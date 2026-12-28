package com.gravityfruit.client;

import com.gravityfruit.Net;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.fabricmc.fabric.api.client.rendering.v1.world.WorldRenderContext;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.Identifier;
import net.minecraft.world.phys.Vec3;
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
        glow(c, size * 3.2f, 0x9D4EDD);
        facingRing(c, size * 1.9f, size * 0.07f, 0xCCFFFFFF);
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
            cube(i % 4, polar(c, size * 2.4, time * 0.12 + i, Math.sin(time * 0.1 + i * 2) * size), size * 0.35f, time * 0.2f + i, 255);
    }

    // ---------- khối lập phương dùng texture block của Minecraft ----------
    /** 0..8 khớp với Net.BLOCKS; phần sau dành cho thiên thạch. */
    private static final String[] TEXTURES = {"dirt", "stone", "grass_block_side", "cobblestone", "oak_log",
            "sand", "deepslate", "oak_leaves", "oak_planks",
            "blackstone", "cobbled_deepslate", "basalt_side", "shroomlight", "crying_obsidian"};

    private record Cube(Vec3 center, float size, float angle, float tilt, int light) { }
    private final Map<Integer, List<Cube>> cubes = new HashMap<>();

    /** Gom theo texture rồi vẽ một lượt ở flushCubes() để đỡ lag. */
    void cube(int texture, Vec3 center, float size, float angle, int light) {
        cubes.computeIfAbsent(texture, k -> new ArrayList<>()).add(new Cube(center, size, angle, angle * 0.6f, light));
    }
    private void block(int texture, Vec3 center, float size, float angle, float tilt) {
        cubes.computeIfAbsent(texture, k -> new ArrayList<>()).add(new Cube(center, size, angle, tilt, 255));
    }

    // 6 mặt: pháp tuyến, trục ngang, trục dọc
    private static final float[][][] FACES = {
            {{0, 1, 0}, {1, 0, 0}, {0, 0, -1}}, {{0, -1, 0}, {1, 0, 0}, {0, 0, 1}},
            {{0, 0, 1}, {1, 0, 0}, {0, 1, 0}}, {{0, 0, -1}, {-1, 0, 0}, {0, 1, 0}},
            {{1, 0, 0}, {0, 0, -1}, {0, 1, 0}}, {{-1, 0, 0}, {0, 0, 1}, {0, 1, 0}}};
    private static final float[][] CORNERS = {{-1, -1, 0, 1}, {1, -1, 1, 1}, {1, 1, 1, 0}, {-1, 1, 0, 0}};

    void flushCubes() {
        PoseStack.Pose pose = context.matrices().last();
        cubes.forEach((texture, list) -> {
            Identifier id = Identifier.withDefaultNamespace("textures/block/" + TEXTURES[texture] + ".png");
            VertexConsumer vc = context.consumers().getBuffer(RenderTypes.entitySolid(id));
            boolean leaves = texture == 7;
            for (Cube c : list) {
                float cos = (float) Math.cos(c.angle), sin = (float) Math.sin(c.angle);
                float ct = (float) Math.cos(c.tilt), st = (float) Math.sin(c.tilt), h = c.size / 2;
                for (float[][] f : FACES) {
                    float[] n = turn(f[0][0], f[0][1], f[0][2], cos, sin, ct, st);
                    for (float[] k : CORNERS) {
                        float[] p = turn(f[0][0] + f[1][0] * k[0] + f[2][0] * k[1], f[0][1] + f[1][1] * k[0] + f[2][1] * k[1],
                                f[0][2] + f[1][2] * k[0] + f[2][2] * k[1], cos, sin, ct, st);
                        vc.addVertex(pose, (float) (c.center.x - cam.x) + p[0] * h, (float) (c.center.y - cam.y) + p[1] * h,
                                        (float) (c.center.z - cam.z) + p[2] * h)
                          .setColor(leaves ? 90 : 255, leaves ? 170 : 255, leaves ? 60 : 255, 255).setUv(k[2], k[3])
                          .setOverlay(OverlayTexture.NO_OVERLAY).setLight(c.light > 200 ? 0xF000F0 : 0xA000A0)
                          .setNormal(pose, n[0], n[1], n[2]);
                    }
                }
            }
        });
        cubes.clear();
    }
    private static float[] turn(float x, float y, float z, float cos, float sin, float ct, float st) {
        float y2 = y * ct - z * st, z2 = y * st + z * ct;   // nghiêng quanh X rồi xoay quanh Y
        return new float[]{x * cos + z2 * sin, y2, z2 * cos - x * sin};
    }

    /** Thiên thạch = cụm khối đá sần sùi, xen khối phát sáng. riding = bản khe tím. */
    void meteor(Vec3 c, float radius, float spin, boolean riding) {
        int n = radius < 1.5f ? 1 : radius < 5 ? 2 : 4;
        float step = radius / (n + 0.5f), angle = spin * 0.08f;
        float cos = (float) Math.cos(angle), sin = (float) Math.sin(angle);
        for (int x = -n; x <= n; x++) for (int y = -n; y <= n; y++) for (int z = -n; z <= n; z++) {
            int hash = Math.floorMod(x * 73 + y * 179 + z * 283, 97);
            double dist = Math.sqrt(x * x + y * y + z * z), edge = n + 0.2 + (hash % 5) * 0.12;
            if (dist > edge || dist < n - 1.1) continue;                 // chỉ vẽ lớp vỏ
            boolean hot = hash % 5 == 0;
            int texture = hot ? (riding ? 13 : 12) : 9 + hash % 3;
            Vec3 at = c.add((x * cos + z * sin) * step, y * step, (z * cos - x * sin) * step);
            block(texture, at, step * (1.05f + (hash % 4) * 0.08f), angle, 0);
        }
        glow(c, radius * 2.1f, riding ? 0x8A2BE2 : 0xFF6A10);
    }

    /** Một khối của Nhà Tù: bay xoắn ốc từ mặt đất vào đúng ô trên mặt quả cầu. */
    void assembling(Net.Vfx v, float age, float time) {
        int slot = v.entity() / 64, texture = v.entity() % 64, total = 220;
        double y = 1 - 2 * (slot * 97 % total + 0.5) / total, r = Math.sqrt(1 - y * y);
        double a = slot * 97 % total * 2.39996 + time * 0.025;
        float left = v.duration() - age;
        double shake = left < 18 ? (18 - left) * 0.025 : 0;
        Vec3 core = v.to();
        Vec3 home = core.add(Math.cos(a) * r * 6 + Math.sin(time * 3 + slot) * shake, y * 6 + Math.cos(time * 4 + slot) * shake,
                Math.sin(a) * r * 6);
        float k = Math.min(1, age / 30f), ease = k * k * (3 - 2 * k);
        Vec3 at = v.from().lerp(home, ease);
        double swirl = Math.sin(k * Math.PI) * 4;
        at = at.add(Math.cos(slot + k * 6) * swirl, 0, Math.sin(slot + k * 6) * swirl);
        block(texture, at, v.size() * (0.6f + 0.4f * ease), (1 - ease) * age * 0.2f + time * 0.025f, (1 - ease) * age * 0.13f);
        if (slot % 9 == 0) spark(at.add(0, 1, 0), 0.25f, 0xFFFFFFFF);
        if (slot == 0) {                       // hiệu ứng chung của quả cầu
            glow(core, 12, left < 18 ? 0xFF7A20 : 0x7B2CBF);
            facingRing(core, 11, 0.55f, 0xCCFFFFFF);
            facingRing(core, 15.5f, 0.8f, 0x99DCEBFF);
            if (left < 18) for (int i = 0; i < 14; i++) {
                Vec3 dir = new Vec3(Math.sin(i * 2.4), Math.cos(i * 1.7), Math.sin(i * 3.9)).normalize();
                beam(core, core.add(dir.scale(7 + (18 - left) * 0.3)), 0.6f, 0xCCFF7A00);
            }
        }
    }

    // ---------- hiệu ứng ánh sáng ----------
    private Vec3[] facing(Vec3 c) {
        Vec3 to = cam.subtract(c).normalize();
        Vec3 right = to.cross(Math.abs(to.y) > 0.98 ? new Vec3(1, 0, 0) : new Vec3(0, 1, 0)).normalize();
        return new Vec3[]{right, right.cross(to)};
    }
    /** Quầng sáng mềm: đậm ở tâm, mờ dần ra rìa. */
    void glow(Vec3 c, float radius, int rgb) {
        if (radius <= 0) return;
        Vec3[] axis = facing(c);
        VertexConsumer vc = context.consumers().getBuffer(RenderTypes.lightning());
        PoseStack.Pose pose = context.matrices().last();
        for (int i = 0; i < 20; i++) {
            double a = Math.PI * 2 * i / 20, b = a + Math.PI / 10;
            Vec3 p = c.add(axis[0].scale(Math.cos(a) * radius)).add(axis[1].scale(Math.sin(a) * radius));
            Vec3 q = c.add(axis[0].scale(Math.cos(b) * radius)).add(axis[1].scale(Math.sin(b) * radius));
            int in = 0x70000000 | rgb;
            vertex(vc, pose, c, in); vertex(vc, pose, p, rgb); vertex(vc, pose, q, rgb); vertex(vc, pose, c, in);
            vertex(vc, pose, c, in); vertex(vc, pose, q, rgb); vertex(vc, pose, p, rgb); vertex(vc, pose, c, in);
        }
    }
    private void band(Vec3 c, Vec3 u, Vec3 w, float r, float width, int argb) {
        for (int i = 0; i < 48; i++) {
            double a = Math.PI * 2 * i / 48, b = a + Math.PI / 24;
            Vec3 o = u.scale(Math.cos(a)).add(w.scale(Math.sin(a))), o2 = u.scale(Math.cos(b)).add(w.scale(Math.sin(b)));
            quad(c.add(o.scale(r)), c.add(o2.scale(r)), c.add(o2.scale(r + width)), c.add(o.scale(r + width)), argb, true);
        }
    }
    void facingRing(Vec3 c, float r, float width, int argb) {
        Vec3[] axis = facing(c);
        band(c, axis[0], axis[1], r, width, argb);
    }
    /** Cổng vòng tròn vuông góc với hướng normal. */
    void portal(Vec3 c, Vec3 normal, float r, float time) {
        Vec3 n = normal.normalize();
        Vec3 u = n.cross(Math.abs(n.y) > 0.98 ? new Vec3(1, 0, 0) : new Vec3(0, 1, 0)).normalize(), w = n.cross(u);
        band(c, u, w, r, r * 0.09f, 0xCCFFD6F5);
        band(c, u, w, r * 0.75f, r * 0.04f, 0xAAE070FF);
        for (int i = 0; i < 8; i++) {
            double a = time * 0.12 + i * Math.PI / 4;
            spark(c.add(u.scale(Math.cos(a) * r * 1.1)).add(w.scale(Math.sin(a) * r * 1.1)), r * 0.08f, 0xFFFF6AE0);
        }
    }
    /** Tia lấp lánh hình chữ X. */
    void spark(Vec3 c, float size, int argb) {
        Vec3[] axis = facing(c);
        for (int s = -1; s <= 1; s += 2) {
            Vec3 d = axis[0].add(axis[1].scale(s)).scale(size);
            Vec3 side = axis[0].scale(-s).add(axis[1]).scale(size * 0.18);
            quad(c.add(d), c.add(side), c.subtract(d), c.subtract(side), argb, true);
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
            meteor(c, 16, age * 0.5f, true);
            for (int i = 0; i < 4; i++) ring(c.add(0, (i - 1.5) * 6, 0), 17, 0.8f, 0xCCC77DFF, age * 0.1f * (i + 1));
        } else {
            float k = age - 76;
            if (k < 14) sphere(c, 10 + k * 2, 0x66FF9ECF, true);
            for (int i = 0; i < 18; i++) {
                double a = i * 2.4, lat = Math.sin(i * 1.7);
                meteor(onSphere(c, 4 + k * 0.9, lat, a), 4, age + i, false);
            }
        }
    }
}
