package dev.rick.jjk.test.servermixin;

import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestInfo;
import net.minecraft.server.level.ServerLevel;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Boxes each test's plot in barriers once its structure is placed (1.20.1 clears the area as it places it). */
@Mixin(GameTestInfo.class)
public abstract class EncaseMixin {
    @Inject(method = "spawnStructure", at = @At("TAIL"))
    private void jjk$encase(BlockPos pos, int padding, CallbackInfo ci) {
        GameTestInfo self = (GameTestInfo) (Object) this;
        jjk$encase(self.getLevel(), self.getStructureBlockPos(), SKY.contains(self.getTestName().toLowerCase(java.util.Locale.ROOT)));
    }


    /** 26.3's tests that left the ceiling open (skyAccess), from tools/sky_access_tests_1201.py. */
    private static final java.util.Set<String> SKY = jjk$sky();

    private static java.util.Set<String> jjk$sky() {
        try (var in = EncaseMixin.class.getClassLoader().getResourceAsStream("jjk-test-sky-access.txt")) {
            if (in == null) throw new IllegalStateException("jjk-test-sky-access.txt missing");
            return java.util.Set.copyOf(new String(in.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8).lines()
                    .map(String::trim).filter(l -> !l.isEmpty()).toList());
        } catch (java.io.IOException e) {
            throw new java.io.UncheckedIOException(e);
        }
    }

    /**
     * 26.3 boxes every test's 8x8x8 plot in barriers (a floor under it, walls round it, a ceiling unless it has sky
     * access), so whatever a test knocks through its floor or flings at a wall stays in the plot. 1.20.1 doesn't: the
     * same box, in the helper's coordinates (relative 0,0,0 is the structure block).
     */
    private static void jjk$encase(ServerLevel level, BlockPos origin, boolean sky) {
        var barrier = net.minecraft.world.level.block.Blocks.BARRIER.defaultBlockState();
        for (int x = -1; x <= 8; x++) for (int y = -1; y <= 8; y++) for (int z = -1; z <= 8; z++) {
            boolean wall = x == -1 || x == 8 || z == -1 || z == 8 || y == -1;
            if (!wall && !(y == 8 && !sky)) continue;
            if (y == 8 && sky && !(x == -1 || x == 8 || z == -1 || z == 8)) continue;
            level.setBlock(origin.offset(x, y, z), barrier, net.minecraft.world.level.block.Block.UPDATE_CLIENTS);
        }
    }

}
