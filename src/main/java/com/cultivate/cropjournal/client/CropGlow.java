package com.cultivate.cropjournal.client;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

import net.minecraft.block.Block;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.world.World;
import net.minecraftforge.client.event.RenderWorldLastEvent;

import org.lwjgl.opengl.GL11;

import com.cultivate.cropjournal.config.JournalConfig;
import com.cultivate.cropjournal.config.NewCropMark;
import com.cultivate.cropjournal.config.NewCropPing;
import com.cultivate.cropjournal.data.CropInfo;
import com.cultivate.cropjournal.data.Crops;
import com.cultivate.cropjournal.journal.Journal;
import com.gtnewhorizon.cropsnh.api.ISeedData;
import com.gtnewhorizon.cropsnh.tileentity.TileEntityCropSticks;

import cpw.mods.fml.common.eventhandler.SubscribeEvent;

/**
 * Marks the crop sticks of the new crops the chat line names, so they are easy to find in a field: a soft golden box
 * around them, a short beam of light rising about a block above the crop, or both ({@link NewCropMark}). A glow lasts
 * until the crop is in the journal, the sticks are
 * broken or the server says they hold something else. Drawn
 * like FindIt's block highlight: plain GL after the world, with every GL setting put back afterwards.
 */
public final class CropGlow {

    /** How long one pulse takes, in milliseconds. */
    private static final long PULSE_MILLIS = 2000;
    /** How far the glow stands out from the block's outline. */
    private static final double MARGIN = 0.02;
    private static final float RED = 1.0F;
    private static final float GREEN = 0.82F;
    private static final float BLUE = 0.3F;
    /** How far the beam rises above the top of the sticks' block. */
    private static final double BEAM_ABOVE = 1.0;
    /** The beam's bright core and its softer halo: half widths, in blocks. */
    private static final double CORE_RADIUS = 0.1;
    private static final double HALO_RADIUS = 0.24;
    /** Slices up the beam, each with its own brightness, for the fade and the bands of light moving up it. */
    private static final int BEAM_SLICES = 16;
    /** Bands of light along the beam's height, and how long one takes to rise its length, in milliseconds. */
    private static final double BANDS = 2.0;
    private static final long BAND_MILLIS = 1600;
    /** How fast the beam turns, in radians per second. */
    private static final double TURN_SPEED = 0.6;

    private static final List<Glow> GLOWS = new ArrayList<>();

    /** A new crop that glows: where it is, which crop, and the block it stands in. */
    private static final class Glow {

        final int dimension;
        final int x;
        final int y;
        final int z;
        final CropInfo crop;
        final Block block;

        Glow(int dimension, int x, int y, int z, CropInfo crop, Block block) {
            this.dimension = dimension;
            this.x = x;
            this.y = y;
            this.z = z;
            this.crop = crop;
            this.block = block;
        }

        boolean at(int dimension, int x, int y, int z) {
            return this.dimension == dimension && this.x == x && this.y == y && this.z == z;
        }
    }

    /** Marks the sticks, unless marks are off. */
    static void add(TileEntityCropSticks sticks, int dimension, CropInfo crop) {
        if (JournalConfig.newCropMark == NewCropMark.OFF) return;
        drop(dimension, sticks.xCoord, sticks.yCoord, sticks.zCoord);
        GLOWS.add(new Glow(dimension, sticks.xCoord, sticks.yCoord, sticks.zCoord, crop, sticks.getBlockType()));
    }

    /** New contents of crop sticks arrived: a glow there ends unless they still hold its crop. */
    static void onUpdate(TileEntityCropSticks sticks, int dimension) {
        if (GLOWS.isEmpty()) return;
        Iterator<Glow> it = GLOWS.iterator();
        while (it.hasNext()) {
            Glow glow = it.next();
            if (glow.at(dimension, sticks.xCoord, sticks.yCoord, sticks.zCoord) && !holds(sticks, glow.crop)) {
                it.remove();
            }
        }
    }

    static void clear() {
        GLOWS.clear();
    }

    private static void drop(int dimension, int x, int y, int z) {
        GLOWS.removeIf(glow -> glow.at(dimension, x, y, z));
    }

    private static boolean holds(TileEntityCropSticks sticks, CropInfo crop) {
        if (sticks.isCrossCrop() || !sticks.hasCrop()) return false;
        ISeedData seed = sticks.getSeed();
        CropInfo held = seed == null ? null
            : Crops.get()
                .of(seed.getCrop());
        return held != null && held.id.equals(crop.id);
    }

    @SubscribeEvent
    public void onRenderWorldLast(RenderWorldLastEvent event) {
        NewCropMark mark = JournalConfig.newCropMark;
        if (GLOWS.isEmpty() || mark == NewCropMark.OFF || JournalConfig.newCropPing == NewCropPing.OFF) return;
        Minecraft mc = Minecraft.getMinecraft();
        World world = mc.theWorld;
        EntityLivingBase view = mc.renderViewEntity != null ? mc.renderViewEntity : mc.thePlayer;
        if (world == null || view == null) return;
        Journal journal = Journal.get();
        int dimension = world.provider.dimensionId;
        List<AxisAlignedBB> boxes = new ArrayList<>();
        Iterator<Glow> it = GLOWS.iterator();
        while (it.hasNext()) {
            Glow glow = it.next();
            if (journal.has(glow.crop)) {
                it.remove();
                continue;
            }
            // Out of reach: keep the glow for when the player comes back.
            if (glow.dimension != dimension || !world.getChunkFromBlockCoords(glow.x, glow.z).isChunkLoaded) continue;
            Block block = world.getBlock(glow.x, glow.y, glow.z);
            if (block != glow.block) {
                it.remove();
                continue;
            }
            block.setBlockBoundsBasedOnState(world, glow.x, glow.y, glow.z);
            AxisAlignedBB box = block.getSelectedBoundingBoxFromPool(world, glow.x, glow.y, glow.z);
            if (box != null) boxes.add(box.expand(MARGIN, MARGIN, MARGIN));
        }
        if (boxes.isEmpty()) return;

        double partial = event.partialTicks;
        double viewX = view.lastTickPosX + (view.posX - view.lastTickPosX) * partial;
        double viewY = view.lastTickPosY + (view.posY - view.lastTickPosY) * partial;
        double viewZ = view.lastTickPosZ + (view.posZ - view.lastTickPosZ) * partial;
        long millis = System.currentTimeMillis();
        float pulse = (float) (0.5 + 0.5 * Math.sin(2 * Math.PI * (millis % PULSE_MILLIS) / PULSE_MILLIS));
        double rise = (double) (millis % BAND_MILLIS) / BAND_MILLIS;
        double turn = (millis % 60_000L) / 1000.0 * TURN_SPEED;

        GL11.glPushMatrix();
        GL11.glPushAttrib(GL11.GL_ALL_ATTRIB_BITS);
        try {
            GL11.glTranslated(-viewX, -viewY, -viewZ);
            GL11.glDisable(GL11.GL_TEXTURE_2D);
            GL11.glDisable(GL11.GL_LIGHTING);
            GL11.glDisable(GL11.GL_CULL_FACE);
            GL11.glDisable(GL11.GL_FOG);
            GL11.glDisable(GL11.GL_ALPHA_TEST);
            GL11.glEnable(GL11.GL_BLEND);
            GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE);
            GL11.glDepthMask(false);
            GL11.glShadeModel(GL11.GL_SMOOTH);
            // Where the sticks can be seen: a glowing box with a brighter edge, and the beam.
            GL11.glEnable(GL11.GL_DEPTH_TEST);
            GL11.glLineWidth(2.0F);
            for (AxisAlignedBB box : boxes) {
                if (mark.box()) {
                    faces(box, 0.08F + 0.12F * pulse);
                    edges(box, 0.35F + 0.35F * pulse);
                }
                if (!mark.beam()) continue;
                double x = (box.minX + box.maxX) / 2;
                double z = (box.minZ + box.maxZ) / 2;
                double top = box.maxY + BEAM_ABOVE;
                beam(x, box.minY, z, top, HALO_RADIUS, Math.PI / 4 - turn / 2, 0.3F, rise, RED, GREEN, BLUE);
                beam(x, box.minY, z, top, CORE_RADIUS, turn, 0.55F + 0.2F * pulse, rise, 1.0F, 0.95F, 0.75F);
            }
            // Behind other crops or blocks: a faint edge, so the glow can be found from anywhere near.
            if (mark.box()) {
                GL11.glDisable(GL11.GL_DEPTH_TEST);
                for (AxisAlignedBB box : boxes) edges(box, 0.12F + 0.1F * pulse);
            }
        } finally {
            GL11.glPopAttrib();
            GL11.glPopMatrix();
        }
    }

    /**
     * A square column of light around (x, z) from bottom to top, turned by the angle, brightest at the bottom and gone
     * at
     * the top, with bands of light moving up it as rise goes from 0 to 1.
     */
    private static void beam(double x, double bottom, double z, double top, double radius, double angle, float alpha,
        double rise, float red, float green, float blue) {
        double[] cornerX = new double[4];
        double[] cornerZ = new double[4];
        for (int i = 0; i < 4; i++) {
            cornerX[i] = x + Math.cos(angle + i * Math.PI / 2) * radius;
            cornerZ[i] = z + Math.sin(angle + i * Math.PI / 2) * radius;
        }
        Tessellator t = Tessellator.instance;
        t.startDrawingQuads();
        for (int slice = 0; slice < BEAM_SLICES; slice++) {
            double low = (double) slice / BEAM_SLICES;
            double high = (double) (slice + 1) / BEAM_SLICES;
            float lowAlpha = beamAlpha(low, alpha, rise);
            float highAlpha = beamAlpha(high, alpha, rise);
            double lowY = bottom + low * (top - bottom);
            double highY = bottom + high * (top - bottom);
            for (int i = 0; i < 4; i++) {
                int next = (i + 1) % 4;
                t.setColorRGBA_F(red, green, blue, lowAlpha);
                t.addVertex(cornerX[i], lowY, cornerZ[i]);
                t.addVertex(cornerX[next], lowY, cornerZ[next]);
                t.setColorRGBA_F(red, green, blue, highAlpha);
                t.addVertex(cornerX[next], highY, cornerZ[next]);
                t.addVertex(cornerX[i], highY, cornerZ[i]);
            }
        }
        t.draw();
    }

    /** The beam's brightness at a height from 0 (bottom) to 1 (top): fading out upwards, with the moving bands. */
    private static float beamAlpha(double height, float alpha, double rise) {
        double fade = Math.pow(1 - height, 0.8);
        double band = 0.7 + 0.3 * Math.sin(2 * Math.PI * (height * BANDS - rise));
        return (float) (alpha * fade * band);
    }

    private static void faces(AxisAlignedBB b, float alpha) {
        Tessellator t = Tessellator.instance;
        t.startDrawingQuads();
        t.setColorRGBA_F(RED, GREEN, BLUE, alpha);
        // Bottom, top, north, south, west, east.
        t.addVertex(b.minX, b.minY, b.minZ);
        t.addVertex(b.maxX, b.minY, b.minZ);
        t.addVertex(b.maxX, b.minY, b.maxZ);
        t.addVertex(b.minX, b.minY, b.maxZ);
        t.addVertex(b.minX, b.maxY, b.minZ);
        t.addVertex(b.minX, b.maxY, b.maxZ);
        t.addVertex(b.maxX, b.maxY, b.maxZ);
        t.addVertex(b.maxX, b.maxY, b.minZ);
        t.addVertex(b.minX, b.minY, b.minZ);
        t.addVertex(b.minX, b.maxY, b.minZ);
        t.addVertex(b.maxX, b.maxY, b.minZ);
        t.addVertex(b.maxX, b.minY, b.minZ);
        t.addVertex(b.minX, b.minY, b.maxZ);
        t.addVertex(b.maxX, b.minY, b.maxZ);
        t.addVertex(b.maxX, b.maxY, b.maxZ);
        t.addVertex(b.minX, b.maxY, b.maxZ);
        t.addVertex(b.minX, b.minY, b.minZ);
        t.addVertex(b.minX, b.minY, b.maxZ);
        t.addVertex(b.minX, b.maxY, b.maxZ);
        t.addVertex(b.minX, b.maxY, b.minZ);
        t.addVertex(b.maxX, b.minY, b.minZ);
        t.addVertex(b.maxX, b.maxY, b.minZ);
        t.addVertex(b.maxX, b.maxY, b.maxZ);
        t.addVertex(b.maxX, b.minY, b.maxZ);
        t.draw();
    }

    private static void edges(AxisAlignedBB b, float alpha) {
        Tessellator t = Tessellator.instance;
        t.startDrawing(GL11.GL_LINES);
        t.setColorRGBA_F(RED, GREEN, BLUE, alpha);
        double[] ys = { b.minY, b.maxY };
        for (double y : ys) {
            t.addVertex(b.minX, y, b.minZ);
            t.addVertex(b.maxX, y, b.minZ);
            t.addVertex(b.maxX, y, b.minZ);
            t.addVertex(b.maxX, y, b.maxZ);
            t.addVertex(b.maxX, y, b.maxZ);
            t.addVertex(b.minX, y, b.maxZ);
            t.addVertex(b.minX, y, b.maxZ);
            t.addVertex(b.minX, y, b.minZ);
        }
        t.addVertex(b.minX, b.minY, b.minZ);
        t.addVertex(b.minX, b.maxY, b.minZ);
        t.addVertex(b.maxX, b.minY, b.minZ);
        t.addVertex(b.maxX, b.maxY, b.minZ);
        t.addVertex(b.maxX, b.minY, b.maxZ);
        t.addVertex(b.maxX, b.maxY, b.maxZ);
        t.addVertex(b.minX, b.minY, b.maxZ);
        t.addVertex(b.minX, b.maxY, b.maxZ);
        t.draw();
    }
}
