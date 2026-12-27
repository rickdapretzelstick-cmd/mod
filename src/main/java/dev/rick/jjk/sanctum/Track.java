package dev.rick.jjk.sanctum;

import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;

/** Where somebody is through a scene: straight lines between marks. Two marks on one tick are a cut. */
public final class Track {
    private record Mark(float t, Vec3 at, float yaw) {}

    private final List<Mark> marks = new ArrayList<>();

    public Track mark(float t, double x, double z, float yaw) {
        return mark(t, x, 0, z, yaw);
    }

    public Track mark(float t, double x, double y, double z, float yaw) {
        marks.add(new Mark(t, new Vec3(x, y, z), yaw));
        return this;
    }

    private int before(float t) {
        int i = 0;
        while (i + 1 < marks.size() && marks.get(i + 1).t <= t) i++;
        return i;
    }

    public Vec3 at(float t) {
        int i = before(t);
        Mark a = marks.get(i);
        if (i + 1 == marks.size() || t <= a.t) return a.at;
        Mark b = marks.get(i + 1);
        return a.at.lerp(b.at, (t - a.t) / (b.t - a.t));
    }

    /** Turned over the first eight ticks after a mark (as a person does), not all the way to the next. */
    public float yaw(float t) {
        int i = before(t);
        Mark a = marks.get(i);
        if (i == 0 || marks.get(i - 1).t == a.t) return a.yaw;
        return Mth.rotLerp(Mth.clamp((t - a.t) / 8, 0, 1), marks.get(i - 1).yaw, a.yaw);
    }

    /** Whether they are somewhere else altogether between the two instants. */
    public boolean cut(float from, float to) {
        for (int i = 1; i < marks.size(); i++) {
            Mark b = marks.get(i);
            if (b.t > from && b.t <= to && marks.get(i - 1).t == b.t) return true;
        }
        return false;
    }
}
