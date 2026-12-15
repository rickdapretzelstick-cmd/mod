package dev.rick.jjk.client.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.rick.jjk.client.anim.rig.Rig;
import dev.rick.jjk.compat.client.HumanoidRenderState;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.player.PlayerRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(PlayerRenderer.class)
public abstract class AvatarRendererMixin {
    /** The arm poses the cursed gear chose this frame (StateExtract) replace vanilla's. */
    @Inject(method = "setModelProperties", at = @At("TAIL"))
    private void jjk$armPoses(AbstractClientPlayer player, CallbackInfo ci) {
        HumanoidRenderState s = HumanoidRenderState.of(player);
        PlayerModel<AbstractClientPlayer> model = ((PlayerRenderer) (Object) this).getModel();
        if (s.rightArmPose != null) model.rightArmPose = s.rightArmPose;
        if (s.leftArmPose != null) model.leftArmPose = s.leftArmPose;
    }

    /** The first-person arm is drawn straight, whatever pose the shared model was left in by the last player drawn. */
    @Inject(method = "renderHand", at = @At("TAIL"))
    private void jjk$straightArm(PoseStack ps, MultiBufferSource buffers, int light, AbstractClientPlayer player, ModelPart arm, ModelPart sleeve, CallbackInfo ci) {
        Rig.Parts parts = Rig.parts(((PlayerRenderer) (Object) this).getModel());
        Rig.resetSegments(parts);
        Rig.syncOverlays(parts);
    }
}
