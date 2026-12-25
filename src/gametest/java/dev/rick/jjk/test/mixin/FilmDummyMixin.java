package dev.rick.jjk.test.mixin;

import dev.rick.jjk.client.render.DummyRenderer;
import dev.rick.jjk.entity.TrainingDummy;
import dev.rick.jjk.test.FilmSkins;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.HumanoidMobRenderer;
import net.minecraft.client.renderer.entity.state.HumanoidRenderState;
import net.minecraft.resources.Identifier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** The dummies of a film wear a fighter's look (see {@link FilmSkins}). */
@Mixin(DummyRenderer.class)
public abstract class FilmDummyMixin extends HumanoidMobRenderer<TrainingDummy, HumanoidRenderState, HumanoidModel<HumanoidRenderState>> {
    private FilmDummyMixin(EntityRendererProvider.Context ctx) {
        super(ctx, null, 0);
    }

    @Override
    public void extractRenderState(TrainingDummy dummy, HumanoidRenderState state, float partial) {
        super.extractRenderState(dummy, state, partial);
        String look = FilmSkins.of(dummy.getId());
        if (FilmSkins.hideBars) state.nameTag = null;
        if (look == null) FilmSkins.STATES.remove(state);
        else FilmSkins.STATES.put(state, look);
    }

    @Inject(method = "getTextureLocation(Lnet/minecraft/client/renderer/entity/state/HumanoidRenderState;)Lnet/minecraft/resources/Identifier;", at = @At("HEAD"), cancellable = true)
    private void jjkTest$look(HumanoidRenderState state, CallbackInfoReturnable<Identifier> cir) {
        String look = FilmSkins.STATES.get(state);
        if (look != null) cir.setReturnValue(FilmSkins.texture(look));
    }
}
