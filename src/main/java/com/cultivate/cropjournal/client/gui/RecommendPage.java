package com.cultivate.cropjournal.client.gui;

import static com.cultivate.cropjournal.client.gui.JournalScreen.STATE;
import static com.cultivate.cropjournal.client.gui.JournalScreen.percent;
import static com.cultivate.cropjournal.client.gui.JournalScreen.tr;

import java.util.BitSet;
import java.util.List;
import java.util.Locale;

import com.cultivate.cropjournal.breeding.Planner;
import com.cultivate.cropjournal.data.CropInfo;
import com.cultivate.cropjournal.data.Crops;

/**
 * The Recommendations tab: fixed recipes the journal has every parent of, then pairs of journal crops on a stick set
 * up to plant as many new crops as possible, in the chosen order.
 */
final class RecommendPage {

    private static final int MAX_ROWS = 40;
    private static final int MAX_NEW_ICONS = 14;

    private RecommendPage() {}

    static void build(JournalScreen screen, Doc doc) {
        Planner.Plan plan = screen.plan();
        if (plan == null) {
            doc.text(tr("plan.working"), Style.DETAIL);
            return;
        }
        String search = screen.search();

        mode(screen, doc, false, plan.ready.size());
        mode(screen, doc, true, -1);
        doc.newline();
        if (STATE.poolBreeding) {
            pools(screen, doc, plan, search);
        } else {
            ready(screen, doc, plan, search);
        }
    }

    /** One of the two buttons at the top that pick what the tab shows. */
    private static void mode(JournalScreen screen, Doc doc, boolean pools, int count) {
        String label = tr(pools ? "rec.modePools" : "rec.modeReady");
        if (count > 0) label += " (" + count + ")";
        doc.chip(label, STATE.poolBreeding == pools, button -> {
            STATE.poolBreeding = pools;
            screen.scrollToTop();
            STATE.changed();
        })
            .tip(tr(pools ? "rec.pools" : "rec.ready"));
    }

    private static void ready(JournalScreen screen, Doc doc, Planner.Plan plan, String search) {
        int shown = 0;
        PathPage.cardGrid(doc);
        for (Planner.Method method : plan.ready) {
            if (!search.isEmpty() && !method.target.searchText()
                .contains(search)) continue;
            doc.card();
            PathPage.tiles(doc, method);
            PathPage.method(screen, doc, method);
            shown++;
        }
        doc.endGrid();
        if (shown == 0) {
            doc.text(tr("rec.readyNone"), Style.DETAIL);
            doc.newline();
        }
    }

    private static void pools(JournalScreen screen, Doc doc, Planner.Plan plan, String search) {
        for (Planner.Sort sort : Planner.Sort.values()) {
            doc.chip(
                tr(
                    "rec.sort." + sort.name()
                        .toLowerCase(Locale.ROOT)),
                STATE.sort == sort,
                button -> {
                    STATE.sort = sort;
                    screen.scrollToTop();
                    STATE.changed();
                })
                .tip(
                    tr(
                        "rec.sortTip." + sort.name()
                            .toLowerCase(Locale.ROOT)));
        }
        doc.newline();
        int shown = 0;
        PathPage.cardGrid(doc);
        for (Planner.Suggestion suggestion : plan.suggestions(STATE.sort)) {
            if (shown >= MAX_ROWS) break;
            if (!makesMatch(suggestion.newCrops, search)) continue;
            suggestion(screen, doc, suggestion);
            shown++;
        }
        doc.endGrid();
        if (shown == 0) {
            doc.text(tr(STATE.sort == Planner.Sort.ONLY_NEW ? "rec.noneClean" : "rec.none"), Style.DETAIL);
            doc.newline();
        }
    }

    private static boolean makesMatch(BitSet crops, String search) {
        if (search.isEmpty()) return true;
        List<CropInfo> all = Crops.get()
            .all();
        for (int i = crops.nextSetBit(0); i >= 0; i = crops.nextSetBit(i + 1)) {
            if (all.get(i)
                .searchText()
                .contains(search)) return true;
        }
        return false;
    }

    /**
     * A pool suggestion in two lines: the parents, the new crops and how often one comes, then how much of what grows
     * is new and how many crops it plants that the journal has.
     */
    private static void suggestion(JournalScreen screen, Doc doc, Planner.Suggestion suggestion) {
        List<CropInfo> all = Crops.get()
            .all();
        doc.card();
        JournalScreen.setupTiles(doc, suggestion.setup, Planner.lightWindow(suggestion.cross, suggestion.setup));
        DetailPage.recipe(screen, doc, suggestion.cross.parents);
        doc.word("->", Style.DETAIL);
        int icons = 0;
        for (int i = suggestion.newCrops.nextSetBit(0); i >= 0; i = suggestion.newCrops.nextSetBit(i + 1)) {
            if (icons++ >= MAX_NEW_ICONS) continue;
            screen.cropIcon(doc, all.get(i));
        }
        if (icons > MAX_NEW_ICONS) doc.word("+" + (icons - MAX_NEW_ICONS), Style.DETAIL);
        doc.word(percent(suggestion.newShare), Style.GOOD)
            .tip(tr("rec.shareTip", percent(suggestion.newShare)));
        doc.newline();
        doc.word(tr("rec.ratio", percent(suggestion.newRatio())), Style.DETAIL);
        int unwanted = suggestion.allCrops.cardinality() - suggestion.newCrops.cardinality();
        if (unwanted > 0) {
            doc.word("·", Style.DETAIL);
            doc.word(tr("rec.unwanted", unwanted), Style.HINT)
                .tip(tr("rec.unwantedTip", unwanted, percent(suggestion.unwanted())));
        }
        doc.newline();
    }
}
