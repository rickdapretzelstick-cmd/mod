package dev.rick.jjk.client.bearer;

import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

import java.util.List;

/** The way it went, as something to be drawn along: where it is and which way it heads, so much of the way there. */
final class Path {
    private final Vec3[] at;
    /** How far it is to each of them. */
    private final double[] far;

    Path(List<Vec3> places) {
        at = places.toArray(Vec3[]::new);
        far = new double[at.length];
        for (int i = 1; i < at.length; i++) far[i] = far[i - 1] + at[i].distanceTo(at[i - 1]);
    }

    Vec3 from() {
        return at[0];
    }

    double length() {
        return far[far.length - 1];
    }

    /** Where it is, {@code q} of the way there. */
    Vec3 at(double q) {
        double d = Mth.clamp(q, 0, 1) * length();
        int i = 1;
        while (i < at.length - 1 && far[i] < d) i++;
        double piece = far[i] - far[i - 1];
        return piece < 1e-6 ? at[i] : at[i - 1].lerp(at[i], (d - far[i - 1]) / piece);
    }

    /** Which way it heads there, on the flat. */
    Vec3 way(double q) {
        double e = 0.35 / Math.max(0.7, length());
        Vec3 d = at(q + e).subtract(at(q - e)).multiply(1, 0, 1);
        return d.lengthSqr() < 1e-8 ? new Vec3(0, 0, 1) : d.normalize();
    }

    static Vec3 side(Vec3 way) {
        return new Vec3(-way.z, 0, way.x);
    }
}
