package dev.rick.jjk.client.mixin;

import net.minecraft.client.Camera;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Camera.class)
public abstract class CameraMixin {
    @Shadow private float xRot;
    @Shadow private float yRot;

    @Shadow
    protected abstract void setRotation(float yRot, float xRot);

    @Shadow
    protected abstract void setPosition(net.minecraft.world.phys.Vec3 position);

    @Shadow
    public abstract net.minecraft.world.phys.Vec3 getPosition();

    /** Every cinematic camera, then the screen shake: decided by the camera director after vanilla places the view. */
    @Inject(method = "setup", at = @At("TAIL"))
    private void jjk$shake(net.minecraft.world.level.BlockGetter level, net.minecraft.world.entity.Entity entity, boolean detached, boolean mirrored, float partialTicks, CallbackInfo ci) {
        // Never shake the view under the rifle's scope: what's centred is what's hit.
        double[] r = dev.rick.jjk.client.camera.CameraDirector.apply(getPosition(), yRot, xRot, partialTicks, dev.rick.jjk.client.rifle.RifleScope.steady());
        if (r == null) return;
        if (r[5] != 0) setPosition(new net.minecraft.world.phys.Vec3(r[0], r[1], r[2]));
        setRotation((float) r[3], (float) r[4]);
    }
}
