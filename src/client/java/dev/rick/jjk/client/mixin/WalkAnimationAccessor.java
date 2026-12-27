package dev.rick.jjk.client.mixin;

import net.minecraft.world.entity.WalkAnimationState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** A creature's stride, taken from the player who is in its body (client/mahito/WornClient). */
@Mixin(WalkAnimationState.class)
public interface WalkAnimationAccessor {
    @Accessor("speedOld") float jjk$old();
    @Accessor("speedOld") void jjk$old(float v);
    @Accessor("speed") float jjk$speed();
    @Accessor("speed") void jjk$speed(float v);
    @Accessor("position") float jjk$at();
    @Accessor("position") void jjk$at(float v);
}
