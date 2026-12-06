package com.cultivate.cropjournal.integration;

import java.lang.reflect.Method;
import java.util.function.Predicate;
import java.util.function.Supplier;

import com.cultivate.cropjournal.CropJournal;
import com.cultivate.cropjournal.client.Keys;
import com.cultivate.cropjournal.data.CropInfo;
import com.cultivate.cropjournal.data.Crops;
import com.cultivate.cropjournal.journal.Journal;

import cpw.mods.fml.common.Loader;

/**
 * Hands CropsNH Analyzer the journal, so its Waila lines can mark crops that aren't in it yet and name the add key.
 * Done by reflection: neither mod needs the other.
 */
public final class AnalyzerBridge {

    private static final String ANALYZER = "cropsnhanalyzer";
    private static final String API = "com.cultivate.cropsnhanalyzer.api.CropCollection";

    private AnalyzerBridge() {}

    public static void register() {
        if (!Loader.isModLoaded(ANALYZER)) return;
        Predicate<String> missing = id -> {
            CropInfo crop = Crops.get()
                .byId(id);
            return crop != null && !Journal.get()
                .has(crop);
        };
        Supplier<String> addKey = () -> Keys.name(Keys.ADD);
        try {
            Method register = Class.forName(API)
                .getMethod("register", String.class, Predicate.class, Supplier.class);
            register.invoke(null, "Crop Journal", missing, addKey);
            CropJournal.LOG.info("CropsNH Analyzer marks crops missing from the journal");
        } catch (ClassNotFoundException | NoSuchMethodException e) {
            CropJournal.LOG.info("this CropsNH Analyzer has no crop collection hook (1.1.2 and later have it)");
        } catch (ReflectiveOperationException | RuntimeException e) {
            CropJournal.LOG.warn("could not hook into CropsNH Analyzer", e);
        }
    }
}
