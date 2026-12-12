package com.cultivate.cropjournal.client.gui;

import static com.cultivate.cropjournal.client.gui.JournalScreen.STATE;
import static com.cultivate.cropjournal.client.gui.JournalScreen.percent;
import static com.cultivate.cropjournal.client.gui.JournalScreen.tr;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.TreeMap;

import com.cultivate.cropjournal.breeding.Breeder;
import com.cultivate.cropjournal.breeding.Planner;
import com.cultivate.cropjournal.client.JournalActions;
import com.cultivate.cropjournal.client.JournalClient;
import com.cultivate.cropjournal.config.JournalConfig;
import com.cultivate.cropjournal.data.CropInfo;
import com.cultivate.cropjournal.data.Crops;
import com.cultivate.cropjournal.journal.Journal;
import com.gtnewhorizon.cropsnh.api.IMutationPool;

/**
 * The Breeding tab's Pathfinder: pick a missing crop, and get the breeding steps from the journal to it, each with its
 * parents, the stick to breed on and what else can come out.
 */
final class PathPage {

    private static final int MAX_OTHERS = 12;
    /** How narrow cards side by side may get; on a narrower page they go one per row. */
    private static final int MIN_CARD_WIDTH = 200;

    private PathPage() {}

    static void build(JournalScreen screen, Doc doc) {
        Planner.Plan plan = screen.plan();
        for (Planner.Route route : Planner.Route.values()) routeChip(screen, doc, route);
        doc.newline();
        if (plan == null) {
            doc.text(tr("plan.working"), Style.DETAIL);
            return;
        }
        Journal journal = screen.journal();
        CropInfo target = STATE.pathTarget;
        if (target == null || journal.has(target)) {
            chooser(screen, doc, plan);
        } else {
            path(screen, doc, plan, target, journal);
        }
    }

    /** One of the buttons at the top that pick how the ways to crops are chosen. */
    private static void routeChip(JournalScreen screen, Doc doc, Planner.Route route) {
        String name = route.name()
            .toLowerCase(Locale.ROOT);
        doc.chip(tr("path.route." + name), STATE.route == route, button -> {
            STATE.route = route;
            STATE.changed();
        })
            .tip(tr("path.routeTip." + name));
    }

    /** Missing crops grouped by how many breeding steps away they are. */
    private static void chooser(JournalScreen screen, Doc doc, Planner.Plan plan) {
        String search = screen.search();
        TreeMap<Integer, List<CropInfo>> byWave = new TreeMap<>();
        for (CropInfo crop : Crops.get()
            .all()) {
            int wave = plan.wave(crop, STATE.route);
            if (wave == 0 || !search.isEmpty() && !crop.searchText()
                .contains(search)) continue;
            byWave.computeIfAbsent(wave < 0 ? Integer.MAX_VALUE : wave, w -> new ArrayList<>())
                .add(crop);
        }
        doc.text(tr("path.pick"), Style.DETAIL);
        doc.newline();
        if (byWave.isEmpty()) {
            doc.text(tr(search.isEmpty() ? "path.allDone" : "crops.none"), Style.DETAIL);
            return;
        }
        for (var group : byWave.entrySet()) {
            int wave = group.getKey();
            doc.section(
                wave == Integer.MAX_VALUE ? tr("path.outOfReach")
                    : wave == 1 ? tr("path.groupOne") : tr("path.group", wave));
            for (CropInfo crop : group.getValue()) {
                // As on every page, a click opens the crop's page; a right-click shows its path.
                screen.cropBadge(doc, crop)
                    .onClick(button -> {
                        if (button == 0) {
                            screen.showDetail(crop);
                        } else if (button == 1) {
                            STATE.pathTarget = crop;
                            STATE.pathFrom = null;
                            screen.scrollToTop();
                            STATE.changed();
                        }
                    })
                    .tip(t -> t.addLine(Style.hint(tr("crop.clickHint.path"))));
            }
            doc.newline();
        }
    }

    private static void path(JournalScreen screen, Doc doc, Planner.Plan plan, CropInfo target, Journal journal) {
        State.Place from = STATE.pathFrom;
        if (from == null) {
            doc.link(tr("path.change"), () -> pickAnother());
        } else {
            doc.link(JournalScreen.backLabel(from), () -> {
                STATE.pathFrom = null;
                screen.returnTo(from);
            });
            doc.word("·", Style.DETAIL);
            doc.link(tr("pickAnother"), () -> pickAnother());
        }
        doc.newline();
        doc.crop(target);
        doc.word(target.name(), Style.HEADING);
        doc.link(tr("path.cropPage"), () -> screen.showDetail(target));
        doc.newline();
        int wave = plan.wave(target, STATE.route);
        if (wave < 0) {
            doc.text(
                tr(target.bredFrom.isEmpty() && target.pools.isEmpty() ? "detail.notBred" : "path.noWay"),
                Style.DETAIL);
            return;
        }
        List<Planner.Method> steps = plan.path(target, STATE.route);
        doc.text(steps.size() == 1 ? tr("path.oneStep") : tr("path.steps", steps.size()), Style.DETAIL);
        doc.newline();
        cardGrid(doc);
        for (int i = 0; i < steps.size(); i++) {
            Planner.Method step = steps.get(i);
            boolean ready = true;
            for (CropInfo parent : step.parents) ready &= journal.has(parent);
            doc.card();
            tiles(doc, step);
            doc.word(tr("path.step", i + 1), Style.HEADING);
            if (ready) doc.word(tr("path.ready"), Style.GOOD)
                .tip(tr("path.readyTip"));
            if (JournalConfig.showHaveIt) doc.button(tr("path.haveIt"), () -> journal.add(step.target))
                .tip(tr("path.haveItTip"));
            findButton(doc, step.parents);
            doc.newline();
            method(screen, doc, step);
        }
        doc.endGrid();
    }

    /** Back to the crop list, to pick another crop. */
    private static void pickAnother() {
        STATE.pathTarget = null;
        STATE.pathFrom = null;
        STATE.changed();
    }

    /** Starts laying out cards two per row, when that option is on and the page is wide enough for it. */
    static void cardGrid(Doc doc) {
        doc.grid(JournalConfig.twoCardsPerRow ? 2 : 1, MIN_CARD_WIDTH);
    }

    /** The stick's blocks and light as tiles down the card's right edge, for a method that breeds on a stick. */
    static void tiles(Doc doc, Planner.Method method) {
        if (method.setup == null) return;
        JournalScreen.setupTiles(doc, method.setup, Planner.lightWindow(method.cross, method.setup));
    }

    /**
     * The find button, when FindIt is installed: FindIt highlights the chests near the player with seeds of the crops,
     * and their slots once opened.
     */
    static void findButton(Doc doc, List<CropInfo> crops) {
        if (!JournalClient.isFindItLoaded()) return;
        doc.iconButton(Style.FIND_ICON, () -> JournalActions.find(crops))
            .tip(tr("find.tip"));
    }

    static void method(JournalScreen screen, Doc doc, Planner.Method method) {
        method(screen, doc, method, false);
    }

    /**
     * How a method breeds its crop, in two lines: the parents, the crop and how likely, then the recipe or pool and the
     * other crops the stick can plant, after the find button when find is true. {@link #tiles} shows the stick's
     * blocks.
     */
    static void method(JournalScreen screen, Doc doc, Planner.Method method, boolean find) {
        DetailPage.recipe(screen, doc, method.parents);
        doc.word("->", Style.DETAIL);
        screen.cropIcon(doc, method.target);
        doc.word(method.target.name(), Style.TEXT);
        if (method.setup != null) {
            doc.word(percent(method.chance), Style.GOOD)
                .tip(tr("path.chanceTip", percent(method.chance)));
        } else if (method.cropBreeder && method.chance > 0.0) {
            doc.word(percent(method.chance), Style.GOOD)
                .tip(tr("path.breederChanceTip", percent(method.chance), JournalConfig.preferCropBreeder.name()));
        }
        doc.newline();
        if (find) findButton(doc, method.parents);
        if (method.recipe != null && method.cropBreeder) {
            doc.word(tr("path.viaBreeder", DetailPage.breederTier(method.target)), Style.DETAIL)
                .tip(tr(Breeder.isMachineOnly(method.recipe) ? "path.viaBreederTip" : "path.inBreederTip"));
        } else if (method.recipe != null) {
            doc.word(tr("path.viaRecipe"), Style.DETAIL)
                .tip(tr("path.howTo"));
        } else {
            StringBuilder pools = new StringBuilder();
            for (IMutationPool pool : method.cross.pools()) {
                if (!pool.contains(method.target.card)) continue;
                if (pools.length() > 0) pools.append(", ");
                pools.append(Crops.poolName(pool));
            }
            doc.word(tr("path.viaPool", pools), Style.DETAIL)
                .tip(tr("path.howTo"));
        }
        if (method.setup != null) others(screen, doc, method.cross, method.setup, method.target);
        doc.newline();
    }

    /** The other crops the stick can plant, after "· also" on the current line. */
    private static void others(JournalScreen screen, Doc doc, Breeder.Cross cross, Breeder.Setup setup,
        CropInfo target) {
        double[] outcomes = cross.outcomes(setup);
        List<CropInfo> all = Crops.get()
            .all();
        int shown = 0;
        int more = 0;
        for (int i = 0; i < outcomes.length; i++) {
            if (outcomes[i] <= 0.0 || all.get(i) == target) continue;
            if (shown == 0) doc.word(tr("path.others"), Style.DETAIL);
            if (shown >= MAX_OTHERS) {
                more++;
                continue;
            }
            double chance = outcomes[i];
            screen.cropIcon(doc, all.get(i))
                .tip(t -> t.addLine(tr("path.otherChance", percent(chance))));
            shown++;
        }
        if (more > 0) doc.word("+" + more, Style.DETAIL);
    }
}
