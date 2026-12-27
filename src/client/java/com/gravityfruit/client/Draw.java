package com.gravityfruit.client;

import com.gravityfruit.GravityMod;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.fabricmc.fabric.api.client.rendering.v1.world.WorldRenderContext;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.Identifier;
import net.minecraft.world.phys.Vec3;
import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Lưới 3D tự dựng. Tọa độ đỉnh tính tương đối so với camera. */
class Draw {
    private final WorldRenderContext context;
    private final Vec3 cam;
    Draw(WorldRenderContext context, Vec3 cam) { this.context = context; this.cam = cam; }

    // ---------- đa giác màu: glow = cộng sáng, ngược lại = màu đục/trong ----------
    private void quad(Vec3 a, Vec3 b, Vec3 c, Vec3 d, int argb, boolean glow) {
        VertexConsumer vc = context.consumers().getBuffer(glow ? RenderTypes.lightning() : RenderTypes.debugQuads());
        PoseStack.Pose pose = context.matrices().last();
        for (Vec3 p : new Vec3[]{a, b, c, d}) vertex(vc, pose, p, argb);
        if (glow) for (Vec3 p : new Vec3[]{d, c, b, a}) vertex(vc, pose, p, argb);
    }
    private void vertex(VertexConsumer vc, PoseStack.Pose pose, Vec3 p, int argb) {
        vc.addVertex(pose, (float) (p.x - cam.x), (float) (p.y - cam.y), (float) (p.z - cam.z)).setColor(argb);
    }
    private static Vec3 polar(Vec3 c, double r, double a, double y) {
        return c.add(Math.cos(a) * r, y, Math.sin(a) * r);
    }
    private static Vec3 onSphere(Vec3 c, double r, double lat, double lon) {
        return c.add(r * Math.cos(lat) * Math.cos(lon), r * Math.sin(lat), r * Math.cos(lat) * Math.sin(lon));
    }

    void sphere(Vec3 c, float r, int argb, boolean glow) {
        int rows = 10, cols = 16;
        for (int i = 0; i < rows; i++) for (int j = 0; j < cols; j++) {
            double a = -Math.PI / 2 + Math.PI * i / rows, b = a + Math.PI / rows;
            double u = Math.PI * 2 * j / cols, w = u + Math.PI * 2 / cols;
            quad(onSphere(c, r, a, u), onSphere(c, r, a, w), onSphere(c, r, b, w), onSphere(c, r, b, u), argb, glow);
        }
    }
    void ring(Vec3 c, float r, float width, int argb, float rotation) {
        int n = 48;
        for (int i = 0; i < n; i++) {
            if (i % 12 == 0) continue; // khe hở để thấy vòng đang xoay
            double a = rotation + Math.PI * 2 * i / n, b = a + Math.PI * 2 / n;
            quad(polar(c, r, a, 0), polar(c, r, b, 0), polar(c, r + width, b, 0), polar(c, r + width, a, 0), argb, true);
        }
    }
    void beam(Vec3 a, Vec3 b, float width, int argb) {
        Vec3 dir = b.subtract(a).normalize();
        Vec3 s = dir.cross(Math.abs(dir.y) > 0.9 ? new Vec3(1, 0, 0) : new Vec3(0, 1, 0)).normalize().scale(width / 2);
        Vec3 u = dir.cross(s).normalize().scale(width / 2);
        for (Vec3 o : new Vec3[]{s, u, s.add(u).scale(0.7), s.subtract(u).scale(0.7)})
            quad(a.add(o), b.add(o), b.subtract(o), a.subtract(o), argb, true);
    }
    void ringsAlong(Vec3 a, Vec3 b, float radius, int argb, float time) {
        Vec3 dir = b.subtract(a);
        double length = dir.length();
        dir = dir.normalize();
        Vec3 s = dir.cross(Math.abs(dir.y) > 0.9 ? new Vec3(1, 0, 0) : new Vec3(0, 1, 0)).normalize();
        Vec3 u = dir.cross(s);
        for (double at = (time * 0.6) % 4; at < length; at += 4) {
            Vec3 c = a.add(dir.scale(at));
            for (int i = 0; i < 20; i++) {
                double p = Math.PI * 2 * i / 20, q = p + Math.PI / 10;
                Vec3 o = s.scale(Math.cos(p)).add(u.scale(Math.sin(p)));
                Vec3 o2 = s.scale(Math.cos(q)).add(u.scale(Math.sin(q)));
                quad(c.add(o.scale(radius)), c.add(o2.scale(radius)), c.add(o2.scale(radius * 1.15)), c.add(o.scale(radius * 1.15)), argb, true);
            }
        }
    }
    void spiral(Vec3 c, float r, float phase, int argb) {
        Vec3 last = null;
        for (int i = 0; i <= 16; i++) {
            double k = i / 16.0;
            Vec3 p = polar(c, r * (1 - k), phase + k * 5, (0.5 - k) * r * Math.sin(phase * 0.3));
            if (last != null) beam(last, p, r * 0.05f, argb);
            last = p;
        }
    }

    /** Lõi đen, sao 4 cánh trắng, quầng tím và đá xoay quanh. */
    void blackHole(Vec3 c, float size, float time) {
        sphere(c, size, 0xF2050008, false);
        sphere(c, size * 1.25f, 0x557B2CBF, true);
        sphere(c, size * 1.55f, 0x22C77DFF, true);
        // sao 4 cánh luôn quay mặt về camera, vẽ trước mặt lõi
        Vec3 toCam = cam.subtract(c).normalize();
        Vec3 right = toCam.cross(new Vec3(0, 1, 0)).normalize(), up = right.cross(toCam);
        Vec3 front = c.add(toCam.scale(size * 1.05));
        double pulse = size * (1.1 + 0.15 * Math.sin(time * 0.6));
        for (Vec3 arm : new Vec3[]{right, up, right.scale(-1), up.scale(-1)}) {
            Vec3 side = toCam.cross(arm).scale(size * 0.14);
            quad(front, front.add(side), front.add(arm.scale(pulse)), front.subtract(side), 0xFFFFFFFF, true);
        }
        for (int i = 0; i < 3; i++) ring(c.add(0, (i - 1) * size * 0.25, 0), size * (1.6f + i * 0.3f), size * 0.08f, 0xAA9D4EDD, time * (0.15f + i * 0.07f));
        for (int i = 0; i < 4; i++) spiral(c, size * 2.6f, time * 0.25f + i * 1.57f, 0xCC3C096C);
        for (int i = 0; i < 6; i++)
            meteor(polar(c, size * 2.2, time * 0.12 + i, Math.sin(time * 0.1 + i * 2) * size), size * 0.18f, time + i, "purple", false);
    }

    // ---------- thiên thạch từ model OBJ ----------
    private record Vert(float x, float y, float z, float u, float v) { }
    private static final Map<String, List<Vert[]>> MODELS = new HashMap<>();

    private static List<Vert[]> model(String name) {
        return MODELS.computeIfAbsent(name, n -> {
            List<float[]> pos = new ArrayList<>(), uv = new ArrayList<>();
            List<Vert[]> tris = new ArrayList<>();
            try (var in = new BufferedReader(new InputStreamReader(
                    Draw.class.getResourceAsStream("/assets/gravity/models/" + n + ".obj"), StandardCharsets.UTF_8))) {
                for (String line; (line = in.readLine()) != null; ) {
                    String[] p = line.split(" ");
                    if (p[0].equals("v")) pos.add(new float[]{Float.parseFloat(p[1]), Float.parseFloat(p[2]), Float.parseFloat(p[3])});
                    else if (p[0].equals("vt")) uv.add(new float[]{Float.parseFloat(p[1]), Float.parseFloat(p[2])});
                    else if (p[0].equals("f")) {
                        Vert[] tri = new Vert[3];
                        for (int i = 0; i < 3; i++) {
                            String[] ids = p[i + 1].split("/");
                            float[] a = pos.get(Integer.parseInt(ids[0]) - 1), b = uv.get(Integer.parseInt(ids[1]) - 1);
                            tri[i] = new Vert(a[0], a[1], a[2], b[0], 1 - b[1]);
                        }
                        tris.add(tri);
                    }
                }
            } catch (Exception ex) {
                throw new IllegalStateException("Không đọc được model " + n, ex);
            }
            return tris;
        });
    }

    private static final Identifier ROCK = GravityMod.id("textures/entity/meteorite.png");

    void meteor(Vec3 c, float radius, float spin, String glow, boolean detailed) {
        List<Vert[]> tris = model(detailed ? "meteorite_high" : "meteorite_low");
        mesh(context.consumers().getBuffer(RenderTypes.entitySolid(ROCK)), tris, c, radius, spin * 0.1f);
        Identifier g = GravityMod.id("textures/entity/meteorite_glow_" + glow + ".png");
        mesh(context.consumers().getBuffer(RenderTypes.eyes(g)), tris, c, radius * 1.002f, spin * 0.1f);
    }
    private void mesh(VertexConsumer vc, List<Vert[]> tris, Vec3 c, float radius, float angle) {
        PoseStack.Pose pose = context.matrices().last();
        float cos = (float) Math.cos(angle), sin = (float) Math.sin(angle);
        float ox = (float) (c.x - cam.x), oy = (float) (c.y - cam.y), oz = (float) (c.z - cam.z);
        for (Vert[] t : tris) {
            for (int i = 0; i < 4; i++) {          // lớp vẽ dạng QUADS: lặp đỉnh cuối
                Vert v = t[Math.min(i, 2)];
                float x = v.x * cos + v.z * sin, z = v.z * cos - v.x * sin;
                vc.addVertex(pose, ox + x * radius, oy + v.y * radius, oz + z * radius)
                  .setColor(255, 255, 255, 255).setUv(v.u, v.v).setOverlay(OverlayTexture.NO_OVERLAY)
                  .setLight(0xF000F0).setNormal(pose, x, v.y, z);
            }
        }
    }

    /** Vết cháy bám theo bề mặt địa hình, có khe dung nham. */
    void scorch(ClientLevel level, Vec3 c, float radius, float alpha) {
        int r = (int) radius, a = (int) (Math.max(0, Math.min(1, alpha)) * 200);
        for (int dx = -r; dx <= r; dx++) for (int dz = -r; dz <= r; dz++) {
            if (dx * dx + dz * dz > r * r) continue;
            BlockPos p = BlockPos.containing(c.x + dx, c.y + 3, c.z + dz);
            int steps = 0;
            while (steps++ < 7 && level.getBlockState(p).getCollisionShape(level, p).isEmpty()) p = p.below();
            if (steps > 7) continue;
            double x = p.getX(), y = p.getY() + 1.02, z = p.getZ();
            quad(new Vec3(x, y, z), new Vec3(x, y, z + 1), new Vec3(x + 1, y, z + 1), new Vec3(x + 1, y, z), (a << 24) | 0x140A0A, false);
            int hash = Math.floorMod(p.getX() * 31 + p.getZ() * 17, 5);
            if (hash < 3) {
                Vec3 from = new Vec3(x, y + 0.01, z + hash * 0.3 + 0.1), to = new Vec3(x + 1, y + 0.01, z + 0.9 - hash * 0.3);
                beam(from, to, 0.09f, (a << 24) | 0xFF4A00);
            }
        }
    }

    // ---------- bầu trời ----------
    /** Vòm trời tối vẽ quanh camera (không đổi thời gian thật của thế giới). */
    void nightSky(float strength) {
        if (strength <= 0) return;
        sphere(cam, 90, ((int) (190 * strength) << 24) | 0x07051A, false);
        Vec3 m = cam.add(-45, 55, -35);
        sphere(m, 6, 0xFFE8E4F5, false);
        sphere(m, 8, 0x338A7CFF, true);
    }
    /** Mặt trăng đá bị tia siết, rồi vỡ thành nhiều mảnh sau tick 76. */
    void moon(Vec3 c, float age) {
        if (age < 36) return;
        if (age < 76) {
            meteor(c, 16, age * 0.1f, "purple", true);
            for (int i = 0; i < 4; i++) ring(c.add(0, (i - 1.5) * 6, 0), 17, 0.8f, 0xCCC77DFF, age * 0.1f * (i + 1));
        } else {
            float k = age - 76;
            if (k < 14) sphere(c, 10 + k * 2, 0x66FF9ECF, true);
            for (int i = 0; i < 18; i++) {
                double a = i * 2.4, lat = Math.sin(i * 1.7);
                meteor(onSphere(c, 4 + k * 0.9, lat, a), 4, age + i, "lava", false);
            }
        }
    }
}
