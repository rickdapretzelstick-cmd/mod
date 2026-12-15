package dev.rick.jjk.compat.client;

import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;

/** 1.21.4+'s item model resolver: on 1.20.1 it only records what to draw (the item renderer resolves at draw time). */
public final class ItemModelResolver {
    public static final ItemModelResolver INSTANCE = new ItemModelResolver();

    public void updateForLiving(ItemStackRenderState s, ItemStack stack, ItemDisplayContext ctx, LivingEntity holder) {
        s.stack = stack;
        s.context = ctx;
        s.holder = holder;
    }

    public void updateForTopItem(ItemStackRenderState s, ItemStack stack, ItemDisplayContext ctx, net.minecraft.world.level.Level level, Object owner, int seed) {
        s.stack = stack;
        s.context = ctx;
        s.holder = owner instanceof LivingEntity le ? le : null;
    }
}
