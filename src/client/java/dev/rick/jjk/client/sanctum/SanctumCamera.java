package dev.rick.jjk.client.sanctum;

import dev.rick.jjk.client.camera.CameraDirector;
import dev.rick.jjk.client.camera.Frame;
import dev.rick.jjk.client.camera.ShotSequence;
import dev.rick.jjk.sanctum.Stage;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.function.DoubleFunction;

/** The shots of a sanctum's scene, on the hero's screen only, on the scene's own clock: every cut is on its tick. */
public final class SanctumCamera implements CameraDirector.Stage {
    @Nullable private static Cut cut;

    /** A cut list being written: each shot runs from the last one's end to its own tick. */
    static final class Cut {
        private final Stage s;
        private final ShotSequence seq = new ShotSequence();
        private final List<float[]> lens = new ArrayList<>();
        private int at;

        Cut(Stage s) {
            this.s = s;
        }

        /** Until {@code tick}, with a lens of {@code fov} degrees; {@code shot} is given how far through itself it is. */
        void to(int tick, float fov, DoubleFunction<Frame> shot) {
            seq.then(shot, (tick - at) * 50.0);
            at = tick;
            lens.add(new float[] {tick, fov});
        }

        /** From one of the place's own spots, looking at another. */
        Frame f(Vec3 pos, Vec3 look) {
            return new Frame(s.at(pos), s.at(look));
        }

        /** The hero, now. */
        Vec3 me() {
            return s.sanctum().script.hero(SanctumClient.now());
        }
    }

    static void begin(Stage stage) {
        cut = new Cut(stage);
        Scene.of(stage.sanctum()).shots(cut);
    }

    @Override
    @Nullable
    public double[] apply(Vec3 pos, float yaw, float pitch) {
        if (cut == null || !SanctumClient.mine()) return null;
        float t = SanctumClient.now();
        Frame f = cut.seq.at(t * 50.0);
        if (f == null) return null;
        double[] r = f.array();
        float sway = CameraDirector.reducedMotion() ? 0 : Scene.of(cut.s.sanctum()).sway(t);
        r[1] += sway * 0.012 * Mth.sin(t * 0.55f);
        r[4] += sway * 0.25 * Mth.sin(t * 0.31f);
        return r;
    }

    @Override
    public boolean last() {
        return SanctumClient.mine();
    }

    @Override
    public float fov() {
        if (cut == null || !SanctumClient.mine()) return Float.NaN;
        float t = SanctumClient.now();
        for (float[] l : cut.lens) if (t < l[0]) return l[1];
        return cut.lens.getLast()[1];
    }
}
