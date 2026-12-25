package dev.rick.jjk.client.camera;

import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.function.DoubleFunction;

/**
 * A cut list: shots one after another on a clock, each joined to the last by a hard {@link Join#CUT} or an eased
 * {@link Join#MOVE}. A shot is a function of its own progress (0..1), so it can push in, drift or orbit while it holds.
 * With Reduced Camera Motion every join is a cut and every shot holds its middle frame.
 */
public final class ShotSequence {
    public enum Join { CUT, MOVE }

    private record Beat(DoubleFunction<Frame> shot, double ms, Join join, double joinMs) {}

    private final List<Beat> beats = new ArrayList<>();
    /** The last frame given out (its beat, its time): a view on a thrown body trails it instead of whipping round after it. */
    @Nullable private Frame last;
    private int lastBeat = -1;
    private double lastAt;

    /** Holds {@code shot} for {@code ms}, reached by {@code join} over {@code joinMs} (a cut ignores it). */
    public ShotSequence then(DoubleFunction<Frame> shot, double ms, Join join, double joinMs) {
        beats.add(new Beat(shot, Math.max(1, ms), join, joinMs));
        return this;
    }

    public ShotSequence then(DoubleFunction<Frame> shot, double ms) {
        return then(shot, ms, Join.CUT, 0);
    }

    public double length() {
        double t = 0;
        for (Beat b : beats) t += b.ms;
        return t;
    }

    /** Which beat plays at {@code t} ms (the last one holds past the end), or -1 if there are none. */
    public int beatAt(double t) {
        double at = 0;
        for (int i = 0; i < beats.size(); i++) {
            at += beats.get(i).ms;
            if (t < at) return i;
        }
        return beats.size() - 1;
    }

    /** Degrees between where two frames look. */
    private static double turn(Frame a, Frame b) {
        double dot = a.look().subtract(a.pos()).normalize().dot(b.look().subtract(b.pos()).normalize());
        return Math.toDegrees(Math.acos(Math.max(-1, Math.min(1, dot))));
    }

    /** The frame at {@code t} ms into the sequence, or null if it has no shots. */
    @Nullable
    public Frame at(double t) {
        Frame f = cutAt(t);
        if (f == null) return null;
        int beat = beatAt(t);
        double dt = t - lastAt;
        boolean on = last != null && !cut && dt >= 0 && dt < 250 && (beat == lastBeat || beats.get(beat).join == Join.MOVE);
        if (on) f = trail(last, f, CameraLimits.TURN * dt / 1000);
        last = f;
        lastBeat = beat;
        lastAt = t;
        return f;
    }

    /** {@code to}, turned at most {@code degrees} from the way {@code from} looks. */
    private static Frame trail(Frame from, Frame to, double degrees) {
        double turn = turn(from, to);
        if (turn <= degrees || turn < 1e-4 || turn > 179) return to;
        double w = Math.toRadians(turn), k = degrees / turn;
        Vec3 a = from.look().subtract(from.pos()).normalize(), d = to.look().subtract(to.pos());
        Vec3 dir = a.scale(Math.sin((1 - k) * w) / Math.sin(w)).add(d.normalize().scale(Math.sin(k * w) / Math.sin(w)));
        return new Frame(to.pos(), to.pos().add(dir.scale(d.length())));
    }

    /** Whether the frame just worked out had no time for its join and cut instead. */
    private boolean cut;

    @Nullable
    private Frame cutAt(double t) {
        cut = false;
        if (beats.isEmpty()) return null;
        boolean still = CameraDirector.reducedMotion();
        double start = 0;
        for (int i = 0; i < beats.size(); i++) {
            Beat b = beats.get(i);
            if (t < start + b.ms || i == beats.size() - 1) {
                double local = Math.max(0, t - start);
                double k = still ? 0.5 : Math.min(1, local / b.ms);
                Frame here = b.shot.apply(k);
                if (!still && i > 0 && b.join == Join.MOVE) {
                    Frame from = beats.get(i - 1).shot.apply(1);
                    // Slower if it has far to turn, and a cut if there is no time to turn gently.
                    // (Small turns never cut: a cut has to change the picture, or it reads as a jolt.)
                    double turn = turn(from, here), join = Math.max(b.joinMs, turn * 1.5 / CameraLimits.TURN * 1000);
                    if (turn < 30) join = Math.min(join, b.ms);
                    if (local < join && join <= b.ms) return from.lerp(here, Shots.ease(local / Math.max(1, join)));
                    cut = join > b.ms && lastBeat != i;
                }
                return here;
            }
            start += b.ms;
        }
        return null;
    }
}
