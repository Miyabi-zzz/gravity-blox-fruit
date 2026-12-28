package com.gravityfruit;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.world.phys.Vec3;

public class Net {
    // Phím
    public static final int M1 = 0, Z = 1, X = 2, C = 3, V = 4, F = 5, R = 6, G = 7;
    public static final int TAP = 0, HOLD = 1, RELEASE = 2;
    // Loại hiệu ứng
    public static final int HOLE = 0, RING = 1, SPHERE = 2, BEAM = 3, METEOR = 4, BOULDER = 5,
            SCORCH = 6, NIGHT = 7, MOON = 8, FLASH = 9, SHAKE = 10, RIDE = 11, CUTSCENE = 12,
            CUBE = 13, BURST = 14, SHOCK = 15, SHOT = 16, PORTAL = 17;
    /** Thứ tự phải khớp với Draw.TEXTURES ở client. */
    public static final String[] BLOCKS = {"dirt", "stone", "grass_block_side", "cobblestone", "oak_log",
            "sand", "deepslate", "oak_leaves", "oak_planks"};

    public record Key(int key, int action) implements CustomPacketPayload {
        public static final Type<Key> TYPE = new Type<>(GravityMod.id("key"));
        public static final StreamCodec<FriendlyByteBuf, Key> CODEC = CustomPacketPayload.codec(
                (v, b) -> { b.writeVarInt(v.key); b.writeVarInt(v.action); },
                b -> new Key(b.readVarInt(), b.readVarInt()));
        @Override public Type<Key> type() { return TYPE; }
    }

    /** cooldown = số tick còn lại của M1, Z, X, C, V, F */
    public record Sync(boolean unlocked, float meter, int[] cooldown, boolean flying, int m1Style) implements CustomPacketPayload {
        public static final Type<Sync> TYPE = new Type<>(GravityMod.id("sync"));
        public static final StreamCodec<FriendlyByteBuf, Sync> CODEC = CustomPacketPayload.codec(
                (v, b) -> { b.writeBoolean(v.unlocked); b.writeFloat(v.meter); b.writeVarIntArray(v.cooldown);
                            b.writeBoolean(v.flying); b.writeVarInt(v.m1Style); },
                b -> new Sync(b.readBoolean(), b.readFloat(), b.readVarIntArray(), b.readBoolean(), b.readVarInt()));
        @Override public Type<Sync> type() { return TYPE; }
    }

    public record Vfx(int kind, Vec3 from, Vec3 to, int duration, float size, int entity) implements CustomPacketPayload {
        public static final Type<Vfx> TYPE = new Type<>(GravityMod.id("vfx"));
        public static final StreamCodec<FriendlyByteBuf, Vfx> CODEC = CustomPacketPayload.codec(
                (v, b) -> { b.writeVarInt(v.kind); write(b, v.from); write(b, v.to);
                            b.writeVarInt(v.duration); b.writeFloat(v.size); b.writeInt(v.entity); },
                b -> new Vfx(b.readVarInt(), read(b), read(b), b.readVarInt(), b.readFloat(), b.readInt()));
        @Override public Type<Vfx> type() { return TYPE; }
        private static void write(FriendlyByteBuf b, Vec3 v) { b.writeDouble(v.x); b.writeDouble(v.y); b.writeDouble(v.z); }
        private static Vec3 read(FriendlyByteBuf b) { return new Vec3(b.readDouble(), b.readDouble(), b.readDouble()); }
    }
}
