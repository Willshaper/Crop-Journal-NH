package com.cultivate.cropjournal.client;

import net.minecraft.client.gui.GuiScreen;

import com.cultivate.cropjournal.CropJournal;
import com.gtnewhorizon.gtnhlib.config.ConfigException;
import com.gtnewhorizon.gtnhlib.config.SimpleGuiConfig;
import com.gtnewhorizon.gtnhlib.config.SimpleGuiFactory;

/** Adds a Config button for Crop Journal to the mod list. */
public class ConfigGuiFactory implements SimpleGuiFactory {

    @Override
    public Class<? extends GuiScreen> mainConfigGuiClass() {
        return ConfigScreen.class;
    }

    public static class ConfigScreen extends SimpleGuiConfig {

        public ConfigScreen(GuiScreen parent) throws ConfigException {

            super(parent, CropJournal.MODID, "Crop Journal");
        }
    }
}
