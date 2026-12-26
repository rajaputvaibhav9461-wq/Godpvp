package com.snakepvp;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractSliderButton;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/** Fake buttons ka layout: drag, size, keys, glow. Save ke baad dabbe chhup jaate hain. */
public class KeyLayoutScreen extends Screen {
    private KeyPad.Pad sel = null;
    private KeyPad.Pad drag = null;
    private boolean preview = false;

    public KeyLayoutScreen() {
        super(Component.literal("Key Layout"));
    }

    @Override
    public boolean isPauseScreen() { return false; }

    private static class GlowSlider extends AbstractSliderButton {
        GlowSlider(int x, int y, int w) {
            super(x, y, w, 20, Component.empty(), KeyPad.glow / 100.0);
            updateMessage();
        }

        @Override
        protected void updateMessage() {
            setMessage(Component.literal("Glow: " + (int) Math.round(this.value * 100)));
        }

        @Override
        protected void applyValue() {
            KeyPad.glow = (int) Math.round(this.value * 100);
        }
    }

    private int startX(int total) {
        return Math.max(2, (this.width - total) / 2);
    }

    @Override
    protected void init() {
        int y1 = this.height - 46;
        int y2 = this.height - 24;

        // ---- row 1: keys + size ----
        int x = startX(272);
        Button k1 = Button.builder(Component.literal("Key 1: " + (sel == null ? "-" : sel.k1)), b -> {
            sel.k1 = KeyPad.nextKey(sel.k1);
            KeyPad.refreshLabel(sel);
            this.rebuildWidgets();
        }).bounds(x, y1, 90, 20).build();
        k1.active = sel != null;
        this.addRenderableWidget(k1);
        x += 94;

        Button k2 = Button.builder(Component.literal("Key 2: " + (sel == null ? "-" : sel.k2)), b -> {
            sel.k2 = KeyPad.nextKey(sel.k2);
            KeyPad.refreshLabel(sel);
            this.rebuildWidgets();
        }).bounds(x, y1, 90, 20).build();
        k2.active = sel != null;
        this.addRenderableWidget(k2);
        x += 94;

        Button plus = Button.builder(Component.literal("Size +"), b -> {
            sel.w = Math.min(150, sel.w + 4);
            sel.h = Math.min(150, sel.h + 4);
        }).bounds(x, y1, 40, 20).build();
        plus.active = sel != null;
        this.addRenderableWidget(plus);
        x += 44;

        Button minus = Button.builder(Component.literal("Size -"), b -> {
            sel.w = Math.max(12, sel.w - 4);
            sel.h = Math.max(12, sel.h - 4);
        }).bounds(x, y1, 40, 20).build();
        minus.active = sel != null;
        this.addRenderableWidget(minus);

        // ---- row 2: add, delete, test, glow, save ----
        x = startX(356);
        this.addRenderableWidget(Button.builder(Component.literal("Add"), b -> {
            sel = KeyPad.addPad("NONE", "NONE", 60, 60, 30, 30);
            this.rebuildWidgets();
        }).bounds(x, y2, 40, 20).build());
        x += 44;

        Button del = Button.builder(Component.literal("Delete"), b -> {
            KeyPad.PADS.remove(sel);
            sel = null;
            this.rebuildWidgets();
        }).bounds(x, y2, 50, 20).build();
        del.active = sel != null;
        this.addRenderableWidget(del);
        x += 54;

        this.addRenderableWidget(Button.builder(
                Component.literal("Test glow: " + (preview ? "ON" : "OFF")), b -> {
                    preview = !preview;
                    this.rebuildWidgets();
                }).bounds(x, y2, 90, 20).build());
        x += 94;

        this.addRenderableWidget(new GlowSlider(x, y2, 110));
        x += 114;

        this.addRenderableWidget(Button.builder(Component.literal("Save"), b -> this.onClose())
                .bounds(x, y2, 50, 20).build());
    }

    @Override
    public void render(GuiGraphics g, int mx, int my, float pt) {
        super.render(g, mx, my, pt);
        g.drawCenteredString(this.font, "Drag karo | Save = dabbe chhup jayenge", this.width / 2, 6, 0xFFFF55);
        for (KeyPad.Pad p : KeyPad.PADS) {
            g.fill(p.x, p.y, p.x + p.w, p.y + p.h, 0x88000000);
            int c = (p == sel) ? 0xFFFFFF55 : 0xFF5555FF;
            g.fill(p.x, p.y, p.x + p.w, p.y + 1, c);
            g.fill(p.x, p.y + p.h - 1, p.x + p.w, p.y + p.h, c);
            g.fill(p.x, p.y, p.x + 1, p.y + p.h, c);
            g.fill(p.x + p.w - 1, p.y, p.x + p.w, p.y + p.h, c);
            g.drawCenteredString(this.font, p.label, p.x + p.w / 2, p.y + p.h / 2 - 4, 0xFFFFFF);
            if (preview) KeyPad.drawGlow(g, p);
        }
    }

    @Override
    public boolean mouseClicked(double x, double y, int button) {
        if (super.mouseClicked(x, y, button)) return true;
        for (int i = KeyPad.PADS.size() - 1; i >= 0; i--) {
            KeyPad.Pad p = KeyPad.PADS.get(i);
            if (x >= p.x && x <= p.x + p.w && y >= p.y && y <= p.y + p.h) {
                sel = p;
                drag = p;
                this.rebuildWidgets();
                return true;
            }
        }
        return false;
    }

    @Override
    public boolean mouseDragged(double x, double y, int button, double dx, double dy) {
        if (drag != null) {
            drag.x = (int) Math.max(0, Math.min(this.width - drag.w, drag.x + dx));
            drag.y = (int) Math.max(0, Math.min(this.height - drag.h, drag.y + dy));
            return true;
        }
        return super.mouseDragged(x, y, button, dx, dy);
    }

    @Override
    public boolean mouseReleased(double x, double y, int button) {
        drag = null;
        return super.mouseReleased(x, y, button);
    }

    @Override
    public void onClose() {
        KeyPad.save();
        super.onClose();
    }
}
