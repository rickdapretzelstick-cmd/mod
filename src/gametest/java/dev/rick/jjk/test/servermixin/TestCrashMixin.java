package dev.rick.jjk.test.servermixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import net.minecraft.gametest.framework.GameTestInfo;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;

/** An exception thrown inside a test fails that test, as on 26.3, instead of crashing the whole test server. */
@Mixin(GameTestInfo.class)
public abstract class TestCrashMixin {
    @Shadow
    public abstract void fail(Throwable error);

    @Shadow
    public abstract boolean isDone();

    @WrapMethod(method = "tick")
    private void jjk$failInsteadOfCrash(Operation<Void> op) {
        try {
            op.call();
        } catch (Throwable e) {
            dev.rick.jjk.JJK.LOGGER.error("Exception in test {}", ((GameTestInfo) (Object) this).getTestName(), e);
            if (!isDone()) fail(e);
            else dev.rick.jjk.JJK.LOGGER.error("Gametest framework error after a test finished", e);
        }
    }

    @org.spongepowered.asm.mixin.injection.Inject(method = "fail", at = @org.spongepowered.asm.mixin.injection.At("HEAD"))
    private void jjk$logFail(Throwable error, org.spongepowered.asm.mixin.injection.callback.CallbackInfo ci) {
        dev.rick.jjk.JJK.LOGGER.error("Test {} failed: {}", ((GameTestInfo) (Object) this).getTestName(), String.valueOf(error));
    }
}
