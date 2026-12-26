package dev.rick.jjk.client.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.rick.jjk.client.firstdeath.Bodies;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** A body in a first death: pressed against what it met, or cut in two ({@link Bodies}). */
@Mixin(EntityRenderDispatcher.class)
public abstract class EntityRenderDispatcherMixin {
    @Unique private boolean jjk$pushed;

    @ModifyVariable(method = "submit", at = @At("HEAD"), argsOnly = true)
    private SubmitNodeCollector jjk$collector(SubmitNodeCollector c, EntityRenderState state, CameraRenderState camera, double x, double y, double z, PoseStack ps) {
        return Bodies.wrap(state, x, y, z, c);
    }

    @Inject(method = "submit", at = @At("HEAD"))
    private void jjk$press(EntityRenderState state, CameraRenderState camera, double x, double y, double z, PoseStack ps, SubmitNodeCollector c, CallbackInfo ci) {
        jjk$pushed = Bodies.push(state, x, y, z, ps);
    }

    @Inject(method = "submit", at = @At("RETURN"))
    private void jjk$release(EntityRenderState state, CameraRenderState camera, double x, double y, double z, PoseStack ps, SubmitNodeCollector c, CallbackInfo ci) {
        if (jjk$pushed) ps.popPose();
        jjk$pushed = false;
    }
}
