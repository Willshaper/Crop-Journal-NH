package com.cultivate.cropjournal.mixins;

import net.minecraft.client.entity.EntityClientPlayerMP;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.cultivate.cropjournal.integration.FindItBridge;
import com.gtnh.findit.service.itemfinder.ClientItemFindService;
import com.gtnh.findit.service.itemfinder.FindItemRequest;
import com.gtnh.findit.service.itemfinder.ItemFoundResponse;

/**
 * FindIt highlights the slots of its latest search only, in the containers the player opens. While the journal's find
 * button searches several crops, this makes it highlight the slots of every crop answered so far.
 */
@Mixin(value = ClientItemFindService.class, remap = false)
public abstract class MixinFindItItems {

    @Shadow
    private FindItemRequest foundItem;

    @Inject(method = "handleResponse", at = @At("RETURN"))
    private void cropjournal$highlightEveryCrop(EntityClientPlayerMP player, ItemFoundResponse response,
        CallbackInfo ci) {
        FindItemRequest all = FindItBridge.onItemFound();
        if (all != null) this.foundItem = all;
    }
}
