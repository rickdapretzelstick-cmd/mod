package dev.rick.jjk.mixin.hush;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.sugar.Local;
import dev.rick.jjk.hush.Hush;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.dimension.LevelStem;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import java.util.Map;

/** The Hush is made by the overworld's own generator, whatever it is in this world, so every hill and river matches. */
@Mixin(MinecraftServer.class)
public abstract class HushGeneratorMixin {
    @ModifyExpressionValue(method = "createLevels", at = @At(value = "INVOKE", target = "Ljava/util/Map$Entry;getValue()Ljava/lang/Object;"))
    private Object jjk$sameLand(Object stem, @Local Map.Entry<ResourceKey<LevelStem>, LevelStem> entry) {
        if (!entry.getKey().identifier().equals(Hush.KEY.identifier())) return stem;
        LevelStem overworld = ((MinecraftServer) (Object) this).registryAccess().lookupOrThrow(Registries.LEVEL_STEM).getValue(LevelStem.OVERWORLD);
        return overworld == null ? stem : new LevelStem(((LevelStem) stem).type(), overworld.generator());
    }
}
