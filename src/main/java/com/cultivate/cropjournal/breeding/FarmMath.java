package com.cultivate.cropjournal.breeding;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import net.minecraft.item.ItemStack;
import net.minecraft.world.biome.BiomeGenBase;
import net.minecraftforge.common.BiomeDictionary;
import net.minecraftforge.fluids.FluidRegistry;

import com.cultivate.cropjournal.data.BiomeInfo;
import com.cultivate.cropjournal.data.CropInfo;
import com.cultivate.cropjournal.data.Fertilizers;
import com.gtnewhorizon.cropsnh.api.IPotencyData;
import com.gtnewhorizon.cropsnh.blocks.BlockAdvancedHarvestingUnit;
import com.gtnewhorizon.cropsnh.blocks.BlockEnvironmentalEnhancementUnit;
import com.gtnewhorizon.cropsnh.blocks.BlockFertilizerUnit;
import com.gtnewhorizon.cropsnh.blocks.BlockGrowthAccelerationUnit;
import com.gtnewhorizon.cropsnh.blocks.BlockOverclockedGrowthAccelerationUnit;
import com.gtnewhorizon.cropsnh.blocks.BlockSeedBed;
import com.gtnewhorizon.cropsnh.farming.registries.HydrationRegistry;
import com.gtnewhorizon.cropsnh.handler.ConfigurationHandler;
import com.gtnewhorizon.cropsnh.items.ItemEnvironmentalModule;
import com.gtnewhorizon.cropsnh.tileentity.TileEntityCropSticks;
import com.gtnewhorizon.cropsnh.tileentity.multi.MTEIndustrialFarm;
import com.gtnewhorizon.cropsnh.tileentity.singleblock.MTECropManager;

import gregtech.api.enums.GTValues;

/**
 * What an Industrial Farm makes from one crop, worked out the way CropsNH 2.0.142's {@code MTEIndustrialFarm} does:
 * nutrients from biome, environment modules, water and fertilizer; growth from the crop's tier and growth stat and the
 * upgrades; drops from the gain stat, the seed bed tier and the harvest upgrades.
 */
public final class FarmMath {

    public static final int MIN_TIER = BlockSeedBed.MIN_TIER;
    public static final int MAX_TIER = BlockSeedBed.MAX_TIER;
    public static final int OC_MIN_TIER = BlockOverclockedGrowthAccelerationUnit.MIN_TIER;
    public static final int MAX_EEU = BlockEnvironmentalEnhancementUnit.MAX_UPGRADE_COUNT;
    public static final int MAX_FU = BlockFertilizerUnit.MAX_UPGRADE_COUNT;
    public static final int MAX_AHU = BlockAdvancedHarvestingUnit.MAX_UPGRADE_COUNT;
    public static final int MAX_OCGAU = BlockOverclockedGrowthAccelerationUnit.MAX_UPGRADE_COUNT;
    public static final int MAX_STAT = 31;
    public static final double CYCLES_PER_HOUR = 3600.0 * 20.0 / MTEIndustrialFarm.CYCLE_DURATION;
    private static final double CHANCE_SCALE = 10_000.0;
    private static final int OVERCLOCK_EU_FACTOR = 4;
    private static final int MAX_MODULE_META = 256;
    /** Crop Managers come in LV to UMV. */
    public static final int MANAGER_MIN_TIER = 1;
    public static final int MANAGER_MAX_TIER = 12;
    /** How many blocks above and below itself a Crop Manager reaches. */
    public static final int MANAGER_HEIGHT = 5;
    private static final int MANAGER_BASE_RADIUS = 3;
    private static final double TICKS_PER_HOUR = 3600.0 * 20.0;
    private static final double GROWTH_TICKS_PER_HOUR = TICKS_PER_HOUR / TileEntityCropSticks.TICK_RATE;
    /** Extra drop rounds per Crop Manager tier ({@code MTECropManager.getHarvestBonusChance}). */
    private static final double MANAGER_HARVEST_BONUS = 0.05;
    /** A Crop Manager tops water and fertilizer back up to 200 once a stick is down to 180: every 20 growth ticks. */
    private static final int MANAGER_REFILL_EVERY = 20;
    /** A harvest costs a Crop Manager an eighth of its voltage, watering or fertilizing a stick a 32nd. */
    private static final int HARVEST_EU_DIVISOR = 8;
    private static final int APPLY_EU_DIVISOR = 32;

    private static List<BiomeDictionary.Type> moduleTags;

    private FarmMath() {}

    /** The farm's settings. */
    public static final class Settings {

        public int tier = MIN_TIER;
        public int seeds = 1;
        public int growth = 1;
        public int gain = 1;
        public int gau;
        public int fu;
        public int ahu;
        public int eeu;
        public int ocgau;
        public boolean fertilizer = true;
        public BiomeGenBase biome;
        /** One tag per environment module (null for none), used for the first {@link #eeu} entries. */
        public final BiomeDictionary.Type[] modules = new BiomeDictionary.Type[MAX_EEU];
        /** The energy hatch tier and amperage, for the overclocked growth unit. */
        public int hatchTier = MIN_TIER;
        public int amps = 1;

        public int upgrades() {
            return this.gau + this.fu + this.ahu + this.eeu + this.ocgau;
        }
    }

    /** One drop and how many the farm makes an hour. */
    public static final class Drop {

        public final ItemStack stack;
        public final double perHour;

        Drop(ItemStack stack, double perHour) {
            this.stack = stack;
            this.perHour = perHour;
        }
    }

    /** A fertilizer and how much of it the farm goes through in an hour when it is the only kind fed. */
    public static final class FertilizerUse {

        public final Fertilizers.Kind kind;
        public final double perHour;
        /** For an item that keeps sticks under full fertilizer: the least and most a stick holds; else 0. */
        public int low;
        public int high;
        /** How many fewer nutrients a stick fed only this gets than the results show; 0 for none. */
        public int nutrientsLost;

        FertilizerUse(Fertilizers.Kind kind, double perHour) {
            this.kind = kind;
            this.perHour = perHour;
        }
    }

    /** The farm's numbers. */
    public static final class Result {

        public int nutrients;
        public int growthRate;
        /** Share of a harvest grown per cycle, per seed; 0 when the crop can't grow. */
        public double progressPerCycle;
        public int overclocks;
        public long eut;
        public int waterPotency;
        public int waterLiters;
        public int fertilizerPotency;
        public final List<FertilizerUse> fertilizers = new ArrayList<>();
        public final List<Drop> drops = new ArrayList<>();
        /** Lang keys of what keeps the farm from running as set up. */
        public final List<String> problems = new ArrayList<>();

        public boolean grows() {
            return this.progressPerCycle > 0.0;
        }
    }

    /** A field of crop sticks that a Crop Manager harvests, and waters and fertilizes when set to. */
    public static final class Field {

        public int tier = MANAGER_MIN_TIER;
        /** Planted sticks in the manager's range; -1 for one full layer around it. */
        public int sticks = -1;
        public boolean water = true;
        public boolean fertilizer = true;
        public boolean sky = true;

        public int sticks() {
            return this.sticks < 0 ? fullLayer(this.tier) : this.sticks;
        }
    }

    /** What a Crop Manager field makes. */
    public static final class FieldResult {

        public int nutrients;
        public int growthRate;
        /** Growth added per growth tick (every 256 game ticks). */
        public int progressPerTick;
        /** 0 when the crop doesn't grow. */
        public double secondsPerHarvest;
        public double eut;
        public double waterLitersPerHour;
        public double fertilizerPotencyPerHour;
        public final List<FertilizerUse> fertilizers = new ArrayList<>();
        public final List<Drop> drops = new ArrayList<>();
        public final List<String> problems = new ArrayList<>();

        public boolean grows() {
            return this.secondsPerHarvest > 0.0;
        }
    }

    /** How far a Crop Manager reaches to each side, as {@code MTECropManager.getHorizontalRadius} has it. */
    public static int managerRadius(int tier) {
        return MANAGER_BASE_RADIUS + Math.max(0, 2 * tier);
    }

    /** The sticks in one layer of a Crop Manager's range, less the manager's own block. */
    public static int fullLayer(int tier) {
        int side = 2 * managerRadius(tier) + 1;
        return side * side - 1;
    }

    /**
     * A field of one crop on crop sticks, harvested by a Crop Manager, worked out the way CropsNH 2.0.142 grows crop
     * sticks in the world ({@code TileEntityCropSticks.doGrowth}) and the manager harvests them
     * ({@code MTECropManager.harvest}).
     */
    public static FieldResult simulateField(CropInfo crop, Settings settings, Field field) {
        FieldResult result = new FieldResult();
        int tier = Math.max(MANAGER_MIN_TIER, Math.min(MANAGER_MAX_TIER, field.tier));
        int sticks = Math.max(0, field.sticks());
        if (crop.machineOnlyHarvest) result.problems.add("field.problem.machineOnly");
        if (!crop.subSoils.isEmpty()) result.problems.add("field.problem.subSoil");
        if (crop.hasLightRule()) result.problems.add("field.problem.light");

        Set<BiomeDictionary.Type> tags = settings.biome == null ? EnumSet.noneOf(BiomeDictionary.Type.class)
            : BiomeInfo.tags(settings.biome);
        int liked = BiomeInfo.liked(crop, tags);
        float rainfall = settings.biome == null ? 0f : settings.biome.rainfall;
        int waterStorage = field.water ? TileEntityCropSticks.MAX_WATER_BONUS_AT : 0;
        result.nutrients = TileEntityCropSticks.getNutrientsPerCycle(
            liked,
            rainfall,
            field.sky,
            waterStorage,
            field.fertilizer ? TileEntityCropSticks.MAX_FERTILIZER_BONUS_AT : 0);
        result.growthRate = TileEntityCropSticks.getGrowthRate(result.nutrients, crop.tier, settings.growth);
        result.progressPerTick = (int) (result.growthRate * ConfigurationHandler.growthMultiplier);

        long voltage = GTValues.V[tier];
        int applications = (field.water ? 1 : 0) + (field.fertilizer ? 1 : 0);
        double applyEu = sticks * applications
            * GROWTH_TICKS_PER_HOUR
            / MANAGER_REFILL_EVERY
            * voltage
            / APPLY_EU_DIVISOR;
        if (field.water) {
            double potency = sticks * GROWTH_TICKS_PER_HOUR;
            IPotencyData water = HydrationRegistry.instance.getPotency(FluidRegistry.WATER);
            if (water != null && water.getPotency() > 0) {
                result.waterLitersPerHour = potency / water.getPotency() * water.getUnitsConsumedPerApplication();
            }
        }
        if (field.fertilizer) {
            // A stick uses one fertilizer a growth tick, and the manager looks at every stick several times in one.
            result.fertilizerPotencyPerHour = sticks * GROWTH_TICKS_PER_HOUR;
            for (Fertilizers.Kind kind : Fertilizers.fluids()) {
                IPotencyData data = kind.potency;
                result.fertilizers.add(
                    new FertilizerUse(
                        kind,
                        result.fertilizerPotencyPerHour / data.getPotency() * data.getUnitsConsumedPerApplication()));
            }
            for (Fertilizers.Kind kind : Fertilizers.items()) {
                IPotencyData data = kind.potency;
                // MTECropManager.applyFertilizer: an item goes on once a stick is down to the threshold, and what
                // would go past the item's cap is lost.
                int cap = data.getMaxStorage(MTECropManager.FERTILIZER_CAP);
                int threshold = Math.max(cap / 2, cap - data.getPotency() / 2);
                int added = Math.min(cap, threshold + data.getPotency()) - threshold;
                if (added <= 0) continue;
                FertilizerUse use = new FertilizerUse(
                    kind,
                    result.fertilizerPotencyPerHour / added * data.getUnitsConsumedPerApplication());
                int nutrients = TileEntityCropSticks
                    .getNutrientsPerCycle(liked, rainfall, field.sky, waterStorage, threshold);
                if (nutrients < result.nutrients) {
                    use.low = threshold;
                    use.high = threshold + added;
                    use.nutrientsLost = result.nutrients - nutrients;
                }
                result.fertilizers.add(use);
            }
        }

        if (result.progressPerTick <= 0) {
            result.problems.add("farm.problem.nutrients");
            result.eut = applyEu / TICKS_PER_HOUR;
            return result;
        }
        int duration = crop.card.getGrowthDuration();
        int growthTicks = duration / result.progressPerTick + (duration % result.progressPerTick == 0 ? 0 : 1);
        result.secondsPerHarvest = growthTicks * TileEntityCropSticks.TICK_RATE / 20.0;
        double harvestsPerHour = 3600.0 / result.secondsPerHarvest;
        result.eut = (sticks * harvestsPerHour * voltage / HARVEST_EU_DIVISOR + applyEu) / TICKS_PER_HOUR;
        if (crop.machineOnlyHarvest) return result;

        double increase = TileEntityCropSticks.getAvgDropCountIncrease(settings.gain);
        double rounds = TileEntityCropSticks.getAvgDropRounds(crop.card, settings.gain)
            * (1.0 + MANAGER_HARVEST_BONUS * tier);
        Map<ItemStack, Integer> table = crop.drops();
        if (table != null) {
            for (Map.Entry<ItemStack, Integer> entry : table.entrySet()) {
                double perHarvest = (entry.getKey().stackSize + increase) * (entry.getValue() / CHANCE_SCALE) * rounds;
                result.drops.add(new Drop(entry.getKey(), perHarvest * harvestsPerHour * sticks));
            }
        }
        return result;
    }

    public static int capacity(int tier) {
        return BlockSeedBed.getCapacity(tier);
    }

    /** How many upgrade blocks the farm has room for. */
    public static int slots(int tier) {
        return BlockSeedBed.getMultiLength(tier);
    }

    /** The biome tags environment modules come in. */
    public static List<BiomeDictionary.Type> moduleTags() {
        if (moduleTags == null) {
            Set<BiomeDictionary.Type> tags = EnumSet.noneOf(BiomeDictionary.Type.class);
            for (int meta = 0; meta < MAX_MODULE_META; meta++) {
                BiomeDictionary.Type tag = ItemEnvironmentalModule.getBiomeTag(meta);
                if (tag != null) tags.add(tag);
            }
            moduleTags = new ArrayList<>(tags);
        }
        return moduleTags;
    }

    public static Result simulate(CropInfo crop, Settings settings) {
        Result result = new Result();
        int tier = Math.max(MIN_TIER, Math.min(MAX_TIER, settings.tier));
        if (crop.seedBedTier > tier) result.problems.add("farm.problem.seedBed");
        if (!crop.subSoils.isEmpty()) result.problems.add("farm.problem.subSoil");
        if (settings.upgrades() > slots(tier)) result.problems.add("farm.problem.slots");
        if (settings.ocgau > 0 && settings.gau > 0) result.problems.add("farm.problem.ocgauGau");
        if (settings.ocgau > 0 && tier < OC_MIN_TIER) result.problems.add("farm.problem.ocgauTier");

        Set<BiomeDictionary.Type> tags = settings.biome == null ? EnumSet.noneOf(BiomeDictionary.Type.class)
            : BiomeInfo.tags(settings.biome);
        for (int i = 0; i < Math.min(settings.eeu, MAX_EEU); i++) {
            if (settings.modules[i] != null) tags.add(settings.modules[i]);
        }
        int fertilizer = settings.fertilizer || settings.fu > 0
            ? MTEIndustrialFarm.SIMULATED_FERTILIZER_STORAGE_WHEN_FERTILIZER_PROVIDED
            : MTEIndustrialFarm.SIMULATED_FERTILIZER_STORAGE_WHEN_FERTILIZER_NOT_PROVIDED;
        result.nutrients = TileEntityCropSticks.getNutrientsPerCycle(
            BiomeInfo.liked(crop, tags),
            settings.biome == null ? 0f : settings.biome.rainfall,
            MTEIndustrialFarm.SIMULATED_CAN_SEE_SKY,
            MTEIndustrialFarm.SIMULATED_WATER_STORAGE,
            fertilizer);
        result.growthRate = TileEntityCropSticks.getGrowthRate(result.nutrients, crop.tier, settings.growth);

        long base = BlockSeedBed.getBaseEUt(tier);
        long power = base;
        power += (long) (base * BlockEnvironmentalEnhancementUnit.BASE_POWER_INCREASE * settings.eeu);
        power += (long) (base * BlockGrowthAccelerationUnit.BASE_POWER_INCREASE * settings.gau);
        power += (long) (base * BlockFertilizerUnit.BASE_POWER_INCREASE * settings.fu);
        power += (long) (base * BlockAdvancedHarvestingUnit.BASE_POWER_INCREASE * settings.ahu);
        if (settings.ocgau > 0) {
            long input = GTValues.V[Math.max(0, Math.min(GTValues.V.length - 1, settings.hatchTier))] * settings.amps;
            while (power * OVERCLOCK_EU_FACTOR <= input) {
                power *= OVERCLOCK_EU_FACTOR;
                result.overclocks++;
            }
        }
        result.eut = power;
        double ocMultiplier = Math.pow(2.0, result.overclocks);

        result.waterPotency = (int) Math.ceil(BlockSeedBed.getWaterConsumption(tier) * ocMultiplier);
        IPotencyData water = HydrationRegistry.instance.getPotency(FluidRegistry.WATER);
        if (water != null && water.getPotency() > 0) {
            result.waterLiters = (int) Math.ceil(result.waterPotency / (double) water.getPotency())
                * water.getUnitsConsumedPerApplication();
        }
        if (settings.fertilizer || settings.fu > 0) {
            result.fertilizerPotency = (int) Math.ceil(BlockSeedBed.getFertilizerConsumption(tier) * ocMultiplier);
            // The farm takes fertilizer only as a fluid, and with a Fertilization Unit only what CropsNH lists for it.
            for (Fertilizers.Kind kind : settings.fu > 0 ? Fertilizers.unitFluids() : Fertilizers.fluids()) {
                IPotencyData data = kind.potency;
                int applications = (int) Math.ceil(result.fertilizerPotency / (double) data.getPotency());
                result.fertilizers.add(
                    new FertilizerUse(
                        kind,
                        (double) applications * data.getUnitsConsumedPerApplication() * CYCLES_PER_HOUR));
            }
        }

        if (result.growthRate <= 0) {
            result.problems.add("farm.problem.nutrients");
            return result;
        }
        int duration = crop.card.getGrowthDuration();
        int ticksPerHarvest = duration / result.growthRate + (duration % result.growthRate == 0 ? 0 : 1);
        double growthMultiplier = (1.0 + settings.gau * BlockGrowthAccelerationUnit.GROWTH_SPEED_BONUS)
            * (1.0 + settings.fu * BlockFertilizerUnit.GROWTH_SPEED_MULTIPLIER)
            * ocMultiplier;
        result.progressPerCycle = 1.0 / Math.max(1, ticksPerHarvest)
            * MTEIndustrialFarm.CYCLE_TICK_RATE_SCALAR
            * growthMultiplier;

        double harvestMultiplier = (1.0 + BlockSeedBed.getHarvestRoundBonus(tier)
            + settings.fu * BlockFertilizerUnit.HARVEST_ROUND_BONUS)
            * (1.0 + settings.ahu * BlockAdvancedHarvestingUnit.HARVEST_ROUND_MULTIPLIER);
        double increase = TileEntityCropSticks.getAvgDropCountIncrease(settings.gain);
        double rounds = TileEntityCropSticks.getAvgDropRounds(crop.card, settings.gain) * harvestMultiplier;
        Map<ItemStack, Integer> table = crop.drops();
        if (table != null) {
            for (Map.Entry<ItemStack, Integer> entry : table.entrySet()) {
                double perCycle = (entry.getKey().stackSize + increase) * (entry.getValue() / CHANCE_SCALE)
                    * rounds
                    * result.progressPerCycle;
                result.drops.add(new Drop(entry.getKey(), perCycle * settings.seeds * CYCLES_PER_HOUR));
            }
        }
        return result;
    }
}
