package dev.rick.jjk.client.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.rick.jjk.client.firstdeath.Bodies;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(LivingEntityRenderer.class)
public abstract class LivingEntityRendererMixin {
    @Shadow protected EntityModel<?> model;

    /** The game sets which way a body faces and whether it is flushed red after ours: a first death has the last word. */
    @Inject(method = "extractRenderState(Lnet/minecraft/world/entity/LivingEntity;Lnet/minecraft/client/renderer/entity/state/LivingEntityRenderState;F)V", at = @At("TAIL"))
    private void jjk$firstDeath(net.minecraft.world.entity.LivingEntity e, LivingEntityRenderState state, float partial, CallbackInfo ci) {
        dev.rick.jjk.client.firstdeath.FirstDeathClient.extract(e, state, partial);
        dev.rick.jjk.client.render.NeverStill.extract(e, state, partial);
    }

    /** Whoever is hurt is drawn in their own skin with it on them. */
    @org.spongepowered.asm.mixin.injection.Redirect(method = "getRenderType", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/entity/LivingEntityRenderer;getTextureLocation(Lnet/minecraft/client/renderer/entity/state/LivingEntityRenderState;)Lnet/minecraft/resources/Identifier;"))
    private net.minecraft.resources.Identifier jjk$wounded(LivingEntityRenderer<?, LivingEntityRenderState, ?> self, LivingEntityRenderState state) {
        return dev.rick.jjk.client.wounds.BodyDamage.skin(state, self.getTextureLocation(state));
    }

    /** What a body held in a first death has in its hand goes where the scene has put its arm. */
    @Inject(method = "submit(Lnet/minecraft/client/renderer/entity/state/LivingEntityRenderState;Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;Lnet/minecraft/client/renderer/state/level/CameraRenderState;)V",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/client/model/EntityModel;setupAnim(Ljava/lang/Object;)V", shift = At.Shift.AFTER))
    private void jjk$heldPose(LivingEntityRenderState state, PoseStack ps, SubmitNodeCollector c, CameraRenderState camera, CallbackInfo ci) {
        Bodies.pose(model, state.getData(Bodies.HELD));
    }
}
