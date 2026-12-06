package com.cultivate.cropjournal.data;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

import net.minecraft.client.Minecraft;
import net.minecraft.util.MathHelper;
import net.minecraft.world.biome.BiomeGenBase;
import net.minecraftforge.common.BiomeDictionary;

import com.gtnewhorizon.cropsnh.tileentity.TileEntityCropSticks;

/** Biomes and the nutrient bonus a crop gets from them, worked out with CropsNH's own nutrient formula. */
public final class BiomeInfo {

    private static List<BiomeGenBase> biomes;

    private BiomeInfo() {}

    /** Every registered biome, sorted by name. */
    public static List<BiomeGenBase> all() {
        if (biomes == null) {
            biomes = new ArrayList<>();
            for (BiomeGenBase biome : BiomeGenBase.getBiomeGenArray()) {
                if (biome != null && biome.biomeName != null) biomes.add(biome);
            }
            biomes.sort(Comparator.comparing(b -> b.biomeName));
        }
        return biomes;
    }

    public static Set<BiomeDictionary.Type> tags(BiomeGenBase biome) {
        Set<BiomeDictionary.Type> tags = EnumSet.noneOf(BiomeDictionary.Type.class);
        tags.addAll(Arrays.asList(BiomeDictionary.getTypesForBiome(biome)));
        return tags;
    }

    /** "FOREST" as "Forest". */
    public static String tagName(BiomeDictionary.Type tag) {
        String name = tag.name()
            .toLowerCase(Locale.ROOT)
            .replace('_', ' ');
        return CropInfo.capitalize(name);
    }

    public static int liked(CropInfo crop, Set<BiomeDictionary.Type> tags) {
        int count = 0;
        for (BiomeDictionary.Type tag : crop.likedTags) if (tags.contains(tag)) count++;
        return count;
    }

    /** The nutrients a crop gets from its biome: liked tags or humidity, whichever is more. */
    public static int bonus(int liked, float rainfall) {
        return TileEntityCropSticks.getNutrientsPerCycle(liked, rainfall, true, 0, 0)
            - TileEntityCropSticks.getNutrientsPerCycle(0, 0f, true, 0, 0);
    }

    public static int bonus(CropInfo crop, BiomeGenBase biome) {
        return bonus(liked(crop, tags(biome)), biome.rainfall);
    }

    /** The nutrients any crop gets from the biome's humidity alone. */
    public static int humidityBonus(BiomeGenBase biome) {
        return bonus(0, biome.rainfall);
    }

    /**
     * How many crops the biome helps, by where their bonus comes from: two or more liked tags, one liked tag, or
     * humidity alone. A crop whose liked tags give as much as the humidity counts for its tags.
     */
    public static int[] boosted(BiomeGenBase biome) {
        Set<BiomeDictionary.Type> tags = tags(biome);
        int humidity = humidityBonus(biome);
        int[] counts = new int[3];
        for (CropInfo crop : Crops.get()
            .all()) {
            int liked = liked(crop, tags);
            int fromTags = liked == 0 ? 0 : bonus(liked, 0f);
            if (fromTags > 0 && fromTags >= humidity) {
                counts[liked >= 2 ? 0 : 1]++;
            } else if (humidity > 0) {
                counts[2]++;
            }
        }
        return counts;
    }

    /** The biome the player stands in, or null outside a world. */
    public static BiomeGenBase current() {
        Minecraft mc = Minecraft.getMinecraft();
        if (mc.thePlayer == null || mc.theWorld == null) return null;
        return mc.theWorld.getBiomeGenForCoords(
            MathHelper.floor_double(mc.thePlayer.posX),
            MathHelper.floor_double(mc.thePlayer.posZ));
    }
}
