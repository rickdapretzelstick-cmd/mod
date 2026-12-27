package dev.rick.jjk.client.firstdeath;

import dev.rick.jjk.firstdeath.Staging;
import net.minecraft.util.Mth;

/** How dark the world is through each scene, for the pair in it (0 none, 1 only what is near is left). */
final class SceneScript {
    private SceneScript() {}

    static float dark(Staging s, float t) {
        // (Over their item: only the two of them, then whatever the scene starts with.)
        if (t < 0) return Mth.lerp(Mth.clamp(1 + t / 10, 0, 1), 0.95f, dark(s, 0));
        return switch (s.thought()) {
            case GOJO -> t < s.crush() ? 0.85f + 0.15f * s.pressed(t) : fade(1, t - s.crush(), 3);
            case YUJI -> t < 44 ? 0.6f + 0.4f * Mth.clamp((t - 24) / 16, 0, 1) : t < 74 ? 0.5f : fade(0.5f, t - 74, 6);
            case HAKARI -> t < 80 ? 0.85f + 0.15f * Mth.clamp((t - 50) / 20, 0, 1) : fade(1, t - 80, 2);
            case YUTA -> t < 56 ? 0.95f : t < 94 ? 0.5f : fade(0.5f, t - 94, 20);
            case RYU -> t < 48 ? 0.5f + 0.35f * Mth.clamp((t - 14) / 30, 0, 1) : fade(0.85f, t - 48, 1);
            case MIWA -> t < Staging.CLICK ? 0.8f : fade(0.8f, t - s.release(), 18);
        };
    }

    private static float fade(float from, float since, float over) {
        return from * (1 - Mth.clamp(since / over, 0, 1));
    }
}
