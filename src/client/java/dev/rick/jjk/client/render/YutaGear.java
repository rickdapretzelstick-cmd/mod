package dev.rick.jjk.client.render;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.rick.jjk.JJK;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.OverlayTexture;

/**
 * Cursed Partners' gear as plain boxes in model pixels, coloured from a swatch palette ({@code yuta_gear.png}, 4x4 px
 * per colour): the katana, its sheath, the necklace with Rika's ring, and True Love's steel casing.
 */
public final class YutaGear {
    public static final RenderType TYPE = RenderTypes.entityCutout(JJK.id("textures/entity/yuta_gear.png"));
    public static final int STEEL = 0, EDGE = 1, GUARD = 2, WRAP = 3, SHEATH = 4, SHEATH_TRIM = 5, RING = 6, CHAIN = 7,
            CASING = 8, CASING_DARK = 9, CASING_LIGHT = 10, GOLD = 11, BLACK = 12, PINK = 13, ROPE = 14, RIVET = 15;

    private YutaGear() {}

    /** An axis-aligned box from (x0, y0, z0) to (x1, y1, z1) in model pixels, in one swatch colour. */
    public static void box(PoseStack.Pose pose, VertexConsumer buf, float x0, float y0, float z0, float x1, float y1, float z1, int swatch, int light) {
        float u = (swatch % 4 * 4 + 2) / 16f, v = (swatch / 4 * 4 + 2) / 16f;
        float a = x0 / 16f, b = y0 / 16f, c = z0 / 16f, d = x1 / 16f, e = y1 / 16f, f = z1 / 16f;
        quad(pose, buf, a, b, c, d, b, c, d, e, c, a, e, c, 0, 0, -1, u, v, light);
        quad(pose, buf, d, b, f, a, b, f, a, e, f, d, e, f, 0, 0, 1, u, v, light);
        quad(pose, buf, a, b, f, a, b, c, a, e, c, a, e, f, -1, 0, 0, u, v, light);
        quad(pose, buf, d, b, c, d, b, f, d, e, f, d, e, c, 1, 0, 0, u, v, light);
        quad(pose, buf, a, b, f, d, b, f, d, b, c, a, b, c, 0, -1, 0, u, v, light);
        quad(pose, buf, a, e, c, d, e, c, d, e, f, a, e, f, 0, 1, 0, u, v, light);
    }

    private static void quad(PoseStack.Pose pose, VertexConsumer buf, float x1, float y1, float z1, float x2, float y2, float z2,
                             float x3, float y3, float z3, float x4, float y4, float z4, float nx, float ny, float nz, float u, float v, int light) {
        vtx(pose, buf, x1, y1, z1, nx, ny, nz, u, v, light);
        vtx(pose, buf, x2, y2, z2, nx, ny, nz, u, v, light);
        vtx(pose, buf, x3, y3, z3, nx, ny, nz, u, v, light);
        vtx(pose, buf, x4, y4, z4, nx, ny, nz, u, v, light);
    }

    private static void vtx(PoseStack.Pose pose, VertexConsumer buf, float x, float y, float z, float nx, float ny, float nz, float u, float v, int light) {
        buf.addVertex(pose, x, y, z).setColor(-1).setUv(u, v).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(pose, nx, ny, nz);
    }

    /**
     * The katana along -z from its grip at the origin: a 6 px wrapped handle behind the origin, the guard, then an
     * 18 px blade with a pale edge on its underside, curving up a touch toward the tip.
     */
    public static void katana(PoseStack.Pose pose, VertexConsumer buf, int light, boolean blade) {
        // Handle: dark wrap with a red diamond pattern, pommel at the end.
        box(pose, buf, -0.55f, -0.65f, -0.5f, 0.55f, 0.65f, 5.5f, BLACK, light);
        for (int i = 0; i < 5; i++) box(pose, buf, -0.6f, -0.7f, 0.3f + i * 1.05f, 0.6f, 0.7f, 0.75f + i * 1.05f, WRAP, light);
        box(pose, buf, -0.65f, -0.75f, 5.4f, 0.65f, 0.75f, 6.0f, GOLD, light);
        // Guard.
        box(pose, buf, -1.4f, -1.5f, -1.0f, 1.4f, 1.5f, -0.5f, GUARD, light);
        if (!blade) return;
        // Blade in three gently rising segments.
        box(pose, buf, -0.22f, -0.75f, -7.0f, 0.22f, 0.45f, -1.0f, STEEL, light);
        box(pose, buf, -0.22f, -0.85f, -13.0f, 0.22f, 0.35f, -7.0f, STEEL, light);
        box(pose, buf, -0.2f, -0.95f, -18.0f, 0.2f, 0.15f, -13.0f, STEEL, light);
        box(pose, buf, -0.12f, 0.45f, -7.0f, 0.12f, 0.62f, -1.0f, EDGE, light);
        box(pose, buf, -0.12f, 0.35f, -13.0f, 0.12f, 0.52f, -7.0f, EDGE, light);
        box(pose, buf, -0.1f, 0.15f, -18.6f, 0.1f, 0.3f, -13.0f, EDGE, light);
    }

    /** The sheath along -z from its mouth at the origin (the katana's handle sits behind the mouth when holstered). */
    public static void sheath(PoseStack.Pose pose, VertexConsumer buf, int light) {
        box(pose, buf, -0.6f, -1.1f, -15.5f, 0.6f, 1.0f, 0f, SHEATH, light);
        box(pose, buf, -0.65f, -1.15f, -0.8f, 0.65f, 1.05f, 0f, SHEATH_TRIM, light);
        box(pose, buf, -0.65f, -1.15f, -16.0f, 0.65f, 1.05f, -15.2f, SHEATH_TRIM, light);
    }

    // --- Kasumi Miwa's katana (New Shadow Style): long, curved, with real fittings ---

    /** Blade length (px, guard to tip along the curve) and how far the tip curves back toward the spine (sori). */
    public static final float MIWA_BLADE = 22.5f, MIWA_SORI = 3.0f;
    private static final float MIWA_HANDLE = 9f;
    private static final int SEGMENTS = 14;

    /** How far the blade's centre line has curved toward the spine (-y) at {@code s} px along it. */
    public static float miwaSag(float s) {
        float k = s / MIWA_BLADE;
        return MIWA_SORI * k * k;
    }

    /**
     * A point on the cutting edge {@code k} of the way from the habaki (0) to the point (1), in the katana's own frame
     * (px): the edge follows the blade's curve and its narrowing, exactly as {@link #miwaKatana} draws it.
     */
    public static org.joml.Vector3f miwaEdge(float k) {
        float s = MIWA_BLADE * k;
        float h = 1.75f - 0.6f * k;
        float top = k > 0.86f ? h * (0.62f - (k - 0.86f) / 0.14f * 0.57f) : h * 0.62f;
        return new org.joml.Vector3f(0, -miwaSag(s) + top + 0.3f, -(1.6f + s));
    }

    /** Where the blade's tip is in the katana's own frame (px): for effects that follow the steel. */
    public static org.joml.Vector3f miwaTip() {
        return new org.joml.Vector3f(0, -miwaSag(MIWA_BLADE), -(1.6f + MIWA_BLADE));
    }

    /** A box segment of the curved blade (or scabbard): its cross-section from y0 to y1, half-width w, from s0 to s1 px. */
    private static void bent(PoseStack.Pose pose, VertexConsumer buf, float start, float s0, float s1, float y0, float y1, float w, int swatch, int light) {
        float sm = (s0 + s1) * 0.5f;
        float slope = 2 * MIWA_SORI * sm / (MIWA_BLADE * MIWA_BLADE);
        PoseStack.Pose p = pose.copy();
        p.translate(0, -miwaSag(s0) / 16f, -(start + s0) / 16f);
        p.rotate(com.mojang.math.Axis.XP.rotation((float) -Math.atan(slope)));
        box(p, buf, -w, y0, -(s1 - s0) - 0.02f, w, y1, 0.02f, swatch, light);
    }

    /**
     * The katana along -z from its grip at the origin, edge toward +y: a 9 px tsuka (two hands' worth) wrapped in a
     * diamond pattern with a gold kashira, a round tsuba, the gold habaki, then a 22.5 px blade with a sori (it curves back
     * toward the spine), a pale hamon along the edge, a dark spine, and an angled kissaki.
     */
    public static void miwaKatana(PoseStack.Pose pose, VertexConsumer buf, int light, boolean blade) {
        // Tsuka: a black core, the wrap crossing it in diamonds, the gold kashira at its end.
        box(pose, buf, -0.6f, -0.72f, -0.4f, 0.6f, 0.72f, MIWA_HANDLE, BLACK, light);
        for (int i = 0; i < 7; i++) {
            float z = 0.2f + i * 1.2f;
            box(pose, buf, -0.66f, -0.78f, z, 0.66f, 0.78f, z + 0.5f, WRAP, light);
        }
        box(pose, buf, -0.7f, -0.82f, MIWA_HANDLE - 0.6f, 0.7f, 0.82f, MIWA_HANDLE + 0.3f, GOLD, light);
        // Tsuba: a rounded guard (two overlapping plates), dark iron.
        box(pose, buf, -1.5f, -1.15f, -1.0f, 1.5f, 1.15f, -0.45f, GUARD, light);
        box(pose, buf, -1.15f, -1.5f, -1.0f, 1.15f, 1.5f, -0.45f, GUARD, light);
        if (!blade) return;
        // Habaki: the gold collar where the blade leaves the guard.
        box(pose, buf, -0.36f, -0.8f, -1.6f, 0.36f, 1.2f, -1.0f, GOLD, light);
        float start = 1.6f;
        for (int i = 0; i < SEGMENTS; i++) {
            float s0 = MIWA_BLADE * i / SEGMENTS, s1 = MIWA_BLADE * (i + 1) / SEGMENTS;
            float k = (s0 + s1) * 0.5f / MIWA_BLADE;
            float h = 1.75f - 0.6f * k;           // the blade narrows toward the point
            boolean point = i >= SEGMENTS - 2;    // the kissaki: the edge sweeps up to meet the spine
            float edgeTop = point ? h * (i == SEGMENTS - 1 ? 0.05f : 0.45f) : h * 0.62f;
            bent(pose, buf, start, s0, s1, -h * 0.38f, edgeTop, 0.24f, STEEL, light);
            bent(pose, buf, start, s0, s1, edgeTop - 0.02f, edgeTop + (point ? 0.22f : 0.42f), 0.14f, EDGE, light);
            bent(pose, buf, start, s0, s1, -h * 0.38f - 0.12f, -h * 0.38f + 0.05f, 0.14f, GUARD, light);
        }
    }

    /** Miwa's scabbard along -z from its mouth at the origin, following the blade's curve, with a gold koiguchi and kojiri. */
    public static void miwaSheath(PoseStack.Pose pose, VertexConsumer buf, int light) {
        float len = MIWA_BLADE + 1.8f;
        for (int i = 0; i < SEGMENTS; i++) {
            float s0 = len * i / SEGMENTS, s1 = len * (i + 1) / SEGMENTS;
            bent(pose, buf, 0f, s0, s1, -0.85f, 1.2f, 0.5f, SHEATH, light);
        }
        box(pose, buf, -0.58f, -0.93f, -0.7f, 0.58f, 1.28f, 0f, GOLD, light);
        bent(pose, buf, 0f, len - 0.8f, len, -0.9f, 1.25f, 0.56f, SHEATH_TRIM, light);
    }

    /** At full slide: how far the sword is out along the scabbard's line, and how far back the scabbard is drawn (px). */
    public static final float MIWA_SLIDE = 3f, MIWA_SAYA_BACK = 4.5f;

    /**
     * Miwa's scabbard at her hip and, if {@code sword}, the sword in it slid {@code out} (0..1) of the way: the blade keeps to
     * the scabbard's curve, so its point never leaves the inside (tools/gen_miwa_anims.py solves her hands to the same path).
     */
    public static void miwaSheathed(PoseStack.Pose pose, VertexConsumer buf, int light, float out, boolean sword) {
        float back = MIWA_SAYA_BACK * out, gap = (MIWA_SLIDE + MIWA_SAYA_BACK) * out;
        PoseStack.Pose saya = pose.copy();
        saya.translate(0, 0, -back / 16f);
        miwaSheath(saya, buf, light);
        if (!sword) return;
        // The part of the blade at the mouth lies along the scabbard there.
        float s = Math.max(0, gap - 1.6f);
        PoseStack.Pose p = saya.copy();
        p.rotate(com.mojang.math.Axis.XP.rotation((float) Math.atan(2 * MIWA_SORI * s / (MIWA_BLADE * MIWA_BLADE))));
        p.translate(0, miwaSag(s) / 16f, gap / 16f);
        miwaKatana(p, buf, light, gap > 0.05f);
    }
}
