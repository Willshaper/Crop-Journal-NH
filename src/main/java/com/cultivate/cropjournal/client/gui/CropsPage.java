package com.cultivate.cropjournal.client.gui;

import static com.cultivate.cropjournal.client.gui.JournalScreen.STATE;
import static com.cultivate.cropjournal.client.gui.JournalScreen.tr;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.BitSet;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.function.IntConsumer;
import java.util.function.IntFunction;

import com.cultivate.cropjournal.data.CropInfo;
import com.cultivate.cropjournal.data.Crops;
import com.cultivate.cropjournal.journal.Journal;
import com.gtnewhorizon.cropsnh.api.IMutationPool;
import com.gtnewhorizon.cropsnh.farming.requirements.SubSoilRequirement;

/** The Crops tab: how many crops the journal has, filters, and every crop as an icon. */
final class CropsPage {

    private static final int STATUS_MISSING = 1;
    private static final int STATUS_OBTAINED = 2;
    private static final int SUB_SOIL_NONE = 1;
    private static final int SUB_SOIL_ANY = 2;
    private static final int SPECIAL_LIGHT = 1;
    private static final int SPECIAL_FARM_ONLY = 2;
    private static final int PROGRESS_WIDTH = 90;

    private static List<Integer> tiers;
    /** Every soil once, by its most common block, and the crops that grow on each. */
    private static List<String> soils;
    private static List<BitSet> soilCrops;
    /** Every sub-soil block once, by name, and the crops that need each. */
    private static List<String> subSoils;
    private static List<BitSet> subSoilCrops;

    private CropsPage() {}

    static void build(JournalScreen screen, Doc doc) {
        Journal journal = screen.journal();
        List<CropInfo> all = Crops.get()
            .all();
        int have = 0;
        for (CropInfo crop : all) if (journal.has(crop)) have++;
        choices();

        doc.word(tr("crops.count", have, all.size()), Style.TEXT);
        doc.bar(all.isEmpty() ? 0 : have / (double) all.size(), PROGRESS_WIDTH, Style.GOOD);
        doc.newline();

        List<IMutationPool> pools = Crops.get()
            .pools();
        List<Filter> filters = Arrays.asList(
            new Filter(STATE.status, labels(3, i -> tr("filter.status." + i)), v -> STATE.status = v),
            new Filter(
                STATE.tier,
                labels(tiers.size() + 1, i -> i == 0 ? tr("filter.tier.any") : tr("filter.tier", tiers.get(i - 1))),
                v -> STATE.tier = v),
            new Filter(
                STATE.pool,
                labels(
                    pools.size() + 1,
                    i -> i == 0 ? tr("filter.pool.any") : tr("filter.pool", Crops.poolName(pools.get(i - 1)))),
                v -> STATE.pool = v),
            new Filter(
                STATE.soil,
                labels(soils.size() + 1, i -> i == 0 ? tr("filter.soil.any") : tr("filter.soil", soils.get(i - 1))),
                v -> STATE.soil = v)
                    .choices(labels(soils.size() + 1, i -> i == 0 ? tr("filter.soil.any") : soils.get(i - 1))),
            new Filter(STATE.subSoil, labels(subSoils.size() + 3, i -> subSoilLabel(i, true)), v -> STATE.subSoil = v)
                .choices(labels(subSoils.size() + 3, i -> subSoilLabel(i, false))),
            new Filter(STATE.special, labels(3, i -> tr("filter.special." + i)), v -> STATE.special = v)
                .tip(tr("filter.specialTip")));
        for (int i = 0; i < filters.size(); i++) {
            Filter filter = filters.get(i);
            int id = i + 1;
            Doc.Element chip = doc
                .chip(filter.labels.get(filter.value), filter.value != 0 || STATE.openFilter == id, button -> {
                    if (button == 1) {
                        filter.set.accept(0);
                        STATE.openFilter = 0;
                    } else {
                        STATE.openFilter = STATE.openFilter == id ? 0 : id;
                    }
                    STATE.changed();
                })
                .tip(tr("filter.tip"));
            if (filter.tip != null) chip.tip(filter.tip);
        }
        if (STATE.status + STATE.tier + STATE.pool + STATE.soil + STATE.subSoil + STATE.special > 0) {
            doc.link(tr("filter.reset"), () -> {
                STATE.status = 0;
                STATE.tier = 0;
                STATE.pool = 0;
                STATE.soil = 0;
                STATE.subSoil = 0;
                STATE.special = 0;
                STATE.openFilter = 0;
                STATE.changed();
            });
        }
        if (STATE.openFilter > 0 && STATE.openFilter <= filters.size()) {
            Filter open = filters.get(STATE.openFilter - 1);
            doc.card();
            for (int v = 0; v < open.choices.size(); v++) {
                int value = v;
                doc.chip(open.choices.get(v), v == open.value, button -> {
                    open.set.accept(value);
                    STATE.openFilter = 0;
                    STATE.changed();
                });
            }
            doc.endCard();
        }
        doc.gap(4);

        String search = screen.search();
        int shown = 0;
        for (CropInfo crop : all) {
            if (!matches(crop, journal, search)) continue;
            gridIcon(screen, doc, crop, journal);
            shown++;
        }
        if (shown == 0) doc.text(tr("crops.none"), Style.DETAIL);
        doc.gap(4);
        doc.text(tr("crops.hint"), Style.HINT);
    }

    /** A crop in the grid: click opens its page, right click adds it to the journal or takes it out. */
    private static void gridIcon(JournalScreen screen, Doc doc, CropInfo crop, Journal journal) {
        boolean has = journal.has(crop);
        screen.cropBadge(doc, crop)
            .tip(t -> t.addLine(Style.hint(tr(has ? "crop.clickHint.remove" : "crop.clickHint.add"))))
            .onClick(button -> {
                if (button == 0) {
                    screen.showDetail(crop);
                } else if (button == 1 && !journal.add(crop)) {
                    journal.remove(crop);
                }
            });
    }

    /**
     * A filter: its value, the chip's label for every choice (0 is "any"), the choices as the open list shows them,
     * and how to set it.
     */
    private static final class Filter {

        final int value;
        final List<String> labels;
        final IntConsumer set;
        List<String> choices;
        /** An extra tooltip line for the filter's chip, or null. */
        String tip;

        Filter(int value, List<String> labels, IntConsumer set) {
            this.value = Math.max(0, Math.min(labels.size() - 1, value));
            this.labels = labels;
            this.choices = labels;
            this.set = set;
        }

        /** The list's own wording, such as "Sand" where the chip says "Soil: Sand". */
        Filter choices(List<String> list) {
            this.choices = list;
            return this;
        }

        Filter tip(String text) {
            this.tip = text;
            return this;
        }
    }

    private static List<String> labels(int count, IntFunction<String> label) {
        List<String> labels = new ArrayList<>(count);
        for (int i = 0; i < count; i++) labels.add(label.apply(i));
        return labels;
    }

    /** A sub-soil choice, with "Sub-soil: " in front of a block for the chip. */
    private static String subSoilLabel(int value, boolean chip) {
        if (value == 0) return tr("filter.subsoil.any");
        if (value == SUB_SOIL_NONE) return tr("filter.subsoil.none");
        if (value == SUB_SOIL_ANY) return tr("filter.subsoil.some");
        String name = subSoils.get(value - 3);
        return chip ? tr("filter.subsoil", name) : name;
    }

    private static boolean matches(CropInfo crop, Journal journal, String search) {
        if (!search.isEmpty() && !crop.searchText()
            .contains(search)) return false;
        boolean has = journal.has(crop);
        if (STATE.status == STATUS_MISSING && has || STATE.status == STATUS_OBTAINED && !has) return false;
        if (STATE.tier > 0 && crop.tier != tiers.get(STATE.tier - 1)) return false;
        if (STATE.pool > 0 && !crop.pools.contains(
            Crops.get()
                .pools()
                .get(STATE.pool - 1))) {
            return false;
        }
        if (STATE.soil > 0 && !crop.anySoil
            && !soilCrops.get(STATE.soil - 1)
                .get(crop.index)) {
            return false;
        }
        if (STATE.subSoil == SUB_SOIL_NONE && !crop.subSoils.isEmpty()) return false;
        if (STATE.subSoil == SUB_SOIL_ANY && crop.subSoils.isEmpty()) return false;
        if (STATE.subSoil > SUB_SOIL_ANY && !subSoilCrops.get(STATE.subSoil - 3)
            .get(crop.index)) return false;
        if (STATE.special == SPECIAL_LIGHT && !crop.hasLightRule()) return false;
        return STATE.special != SPECIAL_FARM_ONLY || crop.machineOnlyHarvest;
    }

    /** The filters' choices, read from the crops once: one per soil, and one per sub-soil rule. */
    private static void choices() {
        if (tiers != null) return;
        TreeSet<Integer> tierSet = new TreeSet<>();
        Map<String, BitSet> subSoilMap = new TreeMap<>(String.CASE_INSENSITIVE_ORDER);
        for (CropInfo crop : Crops.get()
            .all()) {
            tierSet.add(crop.tier);
            // One choice per sub-soil rule, named after its most common block: "Block of Ardite" covers the block
            // and every ardite ore. Rules known by the same block are one choice.
            for (SubSoilRequirement rule : crop.subSoils) {
                subSoilMap.computeIfAbsent(
                    Crops.get()
                        .conditions()
                        .ruleName(rule),
                    n -> new BitSet())
                    .set(crop.index);
            }
        }
        tiers = new ArrayList<>(tierSet);
        // One choice per soil, named after its most common block: "Stone" covers cobblestone, stone bricks and their
        // modded variants.
        Map<String, BitSet> soilMap = Crops.get()
            .conditions()
            .soilCrops();
        soils = new ArrayList<>(soilMap.keySet());
        soilCrops = new ArrayList<>(soilMap.values());
        subSoils = new ArrayList<>(subSoilMap.keySet());
        subSoilCrops = new ArrayList<>(subSoilMap.values());
    }
}
