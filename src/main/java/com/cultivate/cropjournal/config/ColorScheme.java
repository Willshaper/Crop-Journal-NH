package com.cultivate.cropjournal.config;

/** The journal screen's colors. */
public enum ColorScheme {

    MIDNIGHT,
    GREENHOUSE,
    FIELD_JOURNAL,
    GTNH;

    /** The scheme after this one, for the journal's color button. */
    public ColorScheme next() {
        ColorScheme[] all = values();
        return all[(ordinal() + 1) % all.length];
    }
}
