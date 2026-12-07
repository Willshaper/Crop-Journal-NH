package com.cultivate.cropjournal.client;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.inventory.GuiContainer;
import net.minecraft.inventory.Slot;
import net.minecraft.item.ItemStack;
import net.minecraft.util.EnumChatFormatting;
import net.minecraft.util.StatCollector;

import com.cultivate.cropjournal.config.JournalConfig;
import com.cultivate.cropjournal.data.CropInfo;
import com.cultivate.cropjournal.journal.Journal;
import com.gtnewhorizon.cropsnh.farming.SeedStats;

/**
 * The optional auto-tick: scanned seeds in the player's inventory, or in an opened chest or other container, are
 * ticked off. Only what the client already sees is read.
 */
final class AutoTick {

    private static final int MAX_NAMES = 3;

    private AutoTick() {}

    static void scan(Minecraft mc) {
        if (!JournalConfig.autoTickInventory && !JournalConfig.autoTickContainers) return;
        List<CropInfo> added = new ArrayList<>();
        Journal journal = Journal.get();
        if (JournalConfig.autoTickInventory) {
            for (ItemStack stack : mc.thePlayer.inventory.mainInventory) check(stack, journal, added);
        }
        if (JournalConfig.autoTickContainers && mc.currentScreen instanceof GuiContainer gui) {
            for (Object object : gui.inventorySlots.inventorySlots) {
                if (object instanceof Slot slot && slot.inventory != mc.thePlayer.inventory) {
                    check(slot.getStack(), journal, added);
                }
            }
        }
        if (added.isEmpty()) return;
        reportAdded(added);
    }

    /**
     * Adds the crops of the scanned seeds in the slots (with the stats rule, when on): the new ones, and the crops left
     * out because none of their seeds there has the stats.
     */
    static Scan scanStacks(List<Slot> slots) {
        Scan scan = new Scan();
        Journal journal = Journal.get();
        Set<CropInfo> tooLow = new LinkedHashSet<>();
        for (Slot slot : slots) {
            ItemStack stack = slot.getStack();
            if (stack != null && JournalConfig.autoTickNeedsStats && !hasStats(stack)) {
                CropInfo crop = JournalActions.seedCrop(stack);
                if (crop != null) tooLow.add(crop);
            } else {
                check(stack, journal, scan.added);
            }
        }
        for (CropInfo crop : tooLow) if (!journal.has(crop)) scan.belowStats.add(crop);
        return scan;
    }

    /** What a scan button found. */
    static final class Scan {

        final List<CropInfo> added = new ArrayList<>();
        /** Crops of scanned seeds below the stats rule, not in the journal. */
        final List<CropInfo> belowStats = new ArrayList<>();
    }

    /** "[Crop Journal] Added: Flax, Cotton" in green. */
    static void reportAdded(List<CropInfo> added) {
        JournalActions.report(
            StatCollector.translateToLocal("cropjournal.chat.added"),
            names(added),
            EnumChatFormatting.GREEN,
            null);
    }

    /** "Wheat, Carrot, Potato, and 4 more". */
    static String names(List<CropInfo> crops) {
        StringBuilder names = new StringBuilder();
        for (int i = 0; i < Math.min(MAX_NAMES, crops.size()); i++) {
            if (i > 0) names.append(", ");
            names.append(
                crops.get(i)
                    .name());
        }
        if (crops.size() > MAX_NAMES)
            names.append(StatCollector.translateToLocalFormatted("cropjournal.auto.more", crops.size() - MAX_NAMES));
        return names.toString();
    }

    /** Whether the seed is scanned with at least the stats auto-tick asks for. */
    private static boolean hasStats(ItemStack stack) {
        SeedStats stats = SeedStats.getStatsFromStack(stack);
        return stats != null && stats.isAnalyzed()
            && stats.getGrowth() >= JournalConfig.autoTickMinGrowth
            && stats.getGain() >= JournalConfig.autoTickMinGain
            && stats.getResistance() >= JournalConfig.autoTickMinResistance;
    }

    private static void check(ItemStack stack, Journal journal, List<CropInfo> added) {
        if (stack == null || JournalConfig.autoTickNeedsStats && !hasStats(stack)) return;
        CropInfo crop = JournalActions.seedCrop(stack);
        if (crop != null && journal.add(crop)) added.add(crop);
    }
}
