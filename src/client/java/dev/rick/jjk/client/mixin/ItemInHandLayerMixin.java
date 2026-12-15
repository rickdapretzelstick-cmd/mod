package dev.rick.jjk.client.mixin;

import dev.rick.jjk.compat.client.AvatarRenderState;
import dev.rick.jjk.compat.client.HumanoidRenderState;
import net.minecraft.client.renderer.entity.layers.ItemInHandLayer;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/** A player's hands draw what their render state says (a drawn cursed tool in place of what is held, or nothing). */
@Mixin(ItemInHandLayer.class)
public abstract class ItemInHandLayerMixin {
    @Redirect(method = "render", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/LivingEntity;getMainHandItem()Lnet/minecraft/world/item/ItemStack;"))
    private ItemStack jjk$main(LivingEntity e) {
        return held(e, e.getMainArm(), e.getMainHandItem());
    }

    @Redirect(method = "render", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/LivingEntity;getOffhandItem()Lnet/minecraft/world/item/ItemStack;"))
    private ItemStack jjk$off(LivingEntity e) {
        return held(e, e.getMainArm().getOpposite(), e.getOffhandItem());
    }

    private static ItemStack held(LivingEntity e, HumanoidArm arm, ItemStack vanilla) {
        if (!(e instanceof Player)) return vanilla;
        AvatarRenderState s = HumanoidRenderState.of(e);
        if (!s.handsOverridden) return vanilla;
        return arm == HumanoidArm.RIGHT ? s.rightHandItemStack : s.leftHandItemStack;
    }
}
