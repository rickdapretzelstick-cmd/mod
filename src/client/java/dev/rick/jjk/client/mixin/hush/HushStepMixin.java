package dev.rick.jjk.client.mixin.hush;

import dev.rick.jjk.client.hush.HushLook;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** One's own steps come back a moment late. */
@Mixin(Entity.class)
public abstract class HushStepMixin {
    @Inject(method = "playStepSound", at = @At("TAIL"))
    private void jjk$echo(BlockPos pos, BlockState state, CallbackInfo ci) {
        if (((Entity) (Object) this).level().isClientSide()) HushLook.step((Entity) (Object) this, state);
    }
}
