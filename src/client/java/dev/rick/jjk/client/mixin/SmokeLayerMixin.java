package dev.rick.jjk.client.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import dev.rick.jjk.client.firstdeath.FirstDeathClient;
import dev.rick.jjk.client.particle.EnergyParticle;
import dev.rick.jjk.client.render.Glow;
import net.minecraft.client.particle.SingleQuadParticle;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** In the dark of a first death, see-through smoke writes no depth (the dark goes by it, and would leave the sky lit behind it). */
@Mixin(SingleQuadParticle.class)
public abstract class SmokeLayerMixin extends net.minecraft.client.particle.Particle {
    private SmokeLayerMixin() {
        super(null, 0, 0, 0);
    }

    /** Nothing flies into a scene's lens. */
    @Inject(method = "extract", at = @At("HEAD"), cancellable = true)
    private void jjk$lens(net.minecraft.client.renderer.state.level.QuadParticleRenderState state, net.minecraft.client.Camera camera, float partial, CallbackInfo ci) {
        if (FirstDeathClient.filming() && camera.position().distanceToSqr(x, y, z) < 1.3 * 1.3) ci.cancel();
    }

    @ModifyExpressionValue(method = "extractRotatedQuad(Lnet/minecraft/client/renderer/state/level/QuadParticleRenderState;Lorg/joml/Quaternionf;FFFF)V",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/client/particle/SingleQuadParticle;getLayer()Lnet/minecraft/client/particle/SingleQuadParticle$Layer;"))
    private SingleQuadParticle.Layer jjk$smoke(SingleQuadParticle.Layer l) {
        if (l != SingleQuadParticle.Layer.TRANSLUCENT || !FirstDeathClient.dimmed() || (Object) this instanceof EnergyParticle e && !e.smoke()) return l;
        return Glow.THIN;
    }
}
