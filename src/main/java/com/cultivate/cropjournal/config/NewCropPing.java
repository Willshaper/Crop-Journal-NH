package com.cultivate.cropjournal.config;

/** When a cross crop near the player that grows a crop missing from the journal gets a chat line. */
public enum NewCropPing {

    /** Never. */
    OFF,
    /** For any crop missing from the journal. */
    ANY,
    /** Only when its seed has at least the minimum stats of the auto-tick options. */
    MIN_STATS
}
