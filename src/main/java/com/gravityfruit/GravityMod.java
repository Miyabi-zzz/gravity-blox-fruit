package com.gravityfruit;

import com.mojang.brigadier.arguments.BoolArgumentType;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.commands.Commands;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.food.FoodProperties;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

public class GravityMod implements ModInitializer {
    public static final String ID = "gravity";
    public static Item FRUIT;
    /** Tùy chọn server: chiêu C giữ có bóc block thật hay không. Trở về true khi mở lại game. */
    public static boolean realBlocks = true;

    public static Identifier id(String path) { return Identifier.fromNamespaceAndPath(ID, path); }

    @Override
    public void onInitialize() {
        ResourceKey<Item> key = ResourceKey.create(Registries.ITEM, id("gravity_fruit"));
        FRUIT = Registry.register(BuiltInRegistries.ITEM, key, new GravityFruitItem(new Item.Properties()
                .setId(key).stacksTo(1).food(new FoodProperties.Builder().alwaysEdible().build())));
        PlayerData.init();

        PayloadTypeRegistry.playC2S().register(Net.Key.TYPE, Net.Key.CODEC);
        PayloadTypeRegistry.playS2C().register(Net.Sync.TYPE, Net.Sync.CODEC);
        PayloadTypeRegistry.playS2C().register(Net.Vfx.TYPE, Net.Vfx.CODEC);
        ServerPlayNetworking.registerGlobalReceiver(Net.Key.TYPE, (payload, context) ->
                context.server().execute(() -> Skills.onKey(context.player(), payload.key(), payload.action())));

        ServerTickEvents.END_SERVER_TICK.register(server -> {
            Scheduler.tick();
            for (ServerPlayer p : server.getPlayerList().getPlayers()) Skills.playerTick(p);
        });
        ServerLifecycleEvents.SERVER_STOPPING.register(server -> Scheduler.clear());
        ServerLivingEntityEvents.AFTER_DAMAGE.register((entity, source, base, taken, blocked) -> {
            if (entity instanceof ServerPlayer p && taken > 0) Skills.defensiveRift(p, taken);
        });

        CommandRegistrationCallback.EVENT.register((dispatcher, access, env) -> dispatcher.register(
            Commands.literal("gravity").requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS))
                .then(Commands.literal("give").executes(c -> {
                    c.getSource().getPlayerOrException().getInventory().add(new ItemStack(FRUIT));
                    return 1;
                }))
                .then(Commands.literal("clear").executes(c -> {
                    PlayerData.setUnlocked(c.getSource().getPlayerOrException(), false);
                    return 1;
                }))
                .then(Commands.literal("meter").then(Commands.argument("value", IntegerArgumentType.integer(0, 100)).executes(c -> {
                    PlayerData.get(c.getSource().getPlayerOrException()).meter = IntegerArgumentType.getInteger(c, "value");
                    PlayerData.get(c.getSource().getPlayerOrException()).lastHit = Scheduler.time;
                    return 1;
                })))
                .then(Commands.literal("config").then(Commands.literal("realBlocks").then(Commands.argument("value", BoolArgumentType.bool()).executes(c -> {
                    realBlocks = BoolArgumentType.getBool(c, "value");
                    c.getSource().sendSuccess(() -> Component.literal("realBlocks = " + realBlocks), true);
                    return 1;
                }))))));
    }
}
