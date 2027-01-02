package dev.rick.jjk.client.bearer;

import dev.rick.jjk.bearer.FingerBearer;
import dev.rick.jjk.bearer.FingerBearer.Mood;
import dev.rick.jjk.client.camera.CameraDirector;
import dev.rick.jjk.client.camera.Frame;
import dev.rick.jjk.client.camera.Shots;
import dev.rick.jjk.core.combat.Combat;
import dev.rick.jjk.core.combat.CombatState;
import dev.rick.jjk.core.combat.CombatStatus;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

/**
 * While the Finger Bearer has its fun with you, it also has your eyes: its knuckles at the end of your nose, from the side; its face, laughing at
 * that; it standing at your back; your feet leaving the floor. Each of them once, the first time it does that to you, only while you can do nothing anyway
 * (the server says when: TOYED), and not at all with camera work turned down. Then you have your own back, and are looking at it.
 */
public final class BearerCamera {
    @Nullable private static FingerBearer by;
    private static Mood mood = Mood.WATCH;
    private static float fov = Float.NaN;

    public static final CameraDirector.Stage STAGE = new CameraDirector.Stage() {
        @Override
        public double[] apply(Vec3 pos, float yaw, float pitch) {
            return shot();
        }

        @Override
        public boolean last() {
            return true;
        }

        @Override
        public float fov() {
            return active() ? fov : Float.NaN;
        }
    };

    private BearerCamera() {}

    public static boolean active() {
        return by != null && CameraDirector.shots();
    }

    public static void tick(Minecraft mc) {
        LocalPlayer p = mc.player;
        FingerBearer now = null;
        CombatState s = p == null || mc.level == null || !p.isAlive() ? null : Combat.stateOrNull(p);
        boolean toy = s != null && s.has(CombatStatus.TOYED);
        if (toy || s != null && s.has(CombatStatus.GRABBED)) for (FingerBearer e : mc.level.getEntitiesOfClass(FingerBearer.class, p.getBoundingBox().inflate(16))) {
            if (e.watched() != p) continue;
            Mood m = e.mood();
            if (m == Mood.CATCH) holds(p, e);
            if (toy) now = e;
        }
        if (now == null && by != null && p != null && by.isAlive() && mood != Mood.LOOM && active()) {
            // (Back behind their own eyes, it is what they are looking at. Unless it was at their back: that they can find out for themselves.)
            Vec3 d = head(by, 1).subtract(p.getEyePosition());
            p.setYRot((float) (Mth.atan2(-d.x, d.z) * Mth.RAD_TO_DEG));
            p.setXRot((float) (-Mth.atan2(d.y, d.horizontalDistance()) * Mth.RAD_TO_DEG));
            p.setYHeadRot(p.getYRot());
            p.setOldPosAndRot();
        }
        // (Your own heart.)
        if (now != null && active() && now.into() % 11 == 5) mc.level.playLocalSound(p.getX(), p.getEyeY(), p.getZ(), dev.rick.jjk.registry.ModSounds.get("miwa_abs_pulse"), net.minecraft.sounds.SoundSource.PLAYERS, 0.8f, 0.85f, false);
        by = now;
        if (now != null) mood = now.mood();
        else fov = Float.NaN;
    }

    /** In its hand, and nowhere else. */
    private static void holds(LocalPlayer p, FingerBearer e) {
        int t = e.into();
        if (t < 2 || t >= FingerBearer.DROPS) return;
        p.setDeltaMovement(Vec3.ZERO);
        Vec3 go = e.hangs(t).subtract(p.position());
        p.move(MoverType.SELF, go.length() > 0.6 ? go.scale(0.6 / go.length()) : go);
        p.setDeltaMovement(Vec3.ZERO);
        p.resetFallDistance();
    }

    private static Vec3 head(FingerBearer e, float partial) {
        return e.getPosition(partial).add(0, 2.08, 0);
    }

    /** From {@code a} at 0 to {@code b} at 1, and no further. */
    private static double go(double a, double b, double k) {
        return Mth.lerp(Shots.ease(Mth.clamp(k, 0, 1)), a, b);
    }

    @Nullable
    private static double[] shot() {
        Minecraft mc = Minecraft.getInstance();
        FingerBearer e = by;
        LocalPlayer p = mc.player;
        if (!active() || e == null || p == null || mood == Mood.CATCH && e.into() >= FingerBearer.DROPS) return null;
        float partial = mc.getDeltaTracker().getGameTimeDeltaPartialTick(false), t = e.into() + partial;
        Vec3 feet = p.getPosition(partial), eye = p.getEyePosition(partial), head = head(e, partial), n = Shots.flatDir(head, eye), right = new Vec3(-n.z, 0, n.x);
        Frame f = switch (mood) {
            case STOP -> t < 13 ? side(eye, n, right, go(0, 1, (t - 4) / 9), 36) : face(eye, head, n, right, (t - 13) / 18);
            case POKE -> t < 13 ? side(eye.add(0, -0.25, 0), n, right, go(0, 1, (t - 3) / 10), 46) : face(eye, head, n, right, (t - 13) / 8);
            case LOOM -> {
                // (Your face; and what is behind it.)
                double k = (t - 3) / 30;
                fov = (float) go(56, 38, k);
                yield Shots.place(eye.lerp(head, go(0.35, 0.6, k)), eye.add(n.scale(go(2.3, 1.9, k))).add(right.scale(go(1.25, 0.95, k))).add(0, -0.2, 0));
            }
            case CATCH -> {
                if (t < 9) {
                    // Its fingers, going round your arm.
                    double k = t / 9;
                    fov = (float) go(50, 40, k);
                    Vec3 at = e.getPosition(partial).add(n.scale(0.80)).add(right.scale(0.23)).add(0, 1.62, 0);
                    yield Shots.place(at, at.add(right.scale(1.25 - 0.15 * k)).add(n.scale(0.25)).add(0, 0.12, 0));
                }
                if (t < FingerBearer.UP) {
                    // Your feet.
                    fov = 48;
                    Vec3 floor = new Vec3(feet.x, e.getY(), feet.z);
                    yield Shots.place(floor.add(0, 0.32 + 0.2 * go(0, 1, (t - 10) / 8), 0), floor.add(right.scale(1.9)).add(n.scale(0.9)).add(0, 0.22, 0));
                }
                if (t < FingerBearer.SHAKES) {
                    double k = (t - FingerBearer.UP) / (FingerBearer.SHAKES - FingerBearer.UP);
                    fov = 58;
                    Vec3 mid = feet.add(0, 0.7, 0).lerp(head, 0.5);
                    yield Shots.place(mid, mid.add(right.scale(3.0 - 0.3 * k)).add(n.scale(0.6 - 0.9 * k)).add(0, -0.7, 0));
                }
                if (t < 37) yield face(eye, head, n, right.scale(-0.25), (t - FingerBearer.SHAKES) / 10);
                // And its other hand.
                fov = 56;
                Vec3 mid = feet.add(0, 0.9, 0).lerp(head, 0.55);
                yield Shots.place(mid, mid.add(right.scale(-2.6)).subtract(n.scale(0.5)).add(0, -0.35, 0));
            }
            default -> {
                double k = (t - 4) / 32, far = eye.distanceTo(head);
                if (far < FingerBearer.ARM + 1) yield face(eye, head, n, right.scale(-0.6), k);
                // Past your shoulder, and nearer and nearer, without anybody having moved.
                fov = (float) go(50, Mth.clamp(2 * Math.toDegrees(Math.atan(0.75 / far)), 9, 36), k);
                yield Shots.place(head.add(0, -0.15, 0), eye.add(n.scale(go(1.5, -0.9, k))).subtract(right.scale(go(1.0, 0.5, k))).add(0, 0.05, 0));
            }
        };
        // (Nobody is holding it still.)
        double a = (mc.level.getGameTime() % 100000 + partial) * 0.9, by = 0.006;
        return new Frame(f.pos().add(Math.sin(a) * by, Math.sin(a * 1.37 + 1) * by, Math.cos(a * 0.83) * by), f.look()).array();
    }

    /** What is at the end of your nose. */
    private static Frame side(Vec3 eye, Vec3 n, Vec3 right, double k, float wide) {
        fov = (float) Mth.lerp(k, wide + 8, wide);
        Vec3 at = eye.subtract(n.scale(0.32));
        return Shots.place(at, at.add(right.scale(-1.75 + 0.15 * k)).add(n.scale(0.25)).add(0, -0.06, 0));
    }

    /** It, looking down at you, closer and closer; from that side of you where none of its arms is in the way. */
    private static Frame face(Vec3 eye, Vec3 head, Vec3 n, Vec3 right, double k) {
        fov = (float) go(58, 36, k);
        return Shots.place(head.add(0, -0.06, 0), eye.subtract(n.scale(0.36)).add(right.scale(0.42)).add(0, -0.12, 0));
    }
}
