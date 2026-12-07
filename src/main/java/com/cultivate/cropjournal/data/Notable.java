package com.cultivate.cropjournal.data;

import static com.cultivate.cropjournal.data.Notable.Tier.EV;
import static com.cultivate.cropjournal.data.Notable.Tier.HV;
import static com.cultivate.cropjournal.data.Notable.Tier.IV;
import static com.cultivate.cropjournal.data.Notable.Tier.LV;
import static com.cultivate.cropjournal.data.Notable.Tier.MV;
import static com.cultivate.cropjournal.data.Notable.Tier.PRE_LV;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import com.cultivate.cropjournal.CropJournal;

/**
 * Crops worth having at each power tier, after the GTNH wiki's "Notable Crops by Power Tier" list. The Recommended
 * tab shows them as tiles, from {@link #ENTRIES}.
 */
public final class Notable {

    public enum Tier {
        PRE_LV,
        LV,
        MV,
        HV,
        EV,
        IV
    }

    /**
     * One entry per crop or group of crops: its tier, its key, then the CropsNH crop ids without the {@code cropsnh:}
     * prefix (a typo is logged once). Entries show grouped by tier, groups first, each in the order of these entries:
     * to move an entry to another tier, changing its tier is enough; to reorder, move the entry. Its text is in the
     * lang file under {@code cropjournal.notable.<key>.product} and {@code .note}, plus {@code .title} for a group (a
     * single crop goes by its own name), so it moves with the entry. A crop may be in several entries when it matters
     * again at a later tier; keys must stay unique.
     */
    private static final List<Entry> ENTRIES = Collections.unmodifiableList(
        Arrays.asList(
            // Pre-LV
            entry(PRE_LV, "rubber", "stickyCane", "bonsaiSlimy", "bonsaiRubber", "slimeplant"),
            entry(PRE_LV, "string", "cotton", "flax"),
            entry(PRE_LV, "clay", "clayLily"),
            entry(PRE_LV, "leather", "corium"),
            entry(PRE_LV, "paper", "papyrus"),
            entry(
                PRE_LV,
                "wood",
                "bonsaiOak",
                "bonsaiSpruce",
                "bonsaiBirch",
                "bonsaiJungle",
                "bonsaiAcacia",
                "bonsaiDarkOak"),
            entry(PRE_LV, "fertilizer", "fertilia"),
            entry(
                PRE_LV,
                "oreberries",
                "ironOreBerry",
                "goldOreBerry",
                "copperOreBerry",
                "tinOreBerry",
                "aluminiumOreBerry"),
            entry(
                PRE_LV,
                "dyes",
                "dayflower",
                "allium",
                "azureBluet",
                "whiteTulip",
                "pinkTulip",
                "oxeyeDaisy",
                "blueOrchid",
                "poppy",
                "dandelion",
                "purpleTulip",
                "orangeTulip",
                "redTulip"),
            entry(PRE_LV, "mobFood", "meatrose", "eggPlant", "goldfish"),
            // LV
            entry(LV, "iron", "ferrofern"),
            entry(LV, "tin", "tine"),
            entry(LV, "copper", "coppon"),
            entry(LV, "lead", "plumbilia"),
            entry(LV, "nickel", "nickelback"),
            entry(LV, "zinc", "galvania"),
            entry(LV, "manganese", "pyrolusium"),
            entry(LV, "silver", "argentia"),
            entry(LV, "gold", "auronia"),
            entry(LV, "sulfur", "thiosulfine"),
            entry(LV, "emerald", "bobsYerUncleRanks"),
            entry(LV, "mica", "micadia"),
            entry(LV, "quartz", "evilOre"),
            entry(LV, "salt", "saltyRoot"),
            entry(LV, "ghastTear", "tearstalks"),
            entry(LV, "diamond", "diareed"),
            entry(LV, "lapis", "lazulia"),
            entry(LV, "ardite", "arditeOreBerry"),
            entry(LV, "soulSand", "soulSandLily"),
            entry(LV, "sand", "sandLily"),
            // MV
            entry(MV, "aluminium", "bauxia"),
            entry(MV, "oil", "oilBerry"),
            entry(MV, "oxygen", "sugarBeet"),
            entry(MV, "tantalum", "pyrolusium"),
            entry(
                MV,
                "woodMv",
                "bonsaiOak",
                "bonsaiSpruce",
                "bonsaiBirch",
                "bonsaiJungle",
                "bonsaiAcacia",
                "bonsaiDarkOak"),
            entry(MV, "hemp", "hemp"),
            entry(
                MV,
                "stone",
                "stoneLily",
                "tuffLily",
                "deepslateLily",
                "netherStoneLily",
                "redGraniteLily",
                "blackGraniteLily",
                "marbleLily"),
            entry(MV, "ruby", "rubyne"),
            entry(MV, "garnet", "garnydinia"),
            entry(MV, "micaMv", "micadia"),
            // HV
            entry(HV, "gallium", "thiosulfine", "galvania"),
            entry(HV, "oilHv", "oilBerry"),
            entry(HV, "primordial", "primordialBerry"),
            entry(HV, "magic", "magicalNightshade"),
            entry(HV, "platinum", "platina"),
            entry(HV, "thorium", "godOfThunder"),
            // EV
            entry(EV, "titaniumEv", "bauxia"),
            entry(EV, "quartzEv", "evilOre"),
            entry(EV, "plutonium", "trollplant"),
            entry(EV, "uranium", "reactoria"),
            entry(EV, "uuMatter", "transformium"),
            entry(EV, "titanium", "titania"),
            entry(EV, "tungsten", "scheelinium"),
            // IV and up
            entry(IV, "boron", "saltyRoot"),
            entry(IV, "indium", "plumbilia", "thiosulfine", "galvania"),
            entry(IV, "sunnarium", "glowingCoral"),
            entry(IV, "magicIv", "magicalNightshade"),
            entry(IV, "netherStar", "starWart"),
            entry(IV, "blaze", "blazereed"),
            entry(IV, "iridium", "iridine"),
            entry(IV, "osmium", "osmianth"),
            entry(IV, "naquadah", "stargatium"),
            entry(IV, "space", "spaceFlower")));

    /** Ids already logged as not found, so each is logged once. */
    private static final Set<String> UNKNOWN = new HashSet<>();
    /** The tiers each listed crop is notable at, by full crop id, made on first use. */
    private static Map<String, Set<Tier>> byCrop;

    private Notable() {}

    public static List<Entry> all() {
        return ENTRIES;
    }

    public static boolean isNotable(CropInfo crop) {
        return byCrop().containsKey(crop.id);
    }

    /** The tiers the crop is listed at, lowest first; empty when it isn't listed. */
    public static Set<Tier> tiers(CropInfo crop) {
        Set<Tier> tiers = byCrop().get(crop.id);
        return tiers == null ? Collections.emptySet() : tiers;
    }

    private static Map<String, Set<Tier>> byCrop() {
        if (byCrop == null) {
            Map<String, Set<Tier>> map = new HashMap<>();
            for (Entry entry : ENTRIES) {
                for (String id : entry.cropIds) {
                    map.computeIfAbsent("cropsnh:" + id, key -> EnumSet.noneOf(Tier.class))
                        .add(entry.tier);
                }
            }
            byCrop = map;
        }
        return byCrop;
    }

    private static Entry entry(Tier tier, String key, String... cropIds) {
        return new Entry(tier, key, Arrays.asList(cropIds));
    }

    public static final class Entry {

        public final Tier tier;
        public final String key;
        private final List<String> cropIds;

        private Entry(Tier tier, String key, List<String> cropIds) {
            this.tier = tier;
            this.key = key;
            this.cropIds = cropIds;
        }

        /** The entry's crops this CropsNH version has, in the listed order. */
        public List<CropInfo> crops() {
            List<CropInfo> crops = new ArrayList<>();
            for (String id : this.cropIds) {
                CropInfo crop = Crops.get()
                    .byId("cropsnh:" + id);
                if (crop != null) {
                    crops.add(crop);
                } else if (UNKNOWN.add(id)) {
                    CropJournal.LOG.warn("notable crop list: no crop cropsnh:{} in this CropsNH", id);
                }
            }
            return Collections.unmodifiableList(crops);
        }
    }
}
