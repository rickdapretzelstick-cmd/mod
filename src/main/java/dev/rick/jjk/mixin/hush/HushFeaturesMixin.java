package dev.rick.jjk.mixin.hush;

import dev.rick.jjk.hush.Hush;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.Identifier;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.levelgen.feature.MonsterRoomFeature;
import net.minecraft.world.level.levelgen.placement.FeaturePlacer;
import net.minecraft.world.level.levelgen.placement.PlacedFeature;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Somebody built these too, whatever the game calls them: no monster rooms or wells in the Hush. (Each feature has its own seed: the rest stay put.) */
@Mixin(FeaturePlacer.class)
public abstract class HushFeaturesMixin {
    @Unique private static final Identifier JJK$WELL = Identifier.withDefaultNamespace("desert_well");
    @Shadow @Final private WorldGenLevel level;

    @Inject(method = "place(Lnet/minecraft/world/level/levelgen/placement/PlacedFeature;Lnet/minecraft/util/RandomSource;Lnet/minecraft/core/BlockPos;Z)Z", at = @At("HEAD"), cancellable = true)
    private void jjk$nothingBuilt(PlacedFeature placed, RandomSource random, BlockPos origin, boolean check, CallbackInfoReturnable<Boolean> cir) {
        if (!Hush.is(level.getLevel())) return;
        if (placed.feature().value() instanceof MonsterRoomFeature || placed.feature().unwrapKey().filter(k -> k.identifier().equals(JJK$WELL)).isPresent())
            cir.setReturnValue(false);
    }
}
