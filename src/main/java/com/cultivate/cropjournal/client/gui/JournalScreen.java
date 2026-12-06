package com.cultivate.cropjournal.client.gui;

import java.util.Arrays;
import java.util.List;
import java.util.Locale;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.ScaledResolution;
import net.minecraft.init.Blocks;
import net.minecraft.item.ItemStack;
import net.minecraft.util.StatCollector;

import com.cleanroommc.modularui.api.drawable.IDrawable;
import com.cleanroommc.modularui.api.drawable.IKey;
import com.cleanroommc.modularui.drawable.GuiDraw;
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
    /** The light tile's sign. */
    private static final ItemStack TORCH = new ItemStack(Blocks.torch);
    /** The gear button's icon, one string per pixel row. */
    /** Even in size like the button, so it sits in the middle with the same gap on every side. */
    private static final String[] GEAR = { "    ##    ", " #  ##  # ", "  ######  ", "  ######  ", "####  ####",
        "####  ####", "  ######  ", "  ######  ", " #  ##  # ", "    ##    " };

    /** The journal's tabs. */
    enum Tab {

        CROPS,
        RECOMMEND,
        PATH,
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
        this.panel = new ModularPanel("cropjournal").size(width, height)
            .padding(PADDING)
            .background(background)
            .hoverBackground(background);
        return this.panel.child(
            Flow.column()
                .sizeRel(1f)
                .childPadding(4)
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
                .child(
                    new TextFieldWidget().value(this.search)
                        .autoUpdateOnChange(true)
                        .hintText(tr("search.hint"))
                        .widthRel(1f)
                        .height(ROW))
                .child(
                    this.body.widthRel(1f)
                        .expanded()));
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
            if (tab != Tab.SETTINGS) doc.chip(tab.label(), STATE.tab == tab, button -> showTab(tab));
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
            case RECOMMEND -> RecommendPage.build(this, doc);
            case PATH -> PathPage.build(this, doc);
            case BIOMES -> BiomesPage.build(this, doc);
            case FARM -> FarmSimPage.build(this, doc);
            case SETTINGS -> SettingsPage.build(this, doc);
        }
        return doc;
    }

    /** Draws the gear icon in the middle of the button. */
    private static void drawGear(GuiContext context, int x, int y, int width, int height, WidgetTheme theme) {
        int left = x + (width - GEAR[0].length()) / 2;
        int top = y + (height - GEAR.length) / 2;
        for (int row = 0; row < GEAR.length; row++) {
            for (int column = 0; column < GEAR[row].length(); column++) {
                if (GEAR[row].charAt(column) == '#') {
                    GuiDraw.drawRect(left + column, top + row, 1, 1, Style.BUTTON_TEXT);
                }
            }
        }
    }

    void showTab(Tab tab) {
        if (STATE.tab == tab && tab == Tab.CROPS) STATE.detail = null;
        STATE.tab = tab;
        this.search.setStringValue("");
        this.body.scrollToTop();
        STATE.changed();
    }

    void showDetail(CropInfo crop) {
        STATE.tab = Tab.CROPS;
        STATE.detail = crop;
        this.body.scrollToTop();
        STATE.changed();
    }

    void showPath(CropInfo crop) {
        STATE.pathTarget = crop;
        showTab(Tab.PATH);
    }

    void showBiomes(CropInfo crop) {
        STATE.biomeCrop = crop;
        showTab(Tab.BIOMES);
    }

    void showFarm(CropInfo crop) {
        STATE.farmCrop = crop;
        showTab(Tab.FARM);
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
        boolean has = journal().has(crop);
        return doc.crop(crop, has)
            .tip(t -> {
                t.addLine(crop.name());
                t.addLine(
                    Style.hint(tr("crop.tier", crop.tier) + "  " + (has ? tr("crop.obtained") : tr("crop.missing"))));
            });
    }

    /**
     * The stick's topsoil block over its subsoil block as tiles at the right of the card, the subsoil one empty when
     * any block will do, and a torch marked "≤8" beside the topsoil when the light matters.
     */
    static void setupTiles(Doc doc, Breeder.Setup setup, int[] lightWindow) {
        ItemStack subSoil = setup.subSoil.isNone() ? null : setup.subSoil.stack;
        String light = lightWindow == null ? "" : CropInfo.lightText(lightWindow[0], lightWindow[1]);
        List<Doc.Element> tiles = doc.sideTiles(
            new ItemStack[] { setup.topsoil.stack, subSoil },
            light.isEmpty() ? null : TORCH,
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
