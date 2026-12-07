package com.cultivate.cropjournal.breeding;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.BitSet;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import com.cultivate.cropjournal.CropJournal;
import com.cultivate.cropjournal.data.Conditions;
import com.cultivate.cropjournal.data.CropInfo;
import com.cultivate.cropjournal.data.Crops;
import com.cultivate.cropjournal.journal.Journal;
import com.gtnewhorizon.cropsnh.api.IBreedingRequirement;
import com.gtnewhorizon.cropsnh.api.ICropMutation;
import com.gtnewhorizon.cropsnh.api.IMutationPool;
import com.gtnewhorizon.cropsnh.farming.requirements.SubSoilRequirement;

/**
 * Works out, from the crops in the journal, what to breed next (recommendations) and how to reach every missing crop
 * (paths). The work runs on a background thread and is kept until the journal changes.
 */
public final class Planner {

    /** How many pool suggestions each order keeps. */
    private static final int MAX_SUGGESTIONS = 60;
    private static final double EPSILON = 1e-9;

    private static final ExecutorService WORKER = Executors.newSingleThreadExecutor(runnable -> {
        Thread thread = new Thread(runnable, "Crop Journal planner");
        thread.setDaemon(true);
        thread.setPriority(Thread.MIN_PRIORITY);
        return thread;
    });

    private static Plan plan;
    private static Future<Plan> pending;
    private static BitSet pendingFor;
    /** The journal a plan failed for, so the same failure isn't worked out and logged again every frame. */
    private static BitSet failedFor;

    private Planner() {}

    /**
     * The plan for the journal as it is now, or null while it is being worked out (it is started if needed). Call it
     * on the client thread.
     */
    public static Plan current(Journal journal) {
        BitSet obtained = obtained(journal);
        if (plan != null && plan.obtained.equals(obtained)) return plan;
        if (pending != null && pending.isDone()) {
            try {
                Plan done = pending.get();
                if (done.obtained.equals(pendingFor)) plan = done;
            } catch (Exception e) {
                CropJournal.LOG.error("could not work out the breeding plan", e);
                failedFor = pendingFor;
            }
            pending = null;
            if (plan != null && plan.obtained.equals(obtained)) return plan;
        }
        if (pending == null && !obtained.equals(failedFor)) {
            // Built here, on the client thread, before the worker reads it.
            Crops.get()
                .conditions();
            BitSet snapshot = (BitSet) obtained.clone();
            pendingFor = snapshot;
            pending = WORKER.submit(() -> new Plan(snapshot));
        }
        return null;
    }

    public static BitSet obtained(Journal journal) {
        BitSet set = new BitSet();
        for (CropInfo crop : Crops.get()
            .all()) {
            if (journal.has(crop)) set.set(crop.index);
        }
        return set;
    }

    /** How suggestions are ordered. */
    public enum Sort {
        /** Highest share of new crops among everything planted. */
        FEWEST_UNWANTED,
        /** Most new crops per attempt. */
        FASTEST,
        /** Only setups where nothing but new crops is planted, the most different new crops first. */
        ONLY_NEW
    }

    /** A way to get one crop: a fixed recipe or two parents sharing a pool. */
    public static final class Method {

        public final CropInfo target;
        public final List<CropInfo> parents;
        /** The fixed recipe, or null when the crop comes from a pool. */
        public final ICropMutation recipe;
        /** Only the Crop Breeder can run this recipe. */
        public final boolean cropBreeder;
        public final Breeder.Cross cross;
        /** The best stick setup for the target, or null for the Crop Breeder. */
        public final Breeder.Setup setup;
        /** The target's chance per attempt on that stick. */
        public final double chance;
        /** How many breeding steps away from the journal the target is; 1 is right now. */
        public final int wave;

        Method(CropInfo target, ICropMutation recipe, Breeder.Cross cross, Breeder.Setup setup, double chance,
            int wave) {
            this.target = target;
            this.parents = cross.parents;
            this.recipe = recipe;
            this.cropBreeder = recipe != null && Breeder.isMachineOnly(recipe);
            this.cross = cross;
            this.setup = setup;
            this.chance = chance;
            this.wave = wave;
        }
    }

    /** Two parents on a stick set up one way, and how much of what it plants is new. */
    public static final class Suggestion {

        public final Breeder.Cross cross;
        public final Breeder.Setup setup;
        public final double newShare;
        public final double plantedShare;
        /** How many different new crops it can plant. */
        public final int kinds;
        /** The new crops it can plant. */
        public final BitSet newCrops;
        /** Every crop it can plant. */
        public final BitSet allCrops;

        Suggestion(Breeder.Cross cross, Breeder.Setup setup, double newShare, double plantedShare, int kinds,
            BitSet newCrops, BitSet allCrops) {
            this.cross = cross;
            this.setup = setup;
            this.newShare = newShare;
            this.plantedShare = plantedShare;
            this.kinds = kinds;
            this.newCrops = newCrops;
            this.allCrops = allCrops;
        }

        /** The share of attempts that plant a crop the journal already has. */
        public double unwanted() {
            return this.plantedShare - this.newShare;
        }

        public double newRatio() {
            return this.plantedShare <= 0.0 ? 0.0 : this.newShare / this.plantedShare;
        }
    }

    /** Everything worked out for one set of obtained crops. */
    public static final class Plan {

        public final BitSet obtained;
        /** Fixed recipes whose parents are all in the journal and whose crop isn't. */
        public final List<Method> ready = new ArrayList<>();
        private final Map<Sort, List<Suggestion>> suggestions = new HashMap<>();
        private final Method[] methods;
        private final int[] waves;
        private final Map<Long, Breeder.Cross> crosses = new HashMap<>();
        public final long millis;

        Plan(BitSet obtained) {
            long start = System.currentTimeMillis();
            int size = Crops.get()
                .all()
                .size();
            this.obtained = obtained;
            this.methods = new Method[size];
            this.waves = new int[size];
            findReady();
            findSuggestions();
            findPaths();
            this.millis = System.currentTimeMillis() - start;
            CropJournal.LOG.debug("breeding plan for {} crops took {} ms", obtained.cardinality(), this.millis);
        }

        public List<Suggestion> suggestions(Sort sort) {
            List<Suggestion> list = this.suggestions.get(sort);
            return list == null ? Collections.emptyList() : list;
        }

        /** How the crop is reached, or null when it is in the journal or can't be bred from it. */
        public Method method(CropInfo crop) {
            return this.methods[crop.index];
        }

        /**
         * 0 for a crop in the journal, the number of steps to breed it, or -1 when it can't be bred from the journal.
         */
        public int wave(CropInfo crop) {
            return this.waves[crop.index];
        }

        /** The breeding steps to the crop, first step first; empty when it is in the journal or out of reach. */
        public List<Method> path(CropInfo target) {
            List<Method> steps = new ArrayList<>();
            Set<CropInfo> seen = new LinkedHashSet<>();
            collect(target, seen, steps);
            steps.sort(Comparator.comparingInt(m -> m.wave));
            return steps;
        }

        private void collect(CropInfo crop, Set<CropInfo> seen, List<Method> steps) {
            Method method = this.methods[crop.index];
            if (method == null || !seen.add(crop)) return;
            for (CropInfo parent : method.parents) collect(parent, seen, steps);
            steps.add(method);
        }

        private Breeder.Cross cross(CropInfo a, CropInfo b) {
            CropInfo low = a.index <= b.index ? a : b;
            CropInfo high = low == a ? b : a;
            long key = ((long) low.index << 32) | high.index;
            return this.crosses.computeIfAbsent(key, k -> {
                List<CropInfo> parents = new ArrayList<>();
                parents.add(low);
                parents.add(high);
                return new Breeder.Cross(parents);
            });
        }

        private void findReady() {
            for (ICropMutation recipe : Crops.get()
                .mutations()) {
                CropInfo output = Crops.get()
                    .of(recipe.getOutput());
                List<CropInfo> parents = Crops.get()
                    .parents(recipe);
                if (output == null || this.obtained.get(output.index)
                    || parents.size() != recipe.getParents()
                        .size()) {
                    continue;
                }
                boolean all = true;
                for (CropInfo parent : parents) all &= this.obtained.get(parent.index);
                if (!all) continue;
                Method method = recipeMethod(output, recipe, 1);
                if (method != null) this.ready.add(method);
            }
            this.ready.sort(Comparator.comparing(m -> m.target.name()));
        }

        /** The recipe as a way to get its output: in the world at its best stick, or in the Crop Breeder. */
        private Method recipeMethod(CropInfo output, ICropMutation recipe, int wave) {
            Breeder.Cross cross = new Breeder.Cross(
                Crops.get()
                    .parents(recipe));
            if (Breeder.isMachineOnly(recipe)) return new Method(output, recipe, cross, null, 0.0, wave);
            Best best = bestFor(output, cross, recipeSubSoils(recipe));
            return best.setup == null ? null : new Method(output, recipe, cross, best.setup, best.chance, wave);
        }

        private void findSuggestions() {
            List<CropInfo> breeders = new ArrayList<>();
            List<Suggestion> byRatio = new ArrayList<>();
            List<Suggestion> bySpeed = new ArrayList<>();
            List<Suggestion> onlyNew = new ArrayList<>();
            for (CropInfo crop : Crops.get()
                .all()) {
                if (this.obtained.get(crop.index) && crop.canBreed) breeders.add(crop);
            }
            for (int i = 0; i < breeders.size(); i++) {
                for (int j = i; j < breeders.size(); j++) {
                    suggest(cross(breeders.get(i), breeders.get(j)), byRatio, bySpeed, onlyNew);
                }
            }
            this.suggestions.put(Sort.FEWEST_UNWANTED, top(byRatio, Sort.FEWEST_UNWANTED));
            this.suggestions.put(Sort.FASTEST, top(bySpeed, Sort.FASTEST));
            this.suggestions.put(Sort.ONLY_NEW, top(onlyNew, Sort.ONLY_NEW));
        }

        private void suggest(Breeder.Cross cross, List<Suggestion> byRatio, List<Suggestion> bySpeed,
            List<Suggestion> onlyNew) {
            BitSet fresh = cross.support();
            fresh.andNot(this.obtained);
            if (fresh.isEmpty()) return;
            Set<Breeder.Setup> setups = new LinkedHashSet<>();
            for (int index = fresh.nextSetBit(0); index >= 0; index = fresh.nextSetBit(index + 1)) {
                setups.addAll(
                    setupsFor(
                        Crops.get()
                            .all()
                            .get(index),
                        Collections.emptyList()));
            }
            BitSet kinds = new BitSet();
            Suggestion ratio = null;
            Suggestion speed = null;
            Suggestion clean = null;
            for (Breeder.Setup setup : setups) {
                // A fixed recipe that runs here is listed under Fixed recipes; this list is pool breeding only.
                if (cross.usesRecipe(setup)) continue;
                double[] sums = new double[2];
                kinds.clear();
                cross.forEach(setup, (crop, chance) -> {
                    sums[1] += chance;
                    if (!this.obtained.get(crop.index)) {
                        sums[0] += chance;
                        kinds.set(crop.index);
                    }
                });
                if (sums[0] <= EPSILON) continue;
                Suggestion s = new Suggestion(cross, setup, sums[0], sums[1], kinds.cardinality(), null, null);
                if (ratio == null || better(s, ratio, Sort.FEWEST_UNWANTED)) ratio = s;
                if (speed == null || better(s, speed, Sort.FASTEST)) speed = s;
                if (s.unwanted() <= EPSILON && (clean == null || better(s, clean, Sort.ONLY_NEW))) clean = s;
            }
            if (ratio != null) byRatio.add(complete(ratio));
            if (speed != null) bySpeed.add(speed == ratio ? byRatio.get(byRatio.size() - 1) : complete(speed));
            if (clean != null) onlyNew.add(complete(clean));
        }

        /** The suggestion with the sets of crops it plants filled in. */
        private Suggestion complete(Suggestion s) {
            BitSet all = new BitSet();
            s.cross.forEach(s.setup, (crop, chance) -> all.set(crop.index));
            BitSet fresh = (BitSet) all.clone();
            fresh.andNot(this.obtained);
            return new Suggestion(s.cross, s.setup, s.newShare, s.plantedShare, s.kinds, fresh, all);
        }

        private static boolean better(Suggestion a, Suggestion b, Sort sort) {
            double ratioA = a.newRatio();
            double ratioB = b.newRatio();
            if (sort == Sort.FEWEST_UNWANTED) {
                if (Math.abs(ratioA - ratioB) > EPSILON) return ratioA > ratioB;
                return a.newShare > b.newShare + EPSILON;
            }
            if (sort == Sort.ONLY_NEW && a.kinds != b.kinds) return a.kinds > b.kinds;
            if (Math.abs(a.newShare - b.newShare) > EPSILON) return a.newShare > b.newShare;
            return ratioA > ratioB + EPSILON;
        }

        private static List<Suggestion> top(List<Suggestion> list, Sort sort) {
            list.sort((a, b) -> better(a, b, sort) ? -1 : better(b, a, sort) ? 1 : 0);
            return Collections
                .unmodifiableList(new ArrayList<>(list.subList(0, Math.min(MAX_SUGGESTIONS, list.size()))));
        }

        /** Breeding waves out from the journal: wave 1 is breedable now, wave 2 once wave 1 is in, and so on. */
        private void findPaths() {
            List<CropInfo> all = Crops.get()
                .all();
            BitSet known = (BitSet) this.obtained.clone();
            Arrays.fill(this.waves, -1);
            for (int i = known.nextSetBit(0); i >= 0; i = known.nextSetBit(i + 1)) this.waves[i] = 0;
            for (int wave = 1;; wave++) {
                List<Method> found = new ArrayList<>();
                for (CropInfo crop : all) {
                    if (known.get(crop.index)) continue;
                    Method method = bestMethod(crop, known, wave);
                    if (method != null) found.add(method);
                }
                if (found.isEmpty()) return;
                for (Method method : found) {
                    known.set(method.target.index);
                    this.methods[method.target.index] = method;
                    this.waves[method.target.index] = wave;
                }
            }
        }

        /**
         * The best way to the crop using only known crops: the likeliest way on crop sticks, or a Crop Breeder recipe
         * when there is no way on sticks.
         */
        private Method bestMethod(CropInfo target, BitSet known, int wave) {
            Method best = null;
            Method breeder = null;
            for (ICropMutation recipe : target.bredFrom) {
                List<CropInfo> parents = Crops.get()
                    .parents(recipe);
                boolean all = parents.size() == recipe.getParents()
                    .size();
                for (CropInfo parent : parents) all &= known.get(parent.index);
                if (!all) continue;
                Method method = recipeMethod(target, recipe, wave);
                if (method == null) continue;
                if (method.cropBreeder) {
                    if (breeder == null) breeder = method;
                } else if (best == null || method.chance > best.chance) {
                    best = method;
                }
            }
            // The target's own chance doesn't depend on topsoil or light, as long as it grows: one setup per sub-soil
            // is enough to compare parents, and only the winner gets the full search for the cleanest stick.
            List<Breeder.Setup> quick = quickSetups(target);
            Breeder.Cross bestCross = null;
            double bestChance = best == null ? EPSILON : best.chance + EPSILON;
            for (IMutationPool pool : target.pools) {
                List<CropInfo> members = new ArrayList<>();
                for (CropInfo member : Crops.get()
                    .members(pool)) {
                    if (member.canBreed && known.get(member.index)) members.add(member);
                }
                for (int i = 0; i < members.size(); i++) {
                    for (int j = i; j < members.size(); j++) {
                        Breeder.Cross cross = cross(members.get(i), members.get(j));
                        for (Breeder.Setup setup : quick) {
                            double chance = cross.chanceOf(target, setup);
                            if (chance > bestChance) {
                                bestChance = chance;
                                bestCross = cross;
                            }
                        }
                    }
                }
            }
            if (bestCross != null) {
                Best found = bestFor(target, bestCross, Collections.emptyList());
                best = new Method(target, null, bestCross, found.setup, found.chance, wave);
            }
            return best != null ? best : breeder;
        }

        /** The stick setup where the cross plants the target most often, preferring the fewest other crops. */
        private Best bestFor(CropInfo target, Breeder.Cross cross, List<Conditions.SubSoil> extraSubs) {
            Best best = new Best();
            for (Breeder.Setup setup : setupsFor(target, extraSubs)) {
                double[] sums = new double[2];
                cross.forEach(setup, (crop, chance) -> {
                    sums[1] += chance;
                    if (crop == target) sums[0] += chance;
                });
                double ratio = sums[1] <= 0.0 ? 0.0 : sums[0] / sums[1];
                if (sums[0] > best.chance + EPSILON
                    || (Math.abs(sums[0] - best.chance) <= EPSILON && ratio > best.ratio + EPSILON)) {
                    best.setup = setup;
                    best.chance = sums[0];
                    best.ratio = ratio;
                }
            }
            return best;
        }
    }

    /** The best setup found for one crop. */
    private static final class Best {

        Breeder.Setup setup;
        double chance;
        double ratio;
    }

    /** The sub-soil choices that meet a recipe's sub-soil rules; empty when it has none. */
    static List<Conditions.SubSoil> recipeSubSoils(ICropMutation recipe) {
        List<SubSoilRequirement> rules = new ArrayList<>();
        List<Conditions.SubSoil> list = new ArrayList<>();
        for (IBreedingRequirement requirement : recipe.getRequirements()) {
            if (requirement instanceof SubSoilRequirement rule) rules.add(rule);
        }
        if (rules.isEmpty()) return list;
        Conditions conditions = Crops.get()
            .conditions();
        for (Conditions.SubSoil subSoil : conditions.subSoils()) {
            if (conditions.meetsAll(subSoil, rules)) list.add(subSoil);
        }
        return list;
    }

    /**
     * Every stick setup the crop grows on: its topsoils, sub-soils and light levels, plus the extra sub-soils (such
     * as a recipe's) that it also grows with.
     */
    static List<Breeder.Setup> setupsFor(CropInfo crop, List<Conditions.SubSoil> extraSubs) {
        Conditions conditions = Crops.get()
            .conditions();
        Set<Conditions.SubSoil> subs = new LinkedHashSet<>(conditions.subSoilsFor(crop));
        List<Breeder.Setup> setups = new ArrayList<>();
        for (Conditions.SubSoil sub : extraSubs) {
            if (conditions.meetsAll(sub, crop.subSoils)) subs.add(sub);
        }
        for (Conditions.Topsoil topsoil : conditions.topsoilsFor(crop)) {
            for (Conditions.SubSoil sub : subs) {
                for (int light : conditions.lightLevelsFor(crop)) setups.add(new Breeder.Setup(topsoil, sub, light));
            }
        }
        return setups;
    }

    /** One setup per sub-soil the crop grows with, on its first topsoil and light level. */
    static List<Breeder.Setup> quickSetups(CropInfo crop) {
        Conditions conditions = Crops.get()
            .conditions();
        List<Conditions.Topsoil> topsoils = conditions.topsoilsFor(crop);
        List<Breeder.Setup> setups = new ArrayList<>();
        if (topsoils.isEmpty()) return setups;
        int light = conditions.lightLevelsFor(crop)
            .get(0);
        for (Conditions.SubSoil sub : conditions.subSoilsFor(crop)) {
            setups.add(new Breeder.Setup(topsoils.get(0), sub, light));
        }
        return setups;
    }

    /** The light levels around the setup's where the cross plants exactly the same, as {min, max}. */
    public static int[] lightWindow(Breeder.Cross cross, Breeder.Setup setup) {
        double[] base = cross.outcomes(setup);
        int min = setup.light;
        int max = setup.light;
        while (min > 0 && same(base, cross.outcomes(new Breeder.Setup(setup.topsoil, setup.subSoil, min - 1)))) min--;
        while (max < CropInfo.MAX_LIGHT
            && same(base, cross.outcomes(new Breeder.Setup(setup.topsoil, setup.subSoil, max + 1)))) {
            max++;
        }
        return new int[] { min, max };
    }

    private static boolean same(double[] a, double[] b) {
        for (int i = 0; i < a.length; i++) {
            if (Math.abs(a[i] - b[i]) > EPSILON) return false;
        }
        return true;
    }
}
