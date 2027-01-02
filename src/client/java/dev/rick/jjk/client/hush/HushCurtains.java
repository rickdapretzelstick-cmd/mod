package dev.rick.jjk.client.hush;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.rick.jjk.JJK;
import dev.rick.jjk.client.render.Glow;
import dev.rick.jjk.hush.Curtain;
import dev.rick.jjk.hush.HushGates;
import dev.rick.jjk.hush.HushPayload;
import dev.rick.jjk.hush.Talisman;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.LevelLoadingScreen;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;

/**
 * The curtain a talisman brings down, and the circle that shows who it will take (hush/Curtain). Heavy black cloth falls from
 * a point over the circle, closes, and is drawn up again on the other side; from inside, the screen goes black and stays so
 * through the change of world.
 */
public final class HushCurtains {
    private static final RenderType CLOTH = RenderTypes.entityCutout(JJK.id("textures/entity/hush_curtain.png"));
    private static final float TOP = 6.2f, LIFT = 20;
    /** However slow the other side is, the game's own waiting screen is back after this many ticks. */
    private static final int PATIENCE = 240;

    /** One curtain. {@code lifted}: when it began to rise again (-1: not yet). */
    private static final class Cloth {
        final int id;
        final Vec3 at;
        final ClientLevel level;
        final long fell;
        long lifted;

        Cloth(int id, Vec3 at, ClientLevel level, long fell, long lifted) {
            this.id = id;
            this.at = at;
            this.level = level;
            this.fell = fell;
            this.lifted = lifted;
        }

        /** How much of it is down, 0 to 1. */
        float down(float now) {
            float f = Mth.clamp((now - fell) / Curtain.FALL, 0, 1);
            f = f * f * (1.6f - 0.6f * f);
            if (lifted < 0) return f;
            float u = Mth.clamp((now - lifted) / LIFT, 0, 1);
            return f * (1 - u * u * (3 - 2 * u));
        }
    }

    private record Circle(int who, Vec3 at, ClientLevel level, long since) {}

    private static final List<Cloth> CLOTHS = new ArrayList<>();
    private static final List<Circle> CIRCLES = new ArrayList<>();
    /** One that is held up by a stake: big, and nobody is taken anywhere by it. {@code told}: when last; {@code broke}: when its stake did (-1: it hasn't). */
    private static final class Standing {
        final Vec3 at;
        final ClientLevel level;
        long told, broke = -1;

        Standing(Vec3 at, ClientLevel level) {
            this.at = at;
            this.level = level;
            told = clock;
        }
    }

    private static final java.util.Map<Integer, Standing> STANDING = new java.util.HashMap<>();
    private static final float WIDE = 33, HIGH = 21, RISES = 70;
    private static long clock;
    /** Being taken across since (-1: no); standing in a gate's veil since, and out of it since. */
    private static long taken = -1, veil = -1, out = -1;

    private HushCurtains() {}

    public static void clear() {
        CLOTHS.clear();
        CIRCLES.clear();
        STANDING.clear();
        HushLook.lights = List.of();
        taken = veil = out = -1;
    }

    public static void on(HushPayload p) {
        ClientLevel level = Minecraft.getInstance().level;
        switch (p.kind()) {
            case HushPayload.GATHER -> CIRCLES.add(new Circle(p.id(), p.at(), level, clock));
            case HushPayload.LET_GO -> CIRCLES.removeIf(c -> c.who == p.id());
            case HushPayload.FALL -> {
                CIRCLES.removeIf(c -> c.at.distanceToSqr(p.at()) < 1);
                CLOTHS.add(new Cloth(p.id(), p.at(), level, clock, -1));
            }
            case HushPayload.LIFT -> CLOTHS.stream().filter(c -> c.id == p.id()).forEach(c -> c.lifted = clock);
            case HushPayload.TAKEN -> {
                taken = clock;
                veil = out = -1;
            }
            // (Already down; it goes up once there is something to see: tick.)
            case HushPayload.ARRIVE -> CLOTHS.add(new Cloth(p.id(), p.at(), level, clock - 100, taken >= 0 ? Long.MAX_VALUE : clock));
            case HushPayload.VEIL -> {
                veil = clock;
                out = -1;
            }
            case HushPayload.NO_VEIL -> {
                if (veil >= 0) out = clock;
            }
            case HushPayload.STANDS -> {
                Standing s = STANDING.get(p.id());
                if (s == null || s.broke >= 0 || s.level != level) STANDING.put(p.id(), new Standing(p.at(), level));
                else s.told = clock;
            }
            case HushPayload.BREAKS -> {
                Standing s = STANDING.get(p.id());
                if (s != null && s.broke < 0) s.broke = clock;
            }
            default -> {}
        }
    }

    /** Between the two worlds: nothing but black, in place of the game's waiting screen. */
    public static boolean crossing() {
        return taken >= 0 && clock - taken < PATIENCE;
    }

    public static void tick(Minecraft mc) {
        if (mc.level == null || mc.player == null) return;
        clock++;
        if (taken >= 0 && clock - taken > 3 && !(mc.gui.screen() instanceof LevelLoadingScreen)) {
            taken = -1;
            for (Cloth c : CLOTHS) if (c.lifted == Long.MAX_VALUE) c.lifted = clock + 2;
        } else if (taken >= 0 && clock - taken >= PATIENCE * 2) taken = -1;
        CLOTHS.removeIf(c -> c.level != mc.level || c.lifted >= 0 && c.lifted != Long.MAX_VALUE && clock - c.lifted > LIFT || clock - c.fell > 1200);
        STANDING.values().removeIf(s -> s.level != mc.level || (s.broke < 0 ? clock - s.told > 200 : clock - s.broke > RISES));
        CIRCLES.removeIf(c -> c.level != mc.level || clock - c.since > Talisman.HOLD + 40);
        if (out >= 0 && clock - out > 10) veil = out = -1;
    }

    // ---------------------------------------------------------------- in the world

    public static void render(SubmitNodeCollector c, PoseStack ps, Vec3 cam, float partial) {
        float now = clock + partial;
        for (Circle r : CIRCLES) {
            Entity who = r.level.getEntity(r.who);
            float t = Mth.clamp((now - r.since) / Talisman.HOLD, 0, 1), in = Math.min(1, (now - r.since) / 8);
            Vec3 at = who == null ? r.at : who.getPosition(partial);
            ps.pushPose();
            ps.translate(at.x - cam.x, at.y - cam.y + 0.06, at.z - cam.z);
            // The edge it will fall on, faint, and how far it has got, drawn round it.
            Glow.ring(c, ps, (float) Curtain.RADIUS, 0.16f, 0.78f, 0.84f, 0.95f, 0.22f * in);
            Glow.arc(c, ps, (float) Curtain.RADIUS, 0.22f, t, 0.92f, 0.95f, 1f, 0.85f * in);
            Glow.ring(c, ps, (float) Curtain.RADIUS * (1 - (now * 0.02f) % 1f), 0.5f, 0.6f, 0.68f, 0.85f, 0.10f * in * ((now * 0.02f) % 1f));
            ps.popPose();
        }
        standing(c, ps, cam, now);
        for (Cloth k : CLOTHS) {
            float down = k.down(now);
            if (down <= 0.01f) continue;
            ps.pushPose();
            ps.translate(k.at.x - cam.x, k.at.y - cam.y, k.at.z - cam.z);
            c.submitCustomGeometry(ps, CLOTH, (pose, buf) -> cloth(pose, buf, down, now, k.id, (float) Curtain.RADIUS, TOP, 0.5f));
            ps.popPose();
        }
    }

    /** The one over a place: from a point high over it down past the ground. Once its stake is broken it runs up again from the hem. */
    private static void standing(SubmitNodeCollector c, PoseStack ps, Vec3 cam, float now) {
        for (Standing s : STANDING.values()) {
            float u = s.broke < 0 ? 0 : Mth.clamp((now - s.broke) / RISES, 0, 1), down = 1 - u * u * (3 - 2 * u);
            if (down <= 0.01f) continue;
            ps.pushPose();
            ps.translate(s.at.x - cam.x, s.at.y - cam.y, s.at.z - cam.z);
            c.submitCustomGeometry(ps, CLOTH, (pose, buf) -> cloth(pose, buf, down, now, 3, WIDE, HIGH, 14));
            ps.popPose();
        }
    }

    private static final int ROUND = 72, LONG = 16;

    /** The cloth, let down as far as {@code down}: it hangs from a point, over a shoulder, straight to the ground and a little under it. */
    private static void cloth(PoseStack.Pose pose, VertexConsumer buf, float down, float now, int seed, float wide, float top, float under) {
        boolean big = top > TOP;
        float over = big ? 12 : 1.3f;
        float[][] p = new float[(ROUND + 1) * (LONG + 1)][];
        float loose = 1 - down;
        for (int i = 0; i <= ROUND; i++) {
            float a = Mth.TWO_PI * (i % ROUND) / ROUND;
            // Its hem: nowhere quite the same length.
            float len = down * (1 + 0.035f * Mth.sin(a * 5 + seed) + 0.03f * Mth.sin(a * 11 + 2)) + loose * 0.05f * Math.min(1, down * 3) * Mth.sin(a * 7 + now * 0.6f);
            for (int j = 0; j <= LONG; j++) {
                float s = Math.max(0, len) * j / LONG, r, y;
                if (s < 0.3f) {
                    float u = s / 0.3f;
                    r = wide * Mth.sin(u * Mth.HALF_PI);
                    y = top - over * (1 - Mth.cos(u * Mth.HALF_PI));
                } else {
                    float u = (s - 0.3f) / 0.7f;
                    r = wide * (1 + 0.05f * u + loose * 0.22f * u * u);
                    y = top - over - (big ? top - over + under : top + under) * u;
                }
                // The folds: none at the point, deep at the hem, swaying while it moves.
                float fold = Math.min(1, s * 2.2f) * (0.2f + 0.08f * loose) * (big ? 2.6f : 1);
                r += fold * (Mth.sin(a * 12 + seed) + 0.5f * Mth.sin(a * 19 + 1.7f + loose * now * 0.5f)) * Math.min(1, r);
                p[i * (LONG + 1) + j] = new float[] {Mth.cos(a) * r, y, Mth.sin(a) * r, i / (float) ROUND * (big ? 12 : 3), s * (big ? 6 : 2)};
            }
        }
        for (int i = 0; i < ROUND; i++) for (int j = 0; j < LONG; j++) {
            float a = Mth.TWO_PI * (i + 0.5f) / ROUND, nx = Mth.cos(a), nz = Mth.sin(a);
            for (int k : new int[] {i * (LONG + 1) + j, (i + 1) * (LONG + 1) + j, (i + 1) * (LONG + 1) + j + 1, i * (LONG + 1) + j + 1}) {
                float[] v = p[k];
                buf.addVertex(pose, v[0], v[1], v[2]).setColor(-1).setUv(v[3], v[4]).setOverlay(OverlayTexture.NO_OVERLAY).setLight(0xF000F0).setNormal(pose, nx, 0.35f, nz);
            }
        }
    }

    // ---------------------------------------------------------------- over the picture

    /** How black it is on this screen, 0 to 1. */
    static float black(float partial) {
        if (taken >= 0) return 1;
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) return 0;
        float now = clock + partial, b = 0;
        Vec3 me = mc.player.getPosition(partial);
        for (Cloth c : CLOTHS) {
            double x = me.x - c.at.x, z = me.z - c.at.z;
            if (x * x + z * z > Curtain.RADIUS * Curtain.RADIUS || Math.abs(me.y - c.at.y) > 5) continue;
            b = Math.max(b, Mth.clamp((c.down(now) - 0.55f) / 0.4f, 0, 1));
        }
        if (veil >= 0) {
            float in = Mth.clamp((now - veil - 4) / (HushGates.VEIL - 6), 0, 1);
            b = Math.max(b, out < 0 ? in : in * Mth.clamp(1 - (now - out) / 8, 0, 1));
        }
        return b;
    }

    public static void hud(GuiGraphicsExtractor g, float partial) {
        float b = black(partial);
        if (b > 0) g.fill(0, 0, g.guiWidth(), g.guiHeight(), Math.round(b * 255) << 24);
    }
}
