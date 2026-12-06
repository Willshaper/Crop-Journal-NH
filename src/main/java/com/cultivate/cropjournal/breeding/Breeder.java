package com.cultivate.cropjournal.breeding;

import java.util.ArrayList;
import java.util.BitSet;
import java.util.List;

import com.cultivate.cropjournal.data.Conditions;
import com.cultivate.cropjournal.data.CropInfo;
import com.cultivate.cropjournal.data.Crops;
import com.gtnewhorizon.cropsnh.api.IBreedingRequirement;
import com.gtnewhorizon.cropsnh.api.ICropCard;
import com.gtnewhorizon.cropsnh.api.ICropMutation;
import com.gtnewhorizon.cropsnh.api.IMutationPool;
import com.gtnewhorizon.cropsnh.farming.registries.MutationRegistry;
import com.gtnewhorizon.cropsnh.farming.requirements.SubSoilRequirement;
import com.gtnewhorizon.cropsnh.farming.requirements.breeding.MachineOnlyBreedingRequirement;

/**
 * What one breeding attempt on an empty cross crop stick plants, worked out the way CropsNH 2.0.142 picks it
 * ({@code TileEntityCropSticks.attemptBreeding}), for grown parents around the stick.
 *
 * <ul>
 * <li>Half the attempts spread a parent that can cross (the whole attempt breeds when none can).</li>
 * <li>The rest pick one of the fixed recipes the parents match. If its rules aren't met, or there is none, they pick
 * one of the mutation pools holding at least two of the parents (the same crop twice counts), then one of its
 * crops.</li>
 * <li>Whatever comes out has to grow on this stick, or nothing is planted.</li>
 * </ul>
 */
public final class Breeder {

    private static final double CROSSING_SHARE = 0.5;

    private Breeder() {}

    /** The chance per attempt of each crop (indexed like {@link Crops#all()}), for these parents on this stick. */
    public static double[] outcomes(List<CropInfo> parents, Setup setup) {
        return new Cross(parents).outcomes(setup);
    }

    /** Receives each crop an attempt can plant and its chance; the same crop can come more than once. */
    public interface Sink {

        void accept(CropInfo crop, double chance);
    }

    /**
     * Grown parents around a cross crop stick, with the recipes and pools they match worked out once, so the
     * outcome can be checked cheaply for many stick setups.
     */
    public static final class Cross {

        public final List<CropInfo> parents;
        private final List<CropInfo> crossers = new ArrayList<>();
        private final List<ICropMutation> mutations = new ArrayList<>();
        private final List<CropInfo> outputs = new ArrayList<>();
        private final List<IMutationPool> pools;
        /** Every crop the pools can pick, and its chance for each unit of the attempts that fall to the pools. */
        private final List<CropInfo> poolCrops = new ArrayList<>();
        private final List<Double> poolWeights = new ArrayList<>();
        private final double breedShare;
        private final boolean breeds;

        public Cross(List<CropInfo> parents) {
            List<CropInfo> breeders = new ArrayList<>();
            Crops crops = Crops.get();
            this.parents = parents;
            for (CropInfo parent : parents) {
                if (parent.canCross) this.crossers.add(parent);
                if (parent.canBreed) breeders.add(parent);
            }
            this.breedShare = this.crossers.isEmpty() ? 1.0 : 1.0 - CROSSING_SHARE;
            this.breeds = breeders.size() >= 2;
            if (!this.breeds) {
                this.pools = new ArrayList<>();
                return;
            }
            ArrayList<ICropCard> species = new ArrayList<>();
            for (CropInfo breeder : breeders) species.add(breeder.card);
            List<ICropMutation> found = MutationRegistry.instance.getPossibleDeterministicMutations(species);
            if (found != null) {
                for (ICropMutation mutation : found) {
                    this.mutations.add(mutation);
                    this.outputs.add(crops.of(mutation.getOutput()));
                }
            }
            this.pools = matchingPools(breeders);
            for (IMutationPool pool : this.pools) {
                List<CropInfo> members = crops.members(pool);
                // CropsNH picks among all the pool's crops, the hidden ones too.
                double each = 1.0 / this.pools.size()
                    / Math.max(
                        1,
                        pool.getMembers()
                            .size());
                for (CropInfo member : members) {
                    this.poolCrops.add(member);
                    this.poolWeights.add(each);
                }
            }
        }

        /**
         * True when a fixed recipe of the parents runs on a stick set up like this: then the attempts that breed go to
         * the recipe, and the pools never come in.
         */
        public boolean usesRecipe(Setup setup) {
            for (int i = 0; i < this.mutations.size(); i++) {
                if (this.outputs.get(i) != null && canBreedInWorld(this.mutations.get(i), setup)) return true;
            }
            return false;
        }

        public List<IMutationPool> pools() {
            return this.pools;
        }

        /** Gives every crop an attempt plants on a stick set up like this; a null setup ignores where it grows. */
        public void forEach(Setup setup, Sink sink) {
            for (CropInfo crosser : this.crossers) {
                if (grows(setup, crosser)) sink.accept(crosser, CROSSING_SHARE / this.crossers.size());
            }
            if (!this.breeds) return;
            double poolShare = this.breedShare;
            if (!this.mutations.isEmpty()) {
                double each = this.breedShare / this.mutations.size();
                poolShare = 0.0;
                for (int i = 0; i < this.mutations.size(); i++) {
                    CropInfo output = this.outputs.get(i);
                    if (output != null && canBreedInWorld(this.mutations.get(i), setup)) {
                        if (grows(setup, output)) sink.accept(output, each);
                    } else {
                        poolShare += each;
                    }
                }
            }
            if (poolShare <= 0.0) return;
            for (int i = 0; i < this.poolCrops.size(); i++) {
                CropInfo crop = this.poolCrops.get(i);
                if (grows(setup, crop)) sink.accept(crop, poolShare * this.poolWeights.get(i));
            }
        }

        /** The chance per attempt of each crop on a stick set up like this; a null setup ignores where it grows. */
        public double[] outcomes(Setup setup) {
            double[] chances = new double[Crops.get()
                .all()
                .size()];
            forEach(setup, (crop, chance) -> chances[crop.index] += chance);
            return chances;
        }

        /** The chance per attempt that this crop is planted. */
        public double chanceOf(CropInfo target, Setup setup) {
            double[] sum = new double[1];
            forEach(setup, (crop, chance) -> { if (crop == target) sum[0] += chance; });
            return sum[0];
        }

        /** The crops this cross can plant anywhere. */
        public BitSet support() {
            BitSet set = new BitSet();
            forEach(null, (crop, chance) -> set.set(crop.index));
            return set;
        }
    }

    private static boolean grows(Setup setup, CropInfo crop) {
        return setup == null || setup.grows(crop);
    }

    /** The pools holding at least two of the parents, counting the same crop twice (as CropsNH does). */
    public static List<IMutationPool> matchingPools(List<CropInfo> parents) {
        List<IMutationPool> pools = new ArrayList<>();
        for (IMutationPool pool : Crops.get()
            .pools()) {
            int matches = 0;
            for (CropInfo parent : parents) {
                if (pool.contains(parent.card)) matches++;
            }
            if (matches >= 2) pools.add(pool);
        }
        return pools;
    }

    /** CropsNH's in-world breeding rules of a fixed recipe: not Crop Breeder only, and its sub-soil is there. */
    public static boolean canBreedInWorld(ICropMutation mutation, Setup setup) {
        for (IBreedingRequirement requirement : mutation.getRequirements()) {
            if (requirement instanceof MachineOnlyBreedingRequirement) return false;
            if (requirement instanceof SubSoilRequirement rule && setup != null
                && !Crops.get()
                    .conditions()
                    .meets(setup.subSoil, rule)) {
                return false;
            }
        }
        return true;
    }

    /** True when the recipe can only run in the Crop Breeder. */
    public static boolean isMachineOnly(ICropMutation mutation) {
        for (IBreedingRequirement requirement : mutation.getRequirements()) {
            if (requirement instanceof MachineOnlyBreedingRequirement) return true;
        }
        return false;
    }

    /** A cross crop stick's surroundings: topsoil, sub-soil and light level. */
    public static final class Setup {

        public final Conditions.Topsoil topsoil;
        public final Conditions.SubSoil subSoil;
        public final int light;

        public Setup(Conditions.Topsoil topsoil, Conditions.SubSoil subSoil, int light) {
            this.topsoil = topsoil;
            this.subSoil = subSoil;
            this.light = light;
        }

        public boolean grows(CropInfo crop) {
            return Crops.get()
                .conditions()
                .grows(crop, this.topsoil, this.subSoil, this.light);
        }

        @Override
        public boolean equals(Object o) {
            return o instanceof Setup s && s.topsoil == this.topsoil
                && s.subSoil == this.subSoil
                && s.light == this.light;
        }

        @Override
        public int hashCode() {
            return (System.identityHashCode(this.topsoil) * 31 + System.identityHashCode(this.subSoil)) * 31
                + this.light;
        }
    }
}
