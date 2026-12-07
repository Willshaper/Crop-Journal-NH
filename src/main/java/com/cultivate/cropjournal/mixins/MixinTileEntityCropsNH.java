package com.cultivate.cropjournal.mixins;

import net.minecraft.network.NetworkManager;
import net.minecraft.network.play.server.S35PacketUpdateTileEntity;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.cultivate.cropjournal.client.CropPing;
import com.gtnewhorizon.cropsnh.tileentity.TileEntityCropSticks;
import com.gtnewhorizon.cropsnh.tileentity.TileEntityCropsNH;

/**
 * The server sends a crop stick's contents to the players near it each time they change; this hands each update on
 * to {@link CropPing}. {@code onDataPacket} is a Forge method, so its name is the same in every environment. If a
 * CropsNH update renames it, the hook is skipped and only the ping stops working.
 */
@Mixin(value = TileEntityCropsNH.class, remap = false)
public abstract class MixinTileEntityCropsNH {

    @Inject(method = "onDataPacket", at = @At("RETURN"), require = 0)
    private void cropjournal$afterUpdate(NetworkManager network, S35PacketUpdateTileEntity packet, CallbackInfo ci) {
        if ((Object) this instanceof TileEntityCropSticks sticks) CropPing.onUpdate(sticks);
    }
}
