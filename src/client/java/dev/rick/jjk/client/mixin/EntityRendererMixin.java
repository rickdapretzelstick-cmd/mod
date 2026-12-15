package dev.rick.jjk.client.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.LevelReader;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Each entity's render state (pose, visual flags, cursed gear) is filled just before it is drawn. */
@Mixin(EntityRenderDispatcher.class)
public abstract class EntityRendererMixin {
    @Inject(method = "render", at = @At("HEAD"))
    private <E extends Entity> void jjk$state(E entity, double x, double y, double z, float yaw, float partialTicks, PoseStack ps,
                                              MultiBufferSource buffers, int light, CallbackInfo ci) {
        dev.rick.jjk.client.render.StateExtract.extract(entity, partialTicks);
    }

    /** Inside Idle Death Gamble nothing casts a shadow: nothing shows where the floor is. */
    @Inject(method = "renderShadow", at = @At("HEAD"), cancellable = true)
    private static void jjk$noShadow(PoseStack ps, MultiBufferSource buffers, Entity entity, float strength, float partialTicks, LevelReader level,
                                     float size, CallbackInfo ci) {
        if (dev.rick.jjk.client.ClientState.inWhiteRoom(entity.position())) ci.cancel();
    }
}
