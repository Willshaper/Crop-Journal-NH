package com.cultivate.cropjournal.integration;

import java.util.Map;

import net.minecraft.client.gui.inventory.GuiContainer;
import net.minecraft.item.ItemStack;
import net.minecraft.util.StatCollector;

import com.cleanroommc.modularui.screen.RichTooltip;
import com.cultivate.cropjournal.client.JournalActions;
import com.cultivate.cropjournal.client.Keys;
import com.cultivate.cropjournal.client.gui.JournalScreen;
import com.cultivate.cropjournal.data.CropInfo;

import codechicken.nei.KeyManager;
import codechicken.nei.NEIClientUtils;
import codechicken.nei.api.ShortcutInputHandler;
import codechicken.nei.guihook.GuiContainerManager;
import codechicken.nei.guihook.IContainerInputHandler;
import codechicken.nei.recipe.GuiCraftingRecipe;
import codechicken.nei.recipe.GuiUsageRecipe;

/**
 * NEI's side: in any GUI with NEI, the journal's keys work on the seed under the mouse, in inventories and in NEI's
 * own lists. Only loaded when NEI is installed.
 */
public final class NeiIntegration {

    private NeiIntegration() {}

    public static void register() {
        GuiContainerManager.addInputHandler(new InputHandler());
    }

    public static void showRecipes(ItemStack stack) {
        GuiCraftingRecipe.openRecipeGui("item", stack);
    }

    public static void showUses(ItemStack stack) {
        GuiUsageRecipe.openRecipeGui("item", stack);
    }

    /**
     * Lets NEI handle the key just pressed on an item, as it does on its own panels: recipes, uses, bookmark, copy
     * name and the rest, with the player's own key settings. Returns whether NEI used the key.
     */
    public static boolean handleKey(ItemStack stack) {
        try {
            return ShortcutInputHandler.handleKeyEvent(stack);
        } catch (LinkageError e) {
            // An NEI without this API: its keys just don't work in the journal.
            return false;
        }
    }

    /** True while NEI's copy-name key (Ctrl+C unless the player changed it) is down. */
    public static boolean isCopyNameKey() {
        try {
            return KeyManager.isHashDown("copy.name", NEIClientUtils.CTRL_HASH);
        } catch (LinkageError e) {
            return false;
        }
    }

    /** NEI's keys for the item and what they do, listed in the tooltip while Alt is held, as NEI does. */
    public static void addKeyHints(RichTooltip tooltip, ItemStack stack) {
        try {
            if (!NEIClientUtils.altKey()) return;
            Map<String, String> hotkeys = ShortcutInputHandler.handleHotkeys(0, 0, stack);
            if (hotkeys == null) return;
            for (Map.Entry<String, String> hotkey : hotkeys.entrySet()) {
                tooltip.addLine("§8" + hotkey.getKey() + ": " + hotkey.getValue());
            }
        } catch (LinkageError e) {
            // An NEI without this API shows no key hints.
        }
    }

    private static final class InputHandler implements IContainerInputHandler {

        @Override
        public boolean keyTyped(GuiContainer gui, char keyChar, int keyCode) {
            boolean open = Keys.is(Keys.OPEN, keyCode);
            boolean add = Keys.is(Keys.ADD, keyCode);
            if (!open && !add) return false;
            ItemStack hovered = GuiContainerManager.getStackMouseOver(gui);
            if (hovered == null) return false;
            CropInfo crop = JournalActions.seedCrop(hovered);
            if (crop == null) {
                if (!add || !JournalActions.isUnscannedSeed(hovered)) return false;
                JournalActions.chat(StatCollector.translateToLocal("cropjournal.add.unscanned"));
                return true;
            }
            if (open) {
                JournalScreen.open(crop);
            } else {
                JournalActions.add(crop, true);
            }
            return true;
        }

        @Override
        public void onKeyTyped(GuiContainer gui, char keyChar, int keyCode) {}

        @Override
        public boolean lastKeyTyped(GuiContainer gui, char keyChar, int keyCode) {
            return false;
        }

        @Override
        public boolean mouseClicked(GuiContainer gui, int mouseX, int mouseY, int button) {
            return false;
        }

        @Override
        public void onMouseClicked(GuiContainer gui, int mouseX, int mouseY, int button) {}

        @Override
        public void onMouseUp(GuiContainer gui, int mouseX, int mouseY, int button) {}

        @Override
        public boolean mouseScrolled(GuiContainer gui, int mouseX, int mouseY, int scrolled) {
            return false;
        }

        @Override
        public void onMouseScrolled(GuiContainer gui, int mouseX, int mouseY, int scrolled) {}

        @Override
        public void onMouseDragged(GuiContainer gui, int mouseX, int mouseY, int button, long heldTime) {}
    }
}
