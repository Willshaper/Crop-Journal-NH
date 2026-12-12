package com.cultivate.cropjournal.integration;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

import net.minecraft.block.Block;
import net.minecraft.client.Minecraft;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Blocks;
import net.minecraft.item.ItemStack;
import net.minecraft.world.ChunkPosition;
import net.minecraft.world.World;

import com.gtnh.findit.FindIt;
import com.gtnh.findit.FindItNetwork;
import com.gtnh.findit.service.blockfinder.FindBlockRequest;
import com.gtnh.findit.service.itemfinder.FindItemRequest;

import codechicken.nei.NEIClientConfig;

/**
 * FindIt's side: its find keys over the journal's icons, and the find button that looks for several crops at once.
 * Only loaded when FindIt is installed. FindIt searches on the server, in the blocks around the player. CropsNH tells
 * it that a scanned seed matches every scanned seed of the same crop, so the journal's seed finds them whatever their
 * stats.
 */
public final class FindItBridge {

    /** FindIt's key to find a block, Y unless the player changed it. */
    private static final String FIND_BLOCK_KEY = "gui.findit.find_block";
    /** Ticks between two searches: after one, the server ignores the player's searches for 10 ticks by default. */
    private static final int COOLDOWN_TICKS = 12;
    /** Ticks to wait for an answer before asking again, since a search sent during the cooldown gets none. */
    private static final int ANSWER_TICKS = 40;
    private static final int MAX_TRIES = 2;

    /** The find button's searches still to send, in order. */
    private static final Deque<ItemStack> queue = new ArrayDeque<>();
    /** The find button's searches answered so far, for the slot highlight. */
    private static final List<ItemStack> answered = new ArrayList<>();
    /** Every block the find button's searches found so far, highlighted together. */
    private static final Set<ChunkPosition> found = new LinkedHashSet<>();
    /** The search sent and not answered yet, or null. */
    private static ItemStack asking;
    private static World world;
    private static int ticks;
    private static int sentAt;
    private static int answeredAt;
    private static int tries;

    private FindItBridge() {}

    /**
     * Runs FindIt's search on the item if its find key is down, or on the block if its block key is. Returns whether
     * one of them was.
     */
    public static boolean handleKey(ItemStack stack) {
        // With Extra Utilities, FindIt takes over its ping key instead of adding its own.
        String findItemKey = FindIt.isExtraUtilitiesLoaded() ? "gui.xu_ping" : "gui.findit.find_item";
        if (NEIClientConfig.isKeyHashDown(findItemKey)) {
            cancel();
            FindItNetwork.CHANNEL.sendToServer(new FindItemRequest(stack));
            return true;
        }
        if (NEIClientConfig.isKeyHashDown(FIND_BLOCK_KEY)) {
            Block block = Block.getBlockFromItem(stack.getItem());
            if (block == null || block == Blocks.air) return false;
            cancel();
            FindItNetwork.CHANNEL.sendToServer(new FindBlockRequest(block, stack.getItemDamage()));
            return true;
        }
        return false;
    }

    /** Finds the items one after the other, and highlights everything found together. */
    public static void findAll(List<ItemStack> stacks) {
        cancel();
        queue.addAll(stacks);
        world = Minecraft.getMinecraft().theWorld;
        answeredAt = ticks - COOLDOWN_TICKS;
    }

    /** Sends the next search when it's time, and asks again when an answer doesn't come. Runs every client tick. */
    public static void tick() {
        ticks++;
        if (asking == null && queue.isEmpty()) return;
        if (Minecraft.getMinecraft().theWorld != world) {
            cancel();
        } else if (asking == null) {
            if (ticks - answeredAt >= COOLDOWN_TICKS) send(queue.poll(), 1);
        } else if (ticks - sentAt >= ANSWER_TICKS) {
            if (tries < MAX_TRIES) {
                send(asking, tries + 1);
            } else {
                // No answer at all: skip this one and go on with the rest.
                asking = null;
                answeredAt = ticks;
            }
        }
    }

    /** FindIt got the blocks for a search. While the find button's searches run, adds the blocks found before. */
    public static void onBlocksFound(List<ChunkPosition> positions) {
        if (asking == null) return;
        found.addAll(positions);
        positions.clear();
        positions.addAll(found);
    }

    /**
     * FindIt got the item of a search, right after its blocks. While the find button's searches run, returns a search
     * for every item answered so far, so FindIt highlights the slots of all of them; otherwise null.
     */
    public static FindItemRequest onItemFound() {
        if (asking == null) return null;
        answered.add(asking);
        asking = null;
        answeredAt = ticks;
        return new AnyOf(answered);
    }

    private static void send(ItemStack stack, int attempt) {
        asking = stack;
        tries = attempt;
        sentAt = ticks;
        FindItNetwork.CHANNEL.sendToServer(new FindItemRequest(stack));
    }

    private static void cancel() {
        queue.clear();
        answered.clear();
        found.clear();
        asking = null;
    }

    /** Matches what any of several searches match. */
    private static final class AnyOf extends FindItemRequest {

        private final List<FindItemRequest> searches = new ArrayList<>();

        AnyOf(List<ItemStack> stacks) {
            super(stacks.get(0));
            for (ItemStack stack : stacks) this.searches.add(new FindItemRequest(stack));
        }

        @Override
        public boolean isStackSatisfies(EntityPlayer player, ItemStack stack) {
            for (FindItemRequest search : this.searches) {
                if (search.isStackSatisfies(player, stack)) return true;
            }
            return false;
        }
    }
}
