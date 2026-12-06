package com.cultivate.cropjournal.client;

import com.cultivate.cropjournal.CropJournal;
import com.cultivate.cropjournal.config.JournalConfig;
import com.gtnewhorizon.gtnhlib.config.ConfigException;
import com.gtnewhorizon.gtnhlib.config.ConfigurationManager;

import cpw.mods.fml.client.event.ConfigChangedEvent;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;

/**
 * Re-reads the config after it is edited on the in-game options screen. GTNHLib only re-syncs its own config, so
 * without this the edits would not apply until a restart.
 */
public class ConfigChangeHandler {

    @SubscribeEvent
    public void onConfigChanged(ConfigChangedEvent.OnConfigChangedEvent event) {
        if (!CropJournal.MODID.equals(event.modID)) return;
        try {
            ConfigurationManager.registerConfig(JournalConfig.class);
        } catch (ConfigException e) {
            CropJournal.LOG.error("failed to reload the config", e);
        }
    }
}
