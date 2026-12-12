package com.cultivate.cropjournal.client.gui;

import java.util.Locale;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.TextureMap;
import net.minecraft.util.EnumChatFormatting;
import net.minecraft.util.IIcon;

import org.lwjgl.opengl.GL11;

import com.cleanroommc.modularui.drawable.GuiDraw;
import com.cultivate.cropjournal.config.ColorScheme;

/**
 * The colors of what the journal draws itself, set from the color scheme when the screen opens, and small drawing
 * helpers. The panel, the close button and the search box are drawn by the ModularUI theme of the same scheme
 * ({@code assets/cropjournal/themes/<scheme>.json}).
 */
final class Style {

    private static final int OPAQUE = 0xFF000000;
    private static final int HOVER_STEP = 16;
    private static final String[] NOTABLE_DOT = { " ### ", "#hoo#", "#oos#", "#oss#", " ### " };
    /** How wide and high the notable dot is. */
    static final int NOTABLE_DOT_SIZE = 5;
    /** The find button's magnifying glass, one string per pixel row. */
    static final String[] FIND_ICON = { " ####   ", "#    #  ", "#    #  ", "#    #  ", "#    #  ", " #####  ",
        "     ## ", "      ##" };

    static ColorScheme scheme;
    static int TEXT;
    static int DETAIL;
    static int HINT;
    static int HEADING;
    static int LINK;
    static int GOOD;
    static int NEW;
    static int WARN;
    static int BAD;
    /** Humidity and water, a blue in every scheme. */
    static int WATER;
    static int BORDER;
    static int FIELD_FILL;
    static int HOVER_FILL;
    static int BUTTON_FILL;
    static int BUTTON_BORDER;
    static int BUTTON_TEXT;
    static int ACCENT_FILL;
    static int ACCENT_BORDER;
    static int ACCENT_TEXT;
    static int SCROLLBAR;
    static int CARD_FILL;
    static int CARD_BORDER;
    /** Small boxed words, such as biome tags. */
    static int TAG_FILL;
    static int TAG_BORDER;
    /** Behind a crop icon. */
    static int TILE;
    /** Behind the icon of a crop in the journal, and its outline. */
    static int TILE_OWNED;
    static int TILE_OWNED_BORDER;
    static int PANEL_FILL;
    static int PANEL_BORDER;
    /** Tiles drawn sunken, like inventory slots, with these edge colors. */
    static boolean SLOT_TILES;
    static int SLOT_DARK;
    static int SLOT_LIGHT;

    static {
        use(ColorScheme.MIDNIGHT);
    }

    private Style() {}

    /** Sets every color from the scheme. */
    static void use(ColorScheme colors) {
        scheme = colors;
        SLOT_TILES = false;
        switch (colors) {
            case GREENHOUSE -> {
                WATER = OPAQUE | 0x5FA8D3;
                text(0xDDE6DA, 0x9FB09A, 0x6E7F6A, 0xE8C872, 0x9CD67E);
                marks(0x8BD46F, 0x7FE0D0, 0xF0C674, 0xF08A8A);
                controls(0x33473A, 0x151F18, 0x3C5443, 0x2A3B2E, 0x3B5240, 0xDDE6DA);
                accent(0x4E7F3A, 0x7FB35F, 0xFFFFFF, 0x4F6654);
                surfaces(0x26362A, 0x34493A, 0x2E4033, 0x3B5A3F, 0x8BD46F);
                panel(0x1E2B22, 0x33473A);
            }
            case FIELD_JOURNAL -> {
                WATER = OPAQUE | 0x2F5F9A;
                text(0x3B2A1A, 0x6E5A40, 0x9A8664, 0x7A4A16, 0x2F5F9A);
                marks(0x3E7A1E, 0x1E7A7A, 0x9A5A00, 0xA83232);
                controls(0xC9B48A, 0xF6EDD5, 0xD9C79C, 0xE0CFA6, 0xB59E70, 0x3B2A1A);
                accent(0x6B8E23, 0x4E6B18, 0xFFFFFF, 0xB59E70);
                surfaces(0xF6EDD5, 0xD4C090, 0xE3D3AB, 0xC9E0A0, 0x4E7A1E);
                panel(0xEADBB8, 0x6B4A2E);
            }
            case GTNH -> {
                WATER = OPAQUE | 0x55AAFF;
                text(0xE0E0E0, 0xA8A8A8, 0x7A7A7A, 0xFFFFFF, 0x7FB8FF);
                marks(0x55E055, 0x55FFFF, 0xFFC040, 0xFF5555);
                controls(0x555555, 0x1E1E1E, 0x5A5A5A, 0x4A4A4A, 0x6A6A6A, 0xE0E0E0);
                accent(0x2F6A2F, 0x4CD137, 0xFFFFFF, 0x6A6A6A);
                surfaces(0x2E2E2E, 0x555555, 0x262626, 0x2E4A2A, 0x4CD137);
                panel(0x3A3A3A, 0x141414);
                slots(0x181818, 0x4A4A4A);
            }
            default -> {
                WATER = OPAQUE | 0x5A93F0;
                text(0xE3E8F2, 0x98A2B8, 0x667089, 0x9FD4FF, 0x8FB8F5);
                marks(0x7BD88F, 0x6FE3E3, 0xF0C674, 0xF08A8A);
                controls(0x2E3750, 0x141A26, 0x3A4560, 0x252D40, 0x34405A, 0xE3E8F2);
                accent(0x3C6FD0, 0x5A93F0, 0xFFFFFF, 0x4A5570);
                surfaces(0x232B3D, 0x2E3850, 0x2A3348, 0x2F5A45, 0x5FC27A);
                panel(0x1B2130, 0x2E3750);
            }
        }
    }

    /** The ModularUI theme id of the scheme, as listed in {@code assets/cropjournal/themes.json}. */
    static String themeId(ColorScheme colors) {
        return "cropjournal_" + colors.name()
            .toLowerCase(Locale.ROOT);
    }

    private static void text(int text, int detail, int hint, int heading, int link) {
        TEXT = OPAQUE | text;
        DETAIL = OPAQUE | detail;
        HINT = OPAQUE | hint;
        HEADING = OPAQUE | heading;
        LINK = OPAQUE | link;
    }

    private static void marks(int good, int fresh, int warn, int bad) {
        GOOD = OPAQUE | good;
        NEW = OPAQUE | fresh;
        WARN = OPAQUE | warn;
        BAD = OPAQUE | bad;
    }

    private static void controls(int border, int field, int hover, int button, int buttonBorder, int buttonText) {
        BORDER = OPAQUE | border;
        FIELD_FILL = OPAQUE | field;
        HOVER_FILL = OPAQUE | hover;
        BUTTON_FILL = OPAQUE | button;
        BUTTON_BORDER = OPAQUE | buttonBorder;
        BUTTON_TEXT = OPAQUE | buttonText;
    }

    private static void accent(int fill, int border, int text, int scrollbar) {
        ACCENT_FILL = OPAQUE | fill;
        ACCENT_BORDER = OPAQUE | border;
        ACCENT_TEXT = OPAQUE | text;
        SCROLLBAR = OPAQUE | scrollbar;
    }

    private static void panel(int fill, int border) {
        PANEL_FILL = OPAQUE | fill;
        PANEL_BORDER = OPAQUE | border;
    }

    private static void slots(int dark, int light) {
        SLOT_TILES = true;
        SLOT_DARK = OPAQUE | dark;
        SLOT_LIGHT = OPAQUE | light;
    }

    private static void surfaces(int card, int cardBorder, int tile, int owned, int ownedBorder) {
        CARD_FILL = OPAQUE | card;
        CARD_BORDER = OPAQUE | cardBorder;
        TAG_FILL = OPAQUE | tile;
        TAG_BORDER = OPAQUE | cardBorder;
        TILE = OPAQUE | tile;
        TILE_OWNED = OPAQUE | owned;
        TILE_OWNED_BORDER = OPAQUE | ownedBorder;
    }

    /** Grey text for hints in tooltips. */
    static String hint(String text) {
        return EnumChatFormatting.DARK_GRAY + text;
    }

    /** A filled box with a one pixel border and corners rounded off by a pixel. */
    static void box(int x, int y, int w, int h, int fill, int border) {
        box(x, y, w, h, fill, border, 1);
    }

    /** A filled box with a one pixel border and corners rounded off in steps of the radius. */
    static void box(int x, int y, int w, int h, int fill, int border, int radius) {
        round(x, y, w, h, border, radius);
        round(x + 1, y + 1, w - 2, h - 2, fill, Math.max(0, radius - 1));
    }

    /** A rectangle with its corners cut off in pixel steps, like the pack's quest frames. */
    static void round(int x, int y, int w, int h, int color, int radius) {
        int r = Math.min(radius, Math.min(w, h) / 2);
        for (int i = 0; i < r; i++) {
            int inset = r - i;
            GuiDraw.drawRect(x + inset, y + i, w - 2 * inset, 1, color);
            GuiDraw.drawRect(x + inset, y + h - 1 - i, w - 2 * inset, 1, color);
        }
        GuiDraw.drawRect(x, y + r, w, h - 2 * r, color);
    }

    /** The journal's panel. */
    static void panel(int x, int y, int w, int h) {
        box(x, y, w, h, PANEL_FILL, PANEL_BORDER, 3);
    }

    /** The tile behind a crop icon: outlined when the crop is in the journal, sunken in the slot schemes. */
    static void tile(int x, int y, int size, boolean owned, boolean hovered) {
        int fill = owned ? TILE_OWNED : TILE;
        if (hovered) fill = lighter(fill);
        if (owned) {
            box(x, y, size, size, fill, TILE_OWNED_BORDER);
        } else if (SLOT_TILES) {
            GuiDraw.drawRect(x, y, size, size, SLOT_DARK);
            GuiDraw.drawRect(x + 1, y + 1, size - 1, size - 1, SLOT_LIGHT);
            GuiDraw.drawRect(x + 1, y + 1, size - 2, size - 2, fill);
        } else {
            round(x, y, size, size, fill, 1);
        }
    }

    /** The color a little brighter (darker in the light schemes), for hover. */
    static int lighter(int color) {
        int step = isLight() ? -HOVER_STEP : HOVER_STEP;
        int r = Math.max(0, Math.min(255, ((color >> 16) & 0xFF) + step));
        int g = Math.max(0, Math.min(255, ((color >> 8) & 0xFF) + step));
        int b = Math.max(0, Math.min(255, (color & 0xFF) + step));
        return (color & 0xFF000000) | (r << 16) | (g << 8) | b;
    }

    /** Dark or light text, whichever reads better on the color. */
    static int textOn(int color) {
        int r = (color >> 16) & 0xFF;
        int g = (color >> 8) & 0xFF;
        int b = color & 0xFF;
        return r * 299 + g * 587 + b * 114 > 140_000 ? 0xFF101010 : 0xFFF0F0F0;
    }

    private static boolean isLight() {
        return scheme == ColorScheme.FIELD_JOURNAL;
    }

    /** A small icon drawn pixel by pixel from its top left corner, one string per row, # for a pixel in the color. */
    static void pixels(String[] rows, int x, int y, int color) {
        for (int row = 0; row < rows.length; row++) {
            for (int column = 0; column < rows[row].length(); column++) {
                if (rows[row].charAt(column) == '#') GuiDraw.drawRect(x + column, y + row, 1, 1, color);
            }
        }
    }

    /** The golden dot that marks a notable crop, from its top left corner: # outline, h highlight, o fill, s shade. */
    static void notableDot(int x, int y) {
        for (int row = 0; row < NOTABLE_DOT.length; row++) {
            for (int column = 0; column < NOTABLE_DOT[row].length(); column++) {
                int color = switch (NOTABLE_DOT[row].charAt(column)) {
                    case '#' -> 0xFF5A3D00;
                    case 'h' -> 0xFFFFF2B0;
                    case 'o' -> 0xFFF2C230;
                    case 's' -> 0xFFC08A10;
                    default -> 0;
                };
                if (color != 0) GuiDraw.drawRect(x + column, y + row, 1, 1, color);
            }
        }
    }

    /** Draws a sprite from the block texture sheet, such as a crop's growth stage. */
    static void drawBlockIcon(IIcon icon, int x, int y, int size) {
        if (icon == null) return;
        Minecraft.getMinecraft()
            .getTextureManager()
            .bindTexture(TextureMap.locationBlocksTexture);
        GL11.glEnable(GL11.GL_BLEND);
        GL11.glEnable(GL11.GL_TEXTURE_2D);
        GL11.glEnable(GL11.GL_ALPHA_TEST);
        GL11.glColor4f(1f, 1f, 1f, 1f);
        GuiDraw.drawTexture(x, y, x + size, y + size, icon.getMinU(), icon.getMinV(), icon.getMaxU(), icon.getMaxV());
    }
}
