package com.gravityfruit;

import com.mojang.serialization.Codec;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.minecraft.server.level.ServerPlayer;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/** Dữ liệu người chơi. Chỉ "đã ăn trái" được lưu xuống đĩa; meter và hồi chiêu nằm trong RAM. */
public class PlayerData {
    public float meter;
    public long lastHit;
    public final long[] readyAt = new long[6]; // M1, Z, X, C, V, F
    public long riftReady, lostWindowStart, shootingStarUntil;
    public float lostHp;
    public int m1Style = 1;
    public boolean flying, channeling;

    private static final Map<UUID, PlayerData> ALL = new HashMap<>();
    private static AttachmentType<Boolean> UNLOCKED;

    static void init() {
        UNLOCKED = AttachmentRegistry.create(GravityMod.id("unlocked"), b -> b.persistent(Codec.BOOL).copyOnDeath());
    }
    public static PlayerData get(ServerPlayer p) { return ALL.computeIfAbsent(p.getUUID(), u -> new PlayerData()); }
    public static boolean unlocked(ServerPlayer p) { return p.getAttachedOrElse(UNLOCKED, false); }
    public static void setUnlocked(ServerPlayer p, boolean value) {
        p.setAttached(UNLOCKED, value);
        if (!value) { get(p).flying = false; get(p).channeling = false; }
    }
}
