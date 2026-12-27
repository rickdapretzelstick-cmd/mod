package dev.rick.jjk.client.mixin.hush;

import dev.rick.jjk.client.hush.HushLook;
import net.minecraft.client.renderer.block.FluidModel;
import net.minecraft.client.renderer.block.FluidStateModelSet;
import net.minecraft.client.resources.model.sprite.Material;
import net.minecraft.client.resources.model.sprite.MaterialBaker;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.FluidState;
import dev.rick.jjk.JJK;
import java.util.Map;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Water in the Hush: black, and it never moves (the screen makes a mirror of it, shaders/post/hush.fsh). */
@Mixin(FluidStateModelSet.class)
public abstract class HushWaterMixin {
    @Inject(method = "bake", at = @At("RETURN"))
    private static void jjk$bake(MaterialBaker materials, CallbackInfoReturnable<Map<Fluid, FluidModel>> cir) {
        Material black = new Material(JJK.id("block/hush_water"));
        HushLook.water = new FluidModel.Unbaked(black, black, black, null).bake(materials, () -> "Hush water");
    }

    @Inject(method = "get", at = @At("HEAD"), cancellable = true)
    private void jjk$black(FluidState state, CallbackInfoReturnable<FluidModel> cir) {
        if (HushLook.water != null && state.is(FluidTags.WATER) && HushLook.on()) cir.setReturnValue(HushLook.water);
    }
}
