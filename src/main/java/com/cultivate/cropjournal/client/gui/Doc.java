package com.cultivate.cropjournal.client.gui;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.IntConsumer;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.FontRenderer;
import net.minecraft.item.ItemStack;

import org.lwjgl.opengl.GL11;

import com.cleanroommc.modularui.drawable.GuiDraw;
import com.cleanroommc.modularui.screen.RichTooltip;
import com.cultivate.cropjournal.config.JournalConfig;
import com.cultivate.cropjournal.data.CropInfo;
import com.cultivate.cropjournal.data.Notable;

/**
 * A page of the journal, laid out left to right in lines that wrap at the page width: text, crop and item icons,
 * buttons and chips. {@link DocView} draws it, scrolls it and sends it clicks.
 */
public final class Doc {

    static final int TEXT_HEIGHT = 9;
    static final int ICON = 16;
    /** A crop icon with the tile around it. */
    static final int TILE = ICON + 2;
    static final int BUTTON_HEIGHT = 12;
    static final int SPACING = 3;
    /**
     * How wide a text tooltip may be before it wraps. A fixed, narrow width keeps tooltips on the same side of the
     * mouse; ModularUI would otherwise lay a long one out over the whole screen and move it as the mouse moves.
     */
    static final int TIP_WIDTH = 180;
    private static final int LINE_GAP = 2;
    private static final int BUTTON_PADDING = 4;
    private static final int CARD_PADDING = 4;
    private static final int CARD_GAP = 3;
    private static final int ROW_PADDING = 2;
    private static final int CHIP_HEIGHT = 10;
    private static final int CHIP_PADDING = 2;
    private static final int CHIP_GAP = 2;
    private static final int SEGMENT_HEIGHT = 10;
    /** The room between a group's frame and its tiles ({@link #framedCrop}, {@link #frame}). */
    static final int FRAME_PAD = 2;
    /** Text drawn on a block, white like an item's count whatever the color scheme. */
    private static final int LABEL_ON_BLOCK = 0xFFFFFFFF;
    private static final String ELLIPSIS = "...";

    final int width;
    final List<Element> elements = new ArrayList<>();
    /** Gets the keys while the page has the keyboard, or null. */
    KeyHandler keys;
    private final List<Element> line = new ArrayList<>();
    private final FontRenderer font = Minecraft.getMinecraft().fontRenderer;
    private int x;
    private int y;
    private int indent;
    /** The left edge of what is being laid out: the inside of the open card, or 0. */
    private int base;
    /** Where lines wrap: the inside of the open card, or the page width. */
    private int right;
    /** Where the open card's inside starts, so a heading at its top gets no gap. */
    private int top;
    private Card card;
    /** Cards side by side ({@link #grid}): how many in a row, 1 for none, and the row being filled. */
    private int gridColumns = 1;
    private int gridColumn;
    private int gridTop;
    private int gridBottom;
    private final List<Card> gridRow = new ArrayList<>();

    Doc(int width) {
        this.width = width;
        this.right = width;
    }

    /** The height of everything laid out so far. */
    int height() {
        int lineHeight = 0;
        for (Element element : this.line) lineHeight = Math.max(lineHeight, element.h);
        return this.y + lineHeight;
    }

    int textWidth(String text) {
        return this.font.getStringWidth(text);
    }

    /** Text in the default color, wrapped at spaces where it runs past the page edge. */
    Doc text(String text) {
        return text(text, Style.TEXT);
    }

    Doc text(String text, int color) {
        String[] words = text.split(" ", -1);
        StringBuilder run = new StringBuilder();
        for (int i = 0; i < words.length; i++) {
            String next = run.length() == 0 ? words[i] : run + " " + words[i];
            if (run.length() > 0 && this.x + textWidth(next) > this.right) {
                place(new Text(run.toString(), color));
                newline();
                run.setLength(0);
                run.append(words[i]);
            } else {
                run.setLength(0);
                run.append(next);
            }
        }
        if (run.length() > 0) place(new Text(run.toString(), color));
        return this;
    }

    /** One piece of text that never wraps; returned so it can get a tooltip or a click. */
    Element word(String text, int color) {
        return place(new Text(text, color));
    }

    /** Text at least this wide, so things after it line up. */
    Element label(String text, int color, int minWidth) {
        Text label = new Text(text, color);
        label.w = Math.max(label.w, minWidth);
        return place(label);
    }

    /** Text that acts like a link: underlined on hover. */
    Element link(String text, Runnable onClick) {
        Text link = new Text(text, Style.LINK);
        link.underline = true;
        return place(link).onClick(onClick);
    }

    /** How wide lines are where things are laid out now: inside the open card, or the page. */
    int lineWidth() {
        return this.right - this.base;
    }

    /** Whether something this wide fits on the rest of the line, or the line has nothing yet past its indent. */
    boolean fits(int width) {
        return this.x <= this.indent || this.x + width <= this.right;
    }

    Doc space(int pixels) {
        this.x += pixels;
        return this;
    }

    /** Ends the line; does nothing on an empty line. */
    Doc newline() {
        if (this.line.isEmpty()) {
            this.x = this.indent;
            return this;
        }
        int lineHeight = 0;
        for (Element element : this.line) lineHeight = Math.max(lineHeight, element.h);
        for (Element element : this.line) element.y = this.y + (lineHeight - element.h) / 2;
        this.y += lineHeight + LINE_GAP;
        this.x = this.indent;
        this.line.clear();
        return this;
    }

    /** Ends the line and leaves some empty space. */
    Doc gap(int pixels) {
        newline();
        this.y += pixels;
        return this;
    }

    /** Where following lines start, in pixels from the left edge (of the card, inside one). */
    Doc indent(int pixels) {
        this.indent = this.base + pixels;
        if (this.line.isEmpty()) this.x = this.indent;
        return this;
    }

    /**
     * Starts a card: a filled box behind everything laid out until {@link #endCard()}. A new card ends the open one.
     */
    Doc card() {
        Card box = new Card(true, CARD_PADDING, CARD_GAP);
        if (this.gridColumns == 1) return open(box);
        if (this.card != null) endCard();
        newline();
        if (this.gridColumn == this.gridColumns) endGridRow();
        int cell = (this.width - (this.gridColumns - 1) * CARD_GAP) / this.gridColumns;
        box.x = this.gridColumn * (cell + CARD_GAP);
        box.y = this.gridTop;
        // The last one takes what rounding left over, so the row ends at the page edge.
        box.w = this.gridColumn == this.gridColumns - 1 ? this.width - box.x : cell;
        box.gridded = true;
        this.gridRow.add(box);
        return start(box);
    }

    /**
     * Lays out the cards from here on side by side, up to this many in a row as long as each is at least minWidth
     * wide, until {@link #endGrid()}. The cards of a row get the height of the tallest.
     */
    Doc grid(int columns, int minWidth) {
        endCard();
        int fit = (this.width + CARD_GAP) / (minWidth + CARD_GAP);
        this.gridColumns = Math.max(1, Math.min(columns, fit));
        this.gridColumn = 0;
        this.gridTop = this.y;
        this.gridBottom = this.y;
        this.gridRow.clear();
        return this;
    }

    Doc endGrid() {
        endCard();
        if (this.gridColumns > 1) endGridRow();
        this.gridColumns = 1;
        return this;
    }

    private void endGridRow() {
        if (this.gridRow.isEmpty()) return;
        for (Card box : this.gridRow) box.h = this.gridBottom - box.y;
        this.gridTop = this.gridBottom + CARD_GAP;
        this.gridBottom = this.gridTop;
        this.gridColumn = 0;
        this.gridRow.clear();
        this.y = this.gridTop;
    }

    /** Starts a table row: like a card but flat and tight, filled only when shaded, so rows can alternate. */
    Doc row(boolean shaded) {
        return open(new Card(shaded, ROW_PADDING, 0) {

            @Override
            void draw(boolean hovered) {
                if (this.filled) GuiDraw.drawRect(this.x, this.y, this.w, this.h, Style.CARD_FILL);
            }
        });
    }

    private Doc open(Card box) {
        if (this.card != null) endCard();
        newline();
        box.x = this.indent;
        box.y = this.y;
        box.w = this.right - this.indent;
        return start(box);
    }

    private Doc start(Card box) {
        this.elements.add(box);
        this.card = box;
        this.base = box.x + box.padding;
        this.right = box.x + box.w - box.padding;
        this.y = box.y + box.padding;
        this.top = this.y;
        return indent(0);
    }

    /** Ends the open card, if there is one. */
    Doc endCard() {
        newline();
        if (this.card == null) return this;
        this.card.h = Math.max(this.y - LINE_GAP, this.card.bottom) + this.card.padding - this.card.y;
        if (this.card.gridded) {
            this.gridBottom = Math.max(this.gridBottom, this.card.y + this.card.h);
            this.gridColumn++;
            this.y = this.gridBottom + this.card.gap;
        } else {
            this.y = this.card.y + this.card.h + this.card.gap;
        }
        this.base = 0;
        this.right = this.width;
        this.top = 0;
        this.card = null;
        return indent(0);
    }

    /**
     * Item tiles stacked down the right edge of the open card from the next line on, such as the blocks a stick sits
     * on, a null item leaving its tile empty; and, when beside isn't null, a sign tile left of the first one with its
     * label on it, such as a glowstone block marked "≤8". The lines after it wrap before the tiles. Returns the stacked
     * tiles, then the sign.
     */
    List<Element> sideTiles(ItemStack[] stacks, ItemStack beside, String besideLabel) {
        newline();
        List<Element> tiles = new ArrayList<>();
        int x = this.right - TILE;
        int y = this.y;
        for (ItemStack stack : stacks) {
            tiles.add(tile(stack, x, y));
            y += TILE + LINE_GAP;
        }
        this.right = x - SPACING;
        if (beside != null) {
            Element sign = sign(beside, besideLabel);
            sign.x = x - LINE_GAP - sign.w;
            sign.y = this.y;
            this.elements.add(sign);
            tiles.add(sign);
            this.right -= LINE_GAP + sign.w;
            y = Math.max(y, sign.y + sign.h + LINE_GAP);
        }
        if (this.card != null) this.card.bottom = Math.max(this.card.bottom, y - LINE_GAP);
        return tiles;
    }

    private Element tile(ItemStack shown, int x, int y) {
        // Not "stack": inside the tile that name is the tile's own field.
        Element tile = new Element() {

            @Override
            void draw(boolean hovered) {
                Style.tile(this.x, this.y, TILE, false, false);
                if (shown != null) GuiDraw.drawItem(shown, this.x + 1, this.y + 1, ICON, ICON, 0);
            }
        };
        tile.x = x;
        tile.y = y;
        tile.w = TILE;
        tile.h = TILE;
        tile.stack = shown;
        if (shown != null) tile.tip(t -> t.addFromItem(shown));
        this.elements.add(tile);
        return tile;
    }

    /** A tile with a short label on it, such as glowstone marked "≤8" for light: a sign, not a block to look up. */
    private Element sign(ItemStack shown, String label) {
        Element sign = new Element() {

            @Override
            void draw(boolean hovered) {
                Style.tile(this.x, this.y, TILE, false, false);
                GuiDraw.drawItem(shown, this.x + 1, this.y + 1, ICON, ICON, 0);
                // On top of the block like an item's count: shadowed, and narrowed to fit the tile when long.
                int width = textWidth(label);
                float scale = Math.min(1f, (TILE - 2) / (float) width);
                GL11.glPushAttrib(GL11.GL_ENABLE_BIT);
                GL11.glDisable(GL11.GL_LIGHTING);
                GL11.glDisable(GL11.GL_DEPTH_TEST);
                GL11.glPushMatrix();
                GL11.glTranslatef(this.x + TILE / 2f, this.y + TILE / 2f, 0f);
                GL11.glScalef(scale, scale, 1f);
                Doc.this.font.drawStringWithShadow(label, -width / 2, -(TEXT_HEIGHT - 1) / 2, LABEL_ON_BLOCK);
                GL11.glPopMatrix();
                GL11.glPopAttrib();
            }
        };
        sign.w = TILE;
        sign.h = TILE;
        return sign;
    }

    /** Moves along the line to a column, in pixels from the left edge (of the card, inside one). */
    Doc at(int column) {
        this.x = Math.max(this.x, this.base + column);
        return this;
    }

    /** Text cut to the width with "..." when it is longer, and the whole text as tooltip then. */
    Element fitted(String text, int color, int maxWidth) {
        if (textWidth(text) <= maxWidth) return label(text, color, maxWidth);
        String cut = this.font.trimStringToWidth(text, maxWidth - textWidth(ELLIPSIS)) + ELLIPSIS;
        return label(cut, color, maxWidth).tip(text);
    }

    /** A link cut to the width with "..." when it is longer, and the whole text as tooltip then. */
    Element fittedLink(String text, int maxWidth, Runnable onClick) {
        if (textWidth(text) <= maxWidth) return link(text, onClick);
        String cut = this.font.trimStringToWidth(text, maxWidth - textWidth(ELLIPSIS)) + ELLIPSIS;
        return link(cut, onClick).tip(text);
    }

    /** Small boxed words, wrapped in rows inside the width; the marked ones are outlined in the good color. */
    Element tags(List<String> names, boolean[] marked, int maxWidth) {
        TagList tags = new TagList(names, marked, maxWidth);
        return place(tags);
    }

    /**
     * A bar split into colored parts, one per count, each as long as its share of the total, with the count written
     * on it where it fits.
     */
    Element segments(int[] counts, int[] colors, int total, int barWidth) {
        Element element = new Element() {

            @Override
            void draw(boolean hovered) {
                Style.round(this.x, this.y, this.w, this.h, Style.FIELD_FILL, 1);
                int left = this.x;
                for (int i = 0; i < counts.length; i++) {
                    if (counts[i] <= 0) continue;
                    int length = (int) Math.round(this.w * (double) counts[i] / Math.max(1, total));
                    length = Math.min(length, this.x + this.w - left);
                    if (length <= 0) continue;
                    GuiDraw.drawRect(left, this.y, length, this.h, colors[i]);
                    String count = String.valueOf(counts[i]);
                    int textWidth = textWidth(count);
                    if (textWidth + 2 <= length) {
                        Doc.this.font.drawString(
                            count,
                            left + (length - textWidth) / 2,
                            this.y + 1,
                            Style.textOn(colors[i]),
                            false);
                    }
                    left += length;
                }
            }
        };
        element.w = barWidth;
        element.h = SEGMENT_HEIGHT;
        return place(element);
    }

    /** A card with a heading on its first line; it lasts until the next card or {@link #endCard()}. */
    Doc section(String title) {
        card();
        place(new Text(title, Style.HEADING));
        return newline();
    }

    /** A thin line across the page. */
    Doc divider() {
        newline();
        Element rule = new Element() {

            @Override
            void draw(boolean hovered) {
                GuiDraw.drawRect(this.x, this.y, this.w, 1, Style.BORDER);
            }
        };
        rule.w = this.right - this.indent;
        rule.h = 1;
        place(rule);
        return gap(2);
    }

    Element crop(CropInfo crop) {
        return place(new CropIcon(crop, false));
    }

    /** A crop icon on a tile, outlined when the crop is in the journal. */
    Element crop(CropInfo crop, boolean obtained) {
        return place(new CropIcon(crop, obtained));
    }

    /**
     * A crop icon with room above and below for a group's {@link #frame}, and without the notable dot, for a page where
     * every crop is notable.
     */
    Element framedCrop(CropInfo crop, boolean obtained) {
        CropIcon icon = new CropIcon(crop, obtained);
        icon.inset = FRAME_PAD;
        icon.h = TILE + 2 * FRAME_PAD;
        icon.dot = false;
        return place(icon);
    }

    /**
     * A tray in the card colors behind tiles from {@link #framedCrop} that were placed one after another. Where they
     * wrap onto the next line, the tray stays open on the right at the end of the line and on the left where the group
     * goes on, so it still reads as one group.
     */
    void frame(List<Element> tiles) {
        if (tiles.isEmpty()) return;
        Element frame = new Element() {

            @Override
            void draw(boolean hovered) {
                int first = 0;
                while (first < tiles.size()) {
                    int last = first;
                    while (last + 1 < tiles.size() && tiles.get(last + 1).y == tiles.get(first).y) last++;
                    Element start = tiles.get(first);
                    Element end = tiles.get(last);
                    boolean openLeft = first > 0;
                    boolean openRight = last < tiles.size() - 1;
                    int left = start.x - FRAME_PAD;
                    int right = end.x + end.w + FRAME_PAD;
                    int top = start.y;
                    int bottom = start.y + start.h;
                    // Corners are left out, as in the journal's other boxes.
                    int lineLeft = openLeft ? left : left + 1;
                    int lineRight = openRight ? right : right - 1;
                    GuiDraw.drawRect(left, top + 1, right - left, bottom - top - 2, Style.CARD_FILL);
                    GuiDraw.drawRect(lineLeft, top, lineRight - lineLeft, 1, Style.CARD_BORDER);
                    GuiDraw.drawRect(lineLeft, bottom - 1, lineRight - lineLeft, 1, Style.CARD_BORDER);
                    if (!openLeft) GuiDraw.drawRect(left, top + 1, 1, bottom - top - 2, Style.CARD_BORDER);
                    if (!openRight) GuiDraw.drawRect(right - 1, top + 1, 1, bottom - top - 2, Style.CARD_BORDER);
                    first = last + 1;
                }
            }
        };
        // Drawn whenever the page is, behind the tiles; where it goes is only known once the lines are laid out.
        frame.h = Integer.MAX_VALUE / 2;
        this.elements.add(this.elements.indexOf(tiles.get(0)), frame);
    }

    Element sprite(net.minecraft.util.IIcon icon) {
        Element element = new Element() {

            @Override
            void draw(boolean hovered) {
                Style.drawBlockIcon(icon, this.x, this.y, ICON);
            }
        };
        element.w = ICON;
        element.h = ICON;
        return place(element);
    }

    Element item(ItemStack stack) {
        Element element = new Element() {

            @Override
            void draw(boolean hovered) {
                if (stack != null) GuiDraw.drawItem(stack, this.x, this.y, ICON, ICON, 0);
            }
        };
        element.w = ICON;
        element.h = ICON;
        element.stack = stack;
        return place(element).tip(t -> { if (stack != null) t.addFromItem(stack); });
    }

    Element button(String label, Runnable onClick) {
        return place(new Button(label, false)).onClick(onClick);
    }

    Element accentButton(String label, Runnable onClick) {
        return place(new Button(label, true)).onClick(onClick);
    }

    /** A square button with a small pixel icon on it, such as the find button's magnifying glass. */
    Element iconButton(String[] icon, Runnable onClick) {
        Element button = new Element() {

            @Override
            void draw(boolean hovered) {
                Style.box(
                    this.x,
                    this.y,
                    this.w,
                    this.h,
                    hovered ? Style.lighter(Style.BUTTON_FILL) : Style.BUTTON_FILL,
                    hovered ? Style.ACCENT_BORDER : Style.BUTTON_BORDER);
                Style.pixels(
                    icon,
                    this.x + (this.w - icon[0].length()) / 2,
                    this.y + (this.h - icon.length) / 2,
                    Style.BUTTON_TEXT);
            }
        };
        button.w = BUTTON_HEIGHT;
        button.h = BUTTON_HEIGHT;
        return place(button).onClick(onClick);
    }

    /** A small toggle or choice, filled with the accent color while it is on. */
    Element chip(String label, boolean on, IntConsumer onClick) {
        return place(new Button(label, on)).onClick(onClick);
    }

    /** A bar filled to the fraction, for progress. */
    Element bar(double fraction, int barWidth, int color) {
        Element element = new Element() {

            @Override
            void draw(boolean hovered) {
                GuiDraw.drawRect(this.x, this.y, this.w, this.h, Style.FIELD_FILL);
                GuiDraw.drawRect(
                    this.x,
                    this.y,
                    (int) Math.round(this.w * Math.max(0, Math.min(1, fraction))),
                    this.h,
                    color);
            }
        };
        element.w = barWidth;
        element.h = 5;
        return place(element);
    }

    /** Takes the keyboard while the page has it; the handler returns whether it used the key. */
    Doc onKey(KeyHandler handler) {
        this.keys = handler;
        return this;
    }

    /** A box with a value in it, outlined while it is being typed into. */
    Element field(String text, boolean editing) {
        Element element = new Element() {

            @Override
            void draw(boolean hovered) {
                Style.box(
                    this.x,
                    this.y,
                    this.w,
                    this.h,
                    Style.FIELD_FILL,
                    editing || hovered ? Style.ACCENT_BORDER : Style.BUTTON_BORDER);
                Doc.this.font.drawString(text, this.x + BUTTON_PADDING, this.y + 2, Style.TEXT, false);
            }
        };
        element.w = Math.max(textWidth(text), textWidth("0000")) + 2 * BUTTON_PADDING;
        element.h = BUTTON_HEIGHT;
        return place(element);
    }

    /** A key handler. */
    interface KeyHandler {

        boolean key(char character, int keyCode);
    }

    /** Adds the element at the current position, starting a new line first if it doesn't fit. */
    <E extends Element> E place(E element) {
        if (!this.line.isEmpty() && this.x + element.w > this.right) newline();
        element.x = this.x;
        element.y = this.y;
        this.x += element.w + SPACING;
        this.line.add(element);
        this.elements.add(element);
        return element;
    }

    /** Something on the page. */
    abstract static class Element {

        int x;
        int y;
        int w;
        int h;
        Consumer<RichTooltip> tooltip;
        IntConsumer click;
        /** The item NEI's keys act on while the mouse is over this, or null. */
        ItemStack stack;
        /** What NEI's copy-name key copies instead of the item's name, or null. */
        String copyName;
        /** Runs every frame the mouse is over this, before it is drawn, or null. */
        Runnable hover;
        /** Stays in view at the bottom of the page, over what is there, while its own place is further down. */
        boolean stickBottom;

        abstract void draw(boolean hovered);

        boolean contains(int mouseX, int mouseY) {
            return mouseX >= this.x && mouseX < this.x + this.w && mouseY >= this.y && mouseY < this.y + this.h;
        }

        Element tip(Consumer<RichTooltip> tooltip) {
            Consumer<RichTooltip> before = this.tooltip;
            this.tooltip = before == null ? tooltip : t -> {
                before.accept(t);
                tooltip.accept(t);
            };
            return this;
        }

        /** Text lines as tooltip, each wrapped to {@link #TIP_WIDTH}. */
        Element tip(String... lines) {
            return tip(t -> {
                FontRenderer font = Minecraft.getMinecraft().fontRenderer;
                for (String text : lines) {
                    for (Object line : font.listFormattedStringToWidth(text, TIP_WIDTH)) t.addLine((String) line);
                }
            });
        }

        Element onClick(Runnable onClick) {
            this.click = button -> { if (button == 0) onClick.run(); };
            return this;
        }

        Element onClick(IntConsumer onClick) {
            this.click = onClick;
            return this;
        }

        Element onHover(Runnable onHover) {
            this.hover = onHover;
            return this;
        }
    }

    private final class Text extends Element {

        private final String text;
        private final int color;
        boolean underline;

        Text(String text, int color) {
            this.text = text;
            this.color = color;
            this.w = textWidth(text);
            this.h = TEXT_HEIGHT;
        }

        @Override
        void draw(boolean hovered) {
            Doc.this.font.drawString(
                this.text,
                this.x,
                this.y + 1,
                hovered && this.click != null ? Style.TEXT : this.color,
                false);
            if (this.underline && hovered) GuiDraw.drawRect(this.x, this.y + TEXT_HEIGHT, this.w, 1, Style.TEXT);
        }
    }

    /** The box behind a card's contents; it takes no clicks. */
    private static class Card extends Element {

        final boolean filled;
        final int padding;
        final int gap;
        /** The lowest edge of what sits beside the lines, such as side tiles; the card reaches at least that far. */
        int bottom;
        /** In a row of cards side by side. */
        boolean gridded;

        Card(boolean filled, int padding, int gap) {
            this.filled = filled;
            this.padding = padding;
            this.gap = gap;
        }

        @Override
        void draw(boolean hovered) {
            Style.box(this.x, this.y, this.w, this.h, Style.CARD_FILL, Style.CARD_BORDER, 2);
        }
    }

    /** Words in small boxes, wrapped into rows. */
    private final class TagList extends Element {

        private final List<String> names;
        private final boolean[] marked;
        private final int[] xs;
        private final int[] ys;

        TagList(List<String> names, boolean[] marked, int maxWidth) {
            this.names = names;
            this.marked = marked;
            this.xs = new int[names.size()];
            this.ys = new int[names.size()];
            int x = 0;
            int y = 0;
            int widest = 0;
            for (int i = 0; i < names.size(); i++) {
                int w = textWidth(names.get(i)) + 2 * CHIP_PADDING;
                if (x > 0 && x + w > maxWidth) {
                    x = 0;
                    y += CHIP_HEIGHT + CHIP_GAP;
                }
                this.xs[i] = x;
                this.ys[i] = y;
                x += w + CHIP_GAP;
                widest = Math.max(widest, x - CHIP_GAP);
            }
            this.w = Math.max(widest, maxWidth);
            this.h = names.isEmpty() ? CHIP_HEIGHT : y + CHIP_HEIGHT;
        }

        @Override
        void draw(boolean hovered) {
            for (int i = 0; i < this.names.size(); i++) {
                String name = this.names.get(i);
                boolean mark = this.marked != null && this.marked[i];
                int x = this.x + this.xs[i];
                int y = this.y + this.ys[i];
                Style.box(
                    x,
                    y,
                    textWidth(name) + 2 * CHIP_PADDING,
                    CHIP_HEIGHT,
                    Style.TAG_FILL,
                    mark ? Style.TILE_OWNED_BORDER : Style.TAG_BORDER);
                Doc.this.font.drawString(name, x + CHIP_PADDING, y + 1, mark ? Style.GOOD : Style.DETAIL, false);
            }
        }
    }

    private final class Button extends Element {

        private final String label;
        private final int fill;
        private final int border;
        private final int color;

        Button(String label, boolean accent) {
            this.label = label;
            this.fill = accent ? Style.ACCENT_FILL : Style.BUTTON_FILL;
            this.border = accent ? Style.ACCENT_BORDER : Style.BUTTON_BORDER;
            this.color = accent ? Style.ACCENT_TEXT : Style.BUTTON_TEXT;
            this.w = textWidth(label) + 2 * BUTTON_PADDING;
            this.h = BUTTON_HEIGHT;
        }

        @Override
        void draw(boolean hovered) {
            Style.box(
                this.x,
                this.y,
                this.w,
                this.h,
                hovered ? Style.lighter(this.fill) : this.fill,
                hovered ? Style.ACCENT_BORDER : this.border);
            Doc.this.font.drawString(this.label, this.x + BUTTON_PADDING, this.y + 2, this.color, false);
        }
    }

    private static final class CropIcon extends Element {

        private final CropInfo crop;
        private final boolean owned;
        /** Empty space above and below the tile. */
        int inset;
        boolean dot = true;

        CropIcon(CropInfo crop, boolean owned) {
            this.crop = crop;
            this.owned = owned;
            this.stack = crop.seed();
            // NEI copies a seed's name as its ore name ("listAllSeed"); the crop's own name is what's wanted.
            this.copyName = "\"" + crop.name() + "\"";
            this.w = TILE;
            this.h = TILE;
        }

        @Override
        void draw(boolean hovered) {
            int y = this.y + this.inset;
            Style.tile(this.x, y, TILE, this.owned, hovered && this.click != null);
            Style.drawBlockIcon(this.crop.icon(), this.x + 1, y + 1, ICON);
            if (this.dot && JournalConfig.markNotable && Notable.isNotable(this.crop)) {
                Style.notableDot(this.x + TILE - 1 - Style.NOTABLE_DOT_SIZE, y + 1);
            }
        }
    }
}
