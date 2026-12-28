package dev.rick.jjk.client.render;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.rick.jjk.client.anim.PoseKeys;
import dev.rick.jjk.JJK;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.entity.state.HumanoidRenderState;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;

import java.util.HashMap;
import java.util.Map;

/**
 * What the barber of The Last Course does to people, and they have to keep it ({@link dev.rick.jjk.registry.ModAttachments#POMPADOUR}):
 * a long low roll, well out over the brow and round at the end, the sides swept back. It is the colour of their own hair
 * ({@link HairColor}), and it is worn over anything they put on that head.
 */
public class PompadourLayer<S extends HumanoidRenderState, M extends HumanoidModel<S>> extends RenderLayer<S, M> {
    private static final RenderType HAIR = RenderTypes.entityCutout(JJK.id("textures/entity/hair.png"));
    private static final Map<Identifier, int[]> COLORS = new HashMap<>();
    private static long looked;

    /** In the head's pixels (y down, the face to -z): x from, x to, y from, y to, z from, z to, and how much light it gets (0..1). */
    private static final float[][] LOCKS = {
            // Close to the head, and swept back over it.
            {-4.45f, 4.45f, -9.0f, -7.4f, -4.5f, 4.45f, 0.40f},
            {-4.10f, 4.10f, -9.9f, -8.8f, -5.0f, 1.6f, 0.55f},
            {-3.60f, 3.60f, -9.5f, -8.8f, 1.6f, 3.8f, 0.45f},
            // The roll.
            {-4.40f, 4.40f, -10.5f, -7.1f, -9.2f, -4.1f, 0.55f},
            {-3.80f, 3.80f, -11.2f, -10.3f, -8.7f, -2.4f, 0.85f},
            {-2.60f, 2.60f, -11.6f, -11.1f, -7.6f, -3.8f, 0.95f},
            {-3.90f, 3.90f, -10.1f, -6.7f, -10.9f, -9.0f, 0.55f},
            {-3.00f, 3.00f, -9.4f, -6.9f, -11.9f, -10.8f, 0.60f},
            {-3.80f, 3.80f, -7.2f, -6.3f, -9.9f, -5.4f, 0.15f},
            // Down the back.
            {-3.60f, 3.60f, -8.8f, -2.4f, 4.0f, 4.9f, 0.35f},
            {-2.40f, 2.40f, -8.0f, -3.0f, 4.9f, 5.5f, 0.45f},
            // Back over each ear.
            {4.0f, 4.7f, -8.7f, -5.4f, -4.1f, 4.5f, 0.35f}, {-4.7f, -4.0f, -8.7f, -5.4f, -4.1f, 4.5f, 0.35f},
            {4.0f, 5.0f, -8.1f, -6.7f, -3.4f, 4.9f, 0.60f}, {-5.0f, -4.0f, -8.1f, -6.7f, -3.4f, 4.9f, 0.60f},
            // What got away.
            {-2.2f, -1.8f, -7.4f, -5.1f, -4.45f, -4.15f, 0.30f}, {-1.3f, -0.9f, -7.4f, -5.9f, -4.5f, -4.15f, 0.40f}, {1.9f, 2.3f, -7.4f, -5.5f, -4.45f, -4.15f, 0.30f}};

    public PompadourLayer(RenderLayerParent<S, M> parent) {
        super(parent);
    }

    @Override
    public void submit(PoseStack ps, SubmitNodeCollector c, int light, S state, float yRot, float xRot) {
        float much = state.getDataOrDefault(PoseKeys.POMPADOUR, 0f);
        if (much <= 0.01f || state.isInvisible || !(state instanceof AvatarRenderState them)) return;
        float burnt = state.getDataOrDefault(PoseKeys.BURNT, 0f), fire = Math.max(0, burnt - 1);
        int[] hair = burnt <= 0 ? color(them.skin.body().texturePath()) : charred(color(them.skin.body().texturePath()), Math.min(1, burnt), fire, state.ageInTicks);
        ps.pushPose();
        getParentModel().head.translateAndRotate(ps);
        // (It comes up out of the crown.)
        ps.translate(0, -7.4f / 16f, -2 / 16f);
        ps.scale(0.94f + 0.06f * much, much, much);
        ps.translate(0, 7.4f / 16f, 2 / 16f);
        int over = OverlayTexture.pack(OverlayTexture.u(0), OverlayTexture.v(state.hasRedOverlay));
        c.submitCustomGeometry(ps, HAIR, (pose, b) -> {
            // (Alight, it is what lights itself.)
            for (float[] l : LOCKS) lock(pose, b, l, hair, fire > 0 ? 0xF000F0 : light, over);
        });
        ps.popPose();
    }

    /** The same hair, gone to charcoal; and while it burns, glowing from the edges in. */
    private static int[] charred(int[] hair, float k, float fire, float t) {
        int[] coal = {0x0C0B0B, 0x1C1918, 0x3A3431}, out = new int[3];
        float beat = 0.75f + 0.25f * net.minecraft.util.Mth.sin(t * 1.7f);
        int[] ember = {0x5A1204, 0xD84A0C, 0xFFD060};
        for (int i = 0; i < 3; i++) out[i] = blend(blend(hair[i], coal[i], k), ember[i], fire * beat);
        return out;
    }

    private static int blend(int a, int b, float k) {
        int out = 0;
        for (int s = 16; s >= 0; s -= 8) out = out << 8 | Math.round((a >> s & 255) * (1 - k) + (b >> s & 255) * k);
        return out;
    }

    /** What colour a skin's hair is, looked up once; until the skin is there to look at, nobody's. */
    private static int[] color(Identifier skin) {
        int[] known = COLORS.get(skin);
        if (known != null) return known;
        long now = System.currentTimeMillis();
        if (now - looked < 200) return HairColor.PLAIN;
        looked = now;
        Minecraft mc = Minecraft.getInstance();
        if (mc.getTextureManager().getTexture(skin) instanceof DynamicTexture d) {
            NativeImage im = d.getPixels();
            if (im != null && im.getWidth() >= 64) known = HairColor.of(at(im));
        } else {
            try (var in = mc.getResourceManager().open(skin); NativeImage im = NativeImage.read(in)) {
                known = HairColor.of(at(im));
            } catch (java.io.IOException e) {
                known = null;
            }
        }
        if (known == null) return HairColor.PLAIN;
        if (COLORS.size() > 512) COLORS.clear();
        COLORS.put(skin, known);
        return known;
    }

    private static java.util.function.IntBinaryOperator at(NativeImage im) {
        int k = im.getWidth() / 64;
        return (x, y) -> im.getPixel(x * k, y * k);
    }

    /** One lock: strands a pixel wide, side by side, front to back. */
    private static void lock(PoseStack.Pose pose, VertexConsumer b, float[] l, int[] hair, int light, int over) {
        float x0 = l[0], x1 = l[1], y0 = l[2], y1 = l[3], z0 = l[4], z1 = l[5], lit = l[6];
        int n = Math.max(1, Math.round(x1 - x0));
        for (int i = 0; i < n; i++) {
            float a = x0 + (x1 - x0) * i / n, d = x0 + (x1 - x0) * (i + 1) / n, u = Math.floorMod(Math.round((a + d) * 4), 32) / 32f;
            // Pomade: a band of light runs along it, off the middle.
            float mid = (a + d) / 2, gloss = lit > 0.5f && mid > -2.4f && mid < -0.4f ? 0.45f : 0;
            quad(pose, b, a, y0, z1, d, y0, z1, d, y0, z0, a, y0, z0, u, z1, z0, 0, -1, 0, tone(hair, lit + gloss), light, over);
            quad(pose, b, a, y1, z0, d, y1, z0, d, y1, z1, a, y1, z1, u, z0, z1, 0, 1, 0, tone(hair, lit - 0.45f), light, over);
            quad(pose, b, d, y1, z0, a, y1, z0, a, y0, z0, d, y0, z0, u, y1, y0, 0, 0, -1, tone(hair, lit - 0.08f + gloss * 0.6f), light, over);
            quad(pose, b, a, y1, z1, d, y1, z1, d, y0, z1, a, y0, z1, u, y1, y0, 0, 0, 1, tone(hair, lit - 0.1f), light, over);
        }
        // Its sides: the strands run back along them.
        int m = Math.max(1, Math.round(y1 - y0));
        for (int j = 0; j < m; j++) {
            float a = y0 + (y1 - y0) * j / m, d = y0 + (y1 - y0) * (j + 1) / m, u = Math.floorMod(Math.round((a + d) * 4) + 5, 32) / 32f, k = lit - 0.30f * j / m;
            quad(pose, b, x0, a, z0, x0, d, z0, x0, d, z1, x0, a, z1, u, z0, z1, -1, 0, 0, tone(hair, k), light, over);
            quad(pose, b, x1, a, z1, x1, d, z1, x1, d, z0, x1, a, z0, u, z1, z0, 1, 0, 0, tone(hair, k), light, over);
        }
    }

    /** From its shadow through itself to its shine. */
    private static int tone(int[] hair, float k) {
        k = Math.clamp(k, 0, 1) * 2;
        int a = hair[k < 1 ? 0 : 1], b = hair[k < 1 ? 1 : 2], out = 0xFF;
        float f = k < 1 ? k : k - 1;
        for (int s = 16; s >= 0; s -= 8) out = out << 8 | Math.round((a >> s & 255) * (1 - f) + (b >> s & 255) * f);
        return out;
    }

    private static void quad(PoseStack.Pose p, VertexConsumer b, float ax, float ay, float az, float bx, float by, float bz, float cx, float cy, float cz, float dx, float dy, float dz,
                             float u, float from, float to, float nx, float ny, float nz, int color, int light, int over) {
        // (A strand is one column of the picture, and its length runs down it.)
        float w = u + 0.5f / 32, v0 = (from + 16) / 32, v1 = (to + 16) / 32;
        put(p, b, ax, ay, az, w, v0, nx, ny, nz, color, light, over);
        put(p, b, bx, by, bz, w, v0, nx, ny, nz, color, light, over);
        put(p, b, cx, cy, cz, w, v1, nx, ny, nz, color, light, over);
        put(p, b, dx, dy, dz, w, v1, nx, ny, nz, color, light, over);
    }

    private static void put(PoseStack.Pose p, VertexConsumer b, float x, float y, float z, float u, float v, float nx, float ny, float nz, int color, int light, int over) {
        b.addVertex(p, x / 16f, y / 16f, z / 16f).setColor(color).setUv(u, v).setOverlay(over).setLight(light).setNormal(p, nx, ny, nz);
    }
}
