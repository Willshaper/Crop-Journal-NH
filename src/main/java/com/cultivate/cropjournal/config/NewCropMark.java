package com.cultivate.cropjournal.config;

/** How the crop sticks of a new crop the chat line names are marked in the world. */
public enum NewCropMark {

    /** Not marked. */
    OFF,
    /** A glowing box around the sticks, with a faint edge that shows through other blocks. */
    BOX,
    /** A short beam of light rising about a block above the crop. */
    BEAM,
    /** Both the box and the beam. */
    BOTH;

    public boolean box() {
        return this == BOX || this == BOTH;
    }

    public boolean beam() {
        return this == BEAM || this == BOTH;
    }
}
