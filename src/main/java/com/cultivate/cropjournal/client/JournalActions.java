package com.cultivate.cropjournal.client;

import net.minecraft.client.Minecraft;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.ChatComponentText;
import net.minecraft.util.MovingObjectPosition;
import net.minecraft.util.StatCollector;

import com.cultivate.cropjournal.client.gui.JournalScreen;
import com.cultivate.cropjournal.data.CropInfo;
import com.cultivate.cropjournal.data.Crops;
import com.cultivate.cropjournal.journal.Journal;
import com.gtnewhorizon.cropsnh.api.ISeedData;
import com.gtnewhorizon.cropsnh.tileentity.TileEntityCropSticks;
import com.gtnewhorizon.cropsnh.utility.CropsNHUtils;

/** What the journal's keys do: find the crop looked at, held or under the mouse, and open or tick it off. */
public final class JournalActions {

    private JournalActions() {}

    /** The crop planted on the crop sticks the player looks at; null for weeds, empty sticks or anything else. */
    public static CropInfo lookedAt() {
        Minecraft mc = Minecraft.getMinecraft();
        MovingObjectPosition hit = mc.objectMouseOver;
        if (mc.theWorld == null || hit == null || hit.typeOfHit != MovingObjectPosition.MovingObjectType.BLOCK) {
            return null;
        }
        TileEntity tile = mc.theWorld.getTileEntity(hit.blockX, hit.blockY, hit.blockZ);
        if (!(tile instanceof TileEntityCropSticks sticks) || !sticks.hasCrop() || sticks.hasWeed()) return null;
        ISeedData seed = sticks.getSeed();
        return seed == null ? null
            : Crops.get()
                .of(seed.getCrop());
    }

    /** The crop of a scanned seed (alternative seeds count); null for anything else. */
    public static CropInfo seedCrop(ItemStack stack) {
        ISeedData seed = CropsNHUtils.getSeedData(stack, true, true);
        return seed == null ? null
            : Crops.get()
                .of(seed.getCrop());
    }

    public static boolean isUnscannedSeed(ItemStack stack) {
        return CropsNHUtils.getSeedData(stack, true, true) == null
            && CropsNHUtils.getSeedData(stack, true, false) != null;
    }

    /** The open key outside GUIs: the page of the crop looked at or the seed held, or the journal. */
    static void openLookedAt() {
        CropInfo crop = lookedAt();
        if (crop == null) crop = seedCrop(Minecraft.getMinecraft().thePlayer.getHeldItem());
        JournalScreen.open(crop);
    }

    /** The add key outside GUIs: ticks off the crop looked at, or the scanned seed held. */
    static void addLookedAt() {
        ItemStack held = Minecraft.getMinecraft().thePlayer.getHeldItem();
        CropInfo crop = lookedAt();
        if (crop == null) crop = seedCrop(held);
        if (crop != null) {
            add(crop, false);
        } else {
            actionBar(
                StatCollector
                    .translateToLocal(isUnscannedSeed(held) ? "cropjournal.add.unscanned" : "cropjournal.add.nothing"));
        }
    }

    /** Ticks the crop off and says so: in the action bar in the world, in chat over a GUI. */
    public static void add(CropInfo crop, boolean inGui) {
        boolean added = Journal.get()
            .add(crop);
        String text = StatCollector
            .translateToLocalFormatted(added ? "cropjournal.add.added" : "cropjournal.add.already", crop.name());
        if (inGui) {
            chat(text);
        } else {
            actionBar(text);
        }
    }

    static void actionBar(String text) {
        Minecraft.getMinecraft().ingameGUI.func_110326_a(text, false);
    }

    public static void chat(String text) {
        Minecraft mc = Minecraft.getMinecraft();
        if (mc.thePlayer != null) mc.thePlayer.addChatMessage(new ChatComponentText(text));
    }
}
