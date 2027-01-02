package dev.rick.jjk.client.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.rick.jjk.client.render.BodySmear;
import net.minecraft.client.model.Model;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Whose parts are about to be drawn ({@link BodySmear}). */
@Mixin(Model.class)
public abstract class ModelSmearMixin {
    @Inject(method = "renderToBuffer", at = @At("HEAD"))
    private void jjk$begin(PoseStack ps, VertexConsumer buf, int light, int overlay, int color, CallbackInfo ci) {
        BodySmear.begin((Model<?>) (Object) this, ps, buf);
    }

    @Inject(method = "renderToBuffer", at = @At("RETURN"))
    private void jjk$end(PoseStack ps, VertexConsumer buf, int light, int overlay, int color, CallbackInfo ci) {
        BodySmear.end();
    }
}
