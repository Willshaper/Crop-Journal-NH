package com.cultivate.cropjournal.config;

/** The sound played with the chat line for a new crop: one of Minecraft's own sounds, or none. */
public enum NewCropSound {

    OFF(null, 0F, 0F),
    /** An experience orb. */
    DING("random.orb", 0.8F, 1.0F),
    /** A note block's pling, a few notes up. */
    CHIME("note.pling", 1.0F, 1.5F),
    /** A firework's twinkle. */
    TWINKLE("fireworks.twinkle", 0.8F, 1.0F),
    /** The level up sound, a bit quieter. */
    LEVEL_UP("random.levelup", 0.6F, 1.0F);

    /** Minecraft's name for the sound, or null for none. */
    public final String sound;
    public final float volume;
    public final float pitch;

    NewCropSound(String sound, float volume, float pitch) {
        this.sound = sound;
        this.volume = volume;
        this.pitch = pitch;
    }
}
