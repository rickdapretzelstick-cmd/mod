package dev.rick.jjk.client.fx;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import dev.rick.jjk.config.JJKConfig;
import org.jspecify.annotations.Nullable;

/**
 * A blow that stops the picture: what was on the screen at the contact stays there, in its own colours, and judders like a film caught in the
 * gate; hard at first, then less; and then everything goes on at once, with a kick. Only the world: what is drawn over it (the HUD) goes on.
 *
 * <p>Off with the Impact Frames setting; without the judder if the screen isn't to shake.
 */
public final class FreezeFrame {
    /** How long each jolt of it stands, in ms; and how long after the blow the picture is taken (by then the fist is all the way there, and its sparks are out). */
    private static final double JOLT = 30, AFTER = 62;

    @Nullable private static RenderTarget kept;
    private static boolean on, taken;
    private static long started;
    private static float weight;

    private FreezeFrame() {}

    /** {@code w}: 0.5 a flick, 1 a fist, 2 all there is. */
    public static void play(float w) {
        if (!JJKConfig.get().client.impactFrames) return;
        on = true;
        taken = false;
        started = FxClock.nanos();
        weight = Math.clamp(w, 0.3f, 2f);
    }

    public static void reset() {
        on = false;
    }

    /** The world has just been drawn into {@code main}. */
    public static void draw(RenderTarget main) {
        if (!on) return;
        double t = (FxClock.nanos() - started) / 1e6, lasts = 80 + 80 * weight;
        if (t < AFTER) return;
        if (t > lasts + AFTER || taken && (kept == null || kept.width != main.width || kept.height != main.height)) {
            on = false;
            ScreenEffects.shake(0.45f + 0.35f * weight, 9);
            return;
        }
        if (!taken) {
            if (kept == null || kept.width != main.width || kept.height != main.height) {
                if (kept != null) kept.destroyBuffers();
                kept = new TextureTarget("jjk freeze frame", main.width, main.height, main.getColorTexture().getFormat(), null);
            }
            copy(main, kept, 0, 0);
            taken = true;
        }
        copy(kept, main, 0, 0);
        JJKConfig.Client c = JJKConfig.get().client;
        if (!c.screenShake) return;
        // (Every jolt the other way from the last, and smaller. What it leaves bare at the edge is the picture where it was.)
        int n = (int) ((t - AFTER) / JOLT);
        double k = 1 - (t - AFTER) / lasts, far = main.height * 0.030 * weight * (0.25 + 0.75 * k) * c.screenShakeScale * (c.reducedShake ? 0.3 : 1);
        double a = (n % 2 == 0 ? 0 : Math.PI) + 0.9 * Math.sin(n * 2.4 + 0.5);
        copy(kept, main, (int) Math.round(far * Math.cos(a)), (int) Math.round(far * 0.8 * Math.sin(a)));
    }

    private static void copy(RenderTarget from, RenderTarget to, int x, int y) {
        RenderSystem.getDevice().createCommandEncoder().copyTextureToTexture(from.getColorTexture(), to.getColorTexture(), 0,
                Math.max(0, x), Math.max(0, y), Math.max(0, -x), Math.max(0, -y), from.width - Math.abs(x), from.height - Math.abs(y));
    }
}
