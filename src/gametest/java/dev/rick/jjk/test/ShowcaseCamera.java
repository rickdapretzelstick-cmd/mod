package dev.rick.jjk.test;

import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

/**
 * A film camera for the presentation recording: instead of sitting right behind the player (where their body hides the
 * target), it orbits to one side and slightly ahead, looking at the point between the player and the action.
 */
public final class ShowcaseCamera {
    public static volatile boolean enabled;
    /** Angle around the player from straight behind (degrees, positive = to their right). */
    public static volatile float angle = 55;
    public static volatile float distance = 6.5f;
    public static volatile float height = 2.2f;
    /** How far ahead of the player the shot is centred. */
    public static volatile float lookAhead = 3f;

    /** How far above the ground, and to the player's right, the shot is centred. */
    public static volatile float lift = 1.1f, side;

    /** Holds the current shot still (for moves that cross the arena, like teleports). */
    public static volatile boolean frozen;

    /** 0..1 while a frame-stepped recording pins the sub-tick moment being drawn; -1 otherwise. */
    public static volatile float pinnedPartial = -1;

    /** Lets her own short cinematics take the picture while they run (as a player sees them). */
    public static volatile boolean cinematics;

    /** 0..1: how far the shot is centred toward whoever they are fighting (wherever they have been thrown); it backs off as the two part. */
    public static volatile float pair;

    @Nullable private static Vec3 smoothPos, smoothFocus;
    @Nullable private static double[] last;

    private ShowcaseCamera() {}

    public static void set(float angle, float distance, float height, float lookAhead) {
        ShowcaseCamera.angle = angle;
        ShowcaseCamera.distance = distance;
        ShowcaseCamera.height = height;
        ShowcaseCamera.lookAhead = lookAhead;
        lift = 1.1f;
        side = 0;
        enabled = true;
        frozen = false;
    }

    /** "angle distance height lookAhead [lift [side]]": a cut to that shot. */
    static void cut(String[] a) {
        set(Float.parseFloat(a[0]), Float.parseFloat(a[1]), Float.parseFloat(a[2]), Float.parseFloat(a[3]));
        if (a.length > 4) lift = Float.parseFloat(a[4]);
        if (a.length > 5) side = Float.parseFloat(a[5]);
        smoothPos = smoothFocus = null;
    }

    public static void off() {
        enabled = false;
        frozen = false;
        smoothPos = smoothFocus = null;
        last = null;
    }

    /** {x, y, z, yaw, pitch} for this frame, or null to leave the camera alone. */
    @Nullable
    public static double[] apply(float partial) {
        if (!enabled) return null;
        Minecraft mc = Minecraft.getInstance();
        Player p = mc.player;
        if (p == null || dev.rick.jjk.client.clash.ClashClient.playing() || dev.rick.jjk.client.cinematic.DomainCinematic.fullscreen()) return null;
        if (cinematics) {
            double[] own = dev.rick.jjk.client.fx.MiwaCamera.apply(p.getEyePosition(partial), p.getYRot(partial), p.getXRot(partial));
            if (own != null) return own;
        }
        if (frozen && last != null) return last;
        Vec3 base = p.getPosition(partial);
        float yaw = (float) Math.toRadians(p.getYRot(partial));
        Vec3 fwd = new Vec3(-Mth.sin(yaw), 0, Mth.cos(yaw));
        Vec3 right = new Vec3(-fwd.z, 0, fwd.x);
        Vec3 focus = base.add(fwd.scale(lookAhead)).add(right.scale(side)).add(0, lift, 0);
        double back = distance;
        if (pair > 0) {
            Vec3 foe = null;
            for (var e : mc.level.getEntitiesOfClass(dev.rick.jjk.entity.TrainingDummy.class, p.getBoundingBox().inflate(32))) {
                Vec3 at = e.getPosition(partial);
                if (foe == null || at.distanceTo(base) < foe.distanceTo(base)) foe = at;
            }
            if (foe != null) {
                focus = base.lerp(foe, pair).add(0, 1.1, 0);
                back += Math.max(0, foe.distanceTo(base) - 3) * 0.55;
            }
            smoothFocus = smoothFocus == null || smoothFocus.distanceTo(focus) > 14 ? focus : smoothFocus.lerp(focus, 0.2);
            focus = smoothFocus;
        } else {
            smoothFocus = null;
        }
        double a = Math.toRadians(angle);
        Vec3 dir = fwd.scale(-Math.cos(a)).add(right.scale(-Math.sin(a)));
        Vec3 pos = focus.add(dir.scale(back)).add(0, height, 0);
        smoothPos = smoothPos == null || smoothPos.distanceTo(pos) > 12 ? pos : smoothPos.lerp(pos, 0.25);
        Vec3 d = focus.subtract(smoothPos);
        float camYaw = (float) Math.toDegrees(Math.atan2(-d.x, d.z));
        float camPitch = (float) -Math.toDegrees(Math.atan2(d.y, Math.sqrt(d.x * d.x + d.z * d.z)));
        last = new double[] {smoothPos.x, smoothPos.y, smoothPos.z, camYaw, camPitch};
        return last;
    }
}
