package com.cultivate.cropjournal.config;

/**
 * The tier of the player's Crop Breeder, for the Pathfinder to breed in it wherever it can, or OFF. Each tier's ordinal
 * is GregTech's voltage index (LV is 1).
 */
public enum CropBreederTier {

    OFF,
    LV,
    MV,
    HV,
    EV,
    IV,
    LuV,
    ZPM,
    UV,
    UHV,
    UEV,
    UIV,
    UMV;

    /** GregTech's voltage index of the tier, 0 for OFF. */
    public int voltage() {
        return this.ordinal();
    }
}
