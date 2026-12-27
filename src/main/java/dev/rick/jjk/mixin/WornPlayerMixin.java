package dev.rick.jjk.mixin;

import dev.rick.jjk.mahito.Traits;
import dev.rick.jjk.mahito.Worn;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** What a transfigured player's body does by itself, on both sides: spiders climb, chickens flutter down; and it cries out as itself. */
@Mixin(Player.class)
public abstract class WornPlayerMixin {
    @Inject(method = "tick", at = @At("HEAD"))
    private void jjk$worn(CallbackInfo ci) {
        Player p = (Player) (Object) this;
        Worn.refresh(p);
        EntityType<?> t = Worn.type(p);
        if (t == null) return;
        var v = p.getDeltaMovement();
        if (Traits.flutters(t) && !p.onGround() && v.y < 0 && !p.getAbilities().flying && !p.isInWater()) {
            p.setDeltaMovement(v.x, v.y * 0.6, v.z);
            p.resetFallDistance();
        }
    }

    @Inject(method = "onClimbable", at = @At("HEAD"), cancellable = true)
    private void jjk$climb(CallbackInfoReturnable<Boolean> cir) {
        Player p = (Player) (Object) this;
        EntityType<?> t = Worn.type(p);
        if (t != null && Traits.climbs(t) && p.horizontalCollision && !p.getAbilities().flying) cir.setReturnValue(true);
    }

    @Inject(method = "getHurtSound", at = @At("HEAD"), cancellable = true)
    private void jjk$hurt(DamageSource source, CallbackInfoReturnable<SoundEvent> cir) {
        SoundEvent s = Worn.cry((Player) (Object) this, source);
        if (s != null) cir.setReturnValue(s);
    }

    @Inject(method = "getDeathSound", at = @At("HEAD"), cancellable = true)
    private void jjk$death(CallbackInfoReturnable<SoundEvent> cir) {
        SoundEvent s = Worn.cry((Player) (Object) this, null);
        if (s != null) cir.setReturnValue(s);
    }
}
