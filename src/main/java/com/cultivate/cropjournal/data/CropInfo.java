package com.cultivate.cropjournal.data;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import net.minecraft.item.ItemStack;
import net.minecraft.util.IIcon;
import net.minecraft.util.StatCollector;
import net.minecraftforge.common.BiomeDictionary;

import com.gtnewhorizon.cropsnh.api.ICropCard;
import com.gtnewhorizon.cropsnh.api.ICropMutation;
import com.gtnewhorizon.cropsnh.api.IGrowthRequirement;
import com.gtnewhorizon.cropsnh.api.IMutationPool;
import com.gtnewhorizon.cropsnh.api.ISoilList;
import com.gtnewhorizon.cropsnh.api.IWorldGrowthRequirement;
import com.gtnewhorizon.cropsnh.farming.SeedStats;
import com.gtnewhorizon.cropsnh.farming.requirements.SubSoilRequirement;
import com.gtnewhorizon.cropsnh.farming.requirements.growth.MachineOnlyGrowthRequirement;
import com.gtnewhorizon.cropsnh.farming.requirements.growth.MaxLightLevelGrowthRequirement;
import com.gtnewhorizon.cropsnh.farming.requirements.growth.MinLightLevelGrowthRequirement;

/** One CropsNH crop and what the journal needs to know about it, read once from CropsNH's registries. */
public final class CropInfo {

    public static final int MAX_LIGHT = 15;

    /** "Needs a block of iron under it to grow" and the like, from CropsNH's English lang file. */
    private static final Pattern SUB_SOIL_TEXT = Pattern
        .compile("Needs (a block from |a block of |an? )?(.+) under it to grow");
    private static final Pattern TOPSOIL_TEXT = Pattern.compile("Grows on (.+)");
    private static final String BLOCK_FROM = "a block from ";
    /** The soil list of crops that grow on any soil. */
    private static final String ANY_SOIL_KEY = ".global.";

    public final ICropCard card;
    public final String id;
    /** Position in {@link Crops#all()}, used for bit sets. */
    public final int index;
    public final int tier;
    public final ISoilList soil;
    public final boolean anySoil;
    public final List<SubSoilRequirement> subSoils;
    public final int minLight;
    public final int maxLight;
    /** Grows on crop sticks, but only the Industrial Farm can harvest it. */
    public final boolean machineOnlyHarvest;
    /** Has a world growth rule the journal doesn't know, so it can't say where it grows. */
    public final boolean unknownRule;
    public final int seedBedTier;
    public final Set<BiomeDictionary.Type> likedTags;
    public final List<IMutationPool> pools = new ArrayList<>();
    /** Fixed recipes that make this crop. */
    public final List<ICropMutation> bredFrom = new ArrayList<>();
    /** Fixed recipes this crop is a parent of. */
    public final List<ICropMutation> breedsInto = new ArrayList<>();
    public final boolean canBreed;
    public final boolean canCross;

    private String name;
    private ItemStack seed;
    private String searchText;

    CropInfo(ICropCard card, int index) {
        List<SubSoilRequirement> subs = new ArrayList<>();
        int min = 0;
        int max = MAX_LIGHT;
        boolean machineOnly = false;
        boolean unknown = false;

        this.card = card;
        this.id = card.getId();
        this.index = index;
        this.tier = card.getTier();
        this.soil = card.getSoilTypes();
        this.anySoil = this.soil.getUnlocalizedItemTooltip()
            .contains(ANY_SOIL_KEY);
        if (card.getGrowthRequirements() != null) {
            for (IGrowthRequirement requirement : card.getGrowthRequirements()) {
                if (requirement instanceof SubSoilRequirement subSoil) {
                    subs.add(subSoil);
                } else if (requirement instanceof MinLightLevelGrowthRequirement) {
                    min = Math.max(min, lightLevel(requirement, "minLightLevel", 0));
                } else if (requirement instanceof MaxLightLevelGrowthRequirement) {
                    max = Math.min(max, lightLevel(requirement, "maxLightLevel", MAX_LIGHT));
                } else if (requirement instanceof MachineOnlyGrowthRequirement) {
                    machineOnly = true;
                } else if (requirement instanceof IWorldGrowthRequirement world && !world.onlyPreventsHarvest()) {
                    unknown = true;
                }
            }
        }
        this.subSoils = Collections.unmodifiableList(subs);
        this.minLight = min;
        this.maxLight = max;
        this.machineOnlyHarvest = machineOnly;
        this.unknownRule = unknown;
        this.seedBedTier = card.getMinSeedBedTier();
        this.likedTags = card.getLikedBiomeTags();
        this.canBreed = card.getBreedingThreshold() >= 0.0f;
        this.canCross = card.getCrossingThreshold() >= 0.0f;
    }

    /** The private light level of a CropsNH light rule; CropsNH has no getter for it. */
    private static int lightLevel(IGrowthRequirement requirement, String field, int fallback) {
        try {
            Field f = requirement.getClass()
                .getDeclaredField(field);
            f.setAccessible(true);
            return f.getInt(requirement);
        } catch (ReflectiveOperationException | RuntimeException e) {
            return fallback;
        }
    }

    public String name() {
        if (this.name == null) this.name = StatCollector.translateToLocal(this.card.getUnlocalizedName());
        return this.name;
    }

    /** The grown plant's sprite, on the block texture sheet. */
    public IIcon icon() {
        IIcon[] sprites = this.card.getSprites();
        return sprites == null || sprites.length == 0 ? null : sprites[sprites.length - 1];
    }

    public IIcon[] stages() {
        IIcon[] sprites = this.card.getSprites();
        return sprites == null ? new IIcon[0] : sprites;
    }

    /** A scanned seed of this crop, for icons and NEI. */
    public ItemStack seed() {
        if (this.seed == null) this.seed = this.card.getSeedItem(SeedStats.DEFAULT_ANALYZED);
        return this.seed;
    }

    public Map<ItemStack, Integer> drops() {
        return this.card.getDropTable();
    }

    /** "Farmland", or "Any soil". */
    public String soilName() {
        if (this.anySoil) return StatCollector.translateToLocal("cropjournal.soil.any");
        String text = StatCollector.translateToLocal(this.soil.getUnlocalizedItemTooltip());
        Matcher matcher = TOPSOIL_TEXT.matcher(text);
        return matcher.matches() ? capitalize(matcher.group(1)) : text;
    }

    public boolean hasLightRule() {
        return this.minLight > 0 || this.maxLight < MAX_LIGHT;
    }

    public boolean lightOk(int light) {
        return light >= this.minLight && light <= this.maxLight;
    }

    /** "Light 9+", "Light ≤ 7", "Light 4-9", or "" without a light rule. */
    public String lightText() {
        return lightText(this.minLight, this.maxLight);
    }

    public static String lightText(int min, int max) {
        if (min <= 0 && max >= MAX_LIGHT) return "";
        if (max >= MAX_LIGHT) return StatCollector.translateToLocalFormatted("cropjournal.light.min", min);
        if (min <= 0) return StatCollector.translateToLocalFormatted("cropjournal.light.max", max);
        if (min == max) return StatCollector.translateToLocalFormatted("cropjournal.light.exact", min);
        return StatCollector.translateToLocalFormatted("cropjournal.light.range", min, max);
    }

    /** "Needs a block of iron under it to grow" becomes "Iron"; other languages keep the whole text. */
    public static String subSoilName(SubSoilRequirement requirement) {
        String description = requirement.getDescription();
        Matcher matcher = SUB_SOIL_TEXT.matcher(description);
        if (!matcher.matches()) return description;
        String name = capitalize(matcher.group(2));
        return BLOCK_FROM.equals(matcher.group(1)) ? name + " block" : name;
    }

    public static String capitalize(String text) {
        return text.isEmpty() ? text : Character.toUpperCase(text.charAt(0)) + text.substring(1);
    }

    /** Lower-case text the search box matches against: name, id and the names of the drops. */
    public String searchText() {
        if (this.searchText == null) {
            StringBuilder text = new StringBuilder(name()).append(' ')
                .append(this.id);
            Map<ItemStack, Integer> drops = drops();
            if (drops != null) {
                for (ItemStack drop : drops.keySet()) {
                    try {
                        text.append(' ')
                            .append(drop.getDisplayName());
                    } catch (RuntimeException e) {
                        // An item whose name can't be read is left out of the search.
                    }
                }
            }
            this.searchText = text.toString()
                .toLowerCase(Locale.ROOT);
        }
        return this.searchText;
    }

    @Override
    public String toString() {
        return this.id;
    }
}
