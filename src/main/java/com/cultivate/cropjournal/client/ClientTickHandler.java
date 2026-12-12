package com.cultivate.cropjournal.client;

import net.minecraft.client.Minecraft;

import com.cultivate.cropjournal.CropJournal;
import com.cultivate.cropjournal.integration.FindItBridge;

import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.TickEvent;

/**
 * Opens screens, handles the journal's keys outside of GUIs, runs the auto-tick scan and the find button's searches.
 */
public final class ClientTickHandler {

    private static final int SCAN_INTERVAL_TICKS = 20;

    private static Runnable pendingScreenOpener;

    private int ticks;

    /**
     * Opens a screen at the start of the next tick. A screen opened from another screen's click, or from a chat
     * command (chat closes right after), would be undone, so screens go through here.
     */
    public static void openScreenNextTick(Runnable opener) {
        pendingScreenOpener = opener;
    }

    @SubscribeEvent
    public void onClientTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.START) return;
        Runnable opener = pendingScreenOpener;
        if (opener != null) {
            pendingScreenOpener = null;
            try {
                opener.run();
            } catch (RuntimeException e) {
                CropJournal.LOG.error("could not open the journal", e);
            }
        }
        Minecraft mc = Minecraft.getMinecraft();
        if (mc.thePlayer == null || mc.theWorld == null) return;
        if (mc.currentScreen == null) {
            while (Keys.OPEN.isPressed()) JournalActions.openLookedAt();
            while (Keys.ADD.isPressed()) JournalActions.addLookedAt();
        }
        if (++this.ticks % SCAN_INTERVAL_TICKS == 0) AutoTick.scan(mc);
        if (JournalClient.isFindItLoaded()) FindItBridge.tick();
    }
}
