package dev.rick.jjk.client.curse;

import dev.rick.jjk.curse.Shaggy;
import dev.rick.jjk.curse.Shaggy.Mood;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

/** How the shaggy curse means to hold itself, whatever it is at ({@link ShaggyBody} makes of it what it can). */
final class ShaggyPoses {
    private ShaggyPoses() {}

    record Now(Mood mood, float t, boolean armed, float yaw, Vec3 speed, boolean ground) {}

    private static float hump(float t, float from, float to) {
        return t <= from || t >= to ? 0 : Mth.sin(Mth.PI * (t - from) / (to - from));
    }

    private static float ease(float t, float from, float to) {
        return KoBody.smooth((t - from) / (to - from));
    }

    static void pose(ShaggyBody b, Now n) {
        ShaggyBody.Goal g = b.goal;
        float t = n.t;
        // ---- Squatting there, its hands hanging in front of it, pleased with itself.
        java.util.Arrays.fill(g.hip, 0);
        java.util.Arrays.fill(g.body, 0);
        for (float[] w : g.wrist) java.util.Arrays.fill(w, 0);
        g.wide = 6.3f;
        g.ahead = 0;
        g.air = false;
        g.jaw = 0.12f + 0.55f * Math.max(0, b.drift(0.045f, 20) - 0.45f);
        g.looks = g.snap = g.trunk = g.turn = 1;
        g.stalk = g.squash = g.roll = g.sink = 0;
        for (int i = 0; i < 2; i++) {
            g.grip[i] = 1;
            g.curl[i] = 6;
            g.eyeX[i] = g.eyeY[i] = 0;
            g.lid[i] = 0.9f + 0.35f * b.drift(0.03f, 30 + i * 4);
            g.lidLow[i] = 0.9f;
        }
        g.hip[0] = 1.2f * b.drift(0.03f, 1);
        g.body[2] = 2.6f * b.drift(0.03f, 1.4f);
        g.hands(0.5f, -5.2f + 0.7f * b.breathing(), 9.2f);
        g.hand[0][1] += 0.9f * b.drift(0.05f, 5);
        g.hand[1][1] += 0.9f * b.drift(0.05f, 9);
        g.elbows(0.75f, -0.9f, 0.25f);
        // (It thinks of something funny.)
        float funny = Math.max(0, b.drift(0.017f, 40) - 0.62f) * 2.6f;
        g.body[0] += funny * 2.4f * Mth.sin(b.clock * 1.7f);
        g.jaw += funny * (0.35f + 0.3f * Mth.sin(b.clock * 1.7f));
        float yaw = n.yaw * Mth.DEG_TO_RAD;
        g.face.set(-Mth.sin(yaw), 0, Mth.cos(yaw));
        g.up.set(0, 1, 0);
        switch (n.mood) {
            case HOP -> hop(b, n, g, t);
            case RAKE -> rake(g, t);
            case CHOMP -> chomp(g, t);
            case GRAB -> grab(b, g, t);
            case HOLD -> hold(b, g, t);
            case ROLL -> roll(b, n, g, t);
            case DIZZY -> dizzy(b, n, g, t);
            case PLEAD -> plead(b, g, t);
            case REEL -> {
                float k = 1 - ease(t, 8, 24);
                g.body[0] = 15 * k;
                g.body[2] = 7 * k * b.drift(0.3f, 2);
                g.hip[2] = 2.5f * k;
                g.hands(7, 1 * k - 3, 4);
                g.grip[0] = g.grip[1] = 0.4f + 0.6f * (1 - k);
                g.curl[0] = g.curl[1] = -20 * k;
                wide(g, 1 + 0.9f * k);
                g.looks = 1 - 0.8f * k;
                g.jaw = 1.1f * k;
                g.trunk = 0.8f;
            }
            case MAIMED -> maimed(b, g, t);
            case FLEE -> flee(b, n, g);
            case PANT -> {
                // (Bent over its knees, all of it going up and down.)
                float k = ease(t, 0, 6) * (1 - ease(t, 30, 36)), breath = Mth.sin(t * 0.85f);
                g.body[0] = (17 + 6 * breath) * k;
                g.hip[1] -= (1.6f - 1.1f * breath) * k;
                g.jaw = (0.8f + 0.35f * breath) * k;
                wide(g, 1 - 0.45f * k);
                g.looks = 1 - 0.6f * k;
                g.trunk = 0.8f;
            }
            case DOWN -> down(b, n, g, t);
            default -> {}
        }
        if (!n.ground && !g.air && n.speed.y < -0.3) {
            g.air = true;
            g.feet(6, -9 + 2 * Mth.sin(t * 0.9f), 3);
            g.hands(9, 5, 3);
            wide(g, 1.9f);
        }
        if (!n.armed) {
            // What there is left of it is held against it.
            g.hand[1][0] = Mth.lerp(0.7f, g.hand[1][0], -1);
            g.hand[1][1] = -6;
            g.hand[1][2] = 6;
        }
    }

    private static void wide(ShaggyBody.Goal g, float k) {
        for (int i = 0; i < 2; i++) g.lid[i] = g.lidLow[i] = k;
    }

    private static void shake(ShaggyBody b, ShaggyBody.Goal g, float k) {
        g.body[2] += k * Mth.sin(b.clock * 4.3f);
        g.hip[0] += 0.16f * k * Mth.sin(b.clock * 4.0f);
        for (float[] h : g.hand) h[1] += 0.35f * k * Mth.sin(b.clock * 4.9f);
    }

    // ---------------------------------------------------------------- about

    private static void hop(ShaggyBody b, Now n, ShaggyBody.Goal g, float t) {
        float lands = Mood.HOP.lands;
        if (t < lands) {
            // All of it down onto its feet.
            float k = ease(t, 0, lands - 1);
            g.hip[1] = -2.3f * k;
            g.squash = 0.20f * k;
            g.body[0] = -9 * k;
            g.hands(5, -7, 4 - 7 * k);
            g.snap = 1.5f;
            wide(g, 0.75f);
            return;
        }
        air(b, n, g, t - lands);
    }

    private static void air(ShaggyBody b, Now n, ShaggyBody.Goal g, float t) {
        g.air = true;
        g.snap = 1.3f;
        float rise = Mth.clamp((float) n.speed.y / 0.35f, -1, 1), off = ease(t, 0, 2);
        // Its legs: pushed right out behind; hanging; and out in front again for the floor.
        g.feet(Mth.lerp(Math.max(0, rise), 6.2f, 3.6f), -7.0f - 7.5f * Math.max(0, rise) * off + 1.2f * Math.min(0, rise), 4.5f - 8 * Math.max(0, rise) * off);
        g.sole[0] = g.sole[1] = 60 * Math.max(0, rise) - 8 * Math.max(0, -rise);
        g.squash = -0.12f * off * Math.max(0, rise) + 0.02f;
        g.body[0] = -7 * rise;
        // (Its arms are up as it comes down.)
        g.hands(8.5f, 1.5f - 6.5f * rise, 3.5f);
        g.curl[0] = g.curl[1] = -16;
        g.grip[0] = g.grip[1] = 0.8f;
        wide(g, 1.25f - 0.35f * rise);
        g.jaw = 0.35f + 0.3f * Math.max(0, -rise);
    }

    // ---------------------------------------------------------------- its arms

    private static void rake(ShaggyBody.Goal g, float t) {
        g.snap = 1.5f;
        g.wide = 7.4f;
        g.ahead = 2.5f;
        g.hip[1] = -0.8f;
        g.jaw = 0.35f;
        for (int i = 0; i < 2; i++) {
            float at = i == 0 ? Mood.RAKE.lands : Shaggy.SECOND, d = t - at, m = i == 0 ? 1 : -1;
            if (d < -1.6f) {
                // Back and up, the whole of it turned after the hand.
                float e = ease(d, i == 0 ? -12 : -7, -3);
                g.hand(i, Mth.lerp(e, 1, 9.5f), Mth.lerp(e, -5, 5.5f), Mth.lerp(e, 9, -4.5f));
                g.curl[i] = -26 * e;
                g.grip[i] = 1.5f;
                g.body[1] += m * -30 * e;
                g.body[2] += m * 6 * e;
            } else if (d < 4) {
                // And across, its weight with it.
                float e = ease(d, -1.6f, 1.2f);
                g.hand(i, Mth.lerp(e, 6, -7.5f), Mth.lerp(e, 1, -4.5f), 11.5f);
                g.curl[i] = 22 * e;
                g.grip[i] = 3.2f;
                g.body[1] += m * 34 * e;
                g.body[0] = -9;
                g.hip[2] = -2.2f;
                g.trunk = 2.2f;
            }
        }
    }

    private static void chomp(ShaggyBody.Goal g, float t) {
        float lands = Mood.CHOMP.lands;
        g.snap = 1.6f;
        g.wide = 7.2f;
        g.ahead = 1.5f;
        if (t < lands - 2) {
            // It opens; and it goes on opening.
            float k = ease(t, 0, lands - 4);
            g.body[0] = 22 * k;
            g.hip[2] = 3.2f * k;
            g.jaw = 4.6f * k;
            g.hands(8, 2 * k - 3, 3 - 6 * k);
            g.curl[0] = g.curl[1] = -28 * k;
            g.stalk = -14 * k;
            wide(g, 1 + 0.9f * k);
        } else {
            float k = 1 - ease(t, lands + 7, lands + 17);
            g.trunk = 2.4f;
            g.body[0] = -25 * k;
            g.hip[2] = -4.5f * k;
            g.hip[1] = -1.2f * k;
            g.jaw = t < lands - 0.6f ? 4.6f : 0;
            g.hands(5, -5, 5 - 9 * k);
            g.squash = -0.04f * k;
            wide(g, t < lands ? 1.9f : 0.15f + 0.85f * (1 - k));
            // (And it chews.)
            g.jaw += 0.45f * hump(t, lands + 5, lands + 9) + 0.45f * hump(t, lands + 10, lands + 14);
        }
    }

    private static void grab(ShaggyBody b, ShaggyBody.Goal g, float t) {
        float lands = Mood.GRAB.lands, k = ease(t, 0, 10);
        g.snap = 1.4f;
        g.wide = 7.4f;
        g.jaw = 0.5f * k;
        if (t < lands - 2) {
            // Both of them out wide, and every claw of them open.
            g.hands(10.5f, 3.5f * k - 1, 2);
            g.elbows(1, 0.1f, -0.7f);
            g.curl[0] = g.curl[1] = -38 * k;
            g.body[0] = 9 * k;
            g.hip[2] = 2.4f * k;
            g.hip[1] = -1.4f * k;
            wide(g, 1 + 0.6f * k);
            for (int i = 0; i < 2; i++) g.hand[i][1] += 0.6f * k * Mth.sin(b.clock * 1.5f + i * 2);
        } else {
            float e = 1 - ease(t, lands + 8, lands + 18);
            g.hands(Mth.lerp(e, 1, -5.0f), Mth.lerp(e, -5, 0.5f), 12);
            g.curl[0] = g.curl[1] = 40 * e;
            g.grip[0] = g.grip[1] = 1 + 2 * e;
            g.body[0] = -13 * e;
            g.hip[2] = -3.5f * e;
            g.trunk = 2;
            wide(g, 1.3f);
        }
    }

    /** Somebody to stand behind. */
    private static void hold(ShaggyBody b, ShaggyBody.Goal g, float t) {
        g.snap = 1.7f;
        g.wide = 7.2f;
        g.hip[1] = -1.6f;
        g.hip[2] = 1.5f;
        g.body[0] = 3;
        // One hand on top of their head; the other one's claws at their throat.
        g.hand(0, -6.0f, 5.5f, 9.5f);
        g.hand(1, -4.5f, 0.2f, 9.5f);
        g.elbows(1, -0.1f, -0.2f);
        float squeeze = 0;
        for (int i = 1; i <= 3; i++) squeeze += hump(t, i * 13 - 4, i * 13 + 3);
        g.curl[0] = 26 + 24 * squeeze;
        g.curl[1] = 20 + 26 * squeeze;
        g.grip[0] = g.grip[1] = 2.2f;
        g.wrist[0][0] = 24;
        // (It looks about, each eye for itself: nobody is to come near.)
        g.looks = 0.25f;
        for (int i = 0; i < 2; i++) g.eyeY[i] = 34 * Mth.sin(b.clock * 0.23f + i * 2.2f);
        wide(g, 1.35f);
        g.jaw = 0.25f + 0.5f * squeeze;
        if (t > 42) {
            g.body[0] = 14;
            g.hands(-2, 4, 6);
        }
    }

    // ---------------------------------------------------------------- all of it at once

    private static void roll(ShaggyBody b, Now n, ShaggyBody.Goal g, float t) {
        float lands = Mood.ROLL.lands;
        if (t < lands) {
            // Arms round its knees; rocking, once, twice.
            float k = ease(t, 0, 6);
            g.hip[1] = -2.2f * k;
            g.squash = 0.10f * k;
            g.body[0] = 13 * hump(t, 2, 8) - 10 * hump(t, 7, 11) + 24 * ease(t, 10, 14);
            g.hands(Mth.lerp(k, 1, 2.5f), -7, Mth.lerp(k, 9, 6.5f));
            g.curl[0] = g.curl[1] = 40 * k;
            g.stalk = -12 * k;
            g.snap = 1.5f;
            wide(g, 0.5f);
            return;
        }
        g.air = true;
        g.snap = 2;
        g.roll = 0.74f;
        g.sink = 0.20f - 0.10f * Math.abs(Mth.sin((t - lands) * 0.37f));
        g.feet(5.5f, -2.5f, 6.5f);
        g.sole[0] = g.sole[1] = -20;
        g.hands(1.5f, -8, 5.5f);
        g.curl[0] = g.curl[1] = 50;
        g.grip[0] = g.grip[1] = 2;
        g.stalk = -16;
        g.squash = 0.05f * Mth.sin((t - lands) * 0.74f);
        g.looks = 0;
        g.jaw = 0;
        wide(g, 0);
    }

    private static void dizzy(ShaggyBody b, Now n, ShaggyBody.Goal g, float t) {
        float up = ease(t, 42, 50);
        g.looks = 0.1f;
        for (int i = 0; i < 2; i++) {
            // (Round and round, and not together.)
            g.eyeY[i] = (1 - up) * 30 * Mth.sin(t * 0.55f + i * 2.6f);
            g.eyeX[i] = (1 - up) * 20 * Mth.cos(t * 0.55f + i * 2.6f);
        }
        wide(g, 1.5f - 0.5f * up);
        g.jaw = 1.3f * (1 - up);
        if (up < 0.35f) {
            Vector3f f = new Vector3f(g.face);
            g.air = true;
            g.turn = 1.5f;
            g.up.set(new Vector3f(f).negate().add(0, 0.18f, 0));
            g.face.set(new Vector3f(0, 1, 0).add(f.mul(0.18f)));
            g.sink = 0.33f * ease(t, 2, 6);
            float k = 1 - ease(t, 24, 40);
            for (int i = 0; i < 2; i++) {
                g.foot[i][0] = 7;
                g.foot[i][1] = -6.5f + 2.5f * Mth.sin(t * 0.8f + i * 2.5f) * (0.4f + 0.6f * k);
                g.foot[i][2] = 7;
                g.sole[i] = 12 * Mth.sin(t * 0.8f + i);
                g.hand(i, 9.5f, 3 + 3 * Mth.sin(t * 0.7f + i * 1.9f), 5 + 2 * Mth.cos(t * 0.6f + i));
                g.curl[i] = 16 * Mth.sin(t * 0.9f + i);
                g.grip[i] = 0.9f;
            }
            g.squash = 0.06f;
            return;
        }
        g.turn = 1.8f;
        g.squash = 0.10f * (1 - ease(t, 50, 56));
        // (It shakes its head, which is all of it.)
        g.body[1] = 20 * Mth.sin(t * 1.5f) * (1 - ease(t, 52, 60));
    }

    /** Its hands over its eyes, and very small. */
    private static void plead(ShaggyBody b, ShaggyBody.Goal g, float t) {
        float k = ease(t, 2, 9);
        g.hip[1] = -2.3f * k;
        g.squash = 0.10f * k;
        g.body[0] = -7 * k;
        g.hands(Mth.lerp(k, 0.5f, -0.6f), Mth.lerp(k, -5, 3.6f), Mth.lerp(k, 9, 7.5f));
        g.elbows(0.8f, -1, 0.1f);
        g.curl[0] = -4;
        // (That one is open.)
        g.curl[1] = -22;
        for (int i = 0; i < 2; i++) g.wrist[i][0] = 42 * k;
        g.lid[0] = g.lidLow[0] = 1 - k;
        g.lid[1] = 1 - 0.45f * k;
        g.lidLow[1] = 0.7f;
        g.jaw = 0;
        shake(b, g, 0.9f * k);
        // And it peeps.
        float peep = hump(t, 20, 32) + hump(t, 42, 56);
        g.hand[1][1] -= 2.4f * peep;
        g.lid[1] += 0.9f * peep;
        g.body[2] += 5 * peep;
    }

    // ---------------------------------------------------------------- when it isn't funny any more

    private static void maimed(ShaggyBody b, ShaggyBody.Goal g, float t) {
        float k = ease(t, 0, 3);
        g.snap = 1.6f;
        wide(g, 1 + 1.1f * k);
        g.stalk = -10 * k;
        g.jaw = (3.4f + 0.7f * Mth.sin(t * 1.9f)) * k * (1 - ease(t, 26, 34));
        // First it looks at where that was; and then it doesn't.
        g.looks = t < 14 ? 0 : 1;
        for (int i = 0; i < 2; i++) {
            g.eyeY[i] = t < 14 ? -40 : 0;
            g.eyeX[i] = t < 14 ? -24 : 0;
        }
        g.body[1] = t < 14 ? -18 * k : 0;
        g.body[0] = 10 * k;
        g.hip[2] = 2 * k;
        g.hand(0, -7, -2.5f, 8.5f);
        g.curl[0] = 20;
        shake(b, g, 2.0f * k);
    }

    private static void flee(ShaggyBody b, Now n, ShaggyBody.Goal g) {
        if (!n.ground) {
            air(b, n, g, 3);
            g.hand(0, 9, 5 + 3 * Mth.sin(b.clock * 1.4f), 2);
        } else {
            g.hip[1] = -1.8f;
            g.squash = 0.12f;
            g.body[0] = -8;
        }
        // (One eye ahead, and one behind.)
        g.looks = 0;
        g.eyeY[0] = 44 * Mth.sin(b.clock * 0.3f);
        g.eyeY[1] = -40;
        wide(g, 1.9f);
        g.jaw = 0.9f + 0.5f * Mth.sin(b.clock * 1.3f);
        g.snap = 1.5f;
    }

    private static void down(ShaggyBody b, Now n, ShaggyBody.Goal g, float t) {
        float k = ease(t, 0, 6), last = ease(t, 26, 42);
        g.trunk = 0.7f;
        g.hip[1] = -2.4f * k;
        g.squash = 0.06f + 0.20f * last;
        g.body[0] = 8 * k - 16 * last;
        g.body[2] = 9 * last;
        g.hands(8 - 2 * last, Mth.lerp(last, 2 * k, -9), 5);
        g.grip[0] = g.grip[1] = 0.5f;
        g.curl[0] = g.curl[1] = -24 * (1 - last);
        for (int i = 0; i < 2; i++) {
            g.lid[i] = g.lidLow[i] = Mth.lerp(last, 2, i == 0 ? 0.45f : 0.1f);
            g.eyeY[i] = i == 0 ? 24 * last : -30 * last;
            g.eyeX[i] = 20 * last;
        }
        g.looks = 1 - k;
        g.jaw = 2.8f * k * (1 - 0.5f * last);
        g.stalk = -12 * (1 - last) + 16 * last;
        shake(b, g, 2.4f * (1 - last));
    }
}
