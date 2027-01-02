package dev.rick.jjk.client.mixin.rig;

import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.rick.jjk.client.render.BodySmear;
import net.minecraft.client.model.geom.ModelPart;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/** A part that goes too fast for the eye is smeared ({@link BodySmear}). */
@Mixin(ModelPart.class)
public abstract class ModelPartSmearMixin {
    @ModifyVariable(method = "render(Lcom/mojang/blaze3d/vertex/PoseStack;Lcom/mojang/blaze3d/vertex/VertexConsumer;III)V", at = @At("HEAD"), argsOnly = true)
    private VertexConsumer jjk$smear(VertexConsumer buf) {
        return BodySmear.part((ModelPart) (Object) this, buf);
    }
}
