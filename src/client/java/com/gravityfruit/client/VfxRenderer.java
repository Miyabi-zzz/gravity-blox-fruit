package com.gravityfruit.client;

import com.gravityfruit.Net;
import net.fabricmc.fabric.api.client.rendering.v1.world.WorldRenderContext;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import java.util.ArrayList;
import java.util.List;

/** Quản lý vòng đời hiệu ứng và vẽ chúng. Mọi chuyển động nội suy theo partial tick. */
public class VfxRenderer {
    private static class Effect { final Net.Vfx v; int age; Effect(Net.Vfx v) { this.v = v; } }
    private static final List<Effect> EFFECTS = new ArrayList<>();
    private static float partial;

    static void add(Net.Vfx v) { EFFECTS.add(new Effect(v)); }

    static void tick(Minecraft mc) {
        if (mc.level == null) { EFFECTS.clear(); return; }
        if (mc.isPaused()) return;
        for (Effect e : EFFECTS) {
            e.age++;
            if (e.v.kind() == Net.SHAKE && mc.player != null && mc.player.position().distanceTo(e.v.from()) < 60) {
                float power = e.v.size() * (1 - e.age / (float) (e.v.duration() + 1));
                mc.player.setXRot(mc.player.getXRot() + (float) (Math.random() - 0.5) * power * 2);
                mc.player.setYRot(mc.player.getYRot() + (float) (Math.random() - 0.5) * power * 2);
            }
        }
        EFFECTS.removeIf(e -> e.age >= e.v.duration());
    }

    /** Lớp phủ màn hình: chớp sáng và trời đêm. */
    static void overlay(GuiGraphics g) {
        for (Effect e : EFFECTS) {
            float left = 1 - e.age / (float) e.v.duration();
            if (e.v.kind() == Net.FLASH) g.fill(0, 0, g.guiWidth(), g.guiHeight(), ((int) (220 * left) << 24) | 0xFFD7A0);
        }
    }

    static void render(WorldRenderContext context) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || EFFECTS.isEmpty()) return;
        partial = mc.getDeltaTracker().getGameTimeDeltaPartialTick(true);
        Draw d = new Draw(context, context.worldState().cameraRenderState.pos);
        for (Effect e : new ArrayList<>(EFFECTS)) draw(d, mc, e);
    }

    private static void draw(Draw d, Minecraft mc, Effect e) {
        Net.Vfx v = e.v;
        float t = Math.min(1, (e.age + partial) / v.duration());
        float time = (mc.level.getGameTime() % 24000) + partial;
        Vec3 pos = v.from().lerp(v.to(), t);
        float size = v.size();
        switch (v.kind()) {
            case Net.HOLE -> d.blackHole(pos, size, time);
            case Net.RING -> {
                float grow = Math.min(1, (e.age + partial) / 6f);
                for (int i = 1; i <= 3; i++)
                    d.ring(pos.add(0, 0.05 * i, 0), size * grow * i / 3f, 0.12f + size * 0.015f,
                            i == 3 ? 0xFFC77DFF : 0xCC5A4BFF, time * 0.05f * i);
            }
            case Net.SPHERE -> {
                float r = size * (t < 0.8f ? Math.min(1, t * 4) : (1 - t) * 5);
                d.sphere(pos, r, 0x557B2CBF, true);
                d.sphere(pos, r * 0.3f, 0xAAC77DFF, true);
                for (int i = 0; i < 6; i++) d.spiral(pos, r, time * 0.3f + i * 1.05f, 0xFF2A0A45);
            }
            case Net.BEAM -> {
                float w = size * (1 - t * 0.6f);
                d.beam(v.from(), v.to(), w * 2, 0x887B2CBF);
                d.beam(v.from(), v.to(), w * 0.7f, 0xFFF2E6FF);
                d.ringsAlong(v.from(), v.to(), w * 4, 0xAAC77DFF, time);
            }
            case Net.METEOR -> {
                d.meteor(pos, size, time, "lava", size > 2.5f);
                Vec3 tail = pos.add(v.from().subtract(v.to()).normalize().scale(size * 4));
                d.beam(pos, tail, size * 0.8f, 0x99FF6A00);
                d.beam(pos, tail, size * 0.35f, 0xCCFFD23C);
            }
            case Net.BOULDER -> {
                boolean cracked = v.entity() == 1;
                d.meteor(v.from(), size, cracked ? 0 : time * 0.15f, cracked ? "lava" : "purple", true);
                d.sphere(v.from(), size * 1.12f, 0x337B2CBF, true);
            }
            case Net.SCORCH -> d.scorch(mc.level, v.from(), size, 1 - Math.max(0, t - 0.6f) * 2.5f);
            case Net.RIDE -> {
                Entity rider = mc.level.getEntity(v.entity());
                if (rider != null) d.meteor(rider.getPosition(partial).add(0, -size * 0.75, 0), size, time * 0.4f, "purple", true);
            }
            case Net.NIGHT -> d.nightSky(Math.min(1, Math.min(t * 8, (1 - t) * 8)));
            case Net.MOON -> d.moon(v.from().add(30, 75, 30), e.age + partial);
            default -> { }
        }
    }
}
