package com.cultivate.cropjournal.client.gui;

import static com.cultivate.cropjournal.client.gui.JournalScreen.STATE;
import static com.cultivate.cropjournal.client.gui.JournalScreen.percent;
import static com.cultivate.cropjournal.client.gui.JournalScreen.tr;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.BitSet;
import java.util.Deque;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.FontRenderer;

import com.cultivate.cropjournal.breeding.Planner;
import com.cultivate.cropjournal.data.CropInfo;
import com.cultivate.cropjournal.data.Crops;
import com.cultivate.cropjournal.data.Notable;
import com.cultivate.cropjournal.journal.Journal;

/**
 * The Breeding tab: fixed recipes the journal has every parent of, pairs of journal crops on a stick set up to plant as
 * many new crops as possible, in the chosen order, the crops worth having at each power tier, or the Pathfinder.
 */
final class BreedingPage {

    private static final int MAX_ROWS = 40;
    private static final int MAX_NEW_ICONS = 14;

    private BreedingPage() {}

    static void build(JournalScreen screen, Doc doc) {
        Planner.Plan plan = screen.plan();
        String search = screen.search();

        for (State.Breeding view : State.Breeding.values()) {
            viewChip(screen, doc, view, view == State.Breeding.READY && plan != null ? plan.ready.size() : -1);
        }
        doc.newline();
        if (STATE.breeding == State.Breeding.NOTABLE) {
            notable(screen, doc, search);
        } else if (STATE.breeding == State.Breeding.PATH) {
            PathPage.build(screen, doc);
        } else if (plan == null) {
            doc.text(tr("plan.working"), Style.DETAIL);
        } else if (STATE.breeding == State.Breeding.POOLS) {
            pools(screen, doc, plan, search);
        } else {
            ready(screen, doc, plan, search);
        }
    }

    /**
     * One of the buttons at the top that pick what the tab shows. The Pathfinder's button, pressed on a path, goes
     * back to its crop list.
     */
    private static void viewChip(JournalScreen screen, Doc doc, State.Breeding view, int count) {
        String label = viewName(view);
        if (count > 0) label += " (" + count + ")";
        doc.chip(label, STATE.breeding == view, button -> {
            if (view == State.Breeding.PATH && STATE.breeding == State.Breeding.PATH) STATE.pathTarget = null;
            STATE.breeding = view;
            STATE.pathFrom = null;
            screen.scrollToTop();
            STATE.changed();
        })
            .tip(tr("rec.modeTip." + key(view)));
    }

    /** The view's name, as on its button and in links back to it. */
    static String viewName(State.Breeding view) {
        return tr("rec.mode." + key(view));
    }

    private static String key(State.Breeding view) {
        return view.name()
            .toLowerCase(Locale.ROOT);
    }

    /**
     * The notable crops of the chosen power tier, or of every tier with its name in front: groups first, framed, then
     * single crops, which also fill the gaps groups leave at line ends, all on one wrapping list, with a box under it
     * that describes the entry the mouse is on.
     */
    private static void notable(JournalScreen screen, Doc doc, String search) {
        tierChip(screen, doc, null);
        for (Notable.Tier tier : Notable.Tier.values()) tierChip(screen, doc, tier);
        doc.newline();
        Journal journal = screen.journal();
        boolean allTiers = STATE.notableTier == null;
        int labelWidth = 0;
        if (allTiers) {
            for (Notable.Tier tier : Notable.Tier.values())
                labelWidth = Math.max(labelWidth, doc.textWidth(tierName(tier)));
        }
        // Room on the left for the frame of a group that starts a line, after the tier names when they are shown.
        int tilesFrom = Doc.FRAME_PAD + 1 + (allTiers ? labelWidth + Doc.SPACING : 0);
        List<Notable.Entry> shown = new ArrayList<>();
        for (Notable.Tier tier : Notable.Tier.values()) {
            if (!allTiers && tier != STATE.notableTier) continue;
            List<Notable.Entry> groups = new ArrayList<>();
            Deque<Notable.Entry> singles = new ArrayDeque<>();
            for (Notable.Entry entry : Notable.all()) {
                if (entry.tier != tier) continue;
                List<CropInfo> crops = entry.crops();
                if (crops.isEmpty() || !matches(entry, crops, search)) continue;
                if (crops.size() > 1) {
                    groups.add(entry);
                } else {
                    singles.add(entry);
                }
            }
            if (groups.isEmpty() && singles.isEmpty()) continue;
            doc.indent(tilesFrom);
            if (allTiers) {
                doc.indent(0);
                // A line between tiers, so each tier's rows read as one block.
                if (!shown.isEmpty()) {
                    doc.gap(2);
                    doc.divider();
                }
                doc.label(tierName(tier), Style.HEADING, labelWidth);
                doc.at(tilesFrom);
                doc.indent(tilesFrom);
            }
            for (Notable.Entry group : groups) {
                // A group that doesn't fit on the rest of the line starts the next one, and single crops fill the gap
                // it leaves. Only a group wider than the page is split over lines.
                int width = group.crops()
                    .size() * (Doc.TILE + Doc.SPACING) - Doc.SPACING
                    + Doc.FRAME_PAD;
                if (!doc.fits(width)) {
                    while (!singles.isEmpty() && doc.fits(Doc.TILE)) {
                        notableEntry(screen, doc, singles.poll(), journal, shown);
                    }
                    doc.newline();
                }
                notableEntry(screen, doc, group, journal, shown);
            }
            while (!singles.isEmpty()) notableEntry(screen, doc, singles.poll(), journal, shown);
            doc.newline();
        }
        doc.indent(0);
        if (shown.isEmpty()) {
            doc.text(tr("crops.none"), Style.DETAIL);
            doc.newline();
            return;
        }
        doc.gap(2);
        doc.place(new Description(doc.width, shown, journal));
        doc.newline();
    }

    private static void tierChip(JournalScreen screen, Doc doc, Notable.Tier tier) {
        doc.chip(tier == null ? tr("notable.tier.all") : tierName(tier), STATE.notableTier == tier, button -> {
            STATE.notableTier = tier;
            screen.scrollToTop();
            STATE.changed();
        });
    }

    static String tierName(Notable.Tier tier) {
        return tr(
            "notable.tier." + tier.name()
                .toLowerCase(Locale.ROOT));
    }

    /** An entry's crop tiles, framed when there are several. */
    private static void notableEntry(JournalScreen screen, Doc doc, Notable.Entry entry, Journal journal,
        List<Notable.Entry> shown) {
        List<Doc.Element> tiles = new ArrayList<>();
        for (CropInfo crop : entry.crops()) tiles.add(notableTile(screen, doc, crop, entry, journal));
        if (tiles.size() > 1) {
            doc.frame(tiles);
            doc.space(Doc.FRAME_PAD + 2);
        }
        shown.add(entry);
    }

    /**
     * A click opens the crop's page, as on every other page; a right-click on a crop the journal lacks finds its path,
     * like the page's Find a path button.
     */
    private static Doc.Element notableTile(JournalScreen screen, Doc doc, CropInfo crop, Notable.Entry entry,
        Journal journal) {
        boolean has = journal.has(crop);
        return screen.cropTip(doc.framedCrop(crop, has), crop)
            .tip(t -> t.addLine(Style.hint(tr(has ? "crop.clickHint.open" : "crop.clickHint.path"))))
            .onClick(button -> {
                if (button == 0) {
                    screen.showDetail(crop);
                } else if (button == 1 && !has) {
                    screen.showPath(crop);
                }
            })
            .onHover(() -> STATE.notableShown = entry);
    }

    /** A single crop goes by its own name, a group by the entry's title. */
    private static String title(Notable.Entry entry, List<CropInfo> crops) {
        return crops.size() == 1 ? crops.get(0)
            .name() : tr("notable." + entry.key + ".title");
    }

    private static boolean matches(Notable.Entry entry, List<CropInfo> crops, String search) {
        if (search.isEmpty()) return true;
        String text = (title(entry, crops) + " " + tr("notable." + entry.key + ".product")).toLowerCase(Locale.ROOT);
        if (text.contains(search)) return true;
        for (CropInfo crop : crops) {
            if (crop.searchText()
                .contains(search)) return true;
        }
        return false;
    }

    private static void ready(JournalScreen screen, Doc doc, Planner.Plan plan, String search) {
        int shown = 0;
        PathPage.cardGrid(doc);
        for (Planner.Method method : plan.ready) {
            if (!search.isEmpty() && !method.target.searchText()
                .contains(search)) continue;
            doc.card();
            PathPage.tiles(doc, method);
            PathPage.method(screen, doc, method, true);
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
        PathPage.findButton(doc, suggestion.cross.parents);
        doc.word(tr("rec.ratio", percent(suggestion.newRatio())), Style.DETAIL);
        int unwanted = suggestion.allCrops.cardinality() - suggestion.newCrops.cardinality();
        if (unwanted > 0) {
            doc.word("·", Style.DETAIL);
            doc.word(tr("rec.unwanted", unwanted), Style.HINT)
                .tip(
                    tr(
                        unwanted == 1 ? "rec.unwantedTipOne" : "rec.unwantedTip",
                        unwanted,
                        percent(suggestion.unwanted())));
        }
        doc.newline();
    }

    /**
     * The box under the notable crops: name, product and tier of the entry the mouse is on (or was on last, or the
     * first), how many of a group's crops the journal has, then its description. As tall as the longest one needs, so
     * it doesn't jump around, and kept in view at the bottom of the page while the list goes on below.
     */
    private static final class Description extends Doc.Element {

        private static final int PADDING = 4;
        private static final int LINE = Doc.TEXT_HEIGHT + 1;
        private static final int MIN_LINES = 4;

        private final FontRenderer font = Minecraft.getMinecraft().fontRenderer;
        private final Notable.Entry first;
        private final Map<Notable.Entry, Text> texts = new HashMap<>();

        Description(int width, List<Notable.Entry> shown, Journal journal) {
            this.first = shown.get(0);
            this.w = width - 1;
            int inside = this.w - 2 * PADDING;
            int lines = MIN_LINES;
            for (Notable.Entry entry : shown) {
                Text text = new Text();
                List<CropInfo> crops = entry.crops();
                text.title = title(entry, crops);
                text.product = " · " + tr("notable." + entry.key + ".product");
                text.tier = " · " + tierName(entry.tier);
                // A heading too long for one line puts product and tier on the next.
                text.split = this.font.getStringWidth(text.title + text.product + text.tier) > inside;
                if (text.split) text.product = text.product.substring(3);
                if (crops.size() > 1) {
                    int have = 0;
                    for (CropInfo crop : crops) if (journal.has(crop)) have++;
                    text.owned = tr("notable.have", have, crops.size());
                }
                for (Object line : this.font.listFormattedStringToWidth(tr("notable." + entry.key + ".note"), inside)) {
                    text.lines.add((String) line);
                }
                this.texts.put(entry, text);
                lines = Math.max(lines, text.height());
            }
            this.h = 2 * PADDING + lines * LINE;
            this.stickBottom = true;
        }

        @Override
        void draw(boolean hovered) {
            Text text = this.texts.get(STATE.notableShown);
            if (text == null) text = this.texts.get(this.first);
            Style.box(this.x, this.y, this.w, this.h, Style.CARD_FILL, Style.CARD_BORDER, 2);
            int left = this.x + PADDING;
            int y = this.y + PADDING + 1;
            int x = draw(text.title, Style.HEADING, left, y);
            if (text.split) {
                x = left;
                y += LINE;
            }
            x = draw(text.product, Style.GOOD, x, y);
            draw(text.tier, Style.DETAIL, x, y);
            y += LINE;
            if (text.owned != null) {
                draw(text.owned, Style.DETAIL, left, y);
                y += LINE;
            }
            for (String line : text.lines) {
                draw(line, Style.TEXT, left, y);
                y += LINE;
            }
        }

        /** Draws the text and returns where the next text on its line goes. */
        private int draw(String text, int color, int x, int y) {
            this.font.drawString(text, x, y, color, false);
            return x + this.font.getStringWidth(text);
        }

        /** What the box shows for one entry, made once per page build. */
        private static final class Text {

            String title;
            String product;
            String tier;
            boolean split;
            String owned;
            final List<String> lines = new ArrayList<>();

            int height() {
                return (this.split ? 2 : 1) + (this.owned == null ? 0 : 1) + this.lines.size();
            }
        }
    }
}
