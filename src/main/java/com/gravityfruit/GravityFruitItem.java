package com.gravityfruit;

import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

public class GravityFruitItem extends Item {
    public GravityFruitItem(Properties properties) { super(properties); }

    @Override
    public ItemStack finishUsingItem(ItemStack stack, Level level, LivingEntity user) {
        if (user instanceof ServerPlayer p) {
            PlayerData.setUnlocked(p, true);
            p.displayClientMessage(Component.translatable("message.gravity.unlocked"), false);
        }
        return super.finishUsingItem(stack, level, user);
    }
}
