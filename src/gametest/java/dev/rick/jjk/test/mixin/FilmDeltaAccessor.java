package dev.rick.jjk.test.mixin;

import net.minecraft.client.DeltaTracker;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

/** A moment between two ticks, for a picture of it ({@code Recorder}). */
@Mixin(DeltaTracker.DefaultValue.class)
public interface FilmDeltaAccessor {
    @Invoker("<init>")
    static DeltaTracker.DefaultValue jjkTest$at(float partial) {
        throw new AssertionError();
    }
}
