package com.cultivate.cropjournal.mixins;

import net.minecraft.client.entity.EntityClientPlayerMP;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.cultivate.cropjournal.integration.FindItBridge;
import com.gtnh.findit.service.blockfinder.BlockFoundResponse;
import com.gtnh.findit.service.blockfinder.ClientBlockFindService;

/**
 * FindIt highlights the blocks of its latest search only. While the journal's find button searches several crops one
 * after the other, this adds the blocks found before to each answer, so all of them stay highlighted.
 */
@Mixin(value = ClientBlockFindService.class, remap = false)
public abstract class MixinFindItBlocks {

    @Inject(method = "handleResponse", at = @At("HEAD"))
    private void cropjournal$keepEarlierBlocks(EntityClientPlayerMP player, BlockFoundResponse response,
        CallbackInfo ci) {
        FindItBridge.onBlocksFound(response.getPositions());
    }
}
