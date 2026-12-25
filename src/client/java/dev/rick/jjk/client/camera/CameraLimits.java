package dev.rick.jjk.client.camera;

import net.minecraft.util.Mth;

/**
 * How far any effect may move a player's view, whatever asked for it (docs/CAMERA_PLAN.md). Three tiers: every hit, skills,
 * ultimates and finishers. Everything that shakes, tilts or zooms goes through here, so nothing can pass the table and
 * nothing adds up.
 */
public final class CameraLimits {
    /** Degrees of shake, by tier. */
    public static final float SHAKE_HIT = 0.4f, SHAKE_SKILL = 1.2f, SHAKE_ULTIMATE = 2f;
    /** Ticks of shake, by tier. */
    public static final int TICKS_HIT = 3, TICKS_SKILL = 8, TICKS_ULTIMATE = 12;
    /** Share of the field of view a hit and a skill may add or take. */
    public static final float ZOOM_HIT = 0.02f, ZOOM_SKILL = 0.06f;
    /** Degrees of tilt outside a shot. */
    public static final float TILT_SKILL = 1.5f;
    /** Blocks the third-person camera may sit further back than the player's own. */
    public static final float PULL = 4f;
    /** Degrees a second a shot may turn; faster than that it cuts. */
    public static final double TURN = 120;
    /** A shot's length, and the time between one's start and the next. */
    public static final double SHOT_MS = 2000, SHOT_EVERY_MS = 8000;

    private CameraLimits() {}

    /** Degrees of shake for an effect's own strength (up to 0.35: a hit; to 1: a skill; beyond: an ultimate). */
    public static float shake(float strength) {
        if (strength <= 0) return 0;
        if (strength <= 0.35f) return SHAKE_HIT * strength / 0.35f;
        if (strength <= 1f) return Mth.lerp((strength - 0.35f) / 0.65f, SHAKE_HIT, SHAKE_SKILL);
        return Mth.lerp(Math.min(1, (strength - 1f) / 0.5f), SHAKE_SKILL, SHAKE_ULTIMATE);
    }

    /** The longest a shake of that strength may last. */
    public static int shakeTicks(float strength, int wanted) {
        return Mth.clamp(wanted, 2, strength <= 0.35f ? TICKS_HIT : strength <= 1f ? TICKS_SKILL : TICKS_ULTIMATE);
    }

    /** Zooms asked for at once: the strongest in and the strongest out, never their sum. */
    public static float zoom(float... asked) {
        float in = 0, out = 0;
        for (float a : asked) {
            in = Math.min(in, a);
            out = Math.max(out, a);
        }
        return Mth.clamp(in + out, -ZOOM_SKILL, ZOOM_SKILL);
    }

    public static float tilt(float degrees) {
        return Mth.clamp(degrees, -TILT_SKILL, TILT_SKILL);
    }
}
