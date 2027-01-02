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

    /** A transfigured player is drawn as what they are now (client/mahito/WornClient). */
    @Inject(method = "extractEntity", at = @At("HEAD"), cancellable = true)
    private void jjk$worn(net.minecraft.world.entity.Entity e, float partial, org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable<EntityRenderState> cir) {
        if (!(e instanceof net.minecraft.world.entity.player.Player p)) return;
        EntityRenderState s = dev.rick.jjk.client.mahito.WornClient.extract((EntityRenderDispatcher) (Object) this, p, partial);
        if (s != null) cir.setReturnValue(s);
    }

    /** Whatever beast has wandered in is not in the scene one is in. */
    @Inject(method = "shouldRender", at = @At("HEAD"), cancellable = true)
    private void jjk$strays(net.minecraft.world.entity.Entity e, net.minecraft.client.renderer.culling.Frustum view, double x, double y, double z, float partial, org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable<Boolean> cir) {
        if (e instanceof net.minecraft.world.entity.Mob && dev.rick.jjk.client.sanctum.SanctumClient.stray(e)) cir.setReturnValue(false);
    }

    /** A body that is only flesh for now isn't drawn as itself (client/mahito/Flesh). */
    @Inject(method = "submit", at = @At("HEAD"), cancellable = true)
    private void jjk$flesh(EntityRenderState state, CameraRenderState camera, double x, double y, double z, PoseStack ps, SubmitNodeCollector c, CallbackInfo ci) {
        if (dev.rick.jjk.client.mahito.Flesh.hidden(state)) ci.cancel();
    }

    @Inject(method = "submit", at = @At("HEAD"))
    private void jjk$press(EntityRenderState state, CameraRenderState camera, double x, double y, double z, PoseStack ps, SubmitNodeCollector c, CallbackInfo ci) {
        jjk$pushed = dev.rick.jjk.client.render.RikaGrip.push(state, x, y, z, ps) || Bodies.push(state, x, y, z, ps);
    }

    @Inject(method = "submit", at = @At("RETURN"))
    private void jjk$release(EntityRenderState state, CameraRenderState camera, double x, double y, double z, PoseStack ps, SubmitNodeCollector c, CallbackInfo ci) {
        if (jjk$pushed) ps.popPose();
        jjk$pushed = false;
    }
}
