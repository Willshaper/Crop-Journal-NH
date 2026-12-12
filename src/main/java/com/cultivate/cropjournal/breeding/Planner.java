package com.cultivate.cropjournal.breeding;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.BitSet;
import java.util.Collections;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import com.cultivate.cropjournal.CropJournal;
import com.cultivate.cropjournal.config.JournalConfig;
import com.cultivate.cropjournal.data.Conditions;
import com.cultivate.cropjournal.data.CropInfo;
import com.cultivate.cropjournal.data.Crops;
import com.cultivate.cropjournal.journal.Journal;
import com.gtnewhorizon.cropsnh.api.IBreedingRequirement;
import com.gtnewhorizon.cropsnh.api.ICropMutation;
import com.gtnewhorizon.cropsnh.api.IMutationPool;
import com.gtnewhorizon.cropsnh.farming.requirements.SubSoilRequirement;

import gregtech.api.enums.GTValues;

/**
 * Works out, from the crops in the journal, what to breed next (recommendations) and how to reach every missing crop
 * (paths). The work runs on a background thread and is kept until the journal changes.
 */
public final class Planner {

    /** How many pool suggestions each order keeps. */
    private static final int MAX_SUGGESTIONS = 60;
    private static final double EPSILON = 1e-9;
    /**
     * What a Crop Breeder recipe counts as on the {@link Route#FASTEST} route, in attempts: far more than any way on
     * sticks, so the Crop Breeder is only used where sticks don't lead, as on the other routes.
     */
    private static final double BREEDER_ATTEMPTS = 10_000.0;
    /**
     * What a step in the player's Crop Breeder counts as on the {@link Route#FASTEST} route: less than any step on
     * sticks, so it wins over sticks for the same parents.
     */
    private static final double PREFERRED_BREEDER_ATTEMPTS = 0.5;
    /** The Crop Breeder's success chance at LV and what each tier above adds (CropsNH's MTECropBreeder). */
    private static final double BREEDER_LV_CHANCE = 0.4;
    private static final double BREEDER_CHANCE_PER_TIER = 0.1;
    /** A stop for the {@link Route#FASTEST} search, far past the passes it needs. */
    private static final int MAX_PASSES = 1_000;
    /** Wave marks while the waves of a route are counted. */
    private static final int WAVE_UNSET = Integer.MIN_VALUE;
    private static final int WAVE_COUNTING = -2;

    private static final ExecutorService WORKER = Executors.newSingleThreadExecutor(runnable -> {
        Thread thread = new Thread(runnable, "Crop Journal planner");
        thread.setDaemon(true);
        thread.setPriority(Thread.MIN_PRIORITY);
        return thread;
    });

    private static Plan plan;
    private static Future<Plan> pending;
    private static BitSet pendingFor;
    private static int pendingBreeder;
    /** The journal a plan failed for, so the same failure isn't worked out and logged again every frame. */
    private static BitSet failedFor;
    private static int failedBreeder;

    private Planner() {}

    /**
     * The plan for the journal as it is now, or null while it is being worked out (it is started if needed). Call it
     * on the client thread.
     */
    public static Plan current(Journal journal) {
        BitSet obtained = obtained(journal);
        int breeder = JournalConfig.preferCropBreeder.voltage();
        if (plan != null && plan.isFor(obtained, breeder)) return plan;
        if (pending != null && pending.isDone()) {
            try {
                plan = pending.get();
            } catch (Exception e) {
                CropJournal.LOG.error("could not work out the breeding plan", e);
                failedFor = pendingFor;
                failedBreeder = pendingBreeder;
            }
            pending = null;
            if (plan != null && plan.isFor(obtained, breeder)) return plan;
        }
        if (pending == null && !(obtained.equals(failedFor) && breeder == failedBreeder)) {
            // Built here, on the client thread, before the worker reads it.
            Crops.get()
                .conditions();
            BitSet snapshot = (BitSet) obtained.clone();
            pendingFor = snapshot;
            pendingBreeder = breeder;
            pending = WORKER.submit(() -> new Plan(snapshot, breeder));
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

    /** How the Pathfinder picks the way to each missing crop, in the order of its buttons. */
    public enum Route {
        /** The fewest attempts in all: each step counts one over its chance, plus the steps to its parents. */
        FASTEST,
        /** Fixed recipes wherever a chain of them leads to the crop; pool breeding only where none does. */
        FIXED_RECIPES,
        /** The fewest breeding steps, which often means pool breeding. */
        FEWEST_STEPS
    }

    /** A way to get one crop: a fixed recipe or two parents sharing a pool. */
    public static final class Method {

        public final CropInfo target;
        public final List<CropInfo> parents;
        /** The fixed recipe, or null when the crop comes from a pool. */
        public final ICropMutation recipe;
        /**
         * This step runs in the Crop Breeder: a recipe only the Crop Breeder runs, or any recipe the player's Crop
         * Breeder runs.
         */
        public final boolean cropBreeder;
        public final Breeder.Cross cross;
        /** The best stick setup for the target, or null for the Crop Breeder. */
        public final Breeder.Setup setup;
        /**
         * The target's chance per attempt on that stick, or per run in the player's Crop Breeder; 0 in a Crop Breeder
         * of
         * a tier the player hasn't set.
         */
        public final double chance;
        /** How many breeding steps away from the journal the target is; 1 is right now. */
        public final int wave;

        Method(CropInfo target, ICropMutation recipe, Breeder.Cross cross, Breeder.Setup setup, double chance,
            int wave) {
            this(target, recipe, false, cross, setup, chance, wave);
        }

        Method(CropInfo target, ICropMutation recipe, boolean cropBreeder, Breeder.Cross cross, Breeder.Setup setup,
            double chance, int wave) {
            this.target = target;
            this.parents = cross.parents;
            this.recipe = recipe;
            this.cropBreeder = cropBreeder;
            this.cross = cross;
            this.setup = setup;
            this.chance = chance;
            this.wave = wave;
        }

        /** The same way, as a step in another wave. */
        Method atWave(int wave) {
            return wave == this.wave ? this
                : new Method(this.target, this.recipe, this.cropBreeder, this.cross, this.setup, this.chance, wave);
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
        /** The player's Crop Breeder tier as a voltage index, 0 for none. */
        public final int breederTier;
        /** Fixed recipes whose parents are all in the journal and whose crop isn't. */
        public final List<Method> ready = new ArrayList<>();
        private final Map<Sort, List<Suggestion>> suggestions = new HashMap<>();
        private final Map<Route, Method[]> methods = new EnumMap<>(Route.class);
        private final Map<Route, int[]> waves = new EnumMap<>(Route.class);
        private final Map<Long, Breeder.Cross> crosses = new HashMap<>();
        /** Each fixed recipe as a way to its crop, worked out once; null for one that grows on no stick. */
        private final Map<ICropMutation, Method> recipeMethods = new HashMap<>();
        private final int size;
        public final long millis;

        Plan(BitSet obtained, int breederTier) {
            long start = System.currentTimeMillis();
            int size = Crops.get()
                .all()
                .size();
            this.obtained = obtained;
            this.breederTier = breederTier;
            this.size = size;
            findReady();
            findSuggestions();
            long[] routeMillis = new long[Route.values().length];
            for (Route route : Route.values()) {
                long routeStart = System.currentTimeMillis();
                place(route, switch (route) {
                    case FEWEST_STEPS -> fewestSteps();
                    case FIXED_RECIPES -> fixedRecipes();
                    case FASTEST -> fastest();
                });
                routeMillis[route.ordinal()] = System.currentTimeMillis() - routeStart;
            }
            this.millis = System.currentTimeMillis() - start;
            CropJournal.LOG.debug(
                "breeding plan for {} crops took {} ms (routes {} ms)",
                obtained.cardinality(),
                this.millis,
                Arrays.toString(routeMillis));
        }

        boolean isFor(BitSet obtained, int breederTier) {
            return this.obtained.equals(obtained) && this.breederTier == breederTier;
        }

        public List<Suggestion> suggestions(Sort sort) {
            List<Suggestion> list = this.suggestions.get(sort);
            return list == null ? Collections.emptyList() : list;
        }

        /**
         * How the route reaches the crop, or null when it is in the journal or can't be bred from it.
         */
        public Method method(CropInfo crop, Route route) {
            return this.methods.get(route)[crop.index];
        }

        /**
         * 0 for a crop in the journal, how many steps deep the route's way to it goes, or -1 when it can't be bred from
         * the journal.
         */
        public int wave(CropInfo crop, Route route) {
            return this.waves.get(route)[crop.index];
        }

        /**
         * The route's breeding steps to the crop, first step first; empty when it is in the journal or out of reach.
         */
        public List<Method> path(CropInfo target, Route route) {
            List<Method> steps = new ArrayList<>();
            Set<CropInfo> seen = new LinkedHashSet<>();
            collect(target, this.methods.get(route), seen, steps);
            steps.sort(Comparator.comparingInt(m -> m.wave));
            return steps;
        }

        private static void collect(CropInfo crop, Method[] methods, Set<CropInfo> seen, List<Method> steps) {
            Method method = methods[crop.index];
            if (method == null || !seen.add(crop)) return;
            for (CropInfo parent : method.parents) collect(parent, methods, seen, steps);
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
                Method method = recipeMethod(output, recipe);
                if (method != null) this.ready.add(method.atWave(1));
            }
            this.ready.sort(Comparator.comparing(m -> m.target.name()));
        }

        /**
         * The recipe as a way to get its output: in the player's Crop Breeder when it runs the recipe, in the world at
         * its best stick, or in a Crop Breeder of the recipe's tier; null when the output grows on no stick the recipe
         * runs on.
         */
        private Method recipeMethod(CropInfo output, ICropMutation recipe) {
            if (this.recipeMethods.containsKey(recipe)) return this.recipeMethods.get(recipe);
            Breeder.Cross cross = new Breeder.Cross(
                Crops.get()
                    .parents(recipe));
            Method method;
            if (this.breederTier > 0 && recipe.getBreedingMachineRecipeEUt() <= GTValues.V[this.breederTier]) {
                double chance = Math.min(1.0, BREEDER_LV_CHANCE + (this.breederTier - 1) * BREEDER_CHANCE_PER_TIER);
                method = new Method(output, recipe, true, cross, null, chance, 0);
            } else if (Breeder.isMachineOnly(recipe)) {
                method = new Method(output, recipe, true, cross, null, 0.0, 0);
            } else {
                Best best = bestFor(output, cross, recipeSubSoils(recipe));
                method = best.setup == null ? null : new Method(output, recipe, cross, best.setup, best.chance, 0);
            }
            this.recipeMethods.put(recipe, method);
            return method;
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

        /** The fewest steps: in waves out from the journal, each crop by its likeliest way the wave it is reachable. */
        private Method[] fewestSteps() {
            Method[] chosen = new Method[this.size];
            BitSet known = (BitSet) this.obtained.clone();
            while (true) {
                List<Method> found = new ArrayList<>();
                for (CropInfo crop : Crops.get()
                    .all()) {
                    if (known.get(crop.index)) continue;
                    Method method = bestMethod(crop, known);
                    if (method != null) found.add(method);
                }
                if (found.isEmpty()) return chosen;
                learn(found, known, chosen);
            }
        }

        /**
         * Fixed recipes first: in waves like {@link #fewestSteps}, but a wave breeds from a pool (or in the Crop
         * Breeder) only when no fixed recipe on a stick leads to a new crop.
         */
        private Method[] fixedRecipes() {
            Method[] chosen = new Method[this.size];
            BitSet known = (BitSet) this.obtained.clone();
            while (true) {
                List<Method> found = new ArrayList<>();
                for (CropInfo crop : Crops.get()
                    .all()) {
                    if (known.get(crop.index)) continue;
                    Method method = bestRecipe(crop, known);
                    if (method != null) found.add(method);
                }
                if (found.isEmpty()) {
                    for (CropInfo crop : Crops.get()
                        .all()) {
                        if (known.get(crop.index)) continue;
                        Method method = bestMethod(crop, known);
                        if (method != null) found.add(method);
                    }
                }
                if (found.isEmpty()) return chosen;
                learn(found, known, chosen);
            }
        }

        private static void learn(List<Method> found, BitSet known, Method[] chosen) {
            for (Method method : found) {
                known.set(method.target.index);
                chosen[method.target.index] = method;
            }
        }

        /**
         * The fewest attempts: every crop by the way whose attempts, added up with the attempts to its parents, are
         * fewest. A step takes one over its chance in attempts on average. Crops are worked out again whenever a crop
         * their way can use gets cheaper, until none does.
         */
        private Method[] fastest() {
            List<CropInfo> all = Crops.get()
                .all();
            Method[] chosen = new Method[this.size];
            double[] cost = new double[this.size];
            BitSet dirty = new BitSet();
            Arrays.fill(cost, Double.POSITIVE_INFINITY);
            for (CropInfo crop : all) {
                if (this.obtained.get(crop.index)) {
                    cost[crop.index] = 0.0;
                } else {
                    dirty.set(crop.index);
                }
            }
            for (int pass = 0; !dirty.isEmpty() && pass < MAX_PASSES; pass++) {
                BitSet next = new BitSet();
                for (int i = dirty.nextSetBit(0); i >= 0; i = dirty.nextSetBit(i + 1)) {
                    CropInfo crop = all.get(i);
                    Cheapest found = cheapest(crop, cost);
                    if (found == null || found.attempts >= cost[i] - EPSILON * Math.max(1.0, found.attempts)) continue;
                    cost[i] = found.attempts;
                    chosen[i] = found.method;
                    usedBy(crop, next);
                }
                next.andNot(this.obtained);
                dirty = next;
            }
            return chosen;
        }

        /** Marks the crops whose way can use this crop: the crops of its fixed recipes and of its pools. */
        private static void usedBy(CropInfo crop, BitSet into) {
            for (ICropMutation recipe : crop.breedsInto) {
                CropInfo output = Crops.get()
                    .of(recipe.getOutput());
                if (output != null) into.set(output.index);
            }
            for (IMutationPool pool : crop.pools) {
                for (CropInfo member : Crops.get()
                    .members(pool)) into.set(member.index);
            }
        }

        /** The way to the target with the fewest attempts in all, from crops with a known cost; null when none. */
        private Cheapest cheapest(CropInfo target, double[] cost) {
            Method bestMethod = null;
            double best = Double.POSITIVE_INFINITY;
            for (ICropMutation recipe : target.bredFrom) {
                List<CropInfo> parents = Crops.get()
                    .parents(recipe);
                if (parents.size() != recipe.getParents()
                    .size()) continue;
                double attempts = parentAttempts(parents, cost);
                if (attempts == Double.POSITIVE_INFINITY) continue;
                Method method = recipeMethod(target, recipe);
                if (method == null) continue;
                if (!method.cropBreeder) {
                    attempts += 1.0 / method.chance;
                } else {
                    attempts += method.chance > 0.0 ? PREFERRED_BREEDER_ATTEMPTS : BREEDER_ATTEMPTS;
                }
                if (attempts < best) {
                    best = attempts;
                    bestMethod = method;
                }
            }
            // As in bestMethod: one setup per sub-soil to compare parents, the full search only for the winner.
            List<Breeder.Setup> quick = quickSetups(target);
            List<CropInfo> members = new ArrayList<>();
            Breeder.Cross bestCross = null;
            // A pool picks each of its crops, hidden ones too, at most once in as many attempts as it has crops: a step
            // from pools takes at least as many attempts as the smallest of the target's pools has crops.
            double fewest = Double.POSITIVE_INFINITY;
            for (IMutationPool pool : target.pools) {
                fewest = Math.min(
                    fewest,
                    Math.max(
                        1,
                        pool.getMembers()
                            .size()));
            }
            for (IMutationPool pool : target.pools) {
                members.clear();
                for (CropInfo member : Crops.get()
                    .members(pool)) {
                    if (member != target && member.canBreed && cost[member.index] < Double.POSITIVE_INFINITY) {
                        members.add(member);
                    }
                }
                members.sort(Comparator.comparingDouble(member -> cost[member.index]));
                for (int i = 0; i < members.size(); i++) {
                    CropInfo a = members.get(i);
                    // The parents come cheapest first: once they and the fewest attempts reach the best, no later pair
                    // can win.
                    if (cost[a.index] + fewest >= best) break;
                    for (int j = i; j < members.size(); j++) {
                        CropInfo b = members.get(j);
                        double parents = j == i ? cost[a.index] : cost[a.index] + cost[b.index];
                        if (parents + fewest >= best) break;
                        Breeder.Cross cross = cross(a, b);
                        double chance = 0.0;
                        for (Breeder.Setup setup : quick) chance = Math.max(chance, cross.chanceOf(target, setup));
                        if (chance <= EPSILON || parents + 1.0 / chance >= best) continue;
                        best = parents + 1.0 / chance;
                        bestCross = cross;
                    }
                }
            }
            if (bestCross != null) {
                Best found = bestFor(target, bestCross, Collections.emptyList());
                bestMethod = new Method(target, null, bestCross, found.setup, found.chance, 0);
            }
            return bestMethod == null ? null : new Cheapest(bestMethod, best);
        }

        /** The attempts to get every parent, the same crop counted once; infinite when one has no known way. */
        private static double parentAttempts(List<CropInfo> parents, double[] cost) {
            double sum = 0.0;
            for (int i = 0; i < parents.size(); i++) {
                CropInfo parent = parents.get(i);
                if (parents.subList(0, i)
                    .contains(parent)) continue;
                sum += cost[parent.index];
            }
            return sum;
        }

        /** Keeps the route's ways, each as a step one wave after its latest parent. */
        private void place(Route route, Method[] chosen) {
            int[] waves = new int[this.size];
            Method[] placed = new Method[this.size];
            Arrays.fill(waves, WAVE_UNSET);
            for (int i = this.obtained.nextSetBit(0); i >= 0; i = this.obtained.nextSetBit(i + 1)) waves[i] = 0;
            for (int i = 0; i < this.size; i++) waveOf(i, chosen, waves, placed);
            this.methods.put(route, placed);
            this.waves.put(route, waves);
        }

        private static int waveOf(int index, Method[] chosen, int[] waves, Method[] placed) {
            if (waves[index] == WAVE_COUNTING) return -1;
            if (waves[index] != WAVE_UNSET) return waves[index];
            Method method = chosen[index];
            int latest = 0;
            if (method == null) {
                waves[index] = -1;
                return -1;
            }
            waves[index] = WAVE_COUNTING;
            for (CropInfo parent : method.parents) {
                int wave = waveOf(parent.index, chosen, waves, placed);
                if (wave < 0) {
                    waves[index] = -1;
                    return -1;
                }
                latest = Math.max(latest, wave);
            }
            waves[index] = latest + 1;
            placed[index] = method.atWave(latest + 1);
            return latest + 1;
        }

        /**
         * A fixed recipe that breeds the target from known crops in the player's Crop Breeder, or else the likeliest
         * one
         * on a stick, or null.
         */
        private Method bestRecipe(CropInfo target, BitSet known) {
            Method best = null;
            for (ICropMutation recipe : target.bredFrom) {
                if (!allKnown(recipe, known)) continue;
                Method method = recipeMethod(target, recipe);
                if (method == null || method.cropBreeder && method.chance <= 0.0) continue;
                if (method.cropBreeder) return method;
                if (best == null || method.chance > best.chance) best = method;
            }
            return best;
        }

        private static boolean allKnown(ICropMutation recipe, BitSet known) {
            List<CropInfo> parents = Crops.get()
                .parents(recipe);
            if (parents.size() != recipe.getParents()
                .size()) return false;
            for (CropInfo parent : parents) {
                if (!known.get(parent.index)) return false;
            }
            return true;
        }

        /**
         * The best way to the crop using only known crops: the player's Crop Breeder when it runs a recipe of them, the
         * likeliest way on crop sticks, or a Crop Breeder recipe when there is no way on sticks.
         */
        private Method bestMethod(CropInfo target, BitSet known) {
            Method best = bestRecipe(target, known);
            if (best != null && best.cropBreeder) return best;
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
                best = new Method(target, null, bestCross, found.setup, found.chance, 0);
            }
            return best != null ? best : breederRecipe(target, known);
        }

        /** A Crop Breeder recipe that breeds the target from known crops, or null. */
        private Method breederRecipe(CropInfo target, BitSet known) {
            for (ICropMutation recipe : target.bredFrom) {
                if (!allKnown(recipe, known)) continue;
                Method method = recipeMethod(target, recipe);
                if (method != null && method.cropBreeder) return method;
            }
            return null;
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

    /** A way to a crop on the {@link Route#FASTEST} route, and its attempts in all. */
    private static final class Cheapest {

        final Method method;
        final double attempts;

        Cheapest(Method method, double attempts) {
            this.method = method;
            this.attempts = attempts;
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
