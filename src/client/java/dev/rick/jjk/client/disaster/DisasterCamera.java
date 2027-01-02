package dev.rick.jjk.client.disaster;

import dev.rick.jjk.client.camera.CameraDirector;
import dev.rick.jjk.client.camera.Shots;
import dev.rick.jjk.client.camera.Frame;
import dev.rick.jjk.core.combat.Combat;
import dev.rick.jjk.core.combat.CombatStatus;
import dev.rick.jjk.disaster.Act;
import dev.rick.jjk.disaster.Disaster;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

/** The first anybody ever sees of one of the three: up it, from the ground, and then its face. Once for each of them, and never again. */
public final class DisasterCamera {
    @Nullable private static Disaster by;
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

    private DisasterCamera() {}

    public static boolean active() {
        return by != null && CameraDirector.shots();
    }

    public static void tick(Minecraft mc) {
        LocalPlayer p = mc.player;
        Disaster now = null;
        var s = p == null || mc.level == null || !p.isAlive() ? null : Combat.stateOrNull(p);
        if (s != null && s.has(CombatStatus.TOYED)) for (Disaster e : mc.level.getEntitiesOfClass(Disaster.class, p.getBoundingBox().inflate(Disaster.SEES))) if (e.act() == Act.ENTER && e.watched() == p) now = e;
        if (now == null && by != null && p != null && by.isAlive() && active()) {
            Vec3 d = by.getEyePosition().subtract(p.getEyePosition());
            p.setYRot((float) (Mth.atan2(-d.x, d.z) * Mth.RAD_TO_DEG));
            p.setXRot((float) (-Mth.atan2(d.y, d.horizontalDistance()) * Mth.RAD_TO_DEG));
            p.setYHeadRot(p.getYRot());
            p.setOldPosAndRot();
        }
        by = now;
        if (now == null) fov = Float.NaN;
    }

    private static double go(double a, double b, double k) {
        return Mth.lerp(Shots.ease(Mth.clamp(k, 0, 1)), a, b);
    }

    private static double @Nullable [] shot() {
        Minecraft mc = Minecraft.getInstance();
        Disaster e = by;
        LocalPlayer p = mc.player;
        if (!active() || e == null || p == null) return null;
        float partial = mc.getDeltaTracker().getGameTimeDeltaPartialTick(false), t = e.into() + partial;
        double h = e.getBbHeight();
        Vec3 at = e.getPosition(partial), n = Shots.flatDir(at, p.getPosition(partial)), side = new Vec3(-n.z, 0, n.x);
        Frame f;
        if (t < 22) {
            double k = t / 22;
            fov = 46;
            f = Shots.place(at.add(0, h * go(0.12, 0.62, k), 0), at.add(n.scale(go(1.9, 2.7, k))).add(side.scale(go(0.9, 0.5, k))).add(0, h * go(0.10, 0.28, k), 0));
        } else {
            double k = (t - 22) / 30;
            fov = (float) go(44, 30, k);
            f = Shots.place(at.add(0, h * 0.88, 0), at.add(n.scale(go(2.9, 2.4, k))).subtract(side.scale(go(1.1, 0.35, k))).add(0, h * 0.66, 0));
        }
        return f.array();
    }
}
