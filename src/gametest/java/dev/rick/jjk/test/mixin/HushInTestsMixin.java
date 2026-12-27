package dev.rick.jjk.test.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.rick.jjk.JJK;
import net.minecraft.core.MappedRegistry;
import net.minecraft.core.Registry;
import net.minecraft.core.RegistrationInfo;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTestServer;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.WorldLoader;
import net.minecraft.world.level.dimension.LevelStem;
import net.minecraft.world.level.levelgen.WorldDimensions;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** The game test server leaves out every dimension that comes from a data pack; the Hush is one, and has tests. */
@Mixin(GameTestServer.class)
public abstract class HushInTestsMixin {
    @WrapOperation(method = "lambda$create$1", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/levelgen/WorldDimensions;bake(Lnet/minecraft/core/Registry;)Lnet/minecraft/world/level/levelgen/WorldDimensions$Complete;"))
    private static WorldDimensions.Complete jjk$andTheHush(WorldDimensions dims, Registry<LevelStem> none, Operation<WorldDimensions.Complete> original,
                                                           net.minecraft.world.level.LevelSettings settings, WorldLoader.DataLoadContext context) {
        ResourceKey<LevelStem> key = ResourceKey.create(Registries.LEVEL_STEM, JJK.id("hush"));
        MappedRegistry<LevelStem> with = new MappedRegistry<>(Registries.LEVEL_STEM, com.mojang.serialization.Lifecycle.stable());
        with.register(key, context.datapackDimensions().lookupOrThrow(Registries.LEVEL_STEM).getOrThrow(key).value(), RegistrationInfo.BUILT_IN);
        return original.call(dims, with.freeze());
    }
}
