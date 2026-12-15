package dev.rick.jjk.compat.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;

/** 1.21.4+'s resolved item to draw: on 1.20.1 just the stack, the display context and its holder. */
public class ItemStackRenderState {
    public ItemStack stack = ItemStack.EMPTY;
    public ItemDisplayContext context = ItemDisplayContext.FIXED;
    public LivingEntity holder;

    public void clear() {
        stack = ItemStack.EMPTY;
        holder = null;
    }

    public boolean isEmpty() {
        return stack.isEmpty();
    }

    public void submit(PoseStack ps, SubmitNodeCollector c, int light, int overlay, int outlineColor) {
        if (stack.isEmpty()) return;
        Minecraft mc = Minecraft.getInstance();
        mc.getItemRenderer().renderStatic(holder, stack, context, false, ps, c.buffers(), mc.level, light, overlay, 0);
    }
}
