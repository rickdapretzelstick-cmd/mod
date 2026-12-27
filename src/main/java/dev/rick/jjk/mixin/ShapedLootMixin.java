package dev.rick.jjk.mixin;

import dev.rick.jjk.mahito.Shaped;
import dev.rick.jjk.registry.ModAttachments;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.storage.loot.LootTable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.Optional;

/** A monster Mahito made carries nothing of the real one's (or the wheel would be a free supply of anything he has met). */
@Mixin(Mob.class)
public abstract class ShapedLootMixin {
    @Inject(method = "getLootTable", at = @At("HEAD"), cancellable = true)
    private void jjk$nothing(CallbackInfoReturnable<Optional<ResourceKey<LootTable>>> cir) {
        Shaped s = ((Mob) (Object) this).getAttached(ModAttachments.SHAPED);
        if (s != null && s.serves()) cir.setReturnValue(Optional.empty());
    }
}
