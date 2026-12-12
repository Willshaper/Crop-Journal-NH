package com.cultivate.cropjournal.client.gui;

import java.util.Objects;
import java.util.function.IntFunction;
import java.util.function.Supplier;

import net.minecraft.client.Minecraft;
import net.minecraft.client.audio.PositionedSoundRecord;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.util.ResourceLocation;

import org.lwjgl.opengl.GL11;

import com.cleanroommc.modularui.api.UpOrDown;
import com.cleanroommc.modularui.api.widget.IFocusedWidget;
import com.cleanroommc.modularui.api.widget.Interactable;
import com.cleanroommc.modularui.drawable.GuiDraw;
import com.cleanroommc.modularui.drawable.Stencil;
import com.cleanroommc.modularui.screen.viewport.ModularGuiContext;
import com.cleanroommc.modularui.theme.WidgetThemeEntry;
import com.cleanroommc.modularui.widget.Widget;
import com.cultivate.cropjournal.client.JournalClient;
import com.cultivate.cropjournal.integration.FindItBridge;
import com.cultivate.cropjournal.integration.NeiIntegration;

/**
 * Draws a {@link Doc}, rebuilt whenever the stamp changes, with its own wheel scrolling, clicks and tooltips. What is
 * under the mouse is found while drawing, so clicks and tooltips act on what the player sees.
 */
final class DocView extends Widget<DocView> implements Interactable, IFocusedWidget {

    private static final int SCROLLBAR_WIDTH = 4;
    private static final int SCROLL_STEP = 22;

    private final IntFunction<Doc> builder;
    private final Supplier<Object> stamp;
    private final boolean scrolls;
    private Doc doc;
    private Object builtStamp;
    private int builtWidth = -1;
    private int scroll;
    private Doc.Element hovered;
    private boolean focused;

    /**
     * @param builder lays out the page for a width
     * @param stamp   changes whenever the page would look different
     */
    DocView(IntFunction<Doc> builder, Supplier<Object> stamp, boolean scrolls) {
        this.builder = builder;
        this.stamp = stamp;
        this.scrolls = scrolls;
        tooltipDynamic(tooltip -> {
            Doc.Element element = this.hovered;
            if (element != null && element.tooltip != null) element.tooltip.accept(tooltip);
            if (element != null && element.stack != null && JournalClient.isNeiLoaded()) {
                NeiIntegration.addKeyHints(tooltip, element.stack);
            }
        });
        tooltipAutoUpdate(true);
        tooltipShowUpTimer(0);
    }

    void scrollToTop() {
        this.scroll = 0;
    }

    int scroll() {
        return this.scroll;
    }

    /** Scrolls to the position, kept within the page once it is laid out. */
    void scrollTo(int scroll) {
        this.scroll = scroll;
    }

    @Override
    public void draw(ModularGuiContext context, WidgetThemeEntry<?> widgetTheme) {
        int width = getArea().width;
        int height = getArea().height;
        int contentWidth = this.scrolls ? width - SCROLLBAR_WIDTH - 3 : width;
        Object current = this.stamp.get();
        if (this.doc == null || this.builtWidth != contentWidth || !Objects.equals(current, this.builtStamp)) {
            this.doc = this.builder.apply(contentWidth)
                .endCard();
            this.builtStamp = current;
            this.builtWidth = contentWidth;
        }
        int contentHeight = this.doc.height();
        int maxScroll = Math.max(0, contentHeight - height);
        this.scroll = Math.max(0, Math.min(this.scroll, maxScroll));

        int mouseX = context.getMouseX();
        int mouseY = context.getMouseY();
        boolean inside = isHovering() && mouseX >= 0 && mouseY >= 0 && mouseX < contentWidth && mouseY < height;
        Doc.Element found = null;

        // With the mouse on an element stuck to the bottom, nothing under it is hovered.
        for (Doc.Element element : this.doc.elements) {
            if (!element.stickBottom) continue;
            int shownY = stuckY(element, height);
            if (inside && mouseX >= element.x
                && mouseX < element.x + element.w
                && mouseY + this.scroll >= shownY
                && mouseY + this.scroll < shownY + element.h) inside = false;
        }

        Stencil.apply(0, 0, width, height, context);
        GL11.glPushMatrix();
        GL11.glTranslatef(0f, -this.scroll, 0f);
        for (Doc.Element element : this.doc.elements) {
            if (element.stickBottom || element.y + element.h < this.scroll || element.y > this.scroll + height)
                continue;
            boolean over = inside && element.contains(mouseX, mouseY + this.scroll);
            if (over && (element.click != null || element.tooltip != null)) found = element;
            if (over && element.hover != null) element.hover.run();
            element.draw(over);
        }
        // Drawn last, over the rest.
        for (Doc.Element element : this.doc.elements) {
            if (!element.stickBottom) continue;
            GL11.glPushMatrix();
            GL11.glTranslatef(0f, stuckY(element, height) - element.y, 0f);
            element.draw(false);
            GL11.glPopMatrix();
        }
        GL11.glPopMatrix();
        Stencil.remove();
        this.hovered = found;

        if (this.scrolls && maxScroll > 0) {
            int barHeight = Math.max(12, height * height / contentHeight);
            int barY = (height - barHeight) * this.scroll / maxScroll;
            GuiDraw.drawRect(width - SCROLLBAR_WIDTH, barY, SCROLLBAR_WIDTH, barHeight, Style.SCROLLBAR);
        }
    }

    /** Where an element that sticks to the bottom shows: its own place, or the bottom of the view above it. */
    private int stuckY(Doc.Element element, int height) {
        return Math.min(element.y, this.scroll + height - element.h);
    }

    @Override
    public Result onMousePressed(int mouseButton) {
        Doc.Element element = this.hovered;
        if (element == null || element.click == null) return Result.IGNORE;
        Minecraft.getMinecraft()
            .getSoundHandler()
            .playSound(PositionedSoundRecord.func_147674_a(new ResourceLocation("gui.button.press"), 1.0F));
        element.click.accept(mouseButton);
        // Focused, the page gets the keyboard, for typing into a number field.
        if (!this.focused) getContext().focus(this);
        return Result.SUCCESS;
    }

    @Override
    public Result onKeyPressed(char character, int keyCode) {
        Doc.KeyHandler keys = this.doc == null ? null : this.doc.keys;
        if (keys != null && keys.key(character, keyCode)) return Result.SUCCESS;
        // NEI's keys (recipes, uses, bookmark, copy name...) act on the item under the mouse, as on NEI's panels, and
        // so do FindIt's.
        Doc.Element element = this.hovered;
        if (element == null || element.stack == null || !JournalClient.isNeiLoaded()) return Result.IGNORE;
        if (element.copyName != null && NeiIntegration.isCopyNameKey()) {
            GuiScreen.setClipboardString(element.copyName);
            return Result.SUCCESS;
        }
        if (NeiIntegration.handleKey(element.stack)) return Result.SUCCESS;
        return JournalClient.isFindItLoaded() && FindItBridge.handleKey(element.stack) ? Result.SUCCESS : Result.IGNORE;
    }

    @Override
    public boolean isFocused() {
        return this.focused;
    }

    @Override
    public void onFocus(ModularGuiContext context) {
        this.focused = true;
    }

    @Override
    public void onRemoveFocus(ModularGuiContext context) {
        this.focused = false;
    }

    @Override
    public boolean onMouseScroll(UpOrDown scrollDirection, int amount) {
        if (!this.scrolls) return false;
        this.scroll += scrollDirection.isUp() ? -SCROLL_STEP : SCROLL_STEP;
        return true;
    }
}
