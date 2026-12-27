package com.gravityfruit;

import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.phys.Vec3;

public class Fx {
    public static void vfx(ServerLevel level, int kind, Vec3 from, Vec3 to, int duration, float size, int entity) {
        Net.Vfx packet = new Net.Vfx(kind, from, to, duration, size, entity);
        for (ServerPlayer p : level.players())
            if (p.position().distanceToSqr(from) < 160 * 160) ServerPlayNetworking.send(p, packet);
    }
    public static void vfx(ServerLevel level, int kind, Vec3 at, int duration, float size) {
        vfx(level, kind, at, at, duration, size, -1);
    }
    public static void particles(ServerLevel l, ParticleOptions type, Vec3 p, int count, double spread, double speed) {
        l.sendParticles(type, p.x, p.y, p.z, count, spread, spread, spread, speed);
    }
    public static void sound(ServerLevel l, Vec3 p, SoundEvent s, float volume, float pitch) {
        l.playSound(null, p.x, p.y, p.z, s, SoundSource.PLAYERS, volume, pitch);
    }
}
