package dev.rick.jjk.client.mahito;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.rick.jjk.JJK;
import dev.rick.jjk.client.fx.ClientFx;
import dev.rick.jjk.mahito.TransfigurePayload;
import net.fabricmc.fabric.api.client.rendering.v1.RenderStateDataKey;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

/**
 * Idle Transfiguration, seen: a body becoming another body, cube by cube. The skin goes raw from the touch outward while
 * lumps travel about under it and it swells unevenly; it jerks, folds up on itself and is kneaded into a ball of flesh with
 * other people's eyes and teeth in it; then the new shape pushes out of the ball, trunk first and limbs after, too big and
 * then right, and its own skin closes over it last.
 */
public final class Flesh {
    /** On anything that isn't to be drawn: a body that is only cubes for now, or one that has already been used. */
    public static final RenderStateDataKey<Boolean> HIDDEN = RenderStateDataKey.create(() -> "jjk made of flesh");
    private static final RenderType RAW = RenderTypes.entityCutout(JJK.id("textures/entity/flesh.png"));
    /** What a cube of flesh is: a column of the palette (rows are its shades). */
    private static final int MEAT = 0, DARK = 1, PALE = 2, VEIN = 3, WHITE = 4, PUPIL = 5, TOOTH = 6, GUM = 7;
    /** Shares of the whole change. */
    private static final float FOLD = 0.24f, BALL = 0.46f, TURN = 0.53f, GROW = 0.57f, GROWN = 0.84f;

    private static final List<Change> CHANGES = new ArrayList<>();

    private static final class Change {
        final TransfigurePayload p;
        final Body from;
        final boolean player;
        final long start;
        @Nullable Body to;
        /** What they were in when it began (the same player goes from one body to the other). */
        String form = "";
        /** The side they were touched on. */
        float hx, hz;
        int jerked;

        Change(TransfigurePayload p, Body from, boolean player, long start) {
            this.p = p;
            this.from = from;
            this.player = player;
            this.start = start;
        }
    }

    private Flesh() {}

    public static void clear() {
        CHANGES.clear();
    }

    public static void start(TransfigurePayload p) {
        ClientLevel level = Minecraft.getInstance().level;
        if (level == null) return;
        Entity e = level.getEntity(p.from());
        if (e == null) return;
        Body from = Body.of(e, 1);
        if (from.all.isEmpty()) return;
        Change c = new Change(p, from, e instanceof Player, level.getGameTime());
        Player by = level.getNearestPlayer(p.at().x, p.at().y, p.at().z, 6, o -> o != e);
        Vec3 d = by == null ? Vec3.directionFromRotation(0, p.yaw()) : by.position().subtract(p.at()).multiply(1, 0, 1).normalize();
        c.hx = (float) d.x;
        c.hz = (float) d.z;
        c.form = form(e);
        CHANGES.removeIf(o -> o.p.to() == p.to());
        CHANGES.add(c);
        ClientFx.sound("mahito_change", p.at().add(0, 1, 0), 1.3f, 1f);
    }

    /** For checks: how many cubes a body is cut into. */
    public static int cubes(Entity e) {
        return Body.of(e, 1).all.size();
    }

    private static String form(Entity e) {
        var w = dev.rick.jjk.mahito.Worn.of(e);
        return w == null ? "" : w.form();
    }

    /** Whether this one is being remade right now. */
    public static boolean of(int id) {
        ClientLevel level = Minecraft.getInstance().level;
        for (Change c : CHANGES) if (level != null && c.p.to() == id && level.getGameTime() - c.start < c.p.ticks()) return true;
        return false;
    }

    /** Whether this body isn't to be drawn as itself. */
    public static void extract(Entity e, EntityRenderState state) {
        boolean hide = false;
        if (!Body.reading) for (Change c : CHANGES) {
            if (e.getId() == c.p.to() && e.level().getGameTime() - c.start < c.p.ticks() || c.player && e.getId() == c.p.from() && !e.isAlive()) hide = true;
        }
        state.setData(HIDDEN, hide ? true : null);
        if (hide) {
            state.nameTag = null;
            state.shadowPieces.clear();
        }
    }

    public static boolean hidden(EntityRenderState state) {
        return !Body.reading && Boolean.TRUE.equals(state.getData(HIDDEN));
    }

    public static void tick(ClientLevel level) {
        for (Iterator<Change> i = CHANGES.iterator(); i.hasNext(); ) {
            Change c = i.next();
            long age = level.getGameTime() - c.start;
            // (A killed player's own body lies there until they are back: it stays out of sight that long.)
            Entity was = c.player ? level.getEntity(c.p.from()) : null;
            if (age < 0 || age >= c.p.ticks() && (was == null || was.isAlive() || age > 1200)) {
                i.remove();
                continue;
            }
            if (c.to == null) {
                Entity e = level.getEntity(c.p.to());
                if (e != null && (e.getId() != c.p.from() || !form(e).equals(c.form) || age > 6)) c.to = Body.of(e, 1);
            }
        }
    }

    static float rnd(int seed, int k) {
        int h = seed * 0x9E3779B1 + k * 0x85EBCA6B;
        h ^= h >>> 15;
        h *= 0x2C1B3C6D;
        h ^= h >>> 13;
        return (h & 0xFFFF) / 65535f;
    }

    /** Eyes on the ball: which way each looks, and how big it is. */
    private static final float[][] EYES = {{0.52f, 0.35f, 0.78f, 0.30f}, {-0.70f, 0.1f, 0.70f, 0.2f}, {-0.25f, 0.72f, -0.65f, 0.27f}, {0.9f, -0.2f, -0.38f, 0.22f},
            {-0.85f, -0.35f, -0.4f, 0.17f}, {0.1f, 0.93f, 0.35f, 0.16f}};

    /** What the ball shows in one direction: meat, veins, an eye, a mouth full of teeth. */
    static int look(float x, float y, float z, int seed) {
        for (float[] e : EYES) {
            float dx = x - e[0], dy = y - e[1], dz = z - e[2], d = Mth.sqrt(dx * dx + dy * dy + dz * dz);
            if (d < e[3] * 0.42f) return PUPIL;
            if (d < e[3]) return WHITE;
            if (d < e[3] * 1.3f) return DARK;
        }
        // Two mouths: one low in front, one up the back.
        for (int m = 0; m < 2; m++) {
            float s = m == 0 ? 1 : -1, a = (float) Math.atan2(x, z * s), open = m == 0 ? -0.38f : 0.2f;
            if (z * s < 0.15f || Math.abs(a) > 0.95f) continue;
            float d = Math.abs(y - open - 0.12f * a * a);
            if (d < 0.05f) return PUPIL;
            if (d < 0.14f) return Mth.floor(a * 9 + 40) % 4 == 0 ? GUM : TOOTH;
            if (d < 0.2f) return GUM;
        }
        float v = Mth.sin(x * 7 + 2 * Mth.sin(y * 5)) + Mth.sin(z * 8 + 2.3f * Mth.sin(x * 4));
        if (Math.abs(v) < 0.13f) return VEIN;
        float t = Mth.sin(x * 4.1f + 1) * Mth.sin(y * 5.3f) + Mth.sin(z * 4.7f + 2) + 0.7f * (rnd(seed, 6) - 0.5f);
        return t > 0.75f ? PALE : t < -0.75f ? DARK : MEAT;
    }

    /** Lumps, wandering: 0 almost everywhere, up to 1 in the middle of one. */
    private static float lump(float x, float y, float z, float t) {
        float a = Mth.sin(x * 5.1f + t * 0.21f) + Mth.sin(y * 4.3f - t * 0.33f + 1.7f) + Mth.sin(z * 5.7f + t * 0.27f + 4) + Mth.sin((x + y - z) * 3.1f + t * 0.4f);
        a = (a - 0.9f) / 2.4f;
        return a <= 0 ? 0 : Math.min(1, a);
    }

    private static float ease(float k) {
        k = Mth.clamp(k, 0, 1);
        return k * k * (3 - 2 * k);
    }

    private static float bulk(Body b) {
        return Mth.clamp(0.5f * (float) Math.cbrt(b.width * b.width * b.height) + 0.1f, 0.26f, 1.2f);
    }

    // ---------------------------------------------------------------- drawing

    public static void render(SubmitNodeCollector out, PoseStack ps, Vec3 cam, float partial) {
        ClientLevel level = Minecraft.getInstance().level;
        if (level == null) return;
        for (Change c : CHANGES) {
            float t = level.getGameTime() - c.start + partial, whole = c.p.ticks();
            if (t >= whole || c.p.at().distanceToSqr(cam) > 96 * 96) continue;
            float u = t / whole;
            boolean second = u >= TURN && c.to != null;
            Body b = second ? c.to : c.from;
            float r = c.to == null ? bulk(c.from) : Mth.lerp(ease((u - BALL) / (GROW - BALL)), bulk(c.from), bulk(c.to));
            BlockPos lit = BlockPos.containing(c.p.at().add(0, 0.6, 0));
            int light = LightCoordsUtil.pack(level.getBrightness(LightLayer.BLOCK, lit), level.getBrightness(LightLayer.SKY, lit));
            ps.pushPose();
            ps.translate(c.p.at().x - cam.x, c.p.at().y - cam.y, c.p.at().z - cam.z);
            for (Body.Skin s : b.skins) {
                out.submitCustomGeometry(ps, s.type, (pose, vc) -> draw(c, b, s.cells, second, false, u, t, r, light, pose, s.uv == null ? vc : s.uv.wrap(vc)));
            }
            out.submitCustomGeometry(ps, RAW, (pose, vc) -> {
                draw(c, b, b.all, second, true, u, t, r, light, pose, vc);
                bits(c, u, t, r, light, pose, vc);
            });
            ps.popPose();
        }
    }

    /** When a cube loses its skin, or gets its new one (shares of the change). */
    private static boolean raw(Change c, Body b, Body.Cell e, boolean second, float u) {
        if (second) return u < GROWN - 0.04f + 0.15f * e.far + 0.05f * e.rnd - 0.05f;
        float dx = e.x - c.hx * b.width * 0.5f, dy = e.y - b.height * 0.68f, dz = e.z - c.hz * b.width * 0.5f;
        float d = Mth.sqrt(dx * dx + dy * dy * 0.6f + dz * dz) / (b.height * 0.75f + 0.2f);
        return u > 0.015f + 0.27f * d + 0.05f * e.rnd - 0.09f * lump(e.x, e.y, e.z, 0);
    }

    private static void draw(Change c, Body b, List<Body.Cell> cells, boolean second, boolean flesh, float u, float t, float r, int light, PoseStack.Pose pose, VertexConsumer vc) {
        int n = b.all.size();
        // The whole ball: its middle, and the size a cube has to be to close its surface.
        float swell = second ? 1 - ease((u - GROWN) / (1 - GROWN)) : ease(u / 0.14f);
        float cy = r * 0.96f + 0.05f, side = r * Mth.sqrt(4 * Mth.PI / Math.max(1, n)) * 0.72f;
        float spasm = spasm(t);
        for (Body.Cell e : cells) {
            if (raw(c, b, e, second, u) != flesh) continue;
            float k;
            if (second) {
                float at = GROW + 0.13f * e.far + 0.02f * e.rnd, x = Mth.clamp((u - at) / 0.15f, 0, 1);
                // It comes out too far, and draws back.
                float o = 1.9f, y = x - 1;
                k = 1 - (1 + (o + 1) * y * y * y + o * y * y);
            } else {
                float at = FOLD + 0.09f * (1 - e.far) + 0.03f * e.rnd;
                k = ease((u - at) / 0.13f);
            }
            float l = lump(e.x, e.y, e.z, t), out = swell * (0.05f + 0.34f * l * l) * Math.min(1.3f, 0.45f + b.height * 0.35f);
            // The body, swollen, leaning and jerking.
            float hy = e.y / Math.max(0.3f, b.height);
            float px = e.x + e.nx * out + swell * hy * (spasm * 0.16f + 0.05f * Mth.sin(t * 0.7f + e.y * 3));
            float py = e.y + e.ny * out * 0.8f - swell * 0.06f * hy * Math.abs(spasm);
            float pz = e.z + e.nz * out + swell * hy * (spasm(t + 31) * 0.13f + 0.04f * Mth.cos(t * 0.8f + e.y * 4));
            float nx = e.nx, ny = e.ny, nz = e.nz, grow = 1 + swell * (0.25f + 1.1f * l * l), half = e.half * grow;
            if (k != 0) {
                // The ball: kneaded, never round.
                float w = lump(e.dx * 0.9f, e.dy * 0.9f, e.dz * 0.9f, t * 1.7f);
                float rr = r * (0.9f + 0.34f * w + 0.05f * Mth.sin(t * 0.9f + e.dy * 4) + 0.05f * spasm);
                float turn = t * 0.035f, co = Mth.cos(turn), si = Mth.sin(turn);
                float dx = e.dx * co + e.dz * si, dz = e.dz * co - e.dx * si;
                float qx = dx * rr * (1.06f - 0.06f * spasm), qy = cy + e.dy * rr * 0.94f, qz = dz * rr;
                float m = Mth.clamp(k, 0, 1);
                // On the way it is pulled round, not straight.
                float sw = 4 * m * (1 - m) * 0.22f * r * (e.rnd - 0.3f);
                px = Mth.lerp(k, px, qx) + dz * sw;
                py = Math.max(e.half * 0.5f, Mth.lerp(k, py, qy));
                pz = Mth.lerp(k, pz, qz) - dx * sw;
                nx = Mth.lerp(m, nx, dx);
                ny = Mth.lerp(m, ny, e.dy);
                nz = Mth.lerp(m, nz, dz);
                half = Mth.lerp(m, half, side * (1 + 0.35f * w));
            }
            boolean still = !flesh && half < e.half * 1.02f;
            cube(e, px, py, pz, nx, ny, nz, half, still, flesh ? e.look : -1, light, pose, vc);
        }
    }

    /** Jerks: still, then all at once the other way. */
    private static float spasm(float t) {
        float step = 2.6f;
        int i = Mth.floor(t / step);
        float a = rnd(i * 37 + 5, 3) * 2 - 1, b = rnd(i * 37 + 42, 3) * 2 - 1;
        return Mth.lerp(ease((t / step - i) * 2.4f), a, b);
    }

    /** Pieces that come away wet, fall, and lie there a moment. */
    private static void bits(Change c, float u, float t, float r, int light, PoseStack.Pose pose, VertexConsumer vc) {
        float whole = c.p.ticks();
        for (int i = 0; i < 46; i++) {
            float at = whole * (0.12f + 0.62f * rnd(i, 21)), s = t - at;
            if (s < 0) continue;
            float left = whole - 1 - t, a = rnd(i, 22) * Mth.TWO_PI, h0 = (0.35f + 0.65f * rnd(i, 23)) * Math.max(r * 1.6f, c.from.height * (1 - ease(u / 0.5f)));
            float v = 0.03f + 0.055f * rnd(i, 24), up = 0.05f + 0.13f * rnd(i, 25), land = (up + Mth.sqrt(up * up + 0.06f * h0)) / 0.03f, f = Math.min(s, land);
            float size = (0.022f + 0.035f * rnd(i, 26)) * Math.min(1, left / 8);
            if (size <= 0) continue;
            float d = r * 0.7f + v * f, y = Math.max(size * 0.4f, h0 + up * f - 0.015f * f * f);
            BIT.ax = size;
            BIT.ay = BIT.az = 0;
            BIT.by = f >= land ? size * 0.45f : size;
            BIT.bx = BIT.bz = 0;
            BIT.half = 1;
            cube(BIT, Mth.cos(a) * d, y, Mth.sin(a) * d, 0, 0, 1, size, false, i % 9 == 0 ? TOOTH : i % 4 == 0 ? DARK : i % 3 == 0 ? VEIN : MEAT, light, pose, vc);
        }
    }

    private static final Body.Cell BIT = new Body.Cell();

    /** A cube at (x, y, z) facing n, {@code half} its half size; {@code look} its flesh, or -1 for its own pixel of skin. */
    private static void cube(Body.Cell e, float x, float y, float z, float nx, float ny, float nz, float half, boolean faceOnly, int look, int light, PoseStack.Pose pose, VertexConsumer vc) {
        float nl = Mth.sqrt(nx * nx + ny * ny + nz * nz);
        if (nl < 1e-4f) return;
        nx /= nl;
        ny /= nl;
        nz /= nl;
        // Its edges, kept as they were as far as the way it faces lets them.
        float dot = e.ax * nx + e.ay * ny + e.az * nz, ax = e.ax - dot * nx, ay = e.ay - dot * ny, az = e.az - dot * nz;
        float al = Mth.sqrt(ax * ax + ay * ay + az * az);
        if (al < 1e-5f) {
            ax = ny;
            ay = -nx;
            az = 0;
            al = Mth.sqrt(ax * ax + ay * ay);
            if (al < 1e-4f) {
                ax = al = 1;
                ay = 0;
            }
        }
        float ka = half / al;
        ax *= ka;
        ay *= ka;
        az *= ka;
        float bx = ny * az - nz * ay, by = nz * ax - nx * az, bz = nx * ay - ny * ax;
        if (bx * e.bx + by * e.by + bz * e.bz < 0) {
            bx = -bx;
            by = -by;
            bz = -bz;
        }
        float hx = nx * half, hy = ny * half, hz = nz * half, u, v;
        if (look < 0) {
            u = e.u;
            v = e.v;
        } else {
            u = (look + 0.5f) / 8;
            v = (Mth.floor(rnd(e.seed + Math.round(x * 1000) * (e == BIT ? 1 : 0), 8) * 7.99f) + 0.5f) / 8;
        }
        face(pose, vc, x + hx, y + hy, z + hz, ax, ay, az, bx, by, bz, nx, ny, nz, u, v, light);
        if (faceOnly) return;
        float i = 1 / half;
        face(pose, vc, x - hx, y - hy, z - hz, bx, by, bz, ax, ay, az, -nx, -ny, -nz, u, v, light);
        face(pose, vc, x + ax, y + ay, z + az, bx, by, bz, hx, hy, hz, ax * i, ay * i, az * i, u, v, light);
        face(pose, vc, x - ax, y - ay, z - az, hx, hy, hz, bx, by, bz, -ax * i, -ay * i, -az * i, u, v, light);
        face(pose, vc, x + bx, y + by, z + bz, hx, hy, hz, ax, ay, az, bx * i, by * i, bz * i, u, v, light);
        face(pose, vc, x - bx, y - by, z - bz, ax, ay, az, hx, hy, hz, -bx * i, -by * i, -bz * i, u, v, light);
    }

    private static void face(PoseStack.Pose pose, VertexConsumer vc, float x, float y, float z, float ax, float ay, float az, float bx, float by, float bz,
                             float nx, float ny, float nz, float u, float v, int light) {
        // Wound to face out, whichever way round its edges are.
        float turn = (ay * bz - az * by) * nx + (az * bx - ax * bz) * ny + (ax * by - ay * bx) * nz;
        if (turn < 0) {
            ax = -ax;
            ay = -ay;
            az = -az;
        }
        for (int i = 0; i < 4; i++) {
            float p = i == 0 || i == 3 ? -1 : 1, q = i < 2 ? -1 : 1;
            vc.addVertex(pose, x + ax * p + bx * q, y + ay * p + by * q, z + az * p + bz * q).setColor(-1).setUv(u, v)
                    .setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(pose, nx, ny, nz);
        }
    }
}
