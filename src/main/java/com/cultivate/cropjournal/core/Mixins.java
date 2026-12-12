package com.cultivate.cropjournal.core;

import com.gtnewhorizon.gtnhmixins.builders.IMixins;
import com.gtnewhorizon.gtnhmixins.builders.MixinBuilder;

public enum Mixins implements IMixins {

    NEW_CROP_PING(new MixinBuilder("A chat line when a cross crop near you grows a crop missing from the journal")
        .addClientMixins("MixinTileEntityCropsNH")
        .setPhase(Phase.LATE)
        .addRequiredMod(TargetMods.CROPSNH)),
    FIND_BUTTON(new MixinBuilder("FindIt highlights every crop the journal's find button looks for, not just the last")
        .addClientMixins("MixinFindItBlocks", "MixinFindItItems")
        .setPhase(Phase.LATE)
        .addRequiredMod(TargetMods.FINDIT));

    private final MixinBuilder builder;

    Mixins(MixinBuilder builder) {
        this.builder = builder;
    }

    @Override
    public MixinBuilder getBuilder() {
        return this.builder;
    }
}
