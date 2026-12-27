package dev.rick.jjk.client.firstdeath;

import dev.rick.jjk.firstdeath.Staging;
import net.minecraft.util.Mth;

import java.util.List;

/** How dark the world is through each scene, for the pair in it (0 none, 1 only what is near is left). */
final class SceneScript {
    private SceneScript() {}

    /** Something the one whose moment it is says out loud. */
    record Said(int from, int to, String text) {}

    static List<Said> lines(Staging s) {
        return switch (s.thought()) {
            case GOJO -> List.of(new Said(-34, -4, "Don't let it touch me."), new Said(s.contact() + 3, s.press(1), "Oh. It can't."), new Said(s.crush() + 5, s.crush() + 26, "Huh. Easy."));
            case YUJI -> List.of(new Said(-26, 8, "Hit it back."), new Said(84, 122, "What was that?!"));
            case HAKARI -> List.of(new Said(-34, -4, "Bet everything."), new Said(50, 76, "Come on... come on...!"), new Said(Staging.REGROW + 4, Staging.PUNCH - 8, "I feel great!"));
            case YUTA -> List.of(new Said(-38, 0, "Don't leave me alone."), new Said(108, 146, "...You came back."));
            case RYU -> List.of(new Said(-34, 2, "Give it all I've got."), new Said(Staging.COMB + 4, Staging.COMB + 40, "Now that was a meal."));
            case MIWA -> List.of(new Said(-30, 4, "One breath..."), new Said(14, 34, "Draw."), new Said(Staging.CLICK + 6, Staging.CLICK + 46, "...Did I do that?"));
        };
    }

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
