package dev.rick.jjk.mixin;

import dev.rick.jjk.mahito.Traits;
import dev.rick.jjk.mahito.Worn;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Pose;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** A transfigured player is as big as the creature they are, sees from its eyes, and breathes where it does (mahito/Worn). */
@Mixin(LivingEntity.class)
public abstract class WornBodyMixin {
    @Inject(method = "getDimensions", at = @At("HEAD"), cancellable = true)
    private void jjk$size(Pose pose, CallbackInfoReturnable<EntityDimensions> cir) {
        EntityDimensions d = pose == Pose.SLEEPING ? null : Worn.size((LivingEntity) (Object) this);
        if (d != null) cir.setReturnValue(d.scale(((LivingEntity) (Object) this).getScale()));
    }

    @Inject(method = "canBreatheUnderwater", at = @At("HEAD"), cancellable = true)
    private void jjk$water(CallbackInfoReturnable<Boolean> cir) {
        EntityType<?> t = Worn.type((LivingEntity) (Object) this);
        if (t != null && Traits.breathesWater(t)) cir.setReturnValue(true);
    }
}
