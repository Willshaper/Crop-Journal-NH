package com.cultivate.cropjournal;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import com.cultivate.cropjournal.client.JournalClient;
import com.cultivate.cropjournal.config.JournalConfig;
import com.gtnewhorizon.gtnhlib.config.ConfigException;
import com.gtnewhorizon.gtnhlib.config.ConfigurationManager;

import cpw.mods.fml.common.Mod;
import cpw.mods.fml.common.event.FMLInitializationEvent;
import cpw.mods.fml.common.event.FMLPreInitializationEvent;

/**
 * Crop Journal: an in-game collection tracker and breeding planner for CropsNH crops.
 *
 * <p>
 * Everything runs on the client from CropsNH's own registries, which every client has, so the mod is only needed on
 * the client. {@code acceptableRemoteVersions = "*"} lets clients join servers with or without it.
 * </p>
 */
@Mod(
    modid = CropJournal.MODID,
    name = "Crop Journal",
    version = Tags.VERSION,
    dependencies = "required-after:cropsnh;required-after:gtnhlib;required-after:modularui2;after:NotEnoughItems;after:cropsnhanalyzer",
    acceptedMinecraftVersions = "[1.7.10]",
    acceptableRemoteVersions = "*",
    guiFactory = "com.cultivate.cropjournal.client.ConfigGuiFactory")
public class CropJournal {

    public static final String MODID = "cropjournal";
    public static final Logger LOG = LogManager.getLogger("Crop Journal");

    @Mod.EventHandler
    public void preInit(FMLPreInitializationEvent event) {
        try {
            ConfigurationManager.registerConfig(JournalConfig.class);
        } catch (ConfigException e) {
            LOG.error("failed to register the config, using defaults", e);
        }
    }

    @Mod.EventHandler
    public void init(FMLInitializationEvent event) {
        if (event.getSide()
            .isClient()) {
            JournalClient.init();
        }
    }
}
