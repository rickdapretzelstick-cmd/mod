package dev.rick.jjk.client.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import dev.rick.jjk.client.utility.GojoGrabClient;
import net.minecraft.client.renderer.FirstPersonHandsAndItemsRenderer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.state.level.FirstPersonHandsAndItemsRenderState;
import net.minecraft.client.renderer.state.level.PlayerRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** First person at a pedestal ({@code sanctum/RestClient}), and during Gojo's cinematic item grab: his arm, drawn by {@link GojoGrabClient} instead of the hands. */
@Mixin(FirstPersonHandsAndItemsRenderer.class)
public abstract class FirstPersonGrabMixin {
    @Inject(method = "submitHandsWithItems", at = @At("HEAD"), cancellable = true)
    private void jjk$grab(float partialTicks, PoseStack poseStack, SubmitNodeCollector collector, PlayerRenderState playerState,
                          FirstPersonHandsAndItemsRenderState state, CallbackInfo ci) {
        var avatar = playerState.avatarRenderState;
        boolean rest = dev.rick.jjk.client.sanctum.RestClient.reaching();
        if (avatar == null || !rest && !GojoGrabClient.active(partialTicks)) return;
        ci.cancel();
        // The same lag of the hands behind the view that vanilla gives them.
        poseStack.pushPose();
        poseStack.rotateDegrees(Axis.XP, (state.viewXRot - state.xBob) * 0.1F);
        poseStack.rotateDegrees(Axis.YP, (state.viewYRot - state.yBob) * 0.1F);
        if (rest) dev.rick.jjk.client.sanctum.RestClient.hands(poseStack, collector, avatar, partialTicks);
        else GojoGrabClient.submit(poseStack, collector, avatar, partialTicks);
        poseStack.popPose();
    }
}
