package com.cultivate.cropjournal.client;

import java.util.HashSet;
import java.util.Objects;
import java.util.Set;

import net.minecraft.client.Minecraft;
import net.minecraft.client.audio.PositionedSoundRecord;
import net.minecraft.event.ClickEvent;
import net.minecraft.event.HoverEvent;
import net.minecraft.util.ChatComponentText;
import net.minecraft.util.EnumChatFormatting;
import net.minecraft.util.IChatComponent;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.StatCollector;

import com.cultivate.cropjournal.CropJournal;
import com.cultivate.cropjournal.config.JournalConfig;
import com.cultivate.cropjournal.config.NewCropPing;
import com.cultivate.cropjournal.config.NewCropSound;
import com.cultivate.cropjournal.data.CropInfo;
import com.cultivate.cropjournal.data.Crops;
import com.cultivate.cropjournal.journal.Journal;
import com.cultivate.cropjournal.journal.WorldKeys;
import com.gtnewhorizon.cropsnh.api.ISeedData;
import com.gtnewhorizon.cropsnh.api.ISeedStats;
import com.gtnewhorizon.cropsnh.tileentity.TileEntityCropSticks;

/**
 * The new crop ping: a chat line when a cross crop near the player grows a crop that isn't in the journal. The server
 * sends a crop stick's contents to the players near it whenever they change, so the client only has to listen. Only
 * sticks seen as cross crops count, so walking past someone else's field of planted crops stays quiet. The sticks also
 * glow ({@link CropGlow}) when that setting is on.
 */
public final class CropPing {

    /**
     * The cross crops seen in this world or on this server, kept while their chunks are out of reach, so a crop that
     * grew while the player was away still gets its line when they come back.
     */
    private static final Set<Place> CROSS_CROPS = new HashSet<>();
    /** The world or server {@link #CROSS_CROPS} belongs to. */
    private static String worldKey;
    private static boolean hooked;
    /** The world tick a new crop sound last played on. */
    private static long soundTick = -1;
    /**
     * The crops a sound already played for in this world or on this server: a second stick growing the same crop gets
     * its chat line and mark, but no sound.
     */
    private static final Set<String> SOUNDED = new HashSet<>();

    private CropPing() {}

    /** A crop stick's contents arrived from the server. */
    public static void onUpdate(TileEntityCropSticks sticks) {
        if (!hooked) {
            hooked = true;
            CropJournal.LOG.info("new crop ping: listening to crop stick updates");
        }
        Minecraft mc = Minecraft.getMinecraft();
        if (mc.theWorld == null || sticks.getWorldObj() != mc.theWorld) return;
        if (JournalConfig.newCropPing == NewCropPing.OFF) {
            CROSS_CROPS.clear();
            CropGlow.clear();
            return;
        }
        int dimension = mc.theWorld.provider.dimensionId;
        CropGlow.onUpdate(sticks, dimension);
        // Most updates are planted crops growing: with no cross crop seen, they can't be a new crop.
        boolean cross = sticks.isCrossCrop();
        if (!cross && CROSS_CROPS.isEmpty()) return;
        String key = WorldKeys.current(mc);
        if (!Objects.equals(key, worldKey)) {
            CROSS_CROPS.clear();
            SOUNDED.clear();
            CropGlow.clear();
            worldKey = key;
        }
        Place place = new Place(dimension, sticks.xCoord, sticks.yCoord, sticks.zCoord);
        if (cross) {
            CROSS_CROPS.add(place);
            return;
        }
        if (!CROSS_CROPS.remove(place) || !sticks.hasCrop() || sticks.hasWeed()) return;
        ISeedData seed = sticks.getSeed();
        if (seed == null) return;
        CropInfo crop = Crops.get()
            .of(seed.getCrop());
        if (crop == null || Journal.get()
            .has(crop)) return;
        ISeedStats stats = seed.getStats();
        if (JournalConfig.newCropPing == NewCropPing.MIN_STATS && !hasMinimumStats(stats)) return;
        report(crop, stats, place);
        CropGlow.add(sticks, dimension, crop);
    }

    private static boolean hasMinimumStats(ISeedStats stats) {
        return stats != null && stats.getGrowth() >= JournalConfig.autoTickMinGrowth
            && stats.getGain() >= JournalConfig.autoTickMinGain
            && stats.getResistance() >= JournalConfig.autoTickMinResistance;
    }

    /** "[Crop Journal] New crop: Fertilia at 120 64 -40", with the stats on hover; a click opens the crop's page. */
    private static void report(CropInfo crop, ISeedStats stats, Place place) {
        IChatComponent line = new ChatComponentText("");
        IChatComponent prefix = new ChatComponentText(StatCollector.translateToLocal("cropjournal.chat.prefix") + " ");
        prefix.getChatStyle()
            .setColor(EnumChatFormatting.GOLD);
        line.appendSibling(prefix);
        IChatComponent text = new ChatComponentText(
            StatCollector
                .translateToLocalFormatted("cropjournal.chat.newCrop", crop.name(), place.x, place.y, place.z));
        String hover = stats == null ? StatCollector.translateToLocal("cropjournal.chat.newCropOpen")
            : StatCollector.translateToLocalFormatted(
                "cropjournal.chat.newCropTip",
                stats.getGrowth(),
                stats.getGain(),
                stats.getResistance());
        text.getChatStyle()
            .setColor(EnumChatFormatting.GREEN)
            .setChatHoverEvent(new HoverEvent(HoverEvent.Action.SHOW_TEXT, new ChatComponentText(hover)))
            .setChatClickEvent(new ClickEvent(ClickEvent.Action.RUN_COMMAND, "/cropjournal " + crop.id));
        line.appendSibling(text);
        Minecraft mc = Minecraft.getMinecraft();
        if (mc.thePlayer == null) return;
        mc.thePlayer.addChatMessage(line);
        // One sound per crop, and one for several crops at once, as when the player comes back to a field.
        long tick = mc.theWorld.getTotalWorldTime();
        if (SOUNDED.add(crop.id) && tick != soundTick) {
            soundTick = tick;
            play(JournalConfig.newCropSound);
        }
    }

    /** Plays the sound where the player is, so it sounds the same however far away the crop is. */
    public static void play(NewCropSound sound) {
        Minecraft mc = Minecraft.getMinecraft();
        if (sound.sound == null || mc.thePlayer == null) return;
        mc.getSoundHandler()
            .playSound(
                new PositionedSoundRecord(
                    new ResourceLocation(sound.sound),
                    sound.volume,
                    sound.pitch,
                    (float) mc.thePlayer.posX,
                    (float) mc.thePlayer.posY,
                    (float) mc.thePlayer.posZ));
    }

    /** A block in a dimension. */
    private static final class Place {

        final int dimension;
        final int x;
        final int y;
        final int z;

        Place(int dimension, int x, int y, int z) {
            this.dimension = dimension;
            this.x = x;
            this.y = y;
            this.z = z;
        }

        @Override
        public boolean equals(Object other) {
            return other instanceof Place place && place.dimension == this.dimension
                && place.x == this.x
                && place.y == this.y
                && place.z == this.z;
        }

        @Override
        public int hashCode() {
            return ((this.dimension * 31 + this.x) * 31 + this.y) * 31 + this.z;
        }
    }
}
