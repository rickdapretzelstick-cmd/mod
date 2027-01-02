package dev.rick.jjk.client.camera;

import dev.rick.jjk.bearer.Entrance;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

/** The pictures of an {@link Entrance}: it only has to be there; what makes it one is where it is seen from. */
public final class Entrances {
    /** What the last {@link #shot} is taken with (degrees). */
    public static float fov = 60;

    private Entrances() {}

    private static double go(double a, double b, double k) {
        return Mth.lerp(Shots.ease(Mth.clamp(k, 0, 1)), a, b);
    }

    /** {@code t} ticks in: it stands {@code at}, {@code high} blocks of it; they stand at {@code me}. {@code side} (1, -1): which shoulder of it is the nearer. */
    public static Frame shot(float t, Vec3 at, double high, Vec3 me, int side) {
        Vec3 n = Shots.flatDir(at, me), s = new Vec3(-n.z, 0, n.x).scale(side);
        // (Nobody holds it quite still.)
        Vec3 hand = s.scale(0.014 * Math.sin(t * 0.13)).add(0, 0.012 * Math.sin(t * 0.19 + 1), 0);
        Frame f;
        if (t < Entrance.HEARS) {
            // Somebody small; and a long way off, somebody's back.
            double k = t / Entrance.HEARS;
            fov = (float) go(46, 34, k);
            f = Shots.place(at.add(0, high * 0.62, 0), me.add(n.scale(go(5.6, 4.6, k))).add(s.scale(go(1.7, 1.2, k))).add(0, go(0.45, 1.15, k), 0).add(hand));
        } else if (t < Entrance.TURNS) {
            // Close behind its shoulder: it knows.
            double k = (t - Entrance.HEARS) / (Entrance.TURNS - Entrance.HEARS);
            fov = (float) go(44, 36, k);
            f = Shots.place(at.add(0, high * 0.84, 0), at.add(n.scale(go(3.0, 2.5, k))).add(s.scale(go(1.5, 0.9, k))).add(0, high * go(0.66, 0.76, k), 0).add(hand));
        } else if (t < Entrance.STANDS - 8) {
            // Its feet: round, and on, and on; and up the whole of it as it comes.
            double k = (t - Entrance.TURNS) / (Entrance.STANDS - 8 - Entrance.TURNS), up = Mth.clamp((k - 0.45) / 0.55, 0, 1);
            fov = (float) go(48, 56, k);
            f = Shots.place(at.add(0, high * go(0.10, 0.62, up), 0), at.add(n.scale(go(2.5, 3.3, k))).subtract(s.scale(go(1.7, 0.7, k))).add(0, go(0.22, 0.55, up), 0).add(hand));
        } else if (t < Entrance.SHOWS) {
            // What it thinks of them.
            double k = (t - Entrance.STANDS + 8) / (Entrance.SHOWS - Entrance.STANDS + 8);
            fov = (float) go(42, 31, k);
            f = Shots.place(at.add(0, high * 0.86, 0), at.add(n.scale(go(2.9, 2.3, k))).add(s.scale(go(0.7, 0.15, k))).add(0, high * go(0.72, 0.80, k), 0).add(hand));
        } else if (t < Entrance.LEAVES) {
            // All of it, from the ground, and back out of its way.
            double k = (t - Entrance.SHOWS) / (Entrance.LEAVES - Entrance.SHOWS), out = Math.min(1, (t - Entrance.SHOWS) / 6);
            // (Never from behind them, however near they have come: then it is a wider picture from nearer by.)
            double far = go(3.2, 5.6, out) - 0.5 * k, room = Math.max(2.6, Math.min(far, at.distanceTo(me) - 1.3)), half = Math.toRadians((go(68, 56, out) - 4 * k) / 2);
            fov = (float) Math.min(88, 2 * Math.toDegrees(Math.atan(Math.tan(half) * far / room)));
            f = Shots.place(at.add(0, high * 0.44, 0), at.add(n.scale(room)).add(s.scale(1.1 - 2.2 * k)).add(0, 0.28, 0).add(hand));
        } else {
            // Over their shoulder; and then it is their own eyes again.
            double k = (t - Entrance.LEAVES) / (Entrance.OVER - Entrance.LEAVES);
            fov = (float) go(56, 68, k);
            f = Shots.place(at.add(0, high * go(0.6, 0.8, k), 0), me.add(n.scale(go(2.3, 0.7, k))).add(s.scale(go(0.95, 0.1, k))).add(0, go(1.75, 1.72, k), 0));
        }
        return f;
    }
}
