package dev.rick.jjk.client.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import dev.rick.jjk.client.rifle.RifleFirstPerson;
import dev.rick.jjk.client.rifle.RifleStance;
import dev.rick.jjk.compat.client.AvatarRenderState;
import dev.rick.jjk.compat.client.SubmitNodeCollector;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.ItemInHandRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.util.Mth;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** First person with the Cursed Rifle drawn: both arms on the rifle, drawn by {@link RifleFirstPerson} instead of the hands. */
@Mixin(ItemInHandRenderer.class)
public abstract class FirstPersonRifleMixin {
    @Inject(method = "renderHandsWithItems", at = @At("HEAD"), cancellable = true)
    private void jjk$rifle(float partialTicks, PoseStack poseStack, MultiBufferSource.BufferSource buffers, LocalPlayer player, int light, CallbackInfo ci) {
        // In first person the local player isn't drawn, so its state is filled here.
        AvatarRenderState avatar = dev.rick.jjk.client.render.StateExtract.extract(player, partialTicks);
        RifleStance.View v = avatar.getData(RifleStance.VIEW);
        if (v == null) return;
        ci.cancel();
        // The same lag of the hands behind the view that vanilla gives them.
        float xBob = Mth.lerp(partialTicks, player.xBobO, player.xBob), yBob = Mth.lerp(partialTicks, player.yBobO, player.yBob);
        poseStack.pushPose();
        poseStack.mulPose(Axis.XP.rotationDegrees((player.getViewXRot(partialTicks) - xBob) * 0.1F));
        poseStack.mulPose(Axis.YP.rotationDegrees((player.getViewYRot(partialTicks) - yBob) * 0.1F));
        RifleFirstPerson.submit(poseStack, new SubmitNodeCollector(buffers), avatar, v, light);
        poseStack.popPose();
        buffers.endBatch();
    }
}
