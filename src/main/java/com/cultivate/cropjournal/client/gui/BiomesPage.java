package com.cultivate.cropjournal.client.gui;

import static com.cultivate.cropjournal.client.gui.JournalScreen.STATE;
import static com.cultivate.cropjournal.client.gui.JournalScreen.tr;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

import net.minecraft.world.biome.BiomeGenBase;
import net.minecraftforge.common.BiomeDictionary;

import com.cultivate.cropjournal.data.BiomeInfo;
import com.cultivate.cropjournal.data.CropInfo;
import com.cultivate.cropjournal.data.Crops;

/**
 * The Biomes tab: a table of every biome with its tags, its humidity and how many crops it helps, best first; or,
 * for one crop, the biomes ranked by the nutrients the crop gets there.
 */
final class BiomesPage {

    private static final int GAP = 4;
    private static final int HUMIDITY_WIDTH = 62;
    private static final double NAME_SHARE = 0.235;
    private static final double TAGS_SHARE = 0.37;
    private static final int PERCENT = 100;

    /** How many crops each biome helps; biomes and crops don't change while the game runs. */
    private static final Map<BiomeGenBase, int[]> BOOSTED = new IdentityHashMap<>();

    private BiomesPage() {}

    /** Back to the table of every biome. */
    private static void showAll() {
        STATE.biomeCrop = null;
        STATE.biomesFrom = null;
        STATE.changed();
    }

    static void build(JournalScreen screen, Doc doc) {
        CropInfo crop = STATE.biomeCrop;
        String search = screen.search();
        BiomeGenBase here = BiomeInfo.current();
        List<BiomeGenBase> biomes = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        for (BiomeGenBase biome : BiomeInfo.all()) {
            if (!search.isEmpty() && !text(biome).contains(search)) continue;
            // Some mods register the same biome twice; one row is enough.
            if (seen.add(biome.biomeName + BiomeInfo.tags(biome) + biome.rainfall) || biome == here) biomes.add(biome);
        }

        if (crop != null) {
            State.Place from = STATE.biomesFrom;
            if (from == null) {
                doc.link(tr("biomes.all"), BiomesPage::showAll);
            } else {
                doc.link(JournalScreen.backLabel(from), () -> {
                    STATE.biomesFrom = null;
                    screen.returnTo(from);
                });
                doc.word("·", Style.DETAIL);
                doc.link(tr("biomes.allLink"), BiomesPage::showAll);
            }
            doc.newline();
            screen.cropIcon(doc, crop);
            doc.word(tr("biomes.for", crop.name()), Style.HEADING);
            doc.newline();
            doc.text(tr("biomes.explain"), Style.DETAIL);
            doc.newline();
            biomes.sort(Comparator.comparingInt((BiomeGenBase b) -> -BiomeInfo.bonus(crop, b)));
        } else {
            doc.text(tr("biomes.hint"), Style.DETAIL);
            doc.newline();
            doc.chip(tr("biomes.sortBest"), !STATE.biomesByName, button -> sortByName(screen, false));
            doc.chip(tr("biomes.sortName"), STATE.biomesByName, button -> sortByName(screen, true));
            doc.space(8);
            legend(doc);
            doc.newline();
            if (!STATE.biomesByName) {
                biomes.sort(BiomesPage::compareBest);
            }
        }
        doc.gap(2);
        if (biomes.isEmpty()) {
            doc.text(tr("biomes.none"), Style.DETAIL);
            return;
        }

        Columns columns = new Columns(doc.width);
        doc.row(false);
        doc.at(columns.name)
            .word(tr("biomes.colBiome"), Style.HINT);
        doc.at(columns.tags)
            .word(tr("biomes.colTags"), Style.HINT);
        doc.at(columns.humidity)
            .word(tr("biomes.colHumidity"), Style.HINT);
        doc.at(columns.last)
            .word(tr(crop == null ? "biomes.colBoosted" : "biomes.colNutrients"), Style.HINT);
        doc.endCard();
        doc.divider();

        int total = Crops.get()
            .all()
            .size();
        int[] colors = { Style.GOOD, Style.HINT, Style.WATER };
        boolean shaded = false;
        for (BiomeGenBase biome : biomes) {
            doc.row(shaded);
            shaded = !shaded;
            row(doc, columns, biome, crop, biome == here, total, colors);
        }
        doc.endCard();
    }

    private static void row(Doc doc, Columns columns, BiomeGenBase biome, CropInfo crop, boolean here, int total,
        int[] colors) {
        doc.at(columns.name)
            .fitted(biome.biomeName, here ? Style.NEW : Style.TEXT, columns.nameWidth)
            .tip(t -> {
                t.addLine(Style.hint(tr("biomes.id", biome.biomeID)));
                if (here) t.addLine(Style.hint(tr("biomes.here")));
            });

        List<String> names = new ArrayList<>();
        List<BiomeDictionary.Type> tags = new ArrayList<>(BiomeInfo.tags(biome));
        boolean[] liked = new boolean[tags.size()];
        for (int i = 0; i < tags.size(); i++) {
            names.add(BiomeInfo.tagName(tags.get(i)));
            liked[i] = crop != null && crop.likedTags.contains(tags.get(i));
        }
        doc.at(columns.tags)
            .tags(names, liked, columns.tagsWidth);

        int humidity = BiomeInfo.humidityBonus(biome);
        doc.at(columns.humidity)
            .label(
                Math.round(biome.rainfall * PERCENT) + "%" + (humidity > 0 ? " (+" + humidity + ")" : ""),
                humidity > 0 ? Style.WATER : Style.HINT,
                HUMIDITY_WIDTH)
            .tip(tr("biomes.humidityTip", humidity));

        doc.at(columns.last);
        if (crop == null) {
            int[] counts = boosted(biome);
            doc.segments(counts, colors, total, columns.lastWidth)
                .tip(tr("biomes.boostedTip", counts[0], counts[1], counts[2], humidity));
        } else {
            int bonus = BiomeInfo.bonus(crop, biome);
            doc.word(tr("biomes.nutrients", bonus), bonus > 0 ? Style.GOOD : Style.HINT);
        }
    }

    /** What the colors of the boosted-crops bar mean. */
    private static void legend(Doc doc) {
        String[] keys = { "biomes.legendTwo", "biomes.legendOne", "biomes.legendHumidity" };
        int[] colors = { Style.GOOD, Style.HINT, Style.WATER };
        for (int i = 0; i < keys.length; i++) {
            doc.segments(new int[] { 1 }, new int[] { colors[i] }, 1, 6);
            doc.word(tr(keys[i]), Style.DETAIL);
        }
    }

    private static void sortByName(JournalScreen screen, boolean byName) {
        STATE.biomesByName = byName;
        screen.scrollToTop();
        STATE.changed();
    }

    private static int[] boosted(BiomeGenBase biome) {
        return BOOSTED.computeIfAbsent(biome, BiomeInfo::boosted);
    }

    /**
     * Biomes with a humidity bonus first, since it helps every crop without a liked tag there; then the most crops with
     * two liked tags, the wettest, and the most crops with one liked tag.
     */
    private static int compareBest(BiomeGenBase a, BiomeGenBase b) {
        boolean wetA = BiomeInfo.humidityBonus(a) > 0;
        boolean wetB = BiomeInfo.humidityBonus(b) > 0;
        if (wetA != wetB) return wetA ? -1 : 1;
        int[] countsA = boosted(a);
        int[] countsB = boosted(b);
        if (countsA[0] != countsB[0]) return Integer.compare(countsB[0], countsA[0]);
        if (a.rainfall != b.rainfall) return Float.compare(b.rainfall, a.rainfall);
        return Integer.compare(countsB[1], countsA[1]);
    }

    private static String text(BiomeGenBase biome) {
        StringBuilder text = new StringBuilder(biome.biomeName);
        for (BiomeDictionary.Type tag : BiomeInfo.tags(biome)) text.append(' ')
            .append(tag.name());
        return text.toString()
            .toLowerCase(Locale.ROOT);
    }

    /** Where the table's columns start and how wide they are, for the page width. */
    private static final class Columns {

        final int name = 0;
        final int nameWidth;
        final int tags;
        final int tagsWidth;
        final int humidity;
        final int last;
        final int lastWidth;

        Columns(int width) {
            int inside = width - 2 * 2;
            this.nameWidth = (int) (inside * NAME_SHARE);
            this.tags = this.nameWidth + GAP;
            this.tagsWidth = (int) (inside * TAGS_SHARE);
            this.humidity = this.tags + this.tagsWidth + GAP;
            this.last = this.humidity + HUMIDITY_WIDTH + GAP;
            this.lastWidth = Math.max(20, inside - this.last);
        }
    }
}
