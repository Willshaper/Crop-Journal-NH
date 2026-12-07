package com.cultivate.cropjournal.client;

import net.minecraftforge.client.ClientCommandHandler;
import net.minecraftforge.common.MinecraftForge;

import com.cultivate.cropjournal.integration.AnalyzerBridge;
import com.cultivate.cropjournal.integration.NeiIntegration;

import cpw.mods.fml.common.FMLCommonHandler;
import cpw.mods.fml.common.Loader;

/**
 * The client side: keys, the tick handler, the command, the new crop glow and the hooks into NEI and CropsNH Analyzer.
 */
public final class JournalClient {

    private static boolean neiLoaded;

    private JournalClient() {}

    /** NEI is installed; only then may NEI's classes be touched. */
    public static boolean isNeiLoaded() {
        return neiLoaded;
    }

    public static void init() {
        Keys.register();
        FMLCommonHandler.instance()
            .bus()
            .register(new ConfigChangeHandler());
        FMLCommonHandler.instance()
            .bus()
            .register(new ClientTickHandler());
        ClientCommandHandler.instance.registerCommand(new JournalCommand());
        MinecraftForge.EVENT_BUS.register(new ScanButtons());
        MinecraftForge.EVENT_BUS.register(new CropGlow());
        neiLoaded = Loader.isModLoaded("NotEnoughItems");
        if (neiLoaded) NeiIntegration.register();
        AnalyzerBridge.register();
    }
}
