package com.cultivate.cropjournal.journal;

import java.io.File;
import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.text.ParseException;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.Comparator;
import java.util.Date;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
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
 * the "One Journal for All Worlds" option is on. Backups of each go in {@code config/cropjournal/backups/<file>/}.
 */
public final class Journal {

    private static final Gson GSON = new GsonBuilder().setPrettyPrinting()
        .create();
    private static final String SHARED = "shared";
    private static final String OUTSIDE = "outside_worlds";
    private static final long BACKUP_EVERY = 60L * 60L * 1000L;
    private static final int BACKUPS_KEPT = 50;
    /** Backup file names, in local time, so they sort by age. */
    private static final String BACKUP_NAME = "yyyy-MM-dd_HH-mm-ss";

    private static Journal current;

    private final File file;
    private final File backupDir;
    private final String key;
    private final Set<String> obtained = new LinkedHashSet<>();
    private int version;
    /** {@link #backups()}, read again after a backup is made. */
    private List<Backup> backups;

    private Journal(String key) {
        this.key = key;
        File dir = new File(Minecraft.getMinecraft().mcDataDir, "config/" + CropJournal.MODID);
        this.file = new File(dir, key + ".json");
        this.backupDir = new File(dir, "backups/" + key);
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

    /**
     * The journal's backups, newest first: one at most every hour while the journal changes, one before every
     * restore, the newest {@value #BACKUPS_KEPT} kept.
     */
    public List<Backup> backups() {
        if (this.backups == null) {
            List<Backup> list = new ArrayList<>();
            File[] files = this.backupDir.listFiles((dir, name) -> name.endsWith(".json"));
            if (files != null) {
                for (File backupFile : files) {
                    Backup backup = Backup.read(backupFile);
                    if (backup != null) list.add(backup);
                }
            }
            list.sort(
                Comparator.comparingLong((Backup backup) -> backup.time)
                    .reversed());
            this.backups = Collections.unmodifiableList(list);
        }
        return this.backups;
    }

    /** Backs the journal up now, unless it is empty or the newest backup already holds it. */
    public void backUp() {
        if (this.obtained.isEmpty()) return;
        List<Backup> backups = backups();
        if (!backups.isEmpty() && backups.get(0).ids.equals(this.obtained)) return;
        String name = new SimpleDateFormat(BACKUP_NAME, Locale.ROOT).format(new Date()) + ".json";
        if (!write(new File(this.backupDir, name), this.obtained)) return;
        this.backups = null;
        backups = backups();
        for (int i = BACKUPS_KEPT; i < backups.size(); i++) {
            if (!backups.get(i).file.delete()) CropJournal.LOG.warn("could not delete {}", backups.get(i).file);
        }
        this.backups = null;
    }

    /** Puts the journal back as the backup has it, after backing up how it is now. */
    public void restore(Backup backup) {
        backUp();
        this.obtained.clear();
        this.obtained.addAll(backup.ids);
        this.version++;
        save();
    }

    private void changed() {
        this.version++;
        save();
        backUpIfDue();
    }

    /** A backup when the newest is an hour old or there is none, and the journal changed since. */
    private void backUpIfDue() {
        List<Backup> backups = backups();
        if (backups.isEmpty() || System.currentTimeMillis() - backups.get(0).time >= BACKUP_EVERY) backUp();
    }

    private void load() {
        if (!this.file.isFile()) return;
        try {
            Data data = read(this.file);
            if (data != null && data.obtained != null) this.obtained.addAll(data.obtained);
            // A journal from before backups, or a first look at it in a while.
            backUpIfDue();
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
        write(this.file, this.obtained);
    }

    /** Writes the ids through a temporary file, so a crash never leaves half a file. */
    private static boolean write(File target, Collection<String> ids) {
        Data data = new Data();
        data.obtained = new ArrayList<>(ids);
        File temp = new File(target.getPath() + ".tmp");
        try {
            Files.createDirectories(
                target.getParentFile()
                    .toPath());
            try (Writer writer = Files.newBufferedWriter(temp.toPath(), StandardCharsets.UTF_8)) {
                GSON.toJson(data, writer);
            }
            Files.move(temp.toPath(), target.toPath(), StandardCopyOption.REPLACE_EXISTING);
            return true;
        } catch (IOException e) {
            CropJournal.LOG.error("could not save {}", target, e);
            return false;
        }
    }

    private static Data read(File source) throws IOException, JsonParseException {
        try (Reader reader = Files.newBufferedReader(source.toPath(), StandardCharsets.UTF_8)) {
            return GSON.fromJson(reader, Data.class);
        }
    }

    /** The file's contents. */
    private static final class Data {

        List<String> obtained;
    }

    /** A copy of the journal as it was at one time. */
    public static final class Backup {

        public final File file;
        /** When it was made, from its file name. */
        public final long time;
        public final Set<String> ids;

        private Backup(File file, long time, Set<String> ids) {
            this.file = file;
            this.time = time;
            this.ids = Collections.unmodifiableSet(ids);
        }

        /** The backup in the file, or null when the file isn't one. */
        static Backup read(File file) {
            String name = file.getName();
            SimpleDateFormat format = new SimpleDateFormat(BACKUP_NAME, Locale.ROOT);
            format.setLenient(false);
            long time;
            try {
                time = format.parse(name.substring(0, name.length() - ".json".length()))
                    .getTime();
            } catch (ParseException e) {
                return null;
            }
            try {
                Data data = Journal.read(file);
                if (data == null || data.obtained == null) return null;
                return new Backup(file, time, new LinkedHashSet<>(data.obtained));
            } catch (IOException | JsonParseException e) {
                CropJournal.LOG.warn("could not read backup {}", file, e);
                return null;
            }
        }
    }
}
