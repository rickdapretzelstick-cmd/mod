package dev.rick.jjk.test.mixin;

import java.util.List;
import java.util.concurrent.locks.LockSupport;
import java.util.function.BooleanSupplier;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.injector.v2.WrapWithCondition;
import org.slf4j.Logger;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import dev.rick.jjk.test.daemon.TestDaemon;
import net.minecraft.gametest.framework.GameTestBatch;
import net.minecraft.gametest.framework.GameTestServer;
import net.minecraft.gametest.framework.MultipleTestTracker;

/**
 * Keeps the game test server alive as the warm test daemon when {@code -Djjk.testd.port} is set
 * (docs/FAST_TEST_PROMPT.md). Without it every hook below is a no-op and the server runs and halts as before.
 */
@Mixin(GameTestServer.class)
public abstract class TestDaemonMixin {
    @Shadow private List<GameTestBatch> testBatches;

    /** Start empty: the daemon's warm-up is only the boot; tests run on request. */
    @Inject(method = "initServer", at = @At("RETURN"))
    private void jjk$daemonInit(CallbackInfoReturnable<Boolean> cir) {
        if (!TestDaemon.ENABLED) return;
        testBatches = List.of();
        TestDaemon.listen();
    }

    /** Never treat the (empty) vanilla run as finished, so the server never halts. */
    @WrapOperation(method = "tickServer",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/gametest/framework/MultipleTestTracker;isDone()Z"))
    private boolean jjk$neverDone(MultipleTestTracker tracker, Operation<Boolean> original) {
        return !TestDaemon.ENABLED && original.call(tracker);
    }

    /** No progress-bar log lines every 20 ticks while idling. */
    @WrapWithCondition(method = "tickServer",
            at = @At(value = "INVOKE", target = "Lorg/slf4j/Logger;info(Ljava/lang/String;Ljava/lang/Object;)V"))
    private boolean jjk$quiet(Logger logger, String msg, Object arg) {
        return !TestDaemon.ENABLED;
    }

    @Inject(method = "tickServer", at = @At("TAIL"))
    private void jjk$daemonTick(BooleanSupplier hasTime, CallbackInfo ci) {
        if (TestDaemon.ENABLED) TestDaemon.tick((GameTestServer) (Object) this);
    }

    /** The test server never sleeps between ticks; the idle daemon does, so it doesn't spin a core. */
    @Inject(method = "waitUntilNextTick", at = @At("HEAD"))
    private void jjk$idleSleep(CallbackInfo ci) {
        if (TestDaemon.ENABLED && TestDaemon.idle()) LockSupport.parkNanos(20_000_000L);
    }
}
