package com.cultivate.cropjournal.client.gui;

import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.StringJoiner;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.ScaledResolution;
import net.minecraft.init.Blocks;
import net.minecraft.item.ItemStack;
import net.minecraft.util.EnumChatFormatting;
import net.minecraft.util.StatCollector;

import com.cleanroommc.modularui.api.drawable.IDrawable;
import com.cleanroommc.modularui.api.drawable.IKey;
import com.cleanroommc.modularui.factory.ClientGUI;
import com.cleanroommc.modularui.screen.ModularPanel;
import com.cleanroommc.modularui.screen.ModularScreen;
import com.cleanroommc.modularui.screen.UISettings;
import com.cleanroommc.modularui.screen.viewport.GuiContext;
import com.cleanroommc.modularui.theme.WidgetTheme;
import com.cleanroommc.modularui.value.StringValue;
import com.cleanroommc.modularui.widgets.ButtonWidget;
import com.cleanroommc.modularui.widgets.layout.Flow;
import com.cleanroommc.modularui.widgets.textfield.TextFieldWidget;
import com.cultivate.cropjournal.CropJournal;
import com.cultivate.cropjournal.breeding.Breeder;
import com.cultivate.cropjournal.breeding.Planner;
import com.cultivate.cropjournal.client.ClientTickHandler;
import com.cultivate.cropjournal.config.JournalConfig;
import com.cultivate.cropjournal.data.CropInfo;
import com.cultivate.cropjournal.data.Notable;
import com.cultivate.cropjournal.journal.Journal;

/**
 * The journal window: a row of tabs, a search box and the page of the open tab. What the player last looked at
 * (tab, crop, filters, settings) is kept until the game closes.
 */
public final class JournalScreen {

    private static final int MAX_WIDTH = 470;
    private static final int MAX_HEIGHT = 330;
    private static final int MARGIN = 12;
    private static final int PADDING = 6;
    private static final int ROW = 14;
    /** How many pages the crop page's back link remembers. */
    private static final int MAX_BACK = 32;
    /** The light sign's block. */
    private static final ItemStack GLOWSTONE = new ItemStack(Blocks.glowstone);
    /**
     * The gear button's icon, one string per pixel row. Even in size like the button, so it sits in the middle with
     * the same gap on every side.
     */
    private static final String[] GEAR = { "    ##    ", " #  ##  # ", "  ######  ", "  ######  ", "####  ####",
        "####  ####", "  ######  ", "  ######  ", " #  ##  # ", "    ##    " };

    /** The journal's tabs. */
    enum Tab {

        CROPS,
        BREEDING,
        BIOMES,
        FARM,
        /** Behind the gear button, not in the row of tabs. */
        SETTINGS;

        String label() {
            return tr("tab." + name().toLowerCase(Locale.ROOT));
        }
    }

    static final State STATE = new State();

    private final StringValue search = new StringValue("");
    private TextFieldWidget searchField;
    private DocView body;
    private ModularPanel panel;

    private JournalScreen() {}

    /** Opens the journal; on the crop's page when one is given. */
    public static void open(CropInfo crop) {
        ClientTickHandler.openScreenNextTick(() -> openNow(crop));
    }

    private static void openNow(CropInfo crop) {
        JournalScreen screen = new JournalScreen();
        if (crop != null) {
            STATE.tab = Tab.CROPS;
            STATE.detail = crop;
            STATE.back.clear();
            STATE.changed();
        }
        Style.use(JournalConfig.colorScheme);
        ClientGUI.open(
            new ModularScreen(CropJournal.MODID, screen.buildPanel()).useTheme(Style.themeId(Style.scheme)),
            new UISettings());
    }

    private ModularPanel buildPanel() {
        Minecraft mc = Minecraft.getMinecraft();
        ScaledResolution resolution = new ScaledResolution(mc, mc.displayWidth, mc.displayHeight);
        int width = Math.min(MAX_WIDTH, resolution.getScaledWidth() - MARGIN);
        int height = Math.min(MAX_HEIGHT, resolution.getScaledHeight() - MARGIN);
        DocView tabs = new DocView(this::buildTabs, () -> Arrays.asList(STATE.tab, Style.scheme), false);
        this.body = new DocView(this::buildBody, this::stamp, true);
        // The same rounded panel when hovered, or ModularUI draws the theme's square one over the corners.
        IDrawable background = (context, x, y, w, h, theme) -> Style.panel(x, y, w, h);
        // Hidden on pages it filters nothing on; the page below then takes its row.
        this.searchField = new TextFieldWidget().value(this.search)
            .autoUpdateOnChange(true)
            .hintText(tr("search.hint"))
            .widthRel(1f)
            .height(ROW)
            .setEnabledIf(field -> searchShown());
        this.panel = new ModularPanel("cropjournal").size(width, height)
            .padding(PADDING)
            .background(background)
            .hoverBackground(background);
        return this.panel.child(
            Flow.column()
                .sizeRel(1f)
                .childPadding(4)
                .collapseDisabledChild()
                .child(
                    Flow.row()
                        .widthRel(1f)
                        .height(ROW)
                        .childPadding(4)
                        .child(
                            tabs.expanded()
                                .heightRel(1f))
                        .child(
                            new ButtonWidget<>().size(ROW)
                                .overlay(JournalScreen::drawGear)
                                .tooltip(t -> t.addLine(tr("settings.button")))
                                .onMousePressed(button -> {
                                    if (STATE.tab == Tab.SETTINGS) {
                                        showTab(STATE.beforeSettings);
                                    } else {
                                        STATE.beforeSettings = STATE.tab;
                                        showTab(Tab.SETTINGS);
                                    }
                                    return true;
                                }))
                        .child(
                            new ButtonWidget<>().size(ROW)
                                .overlay(IKey.str("x"))
                                .onMousePressed(button -> {
                                    this.panel.closeIfOpen();
                                    return true;
                                })))
                .child(this.searchField)
                .child(
                    this.body.widthRel(1f)
                        .expanded()));
    }

    /** The search box shows on pages that it filters: lists of crops, recipes and biomes. */
    private static boolean searchShown() {
        return switch (STATE.tab) {
            case CROPS -> STATE.detail == null;
            case BREEDING -> STATE.breeding != State.Breeding.PATH || STATE.pathTarget == null
                || Journal.get()
                    .has(STATE.pathTarget);
            case BIOMES -> true;
            case FARM -> STATE.farmCrop == null;
            case SETTINGS -> false;
        };
    }

    /** Everything a page depends on: when it changes, the page is laid out again. */
    private Object stamp() {
        Journal journal = Journal.get();
        Object plan = STATE.tab == Tab.CROPS && STATE.detail == null || STATE.tab == Tab.BIOMES
            || STATE.tab == Tab.SETTINGS ? null : Planner.current(journal);
        return Arrays.asList(STATE.revision, search(), journal, journal.version(), plan);
    }

    private Doc buildTabs(int width) {
        Doc doc = new Doc(width);
        doc.word(tr("title"), Style.HEADING);
        doc.space(4);
        for (Tab tab : Tab.values()) {
            if (tab == Tab.SETTINGS) continue;
            doc.chip(tab.label(), STATE.tab == tab, button -> {
                // The Crops tab always opens on the crop grid, not on the crop page shown last.
                if (tab == Tab.CROPS) STATE.detail = null;
                showTab(tab);
            });
        }
        return doc;
    }

    private Doc buildBody(int width) {
        Doc doc = new Doc(width);
        switch (STATE.tab) {
            case CROPS -> {
                if (STATE.detail != null) {
                    DetailPage.build(this, doc, STATE.detail);
                } else {
                    CropsPage.build(this, doc);
                }
            }
            case BREEDING -> BreedingPage.build(this, doc);
            case BIOMES -> BiomesPage.build(this, doc);
            case FARM -> FarmSimPage.build(this, doc);
            case SETTINGS -> SettingsPage.build(this, doc);
        }
        return doc;
    }

    /** Draws the gear icon in the middle of the button. */
    private static void drawGear(GuiContext context, int x, int y, int width, int height, WidgetTheme theme) {
        Style.pixels(GEAR, x + (width - GEAR[0].length()) / 2, y + (height - GEAR.length) / 2, Style.BUTTON_TEXT);
    }

    void showTab(Tab tab) {
        // Going to the settings and back keeps the ways back.
        if (tab != Tab.SETTINGS && STATE.tab != Tab.SETTINGS) {
            STATE.back.clear();
            STATE.pathFrom = null;
            STATE.biomesFrom = null;
            STATE.farmFrom = null;
        }
        open(tab);
    }

    /** Shows the tab from its top, keeping every way back. */
    private void open(Tab tab) {
        STATE.tab = tab;
        this.search.setStringValue("");
        this.body.scrollToTop();
        STATE.changed();
    }

    /** The page shown now, to come back to. */
    private State.Place here() {
        return new State.Place(
            STATE.tab,
            STATE.tab == Tab.CROPS ? STATE.detail : null,
            STATE.breeding,
            this.body.scroll());
    }

    /** Shows the page again, scrolled as it was. */
    void returnTo(State.Place place) {
        STATE.tab = place.tab;
        STATE.detail = place.detail;
        STATE.breeding = place.view;
        this.body.scrollTo(place.scroll);
        STATE.changed();
    }

    /** Opens the crop's page; its back link returns to the page shown now, scrolled as it is. */
    void showDetail(CropInfo crop) {
        if (STATE.tab != Tab.CROPS || STATE.detail != crop) {
            // Another tab still knows the crop page shown last, which isn't where this one was opened from.
            CropInfo from = STATE.tab == Tab.CROPS ? STATE.detail : null;
            STATE.back.push(new State.Place(STATE.tab, from, STATE.breeding, this.body.scroll()));
            while (STATE.back.size() > MAX_BACK) STATE.back.removeLast();
        }
        STATE.tab = Tab.CROPS;
        STATE.detail = crop;
        this.body.scrollToTop();
        STATE.changed();
    }

    /** Back from a crop page to the page it was opened from, or to the crop grid. */
    void back() {
        State.Place place = STATE.back.poll();
        if (place != null) {
            returnTo(place);
            return;
        }
        STATE.detail = null;
        this.body.scrollToTop();
        STATE.changed();
    }

    /** "< All crops", "< Notable crops", "< Ferrofern": where {@link #back()} goes. */
    String backLabel() {
        return backLabel(STATE.back.peek());
    }

    /** "< All crops", "< Notable crops", "< Ferrofern": the link back to the place. */
    static String backLabel(State.Place place) {
        if (place == null || place.tab == Tab.CROPS && place.detail == null) return tr("detail.back");
        String name;
        if (place.detail != null) {
            name = place.detail.name();
        } else if (place.tab == Tab.BREEDING) {
            name = BreedingPage.viewName(place.view);
        } else {
            name = place.tab.label();
        }
        return tr("detail.backTo", name);
    }

    /** Opens the crop's path on the Breeding tab; its back link returns to the page shown now. */
    void showPath(CropInfo crop) {
        STATE.pathFrom = here();
        STATE.pathTarget = crop;
        STATE.breeding = State.Breeding.PATH;
        open(Tab.BREEDING);
    }

    /** Opens the biomes ranked for the crop; the back link returns to the page shown now. */
    void showBiomes(CropInfo crop) {
        STATE.biomesFrom = here();
        STATE.biomeCrop = crop;
        open(Tab.BIOMES);
    }

    /** Opens Farm Sim for the crop; the back link returns to the page shown now. */
    void showFarm(CropInfo crop) {
        STATE.farmFrom = here();
        STATE.farmCrop = crop;
        open(Tab.FARM);
    }

    void scrollToTop() {
        this.body.scrollToTop();
    }

    /** The search box's text, lower case and trimmed. */
    String search() {
        return this.search.getStringValue()
            .trim()
            .toLowerCase(Locale.ROOT);
    }

    Journal journal() {
        return Journal.get();
    }

    /** The plan for the journal as it is now, or null while it is being worked out. */
    Planner.Plan plan() {
        return Planner.current(Journal.get());
    }

    /**
     * A crop's icon, outlined when it is in the journal, with its name and status as tooltip. Click opens its page;
     * only the Crops grid adds and removes crops by right click, so a stray one elsewhere changes nothing.
     */
    Doc.Element cropIcon(Doc doc, CropInfo crop) {
        return cropBadge(doc, crop).tip(t -> t.addLine(Style.hint(tr("crop.clickHint.open"))))
            .onClick(button -> { if (button == 0) showDetail(crop); });
    }

    /** A crop's icon, outlined when it is in the journal, with its name and status as tooltip. */
    Doc.Element cropBadge(Doc doc, CropInfo crop) {
        return cropTip(doc.crop(crop, journal().has(crop)), crop);
    }

    /** The crop's name and status as the icon's tooltip. */
    Doc.Element cropTip(Doc.Element icon, CropInfo crop) {
        boolean has = journal().has(crop);
        return icon.tip(t -> {
            t.addLine(crop.name());
            t.addLine(Style.hint(tr("crop.tier", crop.tier) + "  " + (has ? tr("crop.obtained") : tr("crop.missing"))));
            if (JournalConfig.markNotable && Notable.isNotable(crop)) {
                StringJoiner tiers = new StringJoiner(", ");
                for (Notable.Tier tier : Notable.tiers(crop)) tiers.add(BreedingPage.tierName(tier));
                t.addLine(EnumChatFormatting.GOLD + tr("crop.notable", tiers));
            }
        });
    }

    /**
     * The stick's topsoil block over its subsoil block as tiles at the right of the card, the subsoil one empty when
     * any block will do, and when the light matters, a glowstone block marked "≤8" beside the topsoil.
     */
    static void setupTiles(Doc doc, Breeder.Setup setup, int[] lightWindow) {
        ItemStack subSoil = setup.subSoil.isNone() ? null : setup.subSoil.stack;
        String light = lightWindow == null ? "" : CropInfo.lightText(lightWindow[0], lightWindow[1]);
        List<Doc.Element> tiles = doc.sideTiles(
            new ItemStack[] { setup.topsoil.stack, subSoil },
            light.isEmpty() ? null : GLOWSTONE,
            light.isEmpty() ? null : lightLabel(lightWindow[0], lightWindow[1]));
        tiles.get(0)
            .tip(t -> t.addLine(Style.hint(tr("setup.topsoilTip"))));
        tiles.get(1)
            .tip(
                setup.subSoil.isNone() ? t -> t.addLine(tr("setup.subsoil", tr("setup.subsoilAny")))
                    : t -> t.addLine(Style.hint(tr("setup.subsoilTip"))));
        if (!light.isEmpty()) tiles.get(2)
            .tip(Character.toUpperCase(light.charAt(0)) + light.substring(1));
    }

    /** The light window as short as it fits on a tile: "≤8", "≥9", "8" or "8-12". */
    private static String lightLabel(int min, int max) {
        if (max >= CropInfo.MAX_LIGHT) return tr("light.shortMin", min);
        if (min <= 0) return tr("light.shortMax", max);
        return min == max ? String.valueOf(min) : min + "-" + max;
    }

    /** "12%", "0.5%" or "<0.1%". */
    static String percent(double fraction) {
        double value = fraction * 100.0;
        if (value <= 0.0) return "0%";
        if (value < 0.1) return "<0.1%";
        if (value < 10.0) return String.format(Locale.ROOT, "%.1f%%", value);
        return String.format(Locale.ROOT, "%.0f%%", value);
    }

    /** "45s", "12m", "3.5h". */
    static String duration(double seconds) {
        if (seconds < 90) return tr("time.seconds", Math.round(seconds));
        if (seconds < 90 * 60) return tr("time.minutes", Math.round(seconds / 60));
        return tr("time.hours", String.format(Locale.ROOT, "%.1f", seconds / 3600));
    }

    static String tr(String key, Object... args) {
        return StatCollector.translateToLocalFormatted(CropJournal.MODID + "." + key, args);
    }

    /** Steps a choice by a click: left click forward, right click back, wrapping around. */
    static int cycle(int value, int count, int button) {
        if (count <= 0) return value;
        return Math.floorMod(value + (button == 1 ? -1 : 1), count);
    }
}
