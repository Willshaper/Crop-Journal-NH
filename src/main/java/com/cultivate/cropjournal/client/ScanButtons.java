package com.cultivate.cropjournal.client;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Collection;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.FontRenderer;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.GuiButton;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.gui.inventory.GuiChest;
import net.minecraft.client.gui.inventory.GuiContainer;
import net.minecraft.client.gui.inventory.GuiInventory;
import net.minecraft.inventory.Slot;
import net.minecraft.util.EnumChatFormatting;
import net.minecraft.util.StatCollector;
import net.minecraftforge.client.event.GuiScreenEvent;

import com.cultivate.cropjournal.CropJournal;
import com.cultivate.cropjournal.config.JournalConfig;

import cpw.mods.fml.common.eventhandler.EventPriority;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.relauncher.ReflectionHelper;

/**
 * A small seed button in chests and the inventory that adds the crops of the scanned seeds there to the journal. With
 * Inventory BogoSorter it sits by each pair of sort and settings buttons, left of a pair side by side and under a pair
 * stacked in a column (elsewhere around the pair where another button is in the way), and scans that group of slots;
 * without it, it sits above the top right corner of chests and the inventory. BogoSorter is only read by reflection.
 */
public final class ScanButtons {

    private static final int SIZE = 10;
    private static final int BUTTON_ID = 0x43524A;
    private static final String SORT_BUTTON = "com.cleanroommc.bogosorter.common.sort.ButtonHandler$SortButton";
    /** The seed icon, one string per pixel row: # outline, o fill. */
    private static final String[] SEED = { "   ##   ", "  #oo#  ", " #oooo# ", " #oooo# ", "#oooooo#", "#oooooo#",
        " #oooo# ", "  ####  " };
    private static final int FILL = 0xFF2B2B2B;
    private static final int BORDER = 0xFF555555;
    private static final int HOVER_BORDER = 0xFFAAAAAA;
    private static final int SEED_OUTLINE = 0xFF2E6B1E;
    private static final int SEED_FILL = 0xFF8BD46F;
    private static final int TOOLTIP_FILL = 0xF0100010;
    private static final int TOOLTIP_PADDING = 3;

    private static Field buttonList;
    private static Field guiLeft;
    private static Field guiTop;
    private static Field xSize;
    private static Field sortField;
    private static Field groupField;
    private static Method getSlots;
    private static boolean broken;

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public void onDrawScreen(GuiScreenEvent.DrawScreenEvent.Pre event) {
        if (broken || !(event.gui instanceof GuiContainer gui)) return;
        try {
            place(gui);
        } catch (ReflectiveOperationException | RuntimeException e) {
            // Something in this game's GUIs or BogoSorter doesn't look as expected: no scan buttons, no crash.
            CropJournal.LOG.warn("scan buttons turned off", e);
            broken = true;
        }
    }

    @SubscribeEvent
    public void onDrawScreenPost(GuiScreenEvent.DrawScreenEvent.Post event) {
        if (broken || !(event.gui instanceof GuiContainer gui)) return;
        List<GuiButton> buttons = buttons(gui);
        if (buttons == null) return;
        for (GuiButton button : buttons) {
            if (button instanceof ScanButton scan && scan.visible && scan.isMouseOver(event.mouseX, event.mouseY)) {
                tooltip(event.gui, StatCollector.translateToLocal("cropjournal.scan.tip"), event.mouseX, event.mouseY);
            }
        }
    }

    @SubscribeEvent
    public void onAction(GuiScreenEvent.ActionPerformedEvent.Pre event) {
        if (!(event.button instanceof ScanButton scan) || !(event.gui instanceof GuiContainer gui)) return;
        event.setCanceled(true);
        AutoTick.Scan found = AutoTick.scanStacks(slots(gui, scan.group));
        if (!found.added.isEmpty()) AutoTick.reportAdded(found.added);
        if (!found.belowStats.isEmpty()) {
            JournalActions.report(
                StatCollector.translateToLocal("cropjournal.chat.skipped"),
                AutoTick.names(found.belowStats),
                EnumChatFormatting.GRAY,
                StatCollector.translateToLocalFormatted(
                    "cropjournal.chat.skippedTip",
                    JournalConfig.autoTickMinGrowth,
                    JournalConfig.autoTickMinGain,
                    JournalConfig.autoTickMinResistance));
        }
        if (found.added.isEmpty() && found.belowStats.isEmpty()) {
            JournalActions.report(
                null,
                StatCollector.translateToLocal("cropjournal.chat.nothingNew"),
                EnumChatFormatting.GRAY,
                null);
        }
    }

    @SuppressWarnings("unchecked")
    private static List<GuiButton> buttons(GuiScreen gui) {
        try {
            if (buttonList == null)
                buttonList = ReflectionHelper.findField(GuiScreen.class, "buttonList", "field_146292_n");
            return (List<GuiButton>) buttonList.get(gui);
        } catch (ReflectiveOperationException | RuntimeException e) {
            return null;
        }
    }

    /** Adds, moves and removes the scan buttons to match BogoSorter's buttons. */
    private static void place(GuiContainer gui) throws ReflectiveOperationException {
        List<GuiButton> buttons = buttons(gui);
        if (buttons == null) return;
        if (!JournalConfig.scanButton || hidden(gui)) {
            buttons.removeIf(button -> button instanceof ScanButton);
            return;
        }
        // BogoSorter's sort and settings buttons, by slot group.
        Map<Object, GuiButton[]> pairs = new IdentityHashMap<>();
        for (GuiButton button : buttons) {
            if (!SORT_BUTTON.equals(
                button.getClass()
                    .getName()))
                continue;
            if (sortField == null) {
                sortField = field(button.getClass(), "sort");
                groupField = field(button.getClass(), "slotGroup");
            }
            pairs.computeIfAbsent(groupField.get(button), group -> new GuiButton[2])[sortField.getBoolean(button) ? 0
                : 1] = button;
        }

        Map<Object, ScanButton> scans = new IdentityHashMap<>();
        for (GuiButton button : buttons) if (button instanceof ScanButton scan) scans.put(scan.group, scan);
        List<ScanButton> keep = new ArrayList<>();
        if (pairs.isEmpty()) {
            if (gui instanceof GuiChest || gui instanceof GuiInventory) {
                ScanButton scan = scans.computeIfAbsent(gui, group -> new ScanButton(gui));
                scan.xPosition = intField(gui, "xSize") + intField(gui, "guiLeft") - SIZE;
                scan.yPosition = intField(gui, "guiTop") - SIZE - 1;
                scan.visible = true;
                keep.add(scan);
            }
        } else {
            for (Map.Entry<Object, GuiButton[]> pair : pairs.entrySet()) {
                GuiButton sort = pair.getValue()[0];
                GuiButton settings = pair.getValue()[1];
                if (sort == null || settings == null) continue;
                ScanButton scan = scans.computeIfAbsent(pair.getKey(), ScanButton::new);
                if (gui.getClass() == GuiChest.class) {
                    // Vanilla chests: on the far side of the sort button, in line with the two, as under them it
                    // would cover a chest slot.
                    scan.xPosition = 2 * sort.xPosition - settings.xPosition;
                    scan.yPosition = 2 * sort.yPosition - settings.yPosition;
                } else {
                    placeBy(scan, sort, settings, buttons);
                }
                scan.visible = sort.visible && sort.enabled;
                keep.add(scan);
            }
        }
        buttons.removeIf(button -> button instanceof ScanButton && !keep.contains(button));
        for (ScanButton scan : keep) if (!buttons.contains(scan)) buttons.add(scan);
    }

    /** Whether the screen's class name starts with one of the names the seed button is hidden in. */
    private static boolean hidden(GuiContainer gui) {
        String name = gui.getClass()
            .getName();
        for (String start : JournalConfig.scanButtonHiddenIn) {
            String trimmed = start.trim();
            if (!trimmed.isEmpty() && name.startsWith(trimmed)) return true;
        }
        return false;
    }

    /**
     * Puts the button by a pair of BogoSorter buttons, as far from them as the two are from each other: left of a pair
     * side by side (such a pair sits right on top of the slots, so under it the button would cover them), under a
     * pair stacked in a column. Where that spot overlaps another button, it takes the next free spot around the pair,
     * or the first spot if none is free.
     */
    private static void placeBy(ScanButton scan, GuiButton sort, GuiButton settings, List<GuiButton> buttons) {
        int left = Math.min(sort.xPosition, settings.xPosition);
        int top = Math.min(sort.yPosition, settings.yPosition);
        int right = Math.max(sort.xPosition + sort.width, settings.xPosition + settings.width);
        int bottom = Math.max(sort.yPosition + sort.height, settings.yPosition + settings.height);
        int middleX = (left + right - SIZE) / 2;
        int[][] spots;
        if (sort.yPosition == settings.yPosition) {
            int gap = Math.max(1, Math.abs(settings.xPosition - sort.xPosition) - sort.width);
            int middleY = (top + bottom - SIZE) / 2;
            spots = new int[][] { { left - gap - SIZE, middleY }, { right + gap, middleY },
                { middleX, top - gap - SIZE }, { middleX, bottom + gap } };
        } else {
            int gap = Math.max(1, Math.abs(settings.yPosition - sort.yPosition) - sort.height);
            spots = new int[][] { { middleX, bottom + gap }, { middleX, top - gap - SIZE },
                { right + gap, bottom - SIZE }, { left - gap - SIZE, bottom - SIZE } };
        }
        for (int[] spot : spots) {
            scan.xPosition = spot[0];
            scan.yPosition = spot[1];
            if (!overlapsButton(scan, buttons)) return;
        }
        scan.xPosition = spots[0][0];
        scan.yPosition = spots[0][1];
    }

    /** Whether the scan button overlaps a visible button that isn't a scan button. */
    private static boolean overlapsButton(ScanButton scan, List<GuiButton> buttons) {
        for (GuiButton other : buttons) {
            if (other instanceof ScanButton || !other.visible) continue;
            if (scan.xPosition < other.xPosition + other.width && other.xPosition < scan.xPosition + SIZE
                && scan.yPosition < other.yPosition + other.height
                && other.yPosition < scan.yPosition + SIZE) return true;
        }
        return false;
    }

    /** The slots a scan button reads: its BogoSorter slot group, or the chest's or the inventory's own slots. */
    private static List<Slot> slots(GuiContainer gui, Object group) {
        List<Slot> slots = new ArrayList<>();
        try {
            if (group != gui) {
                if (getSlots == null) getSlots = group.getClass()
                    .getMethod("getSlots");
                for (Object slot : (Collection<?>) getSlots.invoke(group)) {
                    if (slot instanceof Slot s) slots.add(s);
                }
                return slots;
            }
        } catch (ReflectiveOperationException | RuntimeException e) {
            CropJournal.LOG.warn("could not read BogoSorter's slots, scanning the whole screen", e);
        }
        Minecraft mc = Minecraft.getMinecraft();
        boolean inventory = gui instanceof GuiInventory;
        for (Object object : gui.inventorySlots.inventorySlots) {
            if (object instanceof Slot slot && (slot.inventory == mc.thePlayer.inventory) == inventory) slots.add(slot);
        }
        return slots;
    }

    private static Field field(Class<?> type, String name) throws NoSuchFieldException {
        Field field = type.getDeclaredField(name);
        field.setAccessible(true);
        return field;
    }

    private static int intField(GuiContainer gui, String name) throws ReflectiveOperationException {
        if (guiLeft == null) {
            guiLeft = ReflectionHelper.findField(GuiContainer.class, "guiLeft", "field_147003_i");
            guiTop = ReflectionHelper.findField(GuiContainer.class, "guiTop", "field_147009_r");
            xSize = ReflectionHelper.findField(GuiContainer.class, "xSize", "field_146999_f");
        }
        return switch (name) {
            case "guiLeft" -> guiLeft.getInt(gui);
            case "guiTop" -> guiTop.getInt(gui);
            default -> xSize.getInt(gui);
        };
    }

    private static void tooltip(GuiScreen gui, String text, int mouseX, int mouseY) {
        FontRenderer font = Minecraft.getMinecraft().fontRenderer;
        int x = mouseX + 12;
        int y = mouseY - 12;
        int width = font.getStringWidth(text);
        if (x + width + TOOLTIP_PADDING > gui.width) x = gui.width - width - TOOLTIP_PADDING;
        Gui.drawRect(
            x - TOOLTIP_PADDING,
            y - TOOLTIP_PADDING,
            x + width + TOOLTIP_PADDING,
            y + font.FONT_HEIGHT + TOOLTIP_PADDING,
            TOOLTIP_FILL);
        font.drawStringWithShadow(text, x, y, 0xFFFFFFFF);
    }

    /** The button; its group is BogoSorter's slot group, or the screen itself without BogoSorter. */
    private static final class ScanButton extends GuiButton {

        final Object group;

        ScanButton(Object group) {
            super(BUTTON_ID, 0, 0, SIZE, SIZE, "");
            this.group = group;
        }

        boolean isMouseOver(int mouseX, int mouseY) {
            return mouseX >= this.xPosition && mouseY >= this.yPosition
                && mouseX < this.xPosition + this.width
                && mouseY < this.yPosition + this.height;
        }

        @Override
        public void drawButton(Minecraft mc, int mouseX, int mouseY) {
            if (!this.visible) return;
            boolean hovered = isMouseOver(mouseX, mouseY);
            int x = this.xPosition;
            int y = this.yPosition;
            Gui.drawRect(x, y, x + SIZE, y + SIZE, hovered ? HOVER_BORDER : BORDER);
            Gui.drawRect(x + 1, y + 1, x + SIZE - 1, y + SIZE - 1, FILL);
            for (int row = 0; row < SEED.length; row++) {
                for (int column = 0; column < SEED[row].length(); column++) {
                    char pixel = SEED[row].charAt(column);
                    if (pixel == ' ') continue;
                    int px = x + 1 + column;
                    int py = y + 1 + row;
                    Gui.drawRect(px, py, px + 1, py + 1, pixel == '#' ? SEED_OUTLINE : SEED_FILL);
                }
            }
        }
    }
}
