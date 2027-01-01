package dev.rick.jjk.yuji;

import net.minecraft.util.Mth;

/**
 * Where the shrine stands in its domain, and how much of it there is: right behind whoever opened it, square with the world,
 * its steps at their heels. Shared by the server (which makes it solid) and the client (which draws it). Sizes are in the
 * cubes it is carved from.
 */
public final class ShrineShape {
    private ShrineShape() {}

    /** Blocks to one of its cubes, in a domain of that radius. */
    public static float cell(double radius) {
        return (float) radius * 0.01f;
    }

    /** How far behind the domain's centre its middle is. */
    public static float back(double radius) {
        return (float) radius * 0.39f;
    }

    /** The way it faces: the nearest of the four sides of the world to where they looked. */
    public static float facing(float yaw) {
        return Mth.wrapDegrees(Math.round(yaw / 90f) * 90f);
    }

    /** Whether the block that far from the domain's anchor (the caster's feet) is filled by it. */
    public static boolean solid(int dx, int dy, int dz, double radius, float facing) {
        if (dy < 0) return false;
        float lx = -Mth.sin(facing * Mth.DEG_TO_RAD), lz = Mth.cos(facing * Mth.DEG_TO_RAD), cell = cell(radius);
        float x = Math.abs(dx * -lz + dz * lx) / cell, z = -(dx * lx + dz * lz + back(radius)) / cell, y = (dy + 0.5f) / cell, deep = Math.abs(z);
        // The stairs, the platform, the hall, and the two roofs with the upper floor between them.
        if (y < 8) return x <= 26 && deep <= 21 || x <= 8 && z < 0 && deep <= 25;
        if (y < 37) return x <= 22 && deep <= 18;
        if (y < 48) return x <= 33 - 1.6f * (y - 37) && deep <= 28 - 1.6f * (y - 37);
        if (y < 60) return x <= 15 && deep <= 10;
        return y < 75 && x <= 24 - 1.5f * (y - 60) && deep <= Math.max(2, 19 - 1.5f * (y - 60));
    }
}
