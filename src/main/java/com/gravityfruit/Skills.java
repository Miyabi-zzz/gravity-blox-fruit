package com.gravityfruit;

import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.RandomSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.FallingBlockEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import java.util.ArrayList;
import java.util.List;

/** Toàn bộ logic chiêu thức, chạy phía server. */
public class Skills {
    // Hồi chiêu (tick): M1, Z, X, C, V, F
    private static final int[] COOLDOWN = {12, 160, 200, 280, 400, 200};

    // ---------------- Điều phối phím ----------------
    static void onKey(ServerPlayer p, int key, int action) {
        if (!PlayerData.unlocked(p) || !p.isAlive() || p.isSpectator()) return;
        PlayerData d = PlayerData.get(p);
        if (key == Net.G) { if (action == Net.TAP) d.m1Style = d.m1Style % 3 + 1; return; }
        if (key == Net.R) { wormhole(p, d); return; }
        if (key < 0 || key > Net.F) return;

        if (action == Net.RELEASE) {
            if (key == Net.X) d.channeling = false;
            if (key == Net.F && d.flying) launchRide(p, d);
            return;
        }
        if (Scheduler.time < d.readyAt[key]) return;
        boolean hold = action == Net.HOLD;
        switch (key) {
            case Net.M1 -> m1(p, d, hold);
            case Net.Z -> singularity(p);
            case Net.X -> orbitalChain(p, d, hold);
            case Net.C -> { if (hold) { if (!spend(p, d, 75)) return; prisonHold(p); } else prisonTap(p); }
            case Net.V -> {
                if (hold) { if (!p.onGround() || !spend(p, d, 100)) return; cataclysm(p); }
                else asteroid(p);
            }
            case Net.F -> { if (hold) startRide(p, d); else shootingStar(p, d); }
        }
        d.readyAt[key] = Scheduler.time + COOLDOWN[key];
    }

    private static boolean spend(ServerPlayer p, PlayerData d, int cost) {
        if (d.meter < cost) return false;
        d.meter -= cost;
        return true;
    }

    // ---------------- Tiện ích ----------------
    /** Điểm ngắm: thực thể đầu tiên trên đường nhìn, nếu không thì block. */
    static Vec3 aim(ServerPlayer p, double range) {
        ServerLevel l = p.level();
        Vec3 start = p.getEyePosition(), end = start.add(p.getLookAngle().scale(range));
        HitResult hit = l.clip(new ClipContext(start, end, ClipContext.Block.COLLIDER, ClipContext.Fluid.ANY, p));
        if (hit.getType() != HitResult.Type.MISS) end = hit.getLocation();
        Vec3 best = end;
        double dist = start.distanceToSqr(end);
        for (LivingEntity e : l.getEntitiesOfClass(LivingEntity.class, new AABB(start, end).inflate(1), e -> e != p && e.isAlive())) {
            var at = e.getBoundingBox().inflate(0.6).clip(start, end);
            if (at.isPresent() && start.distanceToSqr(at.get()) < dist) {
                dist = start.distanceToSqr(at.get());
                best = e.position().add(0, e.getBbHeight() / 2, 0);
            }
        }
        return best;
    }

    /** Hạ điểm ngắm xuống mặt đất ngay bên dưới. */
    static Vec3 ground(ServerPlayer p, Vec3 v) {
        HitResult hit = p.level().clip(new ClipContext(v.add(0, 1, 0), v.add(0, -40, 0),
                ClipContext.Block.COLLIDER, ClipContext.Fluid.ANY, p));
        return hit.getType() == HitResult.Type.MISS ? v : hit.getLocation();
    }

    /** MIỄN HÚT / MIỄN SÁT THƯƠNG: chỉ duy nhất người thi triển (so UUID). Người khác có trái Gravity vẫn bị. */
    static List<LivingEntity> targets(ServerPlayer caster, Vec3 c, double radius) {
        return caster.level().getEntitiesOfClass(LivingEntity.class, new AABB(c, c).inflate(radius),
                e -> !e.getUUID().equals(caster.getUUID()) && e.isAlive() && !e.isSpectator()
                        && e.getBoundingBox().getCenter().distanceToSqr(c) <= radius * radius);
    }

    /** magic = xuyên giáp. Gây sát thương thành công thì tích Gravitational Force. */
    static void hit(ServerPlayer p, LivingEntity e, float damage) {
        e.invulnerableTime = 0;
        if (e.hurtServer(p.level(), p.level().damageSources().indirectMagic(p, p), damage)) {
            PlayerData d = PlayerData.get(p);
            d.meter = Math.min(100, d.meter + damage * (e instanceof Player ? 0.9f : 0.45f));
            d.lastHit = Scheduler.time;
        }
    }

    static void push(LivingEntity e, Vec3 velocity) {
        e.setDeltaMovement(velocity);
        e.hurtMarked = true; // đồng bộ vận tốc xuống client (bắt buộc với người chơi)
    }
    static void pull(LivingEntity e, Vec3 to, double strength) {
        Vec3 d = to.subtract(e.position());
        push(e, d.length() < 1 ? d.scale(0.2) : d.normalize().scale(strength));
    }
    static void blast(ServerPlayer p, Vec3 at, double radius, float damage, double knock) {
        for (LivingEntity e : targets(p, at, radius)) {
            hit(p, e, damage);
            Vec3 away = e.position().subtract(at).normalize();
            push(e, new Vec3(away.x * knock, 0.35 + knock * 0.35, away.z * knock));
        }
        ServerLevel l = p.level();
        Fx.particles(l, ParticleTypes.EXPLOSION_EMITTER, at, 1, 0, 0);
        Fx.particles(l, ParticleTypes.LARGE_SMOKE, at, 30, radius / 3, 0.05);
        Fx.sound(l, at, SoundEvents.GENERIC_EXPLODE.value(), 3f, 0.7f);
        Fx.vfx(l, Net.SHAKE, at, 10, (float) Math.min(1.5, radius / 8));
        Fx.vfx(l, Net.SHOCK, at, 12, (float) radius);
        Fx.particles(l, ParticleTypes.END_ROD, at, 25, radius / 5, 0.3);
    }

    private static int keys = 1000;
    /** Khóa âm: client thay hiệu ứng cũ cùng khóa, nhờ vậy vật di chuyển theo chuột không bị nhân đôi. */
    static int newKey() { return -(++keys); }

    /** Chọn texture cho khối bay dựa trên block thật. */
    static int texture(BlockState state) {
        String name = state.getBlock().getDescriptionId();
        for (int i = Net.BLOCKS.length - 1; i >= 0; i--) if (name.endsWith("." + Net.BLOCKS[i])) return i;
        if (name.contains("grass_block")) return 2;
        if (name.contains("leaves")) return 7;
        if (name.contains("log") || name.contains("wood")) return 4;
        if (name.contains("planks")) return 8;
        if (name.contains("sand") || name.contains("gravel")) return 5;
        return name.contains("dirt") ? 0 : 1;
    }

    /** Thiên thạch rơi từ trời, đích đến đuổi theo tâm ngắm của người chơi. */
    static void steeredMeteor(ServerPlayer p, Vec3 start, Vec3 first, int ticks, float size, float damage) {
        ServerLevel l = p.level();
        int key = newKey(), marker = newKey();
        Vec3[] pos = { start };
        Vec3[] target = { first };
        Scheduler.add(age -> {
            if (!p.isAlive()) return false;
            if (age < ticks - 6) {   // 6 tick cuối khóa mục tiêu
                Vec3 move = ground(p, aim(p, 60)).subtract(target[0]);
                if (move.length() > 1.6) move = move.normalize().scale(1.6);
                target[0] = target[0].add(move);
            }
            Vec3 next = pos[0].add(target[0].subtract(pos[0]).scale(1.0 / Math.max(1, ticks - age)));
            Fx.vfx(l, Net.METEOR, pos[0], next, 3, size, key);
            Fx.vfx(l, Net.RING, target[0], target[0], 3, size * 2, marker);
            Fx.particles(l, ParticleTypes.CAMPFIRE_COSY_SMOKE, pos[0], 3, size * 0.5, 0.01);
            Fx.particles(l, ParticleTypes.LAVA, pos[0], 3, size * 0.5, 0);
            pos[0] = next;
            if (age < ticks - 1) return true;
            impact(p, target[0], size, damage, true);
            return false;
        });
    }

    static void impact(ServerPlayer p, Vec3 to, float size, float damage, boolean fire) {
        ServerLevel l = p.level();
        blast(p, to, size * 2.5 + 1.5, damage, 0.8);
        Fx.particles(l, ParticleTypes.LAVA, to, 20, size, 0);
        Fx.particles(l, ParticleTypes.FLAME, to, (int) (30 * size), size * 0.5, 0.2);
        Fx.vfx(l, Net.SCORCH, to, 80, size * 2.2f);
        RandomSource r = l.getRandom();
        for (int i = 0; i < Math.min(24, (int) (size * 5) + 3); i++) {   // mảnh đá văng
            Vec3 v = new Vec3(r.nextDouble() - 0.5, 0.35 + r.nextDouble() * 0.6, r.nextDouble() - 0.5);
            Fx.vfx(l, Net.BURST, to.add(0, 0.5, 0), v, 30, 0.25f + size * 0.12f, r.nextInt(Net.BLOCKS.length));
        }
        if (fire) {
            for (LivingEntity e : targets(p, to, size * 2.5 + 1.5)) e.igniteForSeconds(6);
            placeFire(l, to, (int) size + 2);
        }
    }

    /** Thiên thạch bay từ from tới to, chạm đích thì nổ. */
    static void meteor(ServerPlayer p, Vec3 from, Vec3 to, int ticks, float size, float damage, boolean fire) {
        ServerLevel l = p.level();
        Fx.vfx(l, Net.METEOR, from, to, ticks, size, -1);
        Scheduler.add(age -> {
            Vec3 pos = from.lerp(to, Math.min(1, age / (double) ticks));
            Fx.particles(l, ParticleTypes.FLAME, pos, 6, size * 0.4, 0.02);
            Fx.particles(l, ParticleTypes.CAMPFIRE_COSY_SMOKE, pos, 1, size * 0.3, 0.01);
            if (age < ticks) return true;
            impact(p, to, size, damage, fire);
            return false;
        });
    }

    private static void placeFire(ServerLevel l, Vec3 at, int radius) {
        RandomSource r = l.getRandom();
        for (int i = 0; i < 5; i++) {
            BlockPos pos = BlockPos.containing(at).offset(r.nextInt(radius * 2 + 1) - radius, 2, r.nextInt(radius * 2 + 1) - radius);
            for (int y = 0; y < 5; y++, pos = pos.below()) {
                if (l.getBlockState(pos).isAir() && l.getBlockState(pos.below()).isSolidRender()) {
                    l.setBlockAndUpdate(pos, Blocks.FIRE.defaultBlockState());
                    break;
                }
            }
        }
    }

    // ---------------- M1: 3 cấp ----------------
    private static void m1(ServerPlayer p, PlayerData d, boolean hold) {
        ServerLevel l = p.level();
        Vec3 t = aim(p, 42);
        if (d.m1Style == 1) {                       // V1 Gravity Crush
            Vec3 g = ground(p, t);
            Fx.vfx(l, Net.SPHERE, g.add(0, 1, 0), 6, 1.5f);
            Fx.vfx(l, Net.RING, g, 14, 4);
            Fx.particles(l, ParticleTypes.LARGE_SMOKE, g, 20, 1.5, 0.02);
            Fx.sound(l, g, SoundEvents.WARDEN_SONIC_BOOM, 1.5f, 1.6f);
            for (LivingEntity e : targets(p, g, 4)) {
                hit(p, e, 7);
                e.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, 30, 2));
            }
        } else if (d.m1Style == 2) {                // V2 Sweep & Pull
            Vec3 g = ground(p, t);
            Fx.vfx(l, Net.RING, g, 12, 6);
            for (LivingEntity e : targets(p, g, 5)) hit(p, e, 4);
            Scheduler.later(6, () -> {
                Vec3 from = p.position().add(0, 1.2, 0);
                Fx.vfx(l, Net.BEAM, from, t, 10, 0.45f, -1);
                Fx.sound(l, t, SoundEvents.WARDEN_SONIC_BOOM, 2f, 1.2f);
                Fx.particles(l, ParticleTypes.CAMPFIRE_COSY_SMOKE, g, 15, 1, 0.08);
                for (LivingEntity e : targets(p, t, 6)) { hit(p, e, 6); pull(e, p.position(), 1.4); }
            });
        } else {                                    // V3 Meteor Summon
            int count = hold ? 3 : 1;
            Fx.vfx(l, Net.BEAM, p.position().add(0, 1.2, 0), t.add(0, 16, 0), 14, 0.2f, -1);
            for (int i = 0; i < count; i++) {
                Vec3 g = ground(p, t.add((i - count / 2) * 3, 0, (i % 2) * 2));
                Fx.vfx(l, Net.RING, g, 30 + i * 6, 2.5f);
                Scheduler.later(i * 6, () -> meteor(p, g.add(-8, 24, -4), g, 18, 0.9f, 8, false));
            }
        }
    }

    // ---------------- Z: Singularity ----------------
    private static void singularity(ServerPlayer p) {
        ServerLevel l = p.level();
        Vec3 c = aim(p, 18).add(0, 1, 0);
        Fx.vfx(l, Net.SPHERE, c, 22, 6);
        Fx.sound(l, c, SoundEvents.BEACON_ACTIVATE, 2f, 0.6f);
        Scheduler.add(age -> {
            for (LivingEntity e : targets(p, c, 7)) pull(e, c.subtract(0, 1, 0), 0.55);
            Fx.particles(l, ParticleTypes.REVERSE_PORTAL, c, 25, 1.5, 0.2);
            if (age % 5 == 0) for (LivingEntity e : targets(p, c, 6)) hit(p, e, 2);
            if (age < 20) return true;
            for (int i = 0; i < 14; i++) {
                double a = i * Math.PI * 2 / 14;
                Fx.vfx(l, Net.BEAM, c, c.add(Math.cos(a) * 9, Math.sin(i * 2.1) * 4, Math.sin(a) * 9), 8, 0.2f, -1);
            }
            blast(p, c, 7, 12, 1.4);
            Vec3 g = ground(p, c);
            Fx.vfx(l, Net.SCORCH, g, 70, 4);
            Fx.vfx(l, Net.RING, g, 16, 7);
            return false;
        });
    }

    // ---------------- X: Orbital Chain ----------------
    private static void orbitalChain(ServerPlayer p, PlayerData d, boolean hold) {
        ServerLevel l = p.level();
        int holeKey = newKey(), ringKey = newKey();
        d.channeling = true;
        Scheduler.add(age -> {
            // Bấm nhanh: xả 1.5 giây. Giữ: tối đa 10 giây, thả phím là tắt ngay.
            if (!p.isAlive() || age >= (hold ? 200 : 30) || (hold && !d.channeling)) return false;
            Vec3 look = p.getLookAngle();
            Vec3 flat = new Vec3(look.x, 0, look.z).normalize();
            Vec3 hole = p.getEyePosition().subtract(flat.scale(3)).add(0, 1.2, 0);   // sau lưng
            Fx.vfx(l, Net.HOLE, hole, hole, 3, 1.1f, holeKey);
            Fx.vfx(l, Net.PORTAL, hole, look, 3, 2.6f, ringKey);
            if (age % (age < 90 ? 2 : 4) == 0) {
                RandomSource r = l.getRandom();
                BlockPos below = l.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,
                        BlockPos.containing(p.position().add(r.nextInt(9) - 4, 0, r.nextInt(9) - 4))).below();
                int tex = texture(l.getBlockState(below));
                Vec3 side = new Vec3(-flat.z, 0, flat.x);
                Vec3 from = hole.add(side.scale(r.nextDouble() * 5 - 2.5)).add(0, r.nextDouble() * 2.5 - 0.8, 0);
                Vec3 to = aim(p, 35);
                Fx.vfx(l, Net.SHOT, from, to, 8, 0.75f, tex);
                Fx.sound(l, from, SoundEvents.STONE_BREAK, 1.2f, 0.7f);
                Scheduler.later(7, () -> {
                    Fx.particles(l, ParticleTypes.END_ROD, to, 8, 0.3, 0.15);
                    Fx.particles(l, ParticleTypes.LARGE_SMOKE, to, 3, 0.4, 0.02);
                    for (LivingEntity e : targets(p, to, 2.8)) {
                        hit(p, e, 1.6f);
                        e.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, 10, 6));
                    }
                });
            }
            return true;
        });
    }

    // ---------------- C tap: cầu hố đen điều hướng ----------------
    private static void prisonTap(ServerPlayer p) {
        ServerLevel l = p.level();
        Vec3[] pos = { p.getEyePosition().add(p.getLookAngle().scale(3)) };
        Vec3[] dir = { p.getLookAngle() };
        int key = newKey();
        Fx.sound(l, pos[0], SoundEvents.WARDEN_SONIC_CHARGE, 2f, 1f);
        Scheduler.add(age -> {
            // Đuổi theo điểm trên tâm ngắm, cách mắt bằng khoảng cách hiện tại + 6
            double reach = p.getEyePosition().distanceTo(pos[0]) + 6;
            Vec3 want = p.getEyePosition().add(p.getLookAngle().scale(reach)).subtract(pos[0]).normalize();
            dir[0] = dir[0].scale(0.5).add(want.scale(0.5)).normalize();
            Vec3 next = pos[0].add(dir[0].scale(0.85));
            boolean wall = l.clip(new ClipContext(pos[0], next, ClipContext.Block.COLLIDER,
                    ClipContext.Fluid.NONE, p)).getType() != HitResult.Type.MISS;
            Fx.vfx(l, Net.HOLE, pos[0], next, 3, 2f, key);
            if (!wall) pos[0] = next;
            for (LivingEntity e : targets(p, pos[0], 5)) {
                pull(e, pos[0], 1.1);
                if (age % 5 == 0) hit(p, e, 2);
            }
            if (!wall && age < 60 && p.isAlive()) return true;
            blast(p, pos[0], 9, 16, 1.6);
            Fx.vfx(l, Net.SPHERE, pos[0], 14, 9);
            Fx.vfx(l, Net.RING, ground(p, pos[0]), 18, 11);
            return false;
        });
    }

    // ---------------- C giữ: Nhà Tù Trọng Lực ----------------
    private static final int SPHERE_BLOCKS = 220;

    private static void prisonHold(ServerPlayer p) {
        ServerLevel l = p.level();
        Vec3 base = p.position();
        Vec3 core = base.add(0, 22, 0);
        int[] count = {0};
        int ringKey = newKey();
        Fx.vfx(l, Net.HOLE, base.add(0, 2, 0), core, 24, 1.2f, -1);                 // pha 1
        Fx.sound(l, base, SoundEvents.END_PORTAL_SPAWN, 2f, 0.6f);
        Scheduler.add(age -> {
            if (!p.isAlive()) return false;
            if (age < 24) return true;
            if (age % 2 == 0) Fx.vfx(l, Net.PORTAL, core, new Vec3(base.x - core.x, -8, base.z - core.z).normalize(), 3, 9f, ringKey);
            if (age < 100) {                                                        // pha 2: hút và ghép
                if (age == 24) Fx.vfx(l, Net.HOLE, core, 24, 3.5f);
                for (LivingEntity e : targets(p, base.add(0, 11, 0), 26)) {
                    pull(e, core.subtract(0, 7, 0), 0.9);
                    e.fallDistance = 0;
                    if (age % 10 == 0) hit(p, e, 1.5f);
                }
                RandomSource r = l.getRandom();
                for (int tries = 0, got = 0; age < 70 && tries < 20 && got < 5 && count[0] < SPHERE_BLOCKS; tries++) {
                    BlockPos column = BlockPos.containing(base.add(r.nextInt(45) - 22, 0, r.nextInt(45) - 22));
                    BlockPos pos = l.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, column).below();
                    BlockState state = l.getBlockState(pos);
                    if (state.isAir() || !state.getFluidState().isEmpty() || state.hasBlockEntity()
                            || state.getDestroySpeed(l, pos) < 0 || state.is(Blocks.OBSIDIAN)
                            || state.is(Blocks.CRYING_OBSIDIAN) || Math.abs(pos.getY() - base.y) > 20) continue;
                    // Khối tồn tại tới lúc nổ (tick 100); client tự bay vào đúng ô trên quả cầu
                    Fx.vfx(l, Net.CUBE, Vec3.atCenterOf(pos), core, 100 - age, 1.6f, count[0] * 64 + texture(state));
                    if (GravityMod.realBlocks) l.setBlockAndUpdate(pos, Blocks.AIR.defaultBlockState());
                    count[0]++;
                    got++;
                }
                if (age == 82) Fx.sound(l, core, SoundEvents.LIGHTNING_BOLT_THUNDER, 3f, 0.5f);
                return true;
            }
            blast(p, core, 14, 34, 2.0);                                            // pha 3: nổ
            Fx.particles(l, ParticleTypes.LAVA, core, 80, 5, 0);
            Fx.particles(l, ParticleTypes.FLAME, core, 300, 5, 0.6);
            Fx.vfx(l, Net.FLASH, core, 8, 1);
            Fx.vfx(l, Net.SHAKE, core, 30, 2);
            Fx.vfx(l, Net.SHOCK, core, 30, 26);
            RandomSource r = l.getRandom();
            for (int i = 0; i < 110; i++) {
                Vec3 v = new Vec3(r.nextGaussian(), r.nextGaussian() * 0.7 + 0.5, r.nextGaussian()).normalize()
                        .scale(0.6 + r.nextDouble());
                Fx.vfx(l, Net.BURST, core, v, 60, 0.9f, r.nextInt(Net.BLOCKS.length));
            }
            for (int i = 0; i < 42; i++) {
                double a = r.nextDouble() * Math.PI * 2, dist = 6 + r.nextDouble() * 24;
                Vec3 to = ground(p, core.add(Math.cos(a) * dist, 0, Math.sin(a) * dist));
                meteor(p, core, to, 18 + r.nextInt(30), 0.6f + r.nextFloat() * 0.8f, 7, true);
            }
            return false;
        });
    }

    // ---------------- V tap: thiên thạch đơn ----------------
    private static void asteroid(ServerPlayer p) {
        ServerLevel l = p.level();
        Vec3 g = ground(p, aim(p, 40));
        Fx.vfx(l, Net.HOLE, g.add(0, 0.5, 0), 20, 1.5f);
        Fx.vfx(l, Net.RING, g, 40, 7);
        Fx.vfx(l, Net.BEAM, g, g.add(0, 40, 0), 20, 0.8f, -1);
        Scheduler.later(12, () -> steeredMeteor(p, g.add(-12, 55, -6), g, 50, 4f, 26));
    }

    // ---------------- V giữ: Celestial Cataclysm ----------------
    private static void cataclysm(ServerPlayer p) {
        ServerLevel l = p.level();
        Vec3 c = p.position();
        Fx.vfx(l, Net.NIGHT, c, 240, 1);
        Fx.vfx(l, Net.RING, c, 180, 23);
        for (int i = 0; i < 7; i++) {
            double a = i * Math.PI * 2 / 7;
            Vec3 foot = c.add(Math.cos(a) * 21, 0, Math.sin(a) * 21);
            Fx.vfx(l, Net.BEAM, foot, foot.add(0, 60, 0), 104, 0.5f, -1);
        }
        Fx.vfx(l, Net.MOON, c, 120, 1);
        ServerPlayNetworking.send(p, new Net.Vfx(Net.CUTSCENE, c, c, 104, 1, p.getId()));
        Scheduler.add(age -> {
            if (!p.isAlive()) return false;
            if (age < 104) {
                if (age % 10 == 0) for (LivingEntity e : targets(p, c, 24))
                    e.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, 20, 3));
                if (age == 36) {
                    Vec3 hands = c.add(0, 3, 0);
                    Fx.vfx(l, Net.HOLE, hands, 30, 0.8f);
                    Fx.vfx(l, Net.BEAM, hands, c.add(0, 70, 0), 40, 1f, -1);
                    Fx.sound(l, c, SoundEvents.WARDEN_SONIC_CHARGE, 3f, 0.6f);
                }
                if (age == 76) Fx.sound(l, c, SoundEvents.LIGHTNING_BOLT_THUNDER, 4f, 0.6f);
                return true;
            }
            RandomSource r = l.getRandom();
            if (age < 150 && age % 3 == 0) {                                  // mưa thiên thạch
                double a = r.nextDouble() * Math.PI * 2, dist = r.nextDouble() * 22;
                Vec3 g = ground(p, c.add(Math.cos(a) * dist, 8, Math.sin(a) * dist));
                meteor(p, g.add(-15, 50, -8), g, 16, 1f + r.nextFloat() * 1.5f, 9, true);
            }
            if (age == 112) steeredMeteor(p, c.add(-25, 80, -12), ground(p, aim(p, 60)), 52, 8f, 40);
            if (age < 164) return true;
            Fx.vfx(l, Net.FLASH, c, 12, 1);
            Fx.vfx(l, Net.SHAKE, c, 40, 2.5f);
            Fx.vfx(l, Net.SCORCH, c, 60, 23);
            Fx.vfx(l, Net.RING, c, 25, 30);
            Fx.particles(l, ParticleTypes.LARGE_SMOKE, c, 250, 10, 0.1);
            for (LivingEntity e : targets(p, c, 24)) { hit(p, e, 20); e.igniteForSeconds(8); }
            return false;
        });
    }

    // ---------------- F: Shooting Star ----------------
    private static void shootingStar(ServerPlayer p, PlayerData d) {
        ServerLevel l = p.level();
        Vec3 t = aim(p, 38);
        Vec3 side = new Vec3(-p.getLookAngle().z, 0, p.getLookAngle().x).normalize();
        d.shootingStarUntil = Scheduler.time + 60;
        Fx.vfx(l, Net.RING, p.position(), 14, 4);
        for (int i = -1; i <= 1; i++) {
            Vec3 from = p.position().add(side.scale(i * 4)).add(0, 9, 0);
            Vec3 to = ground(p, t.add(side.scale(i * 4)));
            Scheduler.later((i + 1) * 3, () -> meteor(p, from, to, 14, 1.2f, 9, false));
        }
    }
    private static void startRide(ServerPlayer p, PlayerData d) {
        d.flying = true;
        d.shootingStarUntil = Scheduler.time + 100;
        push(p, new Vec3(0, 0.8, 0));
        Fx.sound(p.level(), p.position(), SoundEvents.BEACON_ACTIVATE, 2f, 1.4f);
    }
    private static void launchRide(ServerPlayer p, PlayerData d) {
        d.flying = false;
        d.shootingStarUntil = Scheduler.time + 60;
        d.readyAt[Net.F] = Scheduler.time + COOLDOWN[Net.F];
        Vec3 from = p.position().subtract(0, 1, 0);
        Vec3 to = aim(p, 80);
        push(p, p.getLookAngle().scale(-0.8).add(0, 0.5, 0));
        meteor(p, from, to, Math.max(5, (int) (from.distanceTo(to) / 2)), 2.5f, 18, false);
    }

    // ---------------- Nội tại ----------------
    private static void wormhole(ServerPlayer p, PlayerData d) {
        if (Scheduler.time < d.riftReady) return;
        d.riftReady = Scheduler.time + 80;
        ServerLevel l = p.level();
        Vec3 from = p.position().add(0, 1, 0);
        Vec3 eye = p.getEyePosition();
        HitResult hit = l.clip(new ClipContext(eye, eye.add(p.getLookAngle().scale(9)),
                ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, p));
        Vec3 dest = hit.getLocation().subtract(p.getLookAngle().scale(1)).subtract(0, p.getEyeHeight(), 0);
        for (int i = 0; i < 3 && !l.noCollision(p, p.getBoundingBox().move(dest.subtract(p.position()))); i++)
            dest = dest.add(0, 1, 0);
        if (l.noCollision(p, p.getBoundingBox().move(dest.subtract(p.position()))))
            p.teleportTo(dest.x, dest.y, dest.z);
        p.fallDistance = 0;
        Fx.vfx(l, Net.HOLE, from, 36, 1.2f);
        Fx.sound(l, from, SoundEvents.ENDERMAN_TELEPORT, 1.5f, 0.6f);
        Scheduler.add(age -> {
            for (LivingEntity e : targets(p, from, 4)) {
                pull(e, from.subtract(0, 1, 0), 0.25);
                if (age % 9 == 0) hit(p, e, 2);
            }
            Fx.particles(l, ParticleTypes.WITCH, from, 4, 1, 0);
            return age < 36;
        });
    }

    /** Sau khi dùng F, mất liên tiếp từ 20% máu thì tự bùng xung trọng lực. */
    static void defensiveRift(ServerPlayer p, float taken) {
        if (!PlayerData.unlocked(p) || !p.isAlive()) return;
        PlayerData d = PlayerData.get(p);
        if (Scheduler.time > d.shootingStarUntil) return;
        if (Scheduler.time - d.lostWindowStart > 60) { d.lostWindowStart = Scheduler.time; d.lostHp = 0; }
        d.lostHp += taken;
        if (d.lostHp < p.getMaxHealth() * 0.2f) return;
        d.lostHp = 0;
        d.shootingStarUntil = 0;
        d.flying = false;
        d.readyAt[Net.F] = Scheduler.time + COOLDOWN[Net.F];
        // Chạy ở tick sau để không gọi sát thương lồng trong sự kiện sát thương
        Scheduler.later(1, () -> {
            Vec3 c = p.position().add(0, 1, 0);
            Fx.vfx(p.level(), Net.SPHERE, c, 10, 7);
            Fx.sound(p.level(), c, SoundEvents.WARDEN_SONIC_BOOM, 2f, 0.9f);
            for (LivingEntity e : targets(p, c, 7)) {
                hit(p, e, 4);
                Vec3 away = e.position().subtract(c).normalize();
                push(e, new Vec3(away.x * 2, 0.6, away.z * 2));
            }
            push(p, p.getLookAngle().scale(-1.2).add(0, 0.4, 0));
        });
    }

    // ---------------- Mỗi tick ----------------
    static void playerTick(ServerPlayer p) {
        PlayerData d = PlayerData.get(p);
        if (d.meter > 0 && Scheduler.time - d.lastHit > 130) d.meter = Math.max(0, d.meter - 0.15f);
        if (!p.isAlive()) { d.flying = false; d.channeling = false; }
        if (d.flying) {
            p.fallDistance = 0;
            p.addEffect(new MobEffectInstance(MobEffects.FIRE_RESISTANCE, 10, 0, false, false));
            if (Scheduler.time % 4 == 0)
                Fx.vfx(p.level(), Net.RIDE, p.position(), p.position(), 5, 1.6f, p.getId());
        }
        if (Scheduler.time % 2 == 0 && ServerPlayNetworking.canSend(p, Net.Sync.TYPE)) {
            int[] cd = new int[6];
            for (int i = 0; i < 6; i++) cd[i] = (int) Math.max(0, d.readyAt[i] - Scheduler.time);
            ServerPlayNetworking.send(p, new Net.Sync(PlayerData.unlocked(p), d.meter, cd, d.flying, d.m1Style));
        }
    }
}
