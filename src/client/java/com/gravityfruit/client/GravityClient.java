package com.gravityfruit.client;

import com.gravityfruit.GravityMod;
import com.gravityfruit.Net;
import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.world.WorldRenderEvents;
import net.minecraft.client.CameraType;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.world.phys.Vec3;
import org.lwjgl.glfw.GLFW;

public class GravityClient implements ClientModInitializer {
    private static final int HOLD_TICKS = 10;
    static Net.Sync state = new Net.Sync(false, 0, new int[6], false, 1);
    static final int[] held = new int[8];
    private static final KeyMapping[] KEYS = new KeyMapping[8];
    private static int cutscene;
    private static CameraType oldCamera;

    @Override
    public void onInitializeClient() {
        KeyMapping.Category category = KeyMapping.Category.register(GravityMod.id("skills"));
        String[] names = {null, "z", "x", "c", "v", "f", "r", "g"};
        int[] codes = {0, GLFW.GLFW_KEY_Z, GLFW.GLFW_KEY_X, GLFW.GLFW_KEY_C, GLFW.GLFW_KEY_V,
                GLFW.GLFW_KEY_F, GLFW.GLFW_KEY_R, GLFW.GLFW_KEY_G};
        for (int i = 1; i < 8; i++)
            KEYS[i] = KeyBindingHelper.registerKeyBinding(
                    new KeyMapping("key.gravity." + names[i], InputConstants.Type.KEYSYM, codes[i], category));

        ClientPlayNetworking.registerGlobalReceiver(Net.Sync.TYPE, (payload, ctx) -> state = payload);
        ClientPlayNetworking.registerGlobalReceiver(Net.Vfx.TYPE, (payload, ctx) -> {
            if (payload.kind() == Net.CUTSCENE) startCutscene(ctx.client(), payload.duration());
            else VfxRenderer.add(payload);
        });
        ClientTickEvents.END_CLIENT_TICK.register(this::tick);
        HudElementRegistry.addLast(GravityMod.id("hud"), GravityHud::render);
        WorldRenderEvents.AFTER_ENTITIES.register(VfxRenderer::render);
    }

    private static void startCutscene(Minecraft mc, int ticks) {
        if (cutscene == 0) oldCamera = mc.options.getCameraType();
        cutscene = ticks;
        mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
    }

    private void tick(Minecraft mc) {
        VfxRenderer.tick(mc);
        if (mc.player == null) { state = new Net.Sync(false, 0, new int[6], false, 1); return; }

        if (cutscene > 0) {   // ngước dần lên trời rồi trả góc nhìn cũ
            cutscene--;
            mc.player.setXRot(mc.player.getXRot() + (-35 - mc.player.getXRot()) * 0.08f);
            if (cutscene == 0) mc.options.setCameraType(oldCamera);
        }
        if (!state.unlocked()) return;

        for (int i = 0; i < 8; i++) {
            boolean down;
            if (i == Net.M1) {
                down = mc.screen == null && mc.options.keyAttack.isDown() && mc.player.getMainHandItem().isEmpty();
            } else {
                down = mc.screen == null && KEYS[i].isDown();
            }
            if (down) {
                held[i]++;
                if (i >= Net.R) { if (held[i] == 1) send(i, Net.TAP); }
                else if (held[i] == HOLD_TICKS) send(i, Net.HOLD);
                else if (i == Net.M1 && held[i] > HOLD_TICKS && held[i] % 14 == 0) send(i, Net.HOLD);
            } else if (held[i] > 0) {
                if (i < Net.R) send(i, held[i] < HOLD_TICKS ? Net.TAP : Net.RELEASE);
                held[i] = 0;
            }
        }

        // Bay trên thiên thạch: client tự điều khiển vận tốc theo hướng nhìn
        if (state.flying()) {
            Vec3 look = mc.player.getLookAngle();
            double speed = mc.options.keyDown.isDown() ? 0.2 : mc.options.keyUp.isDown() ? 1.3 : 0.8;
            mc.player.setDeltaMovement(look.scale(speed).add(0, mc.options.keyJump.isDown() ? 0.5 : 0, 0));
        }
    }

    private static void send(int key, int action) { ClientPlayNetworking.send(new Net.Key(key, action)); }
}
