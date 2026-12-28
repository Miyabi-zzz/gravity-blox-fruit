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

    static void add(Net.Vfx v) {
        if (v.entity() <= -2) EFFECTS.removeIf(e -> e.v.kind() == v.kind() && e.v.entity() == v.entity());
        EFFECTS.add(new Effect(v));
    }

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
        d.flushCubes();
    }

    private static void draw(Draw d, Minecraft mc, Effect e) {
        Net.Vfx v = e.v;
        boolean keyed = v.entity() <= -2;
        float t = Math.min(1, (e.age + partial) / (keyed ? 1 : v.duration()));
        float time = (mc.level.getGameTime() % 24000) + partial;
        Vec3 pos = v.from().lerp(v.to(), t);
        float size = v.size();
        switch (v.kind()) {
            case Net.HOLE -> d.blackHole(pos, size, time);
            case Net.RING -> {
                float grow = keyed ? 1 : Math.min(1, (e.age + partial) / 6f);
                for (int i = 1; i <= 3; i++) {
                    float r = size * grow * i / 3f;
                    d.ring(pos.add(0, 0.05 * i, 0), r, 0.15f + size * 0.025f, i == 3 ? 0xFFC77DFF : 0xCC5A4BFF, time * 0.05f * i);
                    d.ring(pos.add(0, 0.05 * i + 0.02, 0), r * 0.92f, 0.04f + size * 0.006f, 0xEEFFFFFF, -time * 0.08f * i);
                }
            }
            case Net.CUBE -> d.assembling(v, e.age + partial, time);
            case Net.BURST -> {
                float a = e.age + partial;
                Vec3 at = v.from().add(v.to().scale(a)).add(0, -0.022 * a * a, 0);
                float s = size * Math.min(1, (v.duration() - a) / 10f);
                d.cube(v.entity(), at, s, a * 0.2f + v.entity(), 255);
            }
            case Net.SHOT -> {
                float k = Math.min(1, t * 1.15f);
                Vec3 at = v.from().lerp(v.to(), k * k);
                Vec3 back = at.subtract(v.to().subtract(v.from()).normalize().scale(2.5));
                d.cube(v.entity(), at, size, time * 0.35f, 255);
                d.beam(back, at, 0.35f, 0x66E040D0);
                d.beam(back, at, 0.08f, 0xDDFFFFFF);
                for (int i = 0; i < 4; i++) {
                    double a = time * 0.7 + i * 1.57;
                    d.spark(back.lerp(at, i / 4.0).add(Math.cos(a) * 0.5, Math.sin(a) * 0.5, Math.sin(a * 1.3) * 0.5), 0.18f, 0xFFFF4FD8);
                }
            }
            case Net.PORTAL -> d.portal(v.from(), v.to(), size, time);
            case Net.SHOCK -> {
                float r = size * (1 - (1 - t) * (1 - t));
                int a = (int) (220 * (1 - t));
                d.facingRing(v.from(), r, size * 0.08f, (a << 24) | 0xFFC8E8);
                d.facingRing(v.from(), r * 0.7f, size * 0.04f, (a << 24) | 0xFFFFFF);
                d.ring(v.from(), r * 1.2f, size * 0.12f, (a << 24) | 0xFFB0D0, 0);
                d.ring(v.from().add(0, -1.5, 0), r * 0.8f, size * 0.06f, (a << 24) | 0x9FD8FF, 1);
                d.glow(v.from(), size * 0.5f * (1 - t), 0xFF9A30);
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
                d.meteor(pos, size, time, false);
                Vec3 dir = v.from().subtract(v.to()).normalize();
                Vec3 tail = pos.add(dir.scale(size * 6));
                d.beam(pos, tail, size * 1.5f, 0x44FF3000);
                d.beam(pos, pos.add(dir.scale(size * 4)), size * 0.9f, 0x88FF7A10);
                d.beam(pos, pos.add(dir.scale(size * 2.5)), size * 0.4f, 0xCCFFD860);
                for (int i = 0; i < 8; i++) {
                    float k = ((time * 0.13f) + i / 8f) % 1;
                    d.spark(pos.lerp(tail, k).add(Math.sin(i * 2.4) * size, Math.cos(i * 3.1) * size, Math.sin(i * 4.7) * size), size * 0.2f * (1 - k), 0xFFFFB030);
                }
            }
            case Net.SCORCH -> d.scorch(mc.level, v.from(), size, 1 - Math.max(0, t - 0.6f) * 2.5f);
            case Net.RIDE -> {
                Entity rider = mc.level.getEntity(v.entity());
                if (rider != null) d.meteor(rider.getPosition(partial).add(0, -size * 1.1, 0), size, time * 0.4f, true);
            }
            case Net.NIGHT -> d.nightSky(Math.min(1, Math.min(t * 8, (1 - t) * 8)));
            case Net.MOON -> d.moon(v.from().add(30, 75, 30), e.age + partial);
            default -> { }
        }
    }
}
