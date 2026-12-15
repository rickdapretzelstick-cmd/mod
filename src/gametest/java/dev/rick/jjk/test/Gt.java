package dev.rick.jjk.test;

import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.phys.AABB;

import java.util.Objects;

/** The 26.3 gametest helpers 1.20.1's {@link GameTestHelper} lacks. */
public final class Gt {
    private Gt() {}

    public static <T> void assertValueEqual(GameTestHelper h, T actual, T expected, String name) {
        if (!Objects.equals(actual, expected)) h.fail(name + ": expected " + expected + ", got " + actual);
    }

    /** The block entity at a position relative to the test, as the given type. */
    public static <T extends net.minecraft.world.level.block.entity.BlockEntity> T be(GameTestHelper h, net.minecraft.core.BlockPos pos, Class<T> type) {
        return type.cast(h.getBlockEntity(pos));
    }

    /**
     * The test's area (the 8x8x8 empty structure), in world coordinates. Worked out from the test's position: 1.20.1's own
     * bounds come from the structure block, which a test's floor can overwrite.
     */
    public static AABB bounds(GameTestHelper h) {
        return new AABB(h.absolutePos(net.minecraft.core.BlockPos.ZERO), h.absolutePos(new net.minecraft.core.BlockPos(8, 8, 8)));
    }
}
