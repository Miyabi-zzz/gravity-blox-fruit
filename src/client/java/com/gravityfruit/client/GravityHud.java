package com.gravityfruit.client;

import com.gravityfruit.Net;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;

public class GravityHud {
    private static final String[] NAMES = {"Z - Singularity", "X - Orbital Chain", "C - Gravitational Prison",
            "V - Asteroid Crash", "F - Shooting Star"};

    static void render(GuiGraphics g, DeltaTracker delta) {
        Net.Sync s = GravityClient.state;
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) return;
        VfxRenderer.overlay(g);
        if (!s.unlocked()) return;
        int w = 140, x = g.guiWidth() - w - 6, y = g.guiHeight() / 2 - 50;

        g.drawString(mc.font, "Gravitational Force " + (int) s.meter() + "%", x, y - 14, 0xFFE0AAFF, true);
        g.fill(x, y - 3, x + w, y + 3, 0xAA000000);
        g.fill(x, y - 3, x + (int) (w * s.meter() / 100f), y + 3, 0xFFC04CD9);
        for (int mark : new int[]{75, 100}) g.fill(x + w * mark / 100 - 1, y - 5, x + w * mark / 100, y + 5, 0xFFFFFFFF);

        for (int i = 0; i < NAMES.length; i++) {
            int key = i + 1, top = y + 9 + i * 16, cd = s.cooldown()[key];
            g.fill(x, top, x + w, top + 14, 0xAA1A0B2E);
            int charge = GravityClient.held[key];
            if (charge > 0) g.fill(x, top + 12, x + Math.min(w, w * charge / 10), top + 14, 0xFFC77DFF);
            g.drawString(mc.font, NAMES[i], x + 4, top + 3, cd > 0 ? 0xFF777777 : 0xFFFFFFFF, true);
            if (cd > 0) g.drawString(mc.font, (cd / 20 + 1) + "s", x + w - 22, top + 3, 0xFFFF7777, true);
        }
        g.drawString(mc.font, "M1: V" + s.m1Style() + " (G)  |  R: Wormhole", x, y + 92, 0xFFBBBBBB, true);
    }
}
