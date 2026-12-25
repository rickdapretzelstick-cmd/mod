package dev.rick.jjk.client.render;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import org.joml.Quaternionf;

import java.util.HashMap;
import java.util.Map;

/**
 * A beam turned on Miwa's blade (server: miwa/AbsoluteDeflect), from the server's own numbers every tick: where it leaves
 * the blade, which way, and how far it gets. It is the same square torrent as the beam it was, in its own colour, and
 * as wide, but for where it narrows onto the steel and curves off it; and how her blade is tilted, for the pose that holds it (client/anim/ClientAnimations).
 */
public final class MiwaDeflects {
    private static final LoveBeams.Palette RIFLE = new LoveBeams.Palette(0.72f, 0.3f, 1f, new float[] {0.36f, 0.08f, 0.7f}, new float[] {0.1f, 0.01f, 0.2f});
    /** Ticks without a word from the server before a turned beam is taken to be over. */
    private static final int STALE = 4;

    private static final class Beam {
        Vec3 blade, was, now;
        int kind;
        long first, last;
    }

    private static final class Tilt {
        float right, up, wasRight, wasUp;
        /** Half the width of the beam on it. */
        double half = 2.5;
        /** When it met the blade. */
        long since;
        long last;
        /** Which way the beam on it comes in, and its colour. */
        @Nullable Vec3 in;
        int kind;
        @Nullable Vec3 blade;
    }

    private static final Map<Integer, Beam> BEAMS = new HashMap<>();
    private static final Map<Integer, Tilt> TILTS = new HashMap<>();

    private MiwaDeflects() {}

    /** This tick's beam: from {@code blade}, along and as long as {@code out}. True for its first tick. */
    public static boolean beam(int id, Vec3 blade, Vec3 out, int kind, long now) {
        Beam b = BEAMS.get(id);
        boolean fresh = b == null || now - b.last > STALE;
        if (fresh) {
            b = new Beam();
            b.first = now;
            // (Let out from the blade over the first tick, not there all at once.)
            b.now = out.normalize().scale(0.6);
            BEAMS.put(id, b);
        }
        b.was = b.now;
        b.now = out;
        b.blade = blade;
        b.kind = kind;
        b.last = now;
        return fresh;
    }

    /** The beam ending at {@code end}, coming in along {@code in}: how it meets the blade it is stopped on, or null. */
    @Nullable
    static LoveBeams.Neck meet(Vec3 end, Vec3 in) {
        Minecraft mc = Minecraft.getInstance();
        for (var e : TILTS.entrySet()) {
            Tilt t = e.getValue();
            if (t.blade == null || t.blade.distanceTo(end) > Math.max(4, t.half * 2) || mc.level == null || mc.level.getGameTime() - t.last > STALE) continue;
            t.in = in;
            Vec3 at = contact(e.getKey(), t.blade);
            Beam b = BEAMS.get(e.getKey());
            return new LoveBeams.Neck(at, in, b == null ? in.scale(-1) : heading(b, mc.level.getGameTime()
                    + mc.getDeltaTracker().getGameTimeDeltaPartialTick(false)), false);
        }
        return null;
    }

    /** Where the steel meets what is held on it: on the drawn blade itself (or {@code or}, if she isn't drawn or has it elsewhere). */
    public static Vec3 contact(int id, Vec3 or) {
        Vec3 at = BladeTrail.steel(id, or);
        return at == null || at.distanceTo(or) > 2.2 ? or : at;
    }

    private static Vec3 heading(Beam b, float time) {
        Vec3 d = b.was.normalize().lerp(b.now.normalize(), Mth.clamp(time - b.last, 0, 1));
        return d.lengthSqr() < 1e-4 ? b.now.normalize() : d.normalize();
    }

    /** How far her blade is tilted now, in degrees to her right and up, and the beam on it. */
    public static void tilt(int id, Vec3 blade, int kind, float right, float up, double half, long now) {
        if (half > 0.05) TILTS.computeIfAbsent(id, k -> new Tilt()).half = half;
        Tilt t = TILTS.computeIfAbsent(id, k -> new Tilt());
        boolean fresh = now - t.last > STALE;
        if (fresh) {
            t.since = now;
            t.in = null;
        }
        t.blade = blade;
        t.kind = kind;
        t.wasRight = fresh ? right : t.right;
        t.wasUp = fresh ? up : t.up;
        t.right = right;
        t.up = up;
        t.last = now;
    }

    /** {right, up, ticks it has been held} as drawn at {@code time}, or null when she is not holding anything on the blade. */
    @Nullable
    public static float[] tilt(int id, float time) {
        Tilt t = TILTS.get(id);
        if (t == null || time - t.last > STALE) return null;
        float u = Mth.clamp(time - t.last, 0, 1);
        return new float[] {Mth.lerp(u, t.wasRight, t.right), Mth.lerp(u, t.wasUp, t.up), time - t.since};
    }

    public static void end(int id) {
        BEAMS.remove(id);
        TILTS.remove(id);
    }

    public static void clear() {
        BEAMS.clear();
        TILTS.clear();
    }

    static void render(SubmitNodeCollector c, PoseStack ps, Vec3 cam, Quaternionf camRot, long now, float partial) {
        BEAMS.values().removeIf(b -> now - b.last > STALE);
        TILTS.values().removeIf(t -> now - t.last > 40);
        for (var e : BEAMS.entrySet()) {
            Beam b = e.getValue();
            float time = now + partial, age = time - b.first + 1, u = Mth.clamp(time - b.last, 0, 1);
            Vec3 out = heading(b, time);
            double len = Mth.lerp(u, b.was.length(), b.now.length());
            if (len < 0.5) continue;
            Tilt held = TILTS.get(e.getKey());
            double half = held == null ? 2.5 : held.half;
            float gone = Mth.clamp((time - b.last - 1.5f) / (STALE - 1.5f), 0, 1);
            ClientBeam shape = new ClientBeam(b.blade, out, len, half, 1, 4, 1000, b.first, false);
            // (Its own key: a clash or a stop on her attacker's beam has nothing to do with this one.)
            LoveBeams.draw(c, ps, cam, camRot, -1 - e.getKey(), shape, age + 20, time, Math.min(1f, 0.5f + age * 0.2f) * (1 - gone),
                    b.kind == 1 ? LoveBeams.BLUE : b.kind == 0 ? LoveBeams.PINK : RIFLE,
                    new LoveBeams.Neck(contact(e.getKey(), b.blade), held == null || held.in == null ? out.scale(-1) : held.in, out, true));
            Glow.bend(null);
        }
        // White hot where it turns: right on the steel.
        for (var e : TILTS.entrySet()) {
            Tilt t = e.getValue();
            if (t.blade == null || now - t.last > 1) continue;
            Vec3 at = contact(e.getKey(), t.blade);
            float f = 1 + 0.18f * Mth.sin((now + partial) * 2.9f) + 0.1f * Mth.sin((now + partial) * 7.3f);
            float[] k = t.kind == 1 ? new float[] {0.3f, 0.6f, 1f} : t.kind == 0 ? new float[] {1f, 0.45f, 0.95f} : new float[] {0.7f, 0.35f, 1f};
            ps.pushPose();
            ps.translate(at.x - cam.x, at.y - cam.y, at.z - cam.z);
            Glow.halo(c, ps, camRot, 1.9f * f, k[0], k[1], k[2], 0.55f);
            Glow.halo(c, ps, camRot, 0.8f * f, 1f, 1f, 1f, 1f);
            ps.popPose();
        }
    }
}
