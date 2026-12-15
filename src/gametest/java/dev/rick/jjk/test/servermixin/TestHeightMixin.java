package dev.rick.jjk.test.servermixin;

import net.minecraft.gametest.framework.GameTestServer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.ModifyConstant;

/**
 * Tests start at y = 4, as on 26.3, not on 1.20.1's superflat surface (y = -60): they build their own floors, and a
 * domain sealed underneath or ground that must come back exactly needs room below and no real terrain in the way.
 */
@Mixin(GameTestServer.class)
public abstract class TestHeightMixin {
    @ModifyConstant(method = "startTests", constant = @Constant(intValue = -60))
    private int jjk$height(int y) {
        return 4;
    }
}
