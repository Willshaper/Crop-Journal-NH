package com.cultivate.cropjournal.client.gui;

import static com.cultivate.cropjournal.client.gui.JournalScreen.STATE;
import static com.cultivate.cropjournal.client.gui.JournalScreen.tr;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.IntConsumer;

import com.cultivate.cropjournal.config.ColorScheme;
import com.cultivate.cropjournal.config.JournalConfig;
import com.cultivate.cropjournal.journal.Journal;
import com.gtnewhorizon.gtnhlib.config.ConfigurationManager;

/**
 * The settings page, behind the gear button: every option of the mod's config, saved as soon as it changes. The same
 * options are on the mod's config screen.
 */
final class SettingsPage {

    private static final int LABEL_WIDTH = 172;
    private static final int MIN_STAT = 1;
    private static final int MAX_STAT = 31;
    private static final int SHOWN_BACKUPS = 5;
    private static final String BACKUP_TIME = "yyyy-MM-dd HH:mm";

    private SettingsPage() {}

    static void build(JournalScreen screen, Doc doc) {
        doc.link(tr("settings.back"), () -> screen.showTab(STATE.beforeSettings));
        doc.newline();

        doc.section(tr("settings.look"));
        doc.label(tr("settings.colors"), Style.DETAIL, LABEL_WIDTH);
        // Chips that don't fit wrap under the first one, not under the label.
        doc.indent(LABEL_WIDTH + Doc.SPACING);
        for (ColorScheme scheme : ColorScheme.values()) {
            doc.chip(tr("colors." + Style.themeId(scheme)), JournalConfig.colorScheme == scheme, button -> {
                if (JournalConfig.colorScheme == scheme) return;
                JournalConfig.colorScheme = scheme;
                save();
                // A new journal screen replaces this one without closing it first, which would grab the mouse and
                // put it back in the middle of the screen.
                JournalScreen.open(null);
            });
        }
        doc.newline();
        doc.indent(0);
        toggle(doc, "settings.twoPerRow", JournalConfig.twoCardsPerRow, on -> JournalConfig.twoCardsPerRow = on);
        toggle(doc, "settings.markNotable", JournalConfig.markNotable, on -> JournalConfig.markNotable = on);

        doc.section(tr("settings.autoTick"));
        toggle(
            doc,
            "settings.autoTickInventory",
            JournalConfig.autoTickInventory,
            on -> JournalConfig.autoTickInventory = on);
        toggle(
            doc,
            "settings.autoTickContainers",
            JournalConfig.autoTickContainers,
            on -> JournalConfig.autoTickContainers = on);
        toggle(
            doc,
            "settings.autoTickNeedsStats",
            JournalConfig.autoTickNeedsStats,
            on -> JournalConfig.autoTickNeedsStats = on);
        if (JournalConfig.autoTickNeedsStats) {
            doc.indent(12);
            stat(doc, "growth", JournalConfig.autoTickMinGrowth, v -> JournalConfig.autoTickMinGrowth = v);
            stat(doc, "gain", JournalConfig.autoTickMinGain, v -> JournalConfig.autoTickMinGain = v);
            stat(doc, "resistance", JournalConfig.autoTickMinResistance, v -> JournalConfig.autoTickMinResistance = v);
            doc.indent(0);
        }
        toggle(doc, "settings.scanButton", JournalConfig.scanButton, on -> JournalConfig.scanButton = on);

        doc.section(tr("settings.journal"));
        toggle(doc, "settings.shared", JournalConfig.sharedJournal, on -> JournalConfig.sharedJournal = on);

        doc.section(tr("settings.backups"));
        backups(screen, doc);

        doc.endCard();
        doc.text(tr("settings.hint"), Style.HINT);
    }

    /**
     * The journal's backups, newest first, the newest few unless all are asked for: when, how many crops, and what
     * restoring it would add and take out, with a Restore button when it differs from the journal.
     */
    private static void backups(JournalScreen screen, Doc doc) {
        Journal journal = screen.journal();
        doc.text(tr("settings.backupsHint"), Style.HINT);
        doc.newline();
        doc.button(tr("settings.backUpNow"), () -> {
            journal.backUp();
            STATE.changed();
        })
            .tip(tr("settings.backUpNowTip"));
        doc.newline();
        List<Journal.Backup> backups = journal.backups();
        if (backups.isEmpty()) {
            doc.text(tr("settings.noBackups"), Style.DETAIL);
            doc.newline();
            return;
        }
        Set<String> now = new HashSet<>(journal.ids());
        SimpleDateFormat format = new SimpleDateFormat(BACKUP_TIME, Locale.ROOT);
        int timeWidth = doc.textWidth(format.format(new Date())) + Doc.SPACING * 2;
        int countWidth = doc.textWidth(tr("settings.backupCrops", 888)) + Doc.SPACING * 2;
        int shown = STATE.allBackups ? backups.size() : Math.min(SHOWN_BACKUPS, backups.size());
        for (Journal.Backup backup : backups.subList(0, shown)) {
            doc.label(format.format(new Date(backup.time)), Style.DETAIL, timeWidth);
            doc.label(tr("settings.backupCrops", backup.ids.size()), Style.TEXT, countWidth);
            int adds = 0;
            for (String id : backup.ids) if (!now.contains(id)) adds++;
            int takesOut = 0;
            for (String id : now) if (!backup.ids.contains(id)) takesOut++;
            if (adds == 0 && takesOut == 0) {
                doc.word(tr("settings.backupSame"), Style.HINT);
            } else {
                doc.button(tr("settings.restore"), () -> {
                    journal.restore(backup);
                    STATE.changed();
                })
                    .tip(tr("settings.restoreTip"));
                if (adds > 0) doc.word("+" + adds, Style.GOOD)
                    .tip(tr("settings.backupAdds", adds));
                if (takesOut > 0) doc.word("-" + takesOut, Style.BAD)
                    .tip(tr("settings.backupTakesOut", takesOut));
            }
            doc.newline();
        }
        if (backups.size() > SHOWN_BACKUPS) {
            doc.link(tr(STATE.allBackups ? "settings.fewerBackups" : "settings.allBackups", backups.size()), () -> {
                STATE.allBackups = !STATE.allBackups;
                STATE.changed();
            });
            doc.newline();
        }
    }

    /** "Label: [On]" that flips the option. */
    private static void toggle(Doc doc, String key, boolean value, Consumer<Boolean> set) {
        doc.label(tr(key), Style.DETAIL, LABEL_WIDTH)
            .tip(tr(key + "Tip"));
        doc.chip(tr(value ? "farm.on" : "farm.off"), value, button -> {
            set.accept(!value);
            save();
            STATE.changed();
        })
            .tip(tr(key + "Tip"));
        doc.newline();
    }

    /** A minimum stat for auto-tick, 1 to 31, stepped or typed. */
    private static void stat(Doc doc, String name, int value, IntConsumer set) {
        IntConsumer clamped = v -> {
            set.accept(Math.max(MIN_STAT, Math.min(MAX_STAT, v)));
            save();
        };
        FarmSimPage.typed(
            doc,
            "settings." + name,
            tr("settings.min." + name),
            value,
            "",
            d -> clamped.accept(value + d),
            clamped);
    }

    private static void save() {
        ConfigurationManager.save(JournalConfig.class);
    }
}
