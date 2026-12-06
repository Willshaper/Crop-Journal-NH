package com.cultivate.cropjournal.data;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.BitSet;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.TreeSet;

import net.minecraft.block.Block;
import net.minecraft.init.Blocks;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.util.StatCollector;
import net.minecraftforge.oredict.OreDictionary;

import com.gtnewhorizon.cropsnh.api.CropsNHSoilTypes;
import com.gtnewhorizon.cropsnh.api.IBreedingRequirement;
import com.gtnewhorizon.cropsnh.api.ICropMutation;
import com.gtnewhorizon.cropsnh.farming.registries.SoilList;
import com.gtnewhorizon.cropsnh.farming.requirements.SubSoilRequirement;
import com.gtnewhorizon.cropsnh.utility.CropsNHUtils;

/**
 * What can be under and around an empty cross crop stick: the topsoil block, the sub-soil block two below it and the
 * light level. Blocks that let exactly the same crops grow are merged into one choice.
 */
public final class Conditions {

    /** A topsoil block choice and the crops that grow on it. */
    public static final class Topsoil {

        public final ItemStack stack;
        public final String name;
        final BitSet accepts;
        final int rank;

        Topsoil(ItemStack stack, BitSet accepts) {
            this.stack = shown(stack);
            this.name = this.stack.getDisplayName();
            this.accepts = accepts;
            this.rank = soilRank(this.stack);
        }

        public boolean accepts(CropInfo crop) {
            return this.accepts.get(crop.index);
        }
    }

    /** A sub-soil block choice and the sub-soil rules it meets; {@link #none()} meets none. */
    public static final class SubSoil {

        /** Null for "any other block". */
        public final ItemStack stack;
        public final String name;
        private final BitSet meets;
        final int rank;

        SubSoil(ItemStack stack, String name, BitSet meets) {
            this.stack = stack;
            this.name = name;
            this.meets = meets;
            this.rank = stack == null ? VANILLA : rarity(stack);
        }

        public boolean isNone() {
            return this.stack == null;
        }
    }

    /** Ahead of every kind below: the dirt and grass soil goes by "Grass Block", as on Cropdex, not "Dirt". */
    private static final int SOIL_NAME = -1;
    /** Kinds of block, from the most common: what a group of blocks is named after and drawn as. */
    private static final int VANILLA = 0;
    private static final int GT_STORAGE = 1;
    private static final int STORAGE = 2;
    private static final int OTHER = 3;
    private static final int CHISEL = 4;
    private static final int ORE = 5;
    private static final String STORAGE_PREFIX = "block";

    private final List<Topsoil> topsoils = new ArrayList<>();
    private final List<SubSoil> subSoils = new ArrayList<>();
    private final Map<SubSoilRequirement, Integer> ruleIndex = new IdentityHashMap<>();
    private final Map<SubSoilRequirement, String> ruleNames = new IdentityHashMap<>();
    private final int[] lightLevels;
    private final Map<String, BitSet> soilCrops = new TreeMap<>(String.CASE_INSENSITIVE_ORDER);

    Conditions(Crops crops) {
        Map<BitSet, Topsoil> topsoilGroups = new LinkedHashMap<>();
        Map<BitSet, SubSoil> subSoilGroups = new LinkedHashMap<>();
        TreeSet<Integer> levels = new TreeSet<>();

        for (CropInfo crop : crops.all()) {
            for (SubSoilRequirement rule : crop.subSoils) this.ruleIndex.putIfAbsent(rule, this.ruleIndex.size());
        }
        for (ICropMutation mutation : crops.mutations()) {
            for (IBreedingRequirement requirement : mutation.getRequirements()) {
                if (requirement instanceof SubSoilRequirement rule) {
                    this.ruleIndex.putIfAbsent(rule, this.ruleIndex.size());
                }
            }
        }
        for (CropInfo crop : crops.all()) {
            for (ItemStack stack : crop.card.getSoilsForNEI(true)) {
                Block block = CropsNHUtils.getBlockFromItem(stack);
                if (block == null || block == Blocks.air) continue;
                int meta = Math.max(0, Math.min(15, CropsNHUtils.getItemMeta(stack)));
                BitSet accepts = new BitSet();
                for (CropInfo other : crops.all()) {
                    if (other.soil.isRegistered(block, meta)) accepts.set(other.index);
                }
                if (accepts.isEmpty()) continue;
                Topsoil group = topsoilGroups.get(accepts);
                Topsoil candidate = new Topsoil(stack, accepts);
                if (group == null || namesSoilBetter(candidate.rank, candidate.name, group.rank, group.name)) {
                    topsoilGroups.put(accepts, candidate);
                }
            }
            for (SubSoilRequirement rule : crop.subSoils) {
                for (ItemStack stack : rule.getItemsForNEI()) addSubSoil(subSoilGroups, stack);
            }
        }
        for (SubSoilRequirement rule : this.ruleIndex.keySet()) {
            for (ItemStack stack : rule.getItemsForNEI()) addSubSoil(subSoilGroups, stack);
        }
        this.topsoils.addAll(topsoilGroups.values());
        addSoils(crops);
        this.subSoils.add(new SubSoil(null, StatCollector.translateToLocal("cropjournal.subsoil.none"), new BitSet()));
        this.subSoils.addAll(subSoilGroups.values());

        levels.add(0);
        for (CropInfo crop : crops.all()) {
            levels.add(crop.minLight);
            if (crop.maxLight < CropInfo.MAX_LIGHT) levels.add(crop.maxLight + 1);
        }
        this.lightLevels = levels.stream()
            .mapToInt(Integer::intValue)
            .filter(l -> l <= CropInfo.MAX_LIGHT)
            .toArray();
    }

    /**
     * One entry per CropsNH soil type that a crop needs, named after its most common block, as Cropdex lists them.
     * These are the base types, such as gravel and oilsands, not the topsoil groups: a crop that grows on both still
     * shows under each.
     */
    private void addSoils(Crops crops) {
        for (Field field : CropsNHSoilTypes.class.getFields()) {
            Object value;
            try {
                value = field.get(null);
            } catch (IllegalAccessException e) {
                continue;
            }
            if (!(value instanceof SoilList soil)) continue;
            BitSet grows = new BitSet();
            ItemStack best = null;
            String bestName = null;
            int bestRank = 0;
            for (ItemStack stack : (Iterable<ItemStack>) soil.getNEIItemList()::iterator) {
                Block block = CropsNHUtils.getBlockFromItem(stack);
                if (block == null || block == Blocks.air) continue;
                int meta = Math.max(0, Math.min(15, CropsNHUtils.getItemMeta(stack)));
                for (CropInfo crop : crops.all()) {
                    if (!crop.anySoil && crop.soil.isRegistered(block, meta)) grows.set(crop.index);
                }
                ItemStack shown = shown(stack);
                String name = nameOf(shown);
                if (name == null) continue;
                int rank = soilRank(shown);
                if (best == null || namesSoilBetter(rank, name, bestRank, bestName)) {
                    best = shown;
                    bestName = name;
                    bestRank = rank;
                }
            }
            if (best != null && !grows.isEmpty()) {
                this.soilCrops.computeIfAbsent(bestName, n -> new BitSet())
                    .or(grows);
            }
        }
    }

    private void addSubSoil(Map<BitSet, SubSoil> groups, ItemStack stack) {
        if (stack == null || stack.getItem() == null) return;
        BitSet meets = new BitSet();
        for (Map.Entry<SubSoilRequirement, Integer> entry : this.ruleIndex.entrySet()) {
            if (entry.getKey()
                .isValidSubSoil(stack)) meets.set(entry.getValue());
        }
        if (meets.isEmpty()) return;
        SubSoil group = groups.get(meets);
        ItemStack shown = shown(stack);
        String name = nameOf(shown);
        if (name == null) return;
        SubSoil candidate = new SubSoil(shown, name, meets);
        if (group == null || better(candidate.rank, candidate.name, group.rank, group.name)) {
            groups.put(meets, candidate);
        }
    }

    /**
     * The block a sub-soil rule is known by, as Cropdex names them: its most common block, such as "Block of Ardite"
     * rather than one of its ores or Chisel variants.
     */
    public String ruleName(SubSoilRequirement rule) {
        String name = this.ruleNames.get(rule);
        if (name == null) {
            List<ItemStack> blocks = commonFirst(rule.getItemsForNEI());
            name = blocks.isEmpty() ? CropInfo.subSoilName(rule)
                : blocks.get(0)
                    .getDisplayName();
            this.ruleNames.put(rule, name);
        }
        return name;
    }

    /** The blocks, most common first (see {@link #rarity}), each shown with a real metadata. */
    public static List<ItemStack> commonFirst(List<ItemStack> stacks) {
        List<ItemStack> list = new ArrayList<>();
        List<Integer> ranks = new ArrayList<>();
        List<String> names = new ArrayList<>();
        for (ItemStack stack : stacks) {
            if (stack == null || stack.getItem() == null) continue;
            ItemStack shown = shown(stack);
            String name = nameOf(shown);
            if (name == null) continue;
            int rank = rarity(shown);
            int at = list.size();
            while (at > 0 && better(rank, name, ranks.get(at - 1), names.get(at - 1))) at--;
            list.add(at, shown);
            ranks.add(at, rank);
            names.add(at, name);
        }
        return list;
    }

    /** The block's name, or null when it has none or it can't be read. */
    private static String nameOf(ItemStack stack) {
        try {
            String name = stack.getDisplayName();
            return name == null || name.isEmpty() ? null : name;
        } catch (RuntimeException e) {
            return null;
        }
    }

    /**
     * How common a block is, lower first: vanilla blocks, GregTech storage blocks ("Block of Copper"), other storage
     * blocks, other blocks, Chisel variants, then ores.
     */
    private static int rarity(ItemStack stack) {
        boolean storage = false;
        for (int id : OreDictionary.getOreIDs(stack)) {
            String ore = OreDictionary.getOreName(id);
            if (ore.startsWith("ore")) return ORE;
            if (ore.length() > STORAGE_PREFIX.length() && ore.startsWith(STORAGE_PREFIX)
                && Character.isUpperCase(ore.charAt(STORAGE_PREFIX.length()))) {
                storage = true;
            }
        }
        String id = Item.itemRegistry.getNameForObject(stack.getItem());
        if (id == null) return OTHER;
        if (id.contains("blockores")) return ORE;
        String mod = id.indexOf(':') < 0 ? "" : id.substring(0, id.indexOf(':'));
        if ("minecraft".equals(mod)) return VANILLA;
        if ("chisel".equals(mod)) return CHISEL;
        if (storage) return "gregtech".equals(mod) ? GT_STORAGE : STORAGE;
        return OTHER;
    }

    /**
     * Whether a block names a group better than the one it has: it is more common, or it is a vanilla or storage block
     * as common with a shorter name ("Stone" before "Stone Bricks", "Block of Red Garnet" before "Block of Yellow
     * Garnet"; CropsNH keeps both in hash sets). Otherwise the first one stays.
     */
    private static boolean better(int rank, String name, int bestRank, String bestName) {
        if (rank != bestRank) return rank < bestRank;
        return (rank == VANILLA || rank == GT_STORAGE || rank == STORAGE) && name.length() < bestName.length();
    }

    /** How common a topsoil block is, as {@link #rarity}, with grass ahead of every other block. */
    private static int soilRank(ItemStack stack) {
        return CropsNHUtils.getBlockFromItem(stack) == Blocks.grass ? SOIL_NAME : rarity(stack);
    }

    /** Whether a block names its soil better: more common, or as common with a shorter name ("Stone", "Slimy Mud"). */
    private static boolean namesSoilBetter(int rank, String name, int bestRank, String bestName) {
        if (rank != bestRank) return rank < bestRank;
        return name.length() < bestName.length();
    }

    /** The stack to name and draw: a block of any metadata becomes its first one. */
    private static ItemStack shown(ItemStack stack) {
        if (stack.getItemDamage() != OreDictionary.WILDCARD_VALUE) return stack;
        ItemStack copy = stack.copy();
        copy.setItemDamage(0);
        return copy;
    }

    /**
     * Every soil a crop needs by name, A to Z, and the crops that grow on it; crops that grow on any soil aren't in.
     */
    public Map<String, BitSet> soilCrops() {
        return Collections.unmodifiableMap(this.soilCrops);
    }

    public List<Topsoil> topsoils() {
        return Collections.unmodifiableList(this.topsoils);
    }

    /** Every sub-soil choice; the first one is "any other block". */
    public List<SubSoil> subSoils() {
        return Collections.unmodifiableList(this.subSoils);
    }

    public SubSoil none() {
        return this.subSoils.get(0);
    }

    /** Light levels where what can grow changes, lowest first. */
    public int[] lightLevels() {
        return this.lightLevels.clone();
    }

    public boolean meets(SubSoil subSoil, SubSoilRequirement rule) {
        Integer index = this.ruleIndex.get(rule);
        return index != null && subSoil.meets.get(index);
    }

    public boolean meetsAll(SubSoil subSoil, List<SubSoilRequirement> rules) {
        for (SubSoilRequirement rule : rules) {
            if (!meets(subSoil, rule)) return false;
        }
        return true;
    }

    /** Whether the crop grows on an empty cross crop stick set up like this. */
    public boolean grows(CropInfo crop, Topsoil topsoil, SubSoil subSoil, int light) {
        return !crop.unknownRule && topsoil.accepts(crop) && crop.lightOk(light) && meetsAll(subSoil, crop.subSoils);
    }

    public List<Topsoil> topsoilsFor(CropInfo crop) {
        List<Topsoil> list = new ArrayList<>();
        for (Topsoil topsoil : this.topsoils) if (topsoil.accepts(crop)) list.add(topsoil);
        return list;
    }

    /** The sub-soil choices the crop grows with: "any other block" when it needs none. */
    public List<SubSoil> subSoilsFor(CropInfo crop) {
        List<SubSoil> list = new ArrayList<>();
        if (crop.subSoils.isEmpty()) {
            list.add(none());
            return list;
        }
        for (SubSoil subSoil : this.subSoils) if (meetsAll(subSoil, crop.subSoils)) list.add(subSoil);
        return list;
    }

    /** The light levels from {@link #lightLevels()} that the crop grows at. */
    public List<Integer> lightLevelsFor(CropInfo crop) {
        List<Integer> list = new ArrayList<>();
        for (int level : this.lightLevels) if (crop.lightOk(level)) list.add(level);
        if (list.isEmpty()) list.add(crop.minLight);
        return list;
    }
}
