package dev.rick.jjk.client.fx;

import dev.rick.jjk.client.camera.CameraDirector;
import dev.rick.jjk.client.camera.Frame;
import dev.rick.jjk.client.camera.Shots;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.function.DoubleFunction;

/**
 * The view of whoever's awakening it is that goes wrong ({@link BackfireFx}): from outside themselves, shot by shot, for as long as they
 * can do nothing about it anyway (rooted, and out of reach). While Ryu runs about on fire he steers, from behind. With camera work
 * turned down it is the ordinary view from behind throughout.
 */
public final class BackfireCamera {
    /** {@code to}: the tick it ends on. A shot of null: the player's own view, from behind. */
    private record Shot(int to, @Nullable DoubleFunction<Frame> how) {}

    private static final List<Shot> SHOTS = new ArrayList<>();
    private static long start = -1;
    private static Vec3 from = Vec3.ZERO, ahead = new Vec3(0, 0, 1), side = new Vec3(1, 0, 0);
    /** Where the last frame was, so that a long shot over broken ground doesn't jump. */
    private static double lift;

    private BackfireCamera() {}

    static void start(int kit, Vec3 look) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null) return;
        SHOTS.clear();
        start = mc.level.getGameTime();
        from = mc.player.position();
        ahead = look.multiply(1, 0, 1).normalize();
        side = Shots.perpendicular(ahead, 1);
        lift = 0;
        switch (kit) {
            case 0 -> sukuna();
            case 1 -> {
                shot(46, k -> look(1.35, feet(3.6 - 0.9 * k, 1.3, 0.4)));
                shot(64, k -> look(1.7, feet(3.2, 3.4, 0.9)));
                shot(100, k -> look(1.65, feet(3.2 - 0.3 * k, -1.2, 1.5)));
                // The cannon, and what is coming out of it.
                shot(124, k -> look(1.95, feet(2.3 - 0.3 * k, 1.1, 1.75 + 0.1 * k)));
                shot(9999, null);
            }
            case 2 -> {
                shot(44, k -> look(1.35, feet(3.4 - 0.8 * k, -1.0, 0.7)));
                shot(76, k -> orbit(1.4, 2.8 - 0.5 * k, 1.5, 0.5 + 1.1 * k));
                shot(100, k -> orbit(1.4, 2.1 - 0.5 * k, 1.9, 1.6 + 2.2 * k));
                shot(9999, k -> look(0.7, feet(2.6 + 1.2 * k, 1.6, 0.9 + 1.0 * k)));
            }
            case 3 -> {
                shot(22, k -> look(1.4, feet(2.9 - 0.4 * k, 1.1, 0.8)));
                shot(62, k -> look(2.2, feet(6.5, 2.2, 0.6)));
                shot(100, k -> at(from.add(ahead.scale(2.1)).add(0, 2.2, 0), from.add(ahead.scale(2.1)).add(side.scale(7.4 - 0.8 * k)).add(0, 1.6, 0)));
                // Up at her, past his shoulder.
                shot(146, k -> at(from.add(ahead.scale(4)).add(0, 2.3, 0), from.subtract(ahead.scale(1.7 - 0.5 * k)).add(side.scale(1.9)).add(0, 1.2, 0)));
                shot(170, k -> at(from.subtract(ahead.scale(2)).add(0, 1.6, 0), from.subtract(ahead.scale(1.5)).add(side.scale(-7.5)).add(0, 1.3, 0)));
                shot(9999, k -> look(0.9, feet(3.2 - 0.7 * k, -1.2, 0.5)));
            }
            case 4 -> {
                shot(34, k -> look(1.35, feet(3.0 - 0.6 * k, 0.9, 0.7)));
                shot(80, k -> at(from.add(ahead.scale(3.4)).add(0, 2.9, 0), from.subtract(ahead.scale(2.6 - 0.5 * k)).add(side.scale(1.5)).add(0, 1.3, 0)));
                // The last one, close; his face, already sure of it; and the click.
                shot(103, k -> at(from.add(ahead.scale(3.4)).add(side.scale(1.2)).add(0, 3.1, 0), from.add(side.scale(1.4 - 0.2 * k)).subtract(ahead.scale(0.6)).add(0, 2.4, 0)));
                shot(132, k -> look(1.6, feet(2.6, 0.7, 0.9)));
                shot(146, k -> at(from.add(ahead.scale(3.4)).add(side.scale(1.2)).add(0, 3.1, 0), from.add(side.scale(1.2)).subtract(ahead.scale(0.1)).add(0, 2.8, 0)));
                shot(9999, k -> look(1.2, feet(2.5 + 2.2 * k, -0.6, 1.2 + 0.8 * k)));
            }
            case 5 -> {
                shot(44, k -> look(1.2, feet(3.2 - 0.7 * k, 1.4, 1.1)));
                // Her hands on it.
                shot(72, k -> look(0.95, feet(1.9 - 0.15 * k, -0.9, 1.05)));
                shot(98, k -> look(1.2, feet(2.2, -1.2, 1.3)));
                shot(9999, k -> look(1.2, feet(2.5 + 1.4 * k, 1.2, 1.2 + 0.4 * k)));
            }
            default -> stop();
        }
    }

    /** Ryu's fire is out: round to the front, for the face of it. */
    static void out(Vec3 look) {
        Minecraft mc = Minecraft.getInstance();
        if (start < 0 || mc.level == null) return;
        SHOTS.clear();
        start = mc.level.getGameTime();
        ahead = look;
        side = Shots.perpendicular(ahead, 1);
        shot(9999, k -> look(1.6, feet(2.9 - 0.6 * k, 1.0, 1.6)));
    }

    private static void sukuna() {
        // The boy goes; somebody else opens his eyes. (Ticks as in SukunaOut.)
        shot(34, k -> look(1.4, feet(3.0 - 0.7 * k, -0.8, 0.5)));
        shot(62, k -> look(1.55, feet(1.9 - 0.2 * k, 0.6, 1.2)));
        shot(94, k -> look(1.4, feet(3.0 + 1.6 * k, 1.8, 0.5)));
        // From over it, so that each cut can be seen going all the way.
        shot(174, k -> high(from.add(ahead.scale(12)), from.subtract(ahead.scale(15 + 3 * k)).add(side.scale(9)), 19));
        shot(208, k -> at(from.subtract(ahead.scale(4)).add(0, 4.6, 0), from.add(ahead.scale(7.5 + 1.5 * k)).add(side.scale(2.5)).add(0, 1.1, 0)));
        shot(268, k -> high(from, around(33 + 4 * k, 0.6 + 0.75 * k), 24));
        shot(300, k -> look(1.7, feet(3.4 - 0.5 * k, -1.2, 0.6)));
        shot(330, k -> high(from, around(38, 2.4 + 0.4 * k), 27));
        // Open.
        shot(360, k -> look(1.4, feet(2.3 - 0.3 * k, 1.4, 1.0)));
        shot(379, k -> at(from.add(ahead.scale(12)).add(0, 2.4, 0), from.subtract(ahead.scale(2.3)).add(side.scale(1.1)).add(0, 1.8, 0)));
        shot(428, k -> high(from.add(ahead.scale(14)).add(0, 5 + 5 * k, 0), from.subtract(ahead.scale(36 + 8 * k)).add(side.scale(18)), 17 + 4 * k));
        // And who is left there with it.
        shot(462, k -> look(1.2, feet(2.8 - 0.4 * k, 0.9, 0.9)));
        shot(490, k -> look(0.7, feet(2.9 - 0.3 * k, 0.8, 0.5)));
        shot(9999, k -> {
            double up = Mth.clamp((k * (9999 - 490) - 30) / 64.0, 0, 1);
            up = up * up * (3 - 2 * up);
            return look(0.7 - 0.2 * up, from.add(ahead.scale(2.6 - 20 * up)).add(side.scale(0.8 + 7 * up)).add(0, 0.5 + 21 * up, 0));
        });
    }

    private static void shot(int to, @Nullable DoubleFunction<Frame> how) {
        SHOTS.add(new Shot(to, how));
    }

    private static Vec3 body() {
        Minecraft mc = Minecraft.getInstance();
        return mc.player == null ? from : mc.player.getPosition(mc.getDeltaTracker().getGameTimeDeltaPartialTick(false));
    }

    private static Vec3 feet(double forward, double right, double up) {
        return body().add(ahead.scale(forward)).add(side.scale(right)).add(0, up, 0);
    }

    /** At them, so far up. */
    private static Frame look(double up, Vec3 want) {
        return at(body().add(0, up, 0), want);
    }

    private static Frame at(Vec3 look, Vec3 want) {
        return Shots.place(look, want);
    }

    private static Frame orbit(double up, double radius, double height, double turn) {
        return look(up, body().add(Shots.rotate(ahead, turn).scale(radius)).add(0, height, 0));
    }

    private static Vec3 around(double radius, double turn) {
        return from.add(Shots.rotate(ahead, turn).scale(radius));
    }

    /** From far off and above, {@code up} over where he stands or clear over whatever is there: nothing pulls it in. */
    private static Frame high(Vec3 look, Vec3 where, double up) {
        var level = Minecraft.getInstance().level;
        double y = from.y + up, top = level == null ? y : level.getHeight(Heightmap.Types.MOTION_BLOCKING, Mth.floor(where.x), Mth.floor(where.z)) + 5;
        double want = Math.max(0, top - y);
        lift = Math.max(want, lift);
        return new Frame(new Vec3(where.x, y + Math.min(lift, 40), where.z), look);
    }

    public static void stop() {
        start = -1;
        SHOTS.clear();
    }

    static void tick(Minecraft mc) {
        if (start >= 0 && (mc.player == null || !mc.player.isAlive() || mc.level == null || mc.level.getGameTime() - start > 700)) stop();
    }

    public static boolean active() {
        return start >= 0;
    }

    /** {x, y, z, yaw, pitch}, or null when it is their own view. */
    @Nullable
    public static double[] apply(Vec3 vanillaPos, float vanillaYaw, float vanillaPitch) {
        Minecraft mc = Minecraft.getInstance();
        if (start < 0 || mc.level == null || !CameraDirector.shots()) return null;
        double t = mc.level.getGameTime() - start + mc.getDeltaTracker().getGameTimeDeltaPartialTick(false);
        int was = 0;
        for (Shot s : SHOTS) {
            if (t < s.to) {
                // (An open end goes on slowly for as long as it lasts: a hundred ticks of it.)
                double k = s.to == 9999 && was != 490 ? Math.min(1, (t - was) / 100) : (t - was) / (s.to - was);
                return s.how == null ? null : s.how.apply(k).array();
            }
            was = s.to;
        }
        return null;
    }
}
