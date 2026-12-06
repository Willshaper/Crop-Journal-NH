package com.cultivate.cropjournal.journal;

import java.io.File;
import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

import net.minecraft.client.Minecraft;

import com.cultivate.cropjournal.CropJournal;
import com.cultivate.cropjournal.config.JournalConfig;
import com.cultivate.cropjournal.data.CropInfo;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonParseException;

/**
 * The crops the player has, by CropsNH crop id. Kept on the client in {@code config/cropjournal/}: one file per
 * single player world ({@code sp_<folder>.json}) or server ({@code mp_<address>.json}), or {@code shared.json} when
 * the "One Journal for All Worlds" option is on.
 */
public final class Journal {

    private static final Gson GSON = new GsonBuilder().setPrettyPrinting()
        .create();
    private static final String SHARED = "shared";
    private static final String OUTSIDE = "outside_worlds";

    private static Journal current;

    private final File file;
    private final String key;
    private final Set<String> obtained = new LinkedHashSet<>();
    private int version;

    private Journal(String key) {
        this.key = key;
        this.file = new File(
            new File(Minecraft.getMinecraft().mcDataDir, "config/" + CropJournal.MODID),
            key + ".json");
        load();
    }

    /** The journal of the world or server the player is in (or the shared one), switching files when that changes. */
    public static Journal get() {
        String key = JournalConfig.sharedJournal ? SHARED : WorldKeys.current(Minecraft.getMinecraft());
        if (key == null) key = current != null ? current.key : OUTSIDE;
        if (current == null || !current.key.equals(key)) current = new Journal(key);
        return current;
    }

    public boolean has(CropInfo crop) {
        return this.obtained.contains(crop.id);
    }

    public boolean has(String id) {
        return this.obtained.contains(id);
    }

    public int count() {
        return this.obtained.size();
    }

    /** Goes up whenever the journal changes, so screens and plans know to refresh. */
    public int version() {
        return this.version;
    }

    public List<String> ids() {
        return Collections.unmodifiableList(new ArrayList<>(this.obtained));
    }

    /** Ticks the crop off; returns false when it already was. */
    public boolean add(CropInfo crop) {
        if (!this.obtained.add(crop.id)) return false;
        changed();
        return true;
    }

    public boolean remove(CropInfo crop) {
        if (!this.obtained.remove(crop.id)) return false;
        changed();
        return true;
    }

    public void clear() {
        if (this.obtained.isEmpty()) return;
        this.obtained.clear();
        changed();
    }

    private void changed() {
        this.version++;
        save();
    }

    private void load() {
        if (!this.file.isFile()) return;
        try (Reader reader = Files.newBufferedReader(this.file.toPath(), StandardCharsets.UTF_8)) {
            Data data = GSON.fromJson(reader, Data.class);
            if (data != null && data.obtained != null) this.obtained.addAll(data.obtained);
        } catch (IOException | JsonParseException e) {
            CropJournal.LOG.error("could not read {}, keeping it as .broken", this.file, e);
            try {
                Files.move(
                    this.file.toPath(),
                    new File(this.file.getPath() + ".broken").toPath(),
                    StandardCopyOption.REPLACE_EXISTING);
            } catch (IOException moveError) {
                CropJournal.LOG.error("could not rename {}", this.file, moveError);
            }
        }
    }

    private void save() {
        Data data = new Data();
        data.obtained = new ArrayList<>(this.obtained);
        File temp = new File(this.file.getPath() + ".tmp");
        try {
            Files.createDirectories(
                this.file.getParentFile()
                    .toPath());
            try (Writer writer = Files.newBufferedWriter(temp.toPath(), StandardCharsets.UTF_8)) {
                GSON.toJson(data, writer);
            }
            Files.move(temp.toPath(), this.file.toPath(), StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException e) {
            CropJournal.LOG.error("could not save {}", this.file, e);
        }
    }

    /** The file's contents. */
    private static final class Data {

        List<String> obtained;
    }
}
