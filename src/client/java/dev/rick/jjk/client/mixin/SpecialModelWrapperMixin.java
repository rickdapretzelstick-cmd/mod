package dev.rick.jjk.client.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.rick.jjk.client.rifle.RifleItemRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.ItemRenderer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Hands the item's holder and display context to item renderers that pose by their holder (the Cursed Rifle). */
@Mixin(ItemRenderer.class)
public class SpecialModelWrapperMixin {
    @Inject(method = "renderStatic(Lnet/minecraft/world/entity/LivingEntity;Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/world/item/ItemDisplayContext;ZLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;Lnet/minecraft/world/level/Level;III)V", at = @At("HEAD"))
    private void jjk$owner(LivingEntity owner, ItemStack item, ItemDisplayContext ctx, boolean left, PoseStack ps, MultiBufferSource buffers, Level level,
                           int light, int overlay, int seed, CallbackInfo ci) {
        RifleItemRenderer.enter(owner, ctx);
    }

    @Inject(method = "renderStatic(Lnet/minecraft/world/entity/LivingEntity;Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/world/item/ItemDisplayContext;ZLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;Lnet/minecraft/world/level/Level;III)V", at = @At("RETURN"))
    private void jjk$done(LivingEntity owner, ItemStack item, ItemDisplayContext ctx, boolean left, PoseStack ps, MultiBufferSource buffers, Level level,
                          int light, int overlay, int seed, CallbackInfo ci) {
        RifleItemRenderer.exit();
    }
}
