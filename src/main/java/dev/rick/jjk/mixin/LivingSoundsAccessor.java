package dev.rick.jjk.mixin;

import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

/** A creature's cries, for a player in its body (mahito/Worn). */
@Mixin(LivingEntity.class)
public interface LivingSoundsAccessor {
    @Invoker("getHurtSound")
    SoundEvent jjk$hurt(DamageSource source);

    @Invoker("getDeathSound")
    SoundEvent jjk$death();
}
