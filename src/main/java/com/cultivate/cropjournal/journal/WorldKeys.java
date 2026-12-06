package com.cultivate.cropjournal.journal;

import java.util.Locale;

import javax.annotation.Nullable;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.server.integrated.IntegratedServer;

/**
 * Names the file a world's journal is kept in: {@code sp_<save folder>} for a single player world and
 * {@code mp_<address>} for a server.
 */
public final class WorldKeys {

    private static final int MAX_LENGTH = 64;
    private static final String SINGLE_PLAYER_PREFIX = "sp_";
    private static final String MULTIPLAYER_PREFIX = "mp_";
    private static final String UNKNOWN = "unknown";

    private WorldKeys() {}

    /**
     * @return the key of the world the player is in, or null when not in one
     */
    @Nullable
    public static String current(Minecraft mc) {
        IntegratedServer server = mc.getIntegratedServer();
        ServerData serverData = mc.func_147104_D();

        if (mc.theWorld == null) {
            return null;
        }
        if (mc.isSingleplayer() && (server != null)) {
            return SINGLE_PLAYER_PREFIX + toFileName(server.getFolderName());
        }
        if (serverData != null) {
            return MULTIPLAYER_PREFIX + toFileName(serverData.serverIP);
        }
        return UNKNOWN;
    }

    /**
     * Turns a save folder name or server address into a safe file name: lower case letters, digits, dots, dashes and
     * underscores. If anything had to change, a hash of the original is added so two names don't end up the same.
     */
    static String toFileName(@Nullable String raw) {
        String safe;

        if ((raw == null) || raw.isEmpty()) {
            return UNKNOWN;
        }
        safe = raw.toLowerCase(Locale.ROOT)
            .replaceAll("[^a-z0-9._-]", "_");
        if (safe.length() > MAX_LENGTH) {
            safe = safe.substring(0, MAX_LENGTH);
        }
        if (!safe.equals(raw)) {
            safe = safe + "_" + Integer.toHexString(raw.hashCode());
        }
        return safe;
    }
}
