package com.snakepvp;

import net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.player.LocalPlayer;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Properties;

/** Fake buttons: PvP ON ho to jo action ho raha hai uska dabba glow karta hai. */
public class KeyPad {
    static class Pad {
        String label = "NEW";
        int x = 50, y = 50, w = 30, h = 30;
        String k1 = "NONE", k2 = "NONE";
    }

    static final String[] KEYS = {
            "NONE", "W", "A", "S", "D", "SPACE", "SPRINT", "SHIFT", "ATTACK", "USE",
            "SLOT1", "SLOT2", "SLOT3", "SLOT4", "SLOT5", "SLOT6", "SLOT7", "SLOT8", "SLOT9"
    };

    static final List<Pad> PADS = new ArrayList<>();
    static int glow = 35; // 0..100

    private static int lastSel = -1;
    private static long slotMs = 0;

    // ------------------------------------------------------------ DATA
    static Pad addPad(String k1, String k2, int x, int y, int w, int h) {
        Pad p = new Pad();
        p.k1 = k1;
        p.k2 = k2;
        p.x = x;
        p.y = y;
        p.w = w;
        p.h = h;
        refreshLabel(p);
        PADS.add(p);
        return p;
    }

    static String nextKey(String k) {
        for (int i = 0; i < KEYS.length; i++) {
            if (KEYS[i].equals(k)) return KEYS[(i + 1) % KEYS.length];
        }
        return KEYS[0];
    }

    static String shortName(String k) {
        if (k.equals("ATTACK")) return "HIT";
        if (k.startsWith("SLOT")) return k.substring(4);
        return k;
    }

    static void refreshLabel(Pad p) {
        boolean a = !p.k1.equals("NONE");
        boolean b = !p.k2.equals("NONE");
        if (a && b) p.label = shortName(p.k1) + "/" + shortName(p.k2);
        else if (a) p.label = shortName(p.k1);
        else if (b) p.label = shortName(p.k2);
        else p.label = "NEW";
    }

    private static void defaults() {
        glow = 35;
        addPad("W", "NONE", 60, 100, 28, 28);
        addPad("A", "NONE", 28, 132, 28, 28);
        addPad("S", "NONE", 60, 132, 28, 28);
        addPad("D", "NONE", 92, 132, 28, 28);
        addPad("SPACE", "NONE", 60, 164, 28, 28);
        addPad("SPRINT", "NONE", 130, 100, 36, 28);
        addPad("SHIFT", "NONE", 130, 132, 36, 28);
        addPad("ATTACK", "SLOT3", 200, 40, 40, 40);
        addPad("USE", "NONE", 244, 40, 40, 40);
    }

    // ------------------------------------------------------------ KEY STATE
    static void update(Minecraft mc) {
        int sel = mc.player.getInventory().selected;
        if (sel != lastSel) {
            lastSel = sel;
            slotMs = System.currentTimeMillis();
        }
    }

    static boolean down(Minecraft mc, String k) {
        LocalPlayer me = mc.player;
        switch (k) {
            case "W": return mc.options.keyUp.isDown();
            case "A": return mc.options.keyLeft.isDown();
            case "S": return mc.options.keyDown.isDown();
            case "D": return mc.options.keyRight.isDown();
            case "SPACE": return mc.options.keyJump.isDown();
            case "SPRINT": return mc.options.keySprint.isDown();
            case "SHIFT": return mc.options.keyShift.isDown();
            case "ATTACK": return me.swinging || mc.options.keyAttack.isDown();
            case "USE": return me.isUsingItem() || mc.options.keyUse.isDown();
            default:
                if (k.startsWith("SLOT")) {
                    int n = Integer.parseInt(k.substring(4));
                    return me.getInventory().selected == n - 1
                            && System.currentTimeMillis() - slotMs < 300;
                }
                return false;
        }
    }

    // ------------------------------------------------------------ DRAW
    static void register() {
        HudRenderCallback.EVENT.register((g, delta) -> render(g, Minecraft.getInstance()));
    }

    private static void render(GuiGraphics g, Minecraft mc) {
        if (mc.player == null) return;
        update(mc);
        if (!KitManager.running || mc.screen != null || mc.options.hideGui) return;
        for (Pad p : PADS) {
            if (down(mc, p.k1) || down(mc, p.k2)) drawGlow(g, p);
        }
    }

    static void drawGlow(GuiGraphics g, Pad p) {
        int a = Math.max(0, Math.min(220, glow * 220 / 100));
        if (a <= 0) return;
        int halo = a / 3;
        g.fill(p.x - 2, p.y - 2, p.x + p.w + 2, p.y + p.h + 2, (halo << 24) | 0xFFFFFF);
        g.fill(p.x, p.y, p.x + p.w, p.y + p.h, (a << 24) | 0xFFFFFF);
    }

    // ------------------------------------------------------------ SAVE / LOAD
    private static Path file() {
        return FabricLoader.getInstance().getConfigDir().resolve("snakepvp_keypad.properties");
    }

    private static int num(String s, int def) {
        if (s == null) return def;
        try {
            return Integer.parseInt(s.trim());
        } catch (NumberFormatException e) {
            return def;
        }
    }

    static void load() {
        PADS.clear();
        Path f = file();
        if (!Files.exists(f)) {
            defaults();
            return;
        }
        Properties pr = new Properties();
        try (InputStream in = Files.newInputStream(f)) {
            pr.load(in);
        } catch (IOException e) {
            defaults();
            return;
        }
        glow = num(pr.getProperty("glow"), 35);
        int n = num(pr.getProperty("count"), 0);
        for (int i = 0; i < n; i++) {
            String pre = "p" + i + ".";
            Pad p = new Pad();
            p.x = num(pr.getProperty(pre + "x"), 50);
            p.y = num(pr.getProperty(pre + "y"), 50);
            p.w = num(pr.getProperty(pre + "w"), 30);
            p.h = num(pr.getProperty(pre + "h"), 30);
            p.k1 = pr.getProperty(pre + "k1", "NONE");
            p.k2 = pr.getProperty(pre + "k2", "NONE");
            refreshLabel(p);
            PADS.add(p);
        }
    }

    static void save() {
        Properties pr = new Properties();
        pr.setProperty("glow", String.valueOf(glow));
        pr.setProperty("count", String.valueOf(PADS.size()));
        for (int i = 0; i < PADS.size(); i++) {
            Pad p = PADS.get(i);
            String pre = "p" + i + ".";
            pr.setProperty(pre + "x", String.valueOf(p.x));
            pr.setProperty(pre + "y", String.valueOf(p.y));
            pr.setProperty(pre + "w", String.valueOf(p.w));
            pr.setProperty(pre + "h", String.valueOf(p.h));
            pr.setProperty(pre + "k1", p.k1);
            pr.setProperty(pre + "k2", p.k2);
        }
        try (OutputStream out = Files.newOutputStream(file())) {
            pr.store(out, "SnakePvp keypad");
        } catch (IOException ignored) { }
    }
}
