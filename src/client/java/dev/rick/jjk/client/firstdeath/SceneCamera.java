package dev.rick.jjk.client.firstdeath;

import dev.rick.jjk.client.camera.CameraDirector;
import dev.rick.jjk.client.camera.Frame;
import dev.rick.jjk.client.camera.ShotSequence;
import dev.rick.jjk.client.camera.Shots;
import dev.rick.jjk.client.fx.ScreenEffects;
import dev.rick.jjk.firstdeath.Staging;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import java.util.function.DoubleFunction;
import java.util.function.Supplier;

/**
 * The shots of a first death (docs/AWAKENING_SCENES.md), on the hero's screen only. They run on the scene's own clock, so a
 * cut always falls on its beat. Every camera stays on one side of the line between the two of them (whichever has the
 * room), and each shot whose own place has no clear view takes the other side, then one over the hero's shoulder. With
 * Reduced Camera Motion the whole scene is three still shots.
 */
public final class SceneCamera implements CameraDirector.Stage {
    @Nullable private static ShotSequence seq;
    @Nullable private static Staging s;
    private static int side = 1;
    private static float[] zoom = {};
    /** How far ahead of the hero nothing is in the way, up to 9. */
    private static double open = 9;
    @Nullable private static Vec3 foeLast;

    /** Works the cut list out for this scene, here. */
    static void begin(Staging staging) {
        s = staging;
        foeLast = null;
        Vec3 mid = s.spot(s.gap() / 2).add(0, 1.2, 0);
        Vec3 high = s.hero().add(0, 2.6, 0);
        open = Math.max(1.5, Shots.clearance(high, high.add(n().scale(9))) - 0.6);
        side = Shots.clearance(mid, mid.add(out(1, 6))) >= Shots.clearance(mid, mid.add(out(-1, 6))) - 0.5 ? 1 : -1;
        if (s.thought() == dev.rick.jjk.firstdeath.Thought.MIWA && Shots.clearance(mid, mid.add(out(-1, 4.5))) > 4) side = -1; // (the side she wears it on)
        seq = CameraDirector.reducedMotion() ? stills() : switch (s.thought()) {
            case GOJO -> gojo();
            case YUJI -> yuji();
            case HAKARI -> hakari();
            case YUTA -> yuta();
            case RYU -> ryu();
            case MIWA -> miwa();
        };
    }

    // ---------------------------------------------------------------- where things are now

    private static float now() {
        FirstDeathClient.View v = FirstDeathClient.own();
        return v == null ? 0 : v.t(Minecraft.getInstance().getDeltaTracker().getGameTimeDeltaPartialTick(false));
    }

    private static Vec3 n() {
        return s.dir();
    }

    private static Vec3 out(int which, double far) {
        return Shots.perpendicular(s.dir(), which).scale(far);
    }

    /** {@code far} blocks to the camera's side of the line. */
    private static Vec3 out(double far) {
        return out(side, far);
    }

    private static Vec3 h(double up) {
        return s.hero(now()).add(0, up, 0);
    }

    /** The attacker, {@code share} of the way up it, wherever it has got to. */
    private static Vec3 f(double share) {
        float t = now();
        if (t < s.release()) return foeLast = s.foe(t).add(0, s.height() * share, 0);
        Minecraft mc = Minecraft.getInstance();
        FirstDeathClient.View v = FirstDeathClient.own();
        Entity e = mc.level == null || v == null ? null : mc.level.getEntity(v.p.foe());
        if (e != null && !e.isRemoved()) foeLast = e.getPosition(mc.getDeltaTracker().getGameTimeDeltaPartialTick(false)).add(0, s.height() * share, 0);
        return foeLast == null ? s.foe(s.release()).add(0, s.height() * share, 0) : foeLast;
    }

    /** How big the attacker is, for framing it: 1 for someone's own size. */
    private static double big() {
        return Math.max(1, Math.max(s.height() / 1.9, s.width() / 1.2));
    }

    // ---------------------------------------------------------------- building shots

    /** A shot from {@code want} at {@code look}; which of its places it is taken from is settled when it starts. */
    private static DoubleFunction<Frame> shot(DoubleFunction<Vec3> look, DoubleFunction<Vec3> want) {
        int[] place = {-1};
        return k -> {
            Vec3 l = look.apply(k), w = want.apply(k);
            Vec3 mirror = w.subtract(Shots.perpendicular(n(), 1).scale(2 * w.subtract(s.hero()).dot(Shots.perpendicular(n(), 1))));
            Vec3 shoulder = h(1.8).subtract(n().scale(1.05)).add(out(1.3));
            if (place[0] < 0) {
                Vec3[] all = {w, mirror, shoulder};
                for (int i = 0; i < 3 && place[0] < 0; i++) if (Shots.clearance(l, all[i]) >= 0.72 * l.distanceTo(all[i])) place[0] = i;
                if (place[0] < 0) place[0] = 0;
            }
            return Shots.place(l, place[0] == 0 ? w : place[0] == 1 ? mirror : shoulder);
        };
    }

    /** The same shot with what it looks at {@code share} of the way from the middle of the picture to its right edge. */
    private static DoubleFunction<Frame> beside(double share, DoubleFunction<Frame> shot) {
        return k -> {
            Frame f = shot.apply(k);
            Vec3 to = f.look().subtract(f.pos()), flat = to.multiply(1, 0, 1).normalize();
            var win = Minecraft.getInstance().getWindow();
            double half = Math.tan(Math.toRadians(fovNow()) / 2) * win.getWidth() / Math.max(1, win.getHeight());
            return new Frame(f.pos(), f.look().add(new Vec3(flat.z, 0, -flat.x).scale(half * share * to.length())));
        };
    }

    private static DoubleFunction<Frame> hold(Supplier<Vec3> look, Supplier<Vec3> want) {
        return shot(k -> look.get(), k -> want.get());
    }

    private static final class Cuts {
        final ShotSequence q = new ShotSequence();
        final java.util.List<Float> lens = new java.util.ArrayList<>();
        double at;

        /** Holds {@code shot} until tick {@code until}, at {@code fov} degrees. */
        Cuts to(double until, float fov, DoubleFunction<Frame> shot) {
            if (until <= at) return this;
            q.then(shot, (until - at) * 50);
            lens.add((float) until);
            lens.add(fov);
            at = until;
            return this;
        }

        /** The end of every scene: in on the face, and through it, back into one's own eyes. */
        ShotSequence eyes(float fov, double from) {
            to(s.thought().length(s), fov, shot(k -> h(1.6), k -> {
                double in = Shots.ease(Math.max(0, (k - 0.35) / 0.65));
                return h(1.6).add(n().scale(Mth.lerp(in, from, 0.9))).add(out(Mth.lerp(in, 0.55, 0.05))).add(0, Mth.lerp(in, -0.1, 0.02), 0);
            }));
            zoom = new float[lens.size()];
            for (int i = 0; i < zoom.length; i++) zoom[i] = lens.get(i);
            return q;
        }
    }

    private static ShotSequence stills() {
        double len = s.thought().length(s), hit = s.release();
        return new Cuts().to(hit * 0.55, 55, hold(() -> h(1.3).lerp(f(0.6), 0.5), () -> h(1.5).lerp(f(0.6), 0.5).add(out(4.2 * big()))))
                .to(Math.min(len - 24, hit + 16), 60, hold(() -> h(1.2).lerp(s.foe(hit > 0 ? (float) hit - 1 : 0).add(0, s.height() / 2, 0), 0.5),
                        () -> h(1.9).lerp(s.foe((float) hit - 1), 0.5).add(out(6.5 * big()))))
                .eyes(55, 2.2);
    }

    // ---------------------------------------------------------------- the six

    /** Dead centre, perfectly level, and never faster than he walks. */
    private static ShotSequence gojo() {
        int contact = s.contact(), crush = s.crush();
        double low = Math.max(0, 1.0 - 0.55 * s.height());
        Cuts c = new Cuts()
                .to(Staging.STEP, 42, shot(k -> h(1.5).add(n().scale(0.72)), k -> h(1.5).add(n().scale(0.72)).add(out(2.35 * Math.sqrt(big()) - 0.2 * k))))
                .to(Staging.WALK, 46, shot(k -> h(1.45), k -> h(1.5).add(n().scale(s.gap() + s.width() / 2 + 1.25)).add(out(1.55 * big()))));
        if (s.surface() < Staging.FLOOR) {
            c.to(contact - 7, 50, shot(k -> h(0.95).lerp(f(0.5), 0.5), k -> h(1.0).lerp(f(0.5), 0.5).add(out(5.0 * big()))));
        }
        return c.to(s.press(0) - 7, 52, shot(k -> f(0.6).subtract(n().scale(0.2)), k -> h(1.75).subtract(n().scale(0.9)).add(out(1.75 * Math.sqrt(big())))))
                .to(s.press(1) + 5, 46, shot(k -> f(0.52).subtract(n().scale(0.85)).add(0, low, 0), k -> f(0.55).subtract(n().scale(1.5)).add(out((3.6 + 1.2 * low - 0.35 * k) * big())).add(0, low, 0)))
                .to(crush - 2, 40, shot(k -> h(1.6), k -> h(1.6).add(n().scale(0.98)).add(out(0.62 - 0.08 * k))))
                .to(crush + 13, 58, shot(k -> s.foe(crush - 1).add(0, s.height() * 0.5, 0).subtract(n().scale(0.8)),
                        k -> s.foe(crush - 1).add(0, 1.3, 0).subtract(n().scale(3.4 + 0.4 * k)).add(out(4.8 * big()))))
                .eyes(50, 1.9);
    }

    /** Close, low, hard cuts: a brawl. */
    private static ShotSequence yuji() {
        return new Cuts()
                .to(14, 52, shot(k -> h(1.45).add(n().scale(0.5)), k -> h(1.5).add(n().scale(0.3)).add(out(2.0 - 0.2 * k))))
                .to(23, 60, shot(k -> h(0.75), k -> s.foe(0).add(n().scale(0.5 + s.width() / 2)).add(out(0.55 + s.width() * 0.4)).add(0, 0.28, 0)))
                .to(43, 44, shot(k -> h(1.12).add(n().scale(0.1)), k -> h(1.12).add(n().scale(0.45)).add(out(1.85 - 0.35 * k))))
                .to(74, 52, shot(k -> h(1.2).lerp(s.foe(43).add(0, s.height() * 0.6, 0), 0.6), k -> h(1.0).lerp(s.foe(43), 0.6).add(out((4.4 - 0.7 * k) * big())).add(0, 0.9, 0)))
                .to(98, 62, shot(k -> h(1.3).add(n().scale(0.8 * open)), k -> h(1.7).subtract(n().scale(3.4)).add(out(2.6))))
                .eyes(50, 2.0);
    }

    /** Snap zooms on the beat: a game show. */
    private static ShotSequence hakari() {
        return new Cuts()
                .to(9, 60, shot(k -> h(1.55), k -> h(1.5).add(n().scale(0.95)).add(out(1.0 - 0.15 * Shots.ease(k * 3)))))
                .to(20, 54, beside(0.5, shot(k -> h(1.25), k -> h(1.35).add(n().scale(1.15)).add(out(2.6 - 0.2 * k)))))
                .to(34, 48, beside(0.5, shot(k -> h(1.35), k -> h(1.35).add(n().scale(1.05)).add(out(2.0 - 0.15 * k)))))
                .to(56, 42, beside(0.52, shot(k -> h(1.45), k -> h(1.42).add(n().scale(1.1)).add(out(1.6 - 0.15 * k)))))
                .to(80, 34, beside(0.54, shot(k -> h(1.55), k -> h(1.5).add(n().scale(1.2)).add(out(1.35 - 0.12 * k)))))
                .to(93, 66, shot(k -> h(1.2).lerp(f(0.5), 0.35), k -> h(0.7).add(n().scale(0.8)).add(out((4.4 + 0.5 * k) * big()))))
                .to(107, 54, shot(k -> h(1.25).lerp(f(0.6), 0.5), k -> h(0.75).lerp(f(0.3), 0.4).add(out((2.7 - 0.25 * k) * big()))))
                .to(126, 60, shot(k -> h(1.2).add(n().scale(1.6 + 2.5 * k)), k -> h(0.8).subtract(n().scale(1.7)).add(out(3.0))))
                .eyes(50, 2.1);
    }

    /** Low, looking up, things coming in from outside the frame: horror, then tenderness. */
    private static ShotSequence yuta() {
        return new Cuts()
                .to(20, 52, shot(k -> h(1.7), k -> h(0.55).add(n().scale(1.05)).add(out(1.25 - 0.15 * k))))
                .to(38, 54, shot(k -> f(0.55), k -> h(1.75).subtract(n().scale(1.2)).add(out(-1, 1.15))))
                .to(55, 68, shot(k -> h(2.5 + 0.3 * k).subtract(n().scale(0.5)), k -> h(0.35).add(n().scale(1.7)).add(out(2.3))))
                .to(66, 62, shot(k -> h(1.4 + 1.6 * Shots.ease(k)).add(n().scale(1.4)), k -> h(1.0).add(n().scale(0.9)).add(out(6.2 * big()))))
                .to(86, 62, shot(k -> f(0.5).add(0, 0.5, 0).subtract(n().scale(1.1)), k -> s.foe(80).add(0, -0.4 + 1.2 * k, 0).subtract(n().scale(0.6)).add(out(6.4 * big()))))
                .to(114, 60, shot(k -> s.foe(94).add(0, 1.4 + 0.45 * Math.max(0, s.foe(Math.min(94, now())).y - s.foe(94).y), 0), k -> s.foe(94).add(0, 0.55, 0).subtract(n().scale(1.4)).add(out((5.6 + 0.3 * k) * big()))))
                .to(136, 46, shot(k -> h(1.75).add(n().scale(0.65)).add(out(1, 0.7)), k -> h(1.5).add(n().scale(3.5 - 0.35 * k)).add(out(1, -1.25))))
                .eyes(48, 1.8);
    }

    /** Far back, a tiny figure and an enormous sky: scale. */
    private static ShotSequence ryu() {
        return new Cuts()
                .to(14, 54, shot(k -> h(1.35).add(n().scale(0.5)), k -> h(0.7).add(n().scale(1.0)).add(out(2.3 - 0.15 * k))))
                .to(45, 48, shot(k -> h(1.45), k -> h(1.3).add(n().scale(0.6)).add(out(2.5 - 0.5 * k))))
                .to(62, 62, shot(k -> h(1.0 + 0.25 * open).add(n().scale(0.6 * open)), k -> h(1.2 + 0.35 * open).add(n().scale(0.45 * open)).add(out(6 + 1.4 * open + 1.0 * k))))
                .to(86, 66, shot(k -> h(1.4), k -> s.foe(0).add(0, 1.9, 0).add(n().scale(3.2)).add(out(2.9 * big()))))
                .to(110, 66, shot(k -> h(1.0).add(n().scale(open)), k -> h(6.5 + 0.8 * k).subtract(n().scale(5.5)).add(out(3.5))))
                .eyes(54, 2.0);
    }

    /** One flat side view, held far too long: silence. */
    private static ShotSequence miwa() {
        Supplier<Vec3> mid = () -> s.foe(0).add(0, Math.max(1.0, s.height() * 0.5), 0);
        DoubleFunction<Frame> flat = hold(mid, () -> mid.get().add(out(5.2 * big())));
        return new Cuts()
                .to(26, 50, flat)
                .to(39, 38, shot(k -> h(0.86).add(n().scale(0.3)), k -> h(0.95).add(n().scale(0.75)).add(out(1.75 - 0.15 * k))))
                .to(66, 50, hold(mid, () -> mid.get().add(out(5.2 * big()))))
                .to(Staging.CLICK, 40, shot(k -> h(1.38), k -> h(1.3).add(n().scale(2.0 - 0.15 * k)).add(out(0.85))))
                .to(s.release() + 4, 44, shot(k -> mid.get().add(n().scale(0.5)), k -> mid.get().add(n().scale(0.5)).add(out((4.6 - 0.35 * k) * big()))))
                .eyes(48, 1.9);
    }

    // ---------------------------------------------------------------- the stage

    @Override
    public double[] apply(Vec3 pos, float yaw, float pitch) {
        if (!FirstDeathClient.filming() || seq == null) return null;
        Frame f = seq.at(now() * 50.0);
        if (f == null) return null;
        double[] r = f.array();
        if (!CameraDirector.reducedMotion()) {
            // A blow is felt through the picture, as little as it takes.
            float p = Minecraft.getInstance().getDeltaTracker().getGameTimeDeltaPartialTick(false);
            r[3] += ScreenEffects.yawOffset(p) * 0.6;
            r[4] += ScreenEffects.pitchOffset(p) * 0.6;
        }
        return r;
    }

    @Override
    public boolean last() {
        return FirstDeathClient.filming();
    }

    @Override
    public float fov() {
        return FirstDeathClient.filming() && seq != null ? fovNow() : Float.NaN;
    }

    private static float fovNow() {
        float t = now();
        for (int i = 0; i + 1 < zoom.length; i += 2) if (t < zoom[i]) return zoom[i + 1];
        return zoom.length > 1 ? zoom[zoom.length - 1] : Float.NaN;
    }
}
