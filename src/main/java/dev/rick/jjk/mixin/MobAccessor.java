package dev.rick.jjk.mixin;

import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.goal.GoalSelector;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** Whom a mob goes for (Mahito's servants have that decided for them). */
@Mixin(Mob.class)
public interface MobAccessor {
    @Accessor("targetSelector")
    GoalSelector jjk$targets();

    @org.spongepowered.asm.mixin.gen.Invoker("getAmbientSound")
    net.minecraft.sounds.SoundEvent jjk$ambient();
}
