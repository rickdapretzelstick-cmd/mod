package dev.rick.jjk.client.render;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.util.Mth;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * Additive energy geometry (the "lightning" render type: position + color, additive blending). Alpha acts as brightness.
 * All shapes are built around the pose's origin; callers translate to the effect's position first.
 */
public final class Glow {
    public static final RenderType ADDITIVE = additive();

    /**
     * Vanilla's lightning (position + colour, additive), but writing no depth. Vanilla's writes depth, so an all but
     * invisible glow (a halo's faded edge, a sphere's dim side) hid whatever was drawn after it behind it: Hollow
     * Purple's core showed clear wedges where the world came through. Light added on top should never hide anything.
     */
    private static RenderType additive() {
        var pipeline = depthless(net.minecraft.client.renderer.RenderPipelines.LIGHTNING, "glow");
        return dev.rick.jjk.client.mixin.RenderTypeInvoker.jjk$create("jjk_glow",
                net.minecraft.client.renderer.rendertype.RenderSetup.builder(pipeline).sortOnUpload().createRenderSetup());
    }

    /** Vanilla's see-through particles, writing no depth. */
    public static final net.minecraft.client.particle.SingleQuadParticle.Layer THIN = new net.minecraft.client.particle.SingleQuadParticle.Layer(true,
            net.minecraft.client.particle.SingleQuadParticle.Layer.TRANSLUCENT.textureAtlasLocation(),
            depthless(net.minecraft.client.renderer.RenderPipelines.TRANSLUCENT_PARTICLE, "thin_particle"),
            net.minecraft.client.particle.SingleQuadParticle.Layer.TRANSLUCENT.oitPipelineSet());

    /** Position and colour, neither lit nor fogged, that hides what is behind it: a scene's own sea and sky. */
    public static final RenderType SOLID = dev.rick.jjk.client.mixin.RenderTypeInvoker.jjk$create("jjk_solid",
            net.minecraft.client.renderer.rendertype.RenderSetup.builder(depth(net.minecraft.client.renderer.RenderPipelines.DEBUG_QUADS, "solid", true)).createRenderSetup());

    private static com.mojang.renderpearl.api.pipeline.RenderPipeline depthless(com.mojang.renderpearl.api.pipeline.RenderPipeline base, String name) {
        return depth(base, name, false);
    }

    private static com.mojang.renderpearl.api.pipeline.RenderPipeline depth(com.mojang.renderpearl.api.pipeline.RenderPipeline base, String name, boolean writes) {
        var snippet = new com.mojang.renderpearl.api.pipeline.RenderPipeline.Snippet(base.getShaders(), java.util.Optional.of(base.getShaderDefines()),
                java.util.Optional.of(base.getBindGroupLayouts()), base.getColorTargetStates().toArray(new com.mojang.renderpearl.api.pipeline.ColorTargetState[0]),
                base.getColorTargetStates().size(),
                java.util.Optional.of(new com.mojang.renderpearl.api.pipeline.DepthStencilState(base.getDepthStencilState().depthTest(), writes)),
                java.util.Optional.of(base.getPolygonMode()), java.util.Optional.of(base.isCull()),
                base.getVertexFormatBindings().toArray(new com.mojang.renderpearl.api.vertex.VertexFormat[0]), java.util.Optional.of(base.getPrimitiveTopology()),
                base.pushConstantSize());
        return com.mojang.renderpearl.api.pipeline.RenderPipeline.builder(snippet).withLocation(dev.rick.jjk.JJK.id("pipeline/" + name)).build();
    }

    /** Position and colour, see-through, hiding nothing behind it: cubes of an aura ({@link Veil}). */
    static final RenderType VEIL = dev.rick.jjk.client.mixin.RenderTypeInvoker.jjk$create("jjk_veil",
            net.minecraft.client.renderer.rendertype.RenderSetup.builder(depthless(net.minecraft.client.renderer.RenderPipelines.DEBUG_QUADS, "veil")).sortOnUpload().createRenderSetup());

    /** Alpha-blended (not additive) position-colour quads: the "ink" copy of a glow, which shows on white. */
    private static final RenderType INK = RenderTypes.debugQuads();
    /** How strongly glows drawn right now get an ink copy where they sit over Idle Death Gamble's white (0 = none). */
    private static float ink;

    private Glow() {}

    /**
     * Light added to the glowing white of Idle Death Gamble has nothing to add to, so it vanishes there (it only read on
     * Infinite Void's side of a clash). While {@code strength} > 0, every glow drawn over that white also lays down a
     * darker, alpha-blended copy of itself in its own hue, so it stays visible. Callers switch it off again with 0.
     */
    public static void ink(float strength) {
        ink = strength;
    }

    /** Whether what is drawn right now is drawn for {@link BattoDark}: in the colour it knows as light to keep in the dark. */
    private static boolean key;

    /** (See {@link BattoDark}.) Callers switch it off again. */
    static void key(boolean on) {
        key = on;
    }

    /** Colour and brightness as BattoDark's mark (red and blue full, green the brightness). */
    private static VertexConsumer keyed(VertexConsumer buf) {
        return new Key(buf);
    }

    /** What cubes are written to: marked, while {@link #key} is on. */
    static VertexConsumer marked(VertexConsumer buf) {
        return key ? keyed(buf) : buf;
    }

    private record Key(VertexConsumer out) implements VertexConsumer {
        @Override
        public VertexConsumer addVertex(float x, float y, float z) {
            out.addVertex(x, y, z);
            return this;
        }

        @Override
        public VertexConsumer setColor(int r, int g, int b, int a) {
            out.setColor(255, 72 + Math.round(56 * Mth.sqrt(Math.max(r, Math.max(g, b)) / 255f * a / 255f)), 255, 255);
            return this;
        }

        @Override
        public VertexConsumer setColor(int argb) {
            return setColor(argb >> 16 & 255, argb >> 8 & 255, argb & 255, argb >>> 24);
        }

        @Override
        public VertexConsumer setUv(float u, float v) {
            return this;
        }

        @Override
        public VertexConsumer setUv1(int u, int v) {
            return this;
        }

        @Override
        public VertexConsumer setUv2(int u, int v) {
            return this;
        }

        @Override
        public VertexConsumer setUv3(float u, float v) {
            return this;
        }

        @Override
        public VertexConsumer setNormal(float x, float y, float z) {
            return this;
        }

        @Override
        public VertexConsumer setLineWidth(float width) {
            return this;
        }
    }

    private static int lightOrder;

    /**
     * Whether light drawn right now goes on after the solid shapes drawn with it. Within one order the game draws a whole
     * kind at a time, and which kind goes first changes from launch to launch: a beam's white core could end up under its
     * own solid body. Callers switch it off again.
     */
    static void lightOnTop(boolean on) {
        lightOrder = on ? 1 : 0;
    }

    /** Draws something with its light over its solid parts ({@link #lightOnTop}). */
    public static void over(Runnable what) {
        lightOnTop(true);
        try {
            what.run();
        } finally {
            lightOnTop(false);
        }
    }

    private static void submit(net.minecraft.client.renderer.OrderedSubmitNodeCollector c, PoseStack ps, SubmitNodeCollector.CustomGeometryRenderer geo) {
        if (lightOrder > 0 && c instanceof SubmitNodeCollector all) c = all.order(lightOrder);
        if (key) {
            c.submitCustomGeometry(ps, INK, (pose, buf) -> geo.render(pose, keyed(buf)));
            return;
        }
        c.submitCustomGeometry(ps, ADDITIVE, geo);
        if (ink <= 0) return;
        org.joml.Vector3f t = ps.last().pose().getTranslation(new org.joml.Vector3f());
        net.minecraft.world.phys.Vec3 cam = net.minecraft.client.Minecraft.getInstance().gameRenderer.mainCamera().position();
        if (!DomainSpace.overWhite(cam.add(t.x, t.y, t.z))) return;
        float strength = ink;
        c.submitCustomGeometry(ps, INK, (pose, buf) -> geo.render(pose, new Ink(buf, strength)));
    }

    /** Passes vertices through with their colour darkened (hue kept) and their alpha turned into opacity. */
    private record Ink(VertexConsumer out, float strength) implements VertexConsumer {
        private static int dark(int c) {
            return Math.round(c * 0.42f);
        }

        @Override
        public VertexConsumer addVertex(float x, float y, float z) {
            out.addVertex(x, y, z);
            return this;
        }

        @Override
        public VertexConsumer setColor(int r, int g, int b, int a) {
            out.setColor(dark(r), dark(g), dark(b), Math.min(215, Math.round(a * 1.25f * strength)));
            return this;
        }

        @Override
        public VertexConsumer setColor(int argb) {
            return setColor(argb >> 16 & 255, argb >> 8 & 255, argb & 255, argb >>> 24);
        }

        @Override
        public VertexConsumer setUv(float u, float v) {
            out.setUv(u, v);
            return this;
        }

        @Override
        public VertexConsumer setUv1(int u, int v) {
            out.setUv1(u, v);
            return this;
        }

        @Override
        public VertexConsumer setUv2(int u, int v) {
            out.setUv2(u, v);
            return this;
        }

        @Override
        public VertexConsumer setUv3(float u, float v) {
            out.setUv3(u, v);
            return this;
        }

        @Override
        public VertexConsumer setNormal(float x, float y, float z) {
            out.setNormal(x, y, z);
            return this;
        }

        @Override
        public VertexConsumer setLineWidth(float width) {
            out.setLineWidth(width);
            return this;
        }
    }

    /**
     * Sphere with soft edges: brightness falls off toward the silhouette (as seen from {@code toCamera}),
     * so stacked spheres read as a glowing orb rather than a solid ball.
     * @param rim when true the falloff is inverted: bright rim, clear middle (a shell/distortion look)
     */
    /**
     * An opaque-looking white-hot core: as {@link #sphere} (not a rim), but it writes depth like vanilla's lightning, so
     * it hides what's behind it (dust, smoke, a body) instead of letting it show through the light. Only for a core that
     * is solid all over; a soft glow must never write depth (see {@link #ADDITIVE}).
     */
    public static void solidCore(SubmitNodeCollector c, PoseStack ps, float radius, float r, float g, float b, float alpha, Vector3f toCamera) {
        if (Cubes.on()) {
            Cubes.ball(c, ps, radius, r, g, b, alpha * insideFade(ps, radius));
            return;
        }
        final int lat = 10, lon = 18;
        float a = alpha * insideFade(ps, radius);
        Vector3f cam = new Vector3f(toCamera).normalize();
        c.submitCustomGeometry(ps, RenderTypes.lightning(), (pose, buf) -> {
            for (int i = 0; i < lat; i++) {
                float t0 = Mth.PI * i / lat, t1 = Mth.PI * (i + 1) / lat;
                for (int j = 0; j < lon; j++) {
                    float p0 = Mth.TWO_PI * j / lon, p1 = Mth.TWO_PI * (j + 1) / lon;
                    vert(buf, pose, radius, t0, p0, r, g, b, a, cam, false);
                    vert(buf, pose, radius, t1, p0, r, g, b, a, cam, false);
                    vert(buf, pose, radius, t1, p1, r, g, b, a, cam, false);
                    vert(buf, pose, radius, t0, p1, r, g, b, a, cam, false);
                }
            }
        });
    }

    public static void sphere(SubmitNodeCollector c, PoseStack ps, float radius, float r, float g, float b, float alpha, Vector3f toCamera, boolean rim) {
        if (Cubes.on()) {
            if (rim) Cubes.bubble(c, ps, radius, r, g, b, alpha, toCamera);
            else Cubes.ball(c, ps, radius, r, g, b, alpha * insideFade(ps, radius) * 0.8f);
            return;
        }
        final int lat = 10, lon = 18;
        float a = alpha * insideFade(ps, radius);
        Vector3f cam = new Vector3f(toCamera).normalize();
        submit(c, ps, (pose, buf) -> {
            for (int i = 0; i < lat; i++) {
                float t0 = Mth.PI * i / lat, t1 = Mth.PI * (i + 1) / lat;
                for (int j = 0; j < lon; j++) {
                    float p0 = Mth.TWO_PI * j / lon, p1 = Mth.TWO_PI * (j + 1) / lon;
                    vert(buf, pose, radius, t0, p0, r, g, b, a, cam, rim);
                    vert(buf, pose, radius, t1, p0, r, g, b, a, cam, rim);
                    vert(buf, pose, radius, t1, p1, r, g, b, a, cam, rim);
                    vert(buf, pose, radius, t0, p1, r, g, b, a, cam, rim);
                }
            }
        });
    }

    private static void vert(VertexConsumer buf, PoseStack.Pose pose, float radius, float theta, float phi, float r, float g, float b, float a,
                             Vector3f cam, boolean rim) {
        float nx = Mth.sin(theta) * Mth.cos(phi), ny = Mth.cos(theta), nz = Mth.sin(theta) * Mth.sin(phi);
        float facing = Math.abs(nx * cam.x + ny * cam.y + nz * cam.z);
        float k = rim ? (1 - facing) * (1 - facing) : facing * facing;
        buf.addVertex(pose, nx * radius, ny * radius, nz * radius).setColor(r, g, b, a * k);
    }

    /**
     * Additive light seen from inside covers the whole screen. Poses are camera-relative, so the translation is the
     * distance to the camera: dim the effect as the camera gets inside it, down to a hint.
     */
    private static float insideFade(PoseStack ps, float radius) {
        org.joml.Vector3f t = ps.last().pose().getTranslation(new org.joml.Vector3f());
        float d = t.length();
        return d >= radius ? 1f : Math.max(0.2f, d / radius);
    }

    /** Camera-facing disc, bright in the middle and fading to nothing at {@code radius}. */
    public static void halo(SubmitNodeCollector c, PoseStack ps, Quaternionf cameraOrientation, float radius, float r, float g, float b, float alpha) {
        if (Cubes.on()) {
            Cubes.halo(c, ps, radius, r, g, b, alpha * insideFade(ps, radius));
            return;
        }
        float a = alpha * insideFade(ps, radius);
        ps.pushPose();
        ps.rotate(cameraOrientation);
        final int seg = 24;
        submit(c, ps, (pose, buf) -> {
            for (int i = 0; i < seg; i++) {
                float a0 = Mth.TWO_PI * i / seg, a1 = Mth.TWO_PI * (i + 1) / seg;
                buf.addVertex(pose, 0, 0, 0).setColor(r, g, b, a);
                buf.addVertex(pose, Mth.cos(a0) * radius, Mth.sin(a0) * radius, 0).setColor(r, g, b, 0f);
                buf.addVertex(pose, Mth.cos(a1) * radius, Mth.sin(a1) * radius, 0).setColor(r, g, b, 0f);
                buf.addVertex(pose, 0, 0, 0).setColor(r, g, b, a);
            }
        });
        ps.popPose();
    }

    /** Part of a flat ring in the XZ plane, from straight ahead of -Z round, soft on both edges. */
    public static void arc(SubmitNodeCollector c, PoseStack ps, float radius, float width, float part, float r, float g, float b, float a) {
        if (Cubes.on()) {
            Cubes.ring(c, ps, radius, width, -Mth.HALF_PI, part, r, g, b, a, true);
            return;
        }
        final int seg = Math.max(1, Math.round(48 * part));
        if (part <= 0.001f) return;
        submit(c, ps, (pose, buf) -> {
            for (int i = 0; i < seg; i++) {
                float a0 = Mth.TWO_PI * part * i / seg - Mth.HALF_PI, a1 = Mth.TWO_PI * part * (i + 1) / seg - Mth.HALF_PI;
                float c0 = Mth.cos(a0), s0 = Mth.sin(a0), c1 = Mth.cos(a1), s1 = Mth.sin(a1);
                for (int k = -1; k <= 1; k += 2) {
                    float e = radius + k * width / 2;
                    buf.addVertex(pose, c0 * e, 0, s0 * e).setColor(r, g, b, 0f);
                    buf.addVertex(pose, c1 * e, 0, s1 * e).setColor(r, g, b, 0f);
                    buf.addVertex(pose, c1 * radius, 0, s1 * radius).setColor(r, g, b, a);
                    buf.addVertex(pose, c0 * radius, 0, s0 * radius).setColor(r, g, b, a);
                }
            }
        });
    }

    /** A hard stroke on the ground from (x0, z0) to (x1, z1). */
    public static void quad(SubmitNodeCollector c, PoseStack ps, float x0, float z0, float x1, float z1, float half, float r, float g, float b, float a) {
        if (Cubes.on()) {
            Cubes.path(c, ps, new Vector3f[] {new Vector3f(x0, 0.01f, z0), new Vector3f(x1, 0.01f, z1)}, new float[] {half, half}, new float[] {a, a}, r, g, b, false);
            return;
        }
        float dx = x1 - x0, dz = z1 - z0, l = Math.max(1e-4f, Mth.sqrt(dx * dx + dz * dz));
        float px = -dz / l * half, pz = dx / l * half;
        submit(c, ps, (pose, buf) -> {
            buf.addVertex(pose, x0 - px, 0.01f, z0 - pz).setColor(r, g, b, a);
            buf.addVertex(pose, x1 - px, 0.01f, z1 - pz).setColor(r, g, b, a);
            buf.addVertex(pose, x1 + px, 0.01f, z1 + pz).setColor(r, g, b, a);
            buf.addVertex(pose, x0 + px, 0.01f, z0 + pz).setColor(r, g, b, a);
        });
    }

    /** A sliver of light standing on the ground at (x, z), drawn to a point. */
    public static void blade(SubmitNodeCollector c, PoseStack ps, float x, float z, float height, float half, float r, float g, float b, float a) {
        if (Cubes.on()) {
            Cubes.path(c, ps, new Vector3f[] {new Vector3f(x, 0, z), new Vector3f(x, height, z)}, new float[] {half, half * 0.3f}, new float[] {a, 0.1f * a}, r, g, b, true);
            return;
        }
        submit(c, ps, (pose, buf) -> {
            for (int k = 0; k < 2; k++) {
                float wx = k == 0 ? half : 0, wz = k == 0 ? 0 : half;
                buf.addVertex(pose, x - wx, 0, z - wz).setColor(r, g, b, a);
                buf.addVertex(pose, x + wx, 0, z + wz).setColor(r, g, b, a);
                buf.addVertex(pose, x, height, z).setColor(r, g, b, 0f);
                buf.addVertex(pose, x, height, z).setColor(r, g, b, 0f);
            }
        });
    }

    /** Flat ring band in the XZ plane of the current pose, soft on both edges. */
    public static void ring(SubmitNodeCollector c, PoseStack ps, float radius, float width, float r, float g, float b, float a) {
        if (Cubes.on()) {
            Cubes.ring(c, ps, radius, width, 0, 1, r, g, b, a, true);
            return;
        }
        final int seg = 40;
        float inner = radius - width / 2, outer = radius + width / 2;
        submit(c, ps, (pose, buf) -> {
            for (int i = 0; i < seg; i++) {
                float a0 = Mth.TWO_PI * i / seg, a1 = Mth.TWO_PI * (i + 1) / seg;
                float c0 = Mth.cos(a0), s0 = Mth.sin(a0), c1 = Mth.cos(a1), s1 = Mth.sin(a1);
                // Inner half fades in, outer half fades out.
                buf.addVertex(pose, c0 * inner, 0, s0 * inner).setColor(r, g, b, 0f);
                buf.addVertex(pose, c1 * inner, 0, s1 * inner).setColor(r, g, b, 0f);
                buf.addVertex(pose, c1 * radius, 0, s1 * radius).setColor(r, g, b, a);
                buf.addVertex(pose, c0 * radius, 0, s0 * radius).setColor(r, g, b, a);
                buf.addVertex(pose, c0 * radius, 0, s0 * radius).setColor(r, g, b, a);
                buf.addVertex(pose, c1 * radius, 0, s1 * radius).setColor(r, g, b, a);
                buf.addVertex(pose, c1 * outer, 0, s1 * outer).setColor(r, g, b, 0f);
                buf.addVertex(pose, c0 * outer, 0, s0 * outer).setColor(r, g, b, 0f);
            }
        });
    }

    /**
     * A dark beam (alpha-blended, not additive) from the origin along +Z: solid along its middle, feathered to its edges.
     * Additive light can't draw black; this can (Sukuna's slashes have black cores).
     */
    public static void darkBeam(SubmitNodeCollector c, PoseStack ps, float length, float width, float r, float g, float b, float a) {
        if (Cubes.on()) {
            float cut = Math.min(0.4f, Math.min(length * 0.15f, width * 6) / Math.max(1e-3f, length));
            Cubes.line(c, ps, length, width, r, g, b, t -> a * Math.min(1, Math.min(t, 1 - t) / cut), true);
            return;
        }
        c.submitCustomGeometry(ps, INK, (pose, buf) -> {
            for (int k = 0; k < 2; k++) {
                float wx = k == 0 ? width : 0, wy = k == 0 ? 0 : width;
                // Taper at both ends so a slash comes to a point.
                float cut = Math.min(length * 0.15f, width * 6);
                buf.addVertex(pose, -wx, -wy, cut).setColor(r, g, b, 0f);
                buf.addVertex(pose, 0, 0, 0).setColor(r, g, b, a);
                buf.addVertex(pose, 0, 0, length).setColor(r, g, b, a);
                buf.addVertex(pose, -wx, -wy, length - cut).setColor(r, g, b, 0f);
                buf.addVertex(pose, 0, 0, 0).setColor(r, g, b, a);
                buf.addVertex(pose, wx, wy, cut).setColor(r, g, b, 0f);
                buf.addVertex(pose, wx, wy, length - cut).setColor(r, g, b, 0f);
                buf.addVertex(pose, 0, 0, length).setColor(r, g, b, a);
            }
        });
    }

    /** A glowing beam from the origin along +Z of the current pose, as two crossed soft quads. */
    public static void beam(SubmitNodeCollector c, PoseStack ps, float length, float width, float r, float g, float b, float a) {
        if (Cubes.on()) {
            Cubes.line(c, ps, length, width, r, g, b, t -> a * Math.max(r, Math.max(g, b)) * (1 - t), Math.min(r, Math.min(g, b)) > 0.88f);
            return;
        }
        submit(c, ps, (pose, buf) -> {
            for (int k = 0; k < 2; k++) {
                float wx = k == 0 ? width : 0, wy = k == 0 ? 0 : width;
                buf.addVertex(pose, -wx, -wy, 0).setColor(r, g, b, 0f);
                buf.addVertex(pose, 0, 0, 0).setColor(r, g, b, a);
                buf.addVertex(pose, 0, 0, length).setColor(r, g, b, 0f);
                buf.addVertex(pose, -wx, -wy, length).setColor(r, g, b, 0f);
                buf.addVertex(pose, 0, 0, 0).setColor(r, g, b, a);
                buf.addVertex(pose, wx, wy, 0).setColor(r, g, b, 0f);
                buf.addVertex(pose, wx, wy, length).setColor(r, g, b, 0f);
                buf.addVertex(pose, 0, 0, length).setColor(r, g, b, 0f);
            }
        });
    }

    /**
     * Spiral arms in the XZ plane winding from {@code rOuter} into {@code rInner}: the visual signature of pulling inward
     * (Blue) when the phase advances, or of spraying outward (Red) when it runs backwards. Brighter toward the center.
     */
    public static void spiral(SubmitNodeCollector c, PoseStack ps, int arms, float rOuter, float rInner, float turns, float width,
                              float r, float g, float b, float a, float phase) {
        if (Cubes.on()) {
            final int n = 22;
            for (int arm = 0; arm < arms; arm++) {
                Vector3f[] pts = new Vector3f[n];
                float[] w = new float[n], al = new float[n];
                for (int i = 0; i < n; i++) {
                    float t = i / (n - 1f), rad = rOuter * (float) Math.pow(rInner / rOuter, t), an = phase + Mth.TWO_PI * arm / arms + t * turns * Mth.TWO_PI;
                    pts[i] = new Vector3f(Mth.cos(an) * rad, 0, Mth.sin(an) * rad);
                    w[i] = width * (1 - t * 0.6f);
                    al[i] = a * (0.15f + 0.85f * t);
                }
                Cubes.path(c, ps, pts, w, al, r, g, b, true);
            }
            return;
        }
        final int steps = 28;
        submit(c, ps, (pose, buf) -> {
            for (int arm = 0; arm < arms; arm++) {
                float base = phase + Mth.TWO_PI * arm / arms;
                for (int i = 0; i < steps; i++) {
                    float t0 = (float) i / steps, t1 = (float) (i + 1) / steps;
                    float r0 = rOuter * (float) Math.pow(rInner / rOuter, t0), r1 = rOuter * (float) Math.pow(rInner / rOuter, t1);
                    float a0 = base + t0 * turns * Mth.TWO_PI, a1 = base + t1 * turns * Mth.TWO_PI;
                    float w0 = width * (1 - t0 * 0.6f), w1 = width * (1 - t1 * 0.6f);
                    float al0 = a * (0.15f + 0.85f * t0), al1 = a * (0.15f + 0.85f * t1);
                    float c0 = Mth.cos(a0), s0 = Mth.sin(a0), c1 = Mth.cos(a1), s1 = Mth.sin(a1);
                    buf.addVertex(pose, c0 * (r0 - w0), 0, s0 * (r0 - w0)).setColor(r, g, b, 0f);
                    buf.addVertex(pose, c1 * (r1 - w1), 0, s1 * (r1 - w1)).setColor(r, g, b, 0f);
                    buf.addVertex(pose, c1 * r1, 0, s1 * r1).setColor(r, g, b, al1);
                    buf.addVertex(pose, c0 * r0, 0, s0 * r0).setColor(r, g, b, al0);
                    buf.addVertex(pose, c0 * r0, 0, s0 * r0).setColor(r, g, b, al0);
                    buf.addVertex(pose, c1 * r1, 0, s1 * r1).setColor(r, g, b, al1);
                    buf.addVertex(pose, c1 * (r1 + w1), 0, s1 * (r1 + w1)).setColor(r, g, b, 0f);
                    buf.addVertex(pose, c0 * (r0 + w0), 0, s0 * (r0 + w0)).setColor(r, g, b, 0f);
                }
            }
        });
    }

    /** Jagged radial spikes around the origin (unstable, violent energy: Red). {@code seed} changes every tick for flicker. */
    public static void spikes(SubmitNodeCollector c, PoseStack ps, int count, float inner, float outer, float width, float r, float g, float b,
                              float a, long seed) {
        java.util.Random rnd = new java.util.Random(seed);
        for (int i = 0; i < count; i++) {
            ps.pushPose();
            ps.rotate(com.mojang.math.Axis.YP.rotation(rnd.nextFloat() * Mth.TWO_PI));
            ps.rotate(com.mojang.math.Axis.XP.rotation((rnd.nextFloat() - 0.5f) * Mth.PI));
            ps.translate(0, 0, inner);
            beam(c, ps, (outer - inner) * (0.4f + rnd.nextFloat() * 0.6f), width, r, g, b, a * (0.5f + rnd.nextFloat() * 0.5f));
            ps.popPose();
        }
    }

    // --- Shapes with a direction of their own: ribbons, lightning, swirls, ink ---

    /** Where the camera is in the current pose's local space (poses are camera-relative, so the camera is their origin). */
    /**
     * A swept band between two polylines (pose-local): the surface a blade sweeps, base to tip. Each column has its own
     * brightness; the base edge is dimmed by {@code baseShare}, so the light gathers toward the tip where the steel moves
     * fastest. Additive.
     */
    public static void sweep(net.minecraft.client.renderer.OrderedSubmitNodeCollector c, PoseStack ps, Vector3f[] base, Vector3f[] tip, float[] alphas, float baseShare,
                             float r, float g, float b) {
        if (Cubes.on()) {
            if (base.length > 1) Cubes.swept(c, ps, base, tip, alphas, r, g, b);
            return;
        }
        if (base.length < 2) return;
        submit(c, ps, (pose, buf) -> {
            for (int i = 0; i + 1 < base.length; i++) {
                float a0 = alphas[i], a1 = alphas[i + 1];
                if (a0 <= 0.002f && a1 <= 0.002f) continue;
                Vector3f p0 = base[i], q0 = tip[i], p1 = base[i + 1], q1 = tip[i + 1];
                buf.addVertex(pose, p0.x, p0.y, p0.z).setColor(r, g, b, a0 * baseShare);
                buf.addVertex(pose, q0.x, q0.y, q0.z).setColor(r, g, b, a0);
                buf.addVertex(pose, q1.x, q1.y, q1.z).setColor(r, g, b, a1);
                buf.addVertex(pose, p1.x, p1.y, p1.z).setColor(r, g, b, a1 * baseShare);
                // Both windings: a sweep is seen from either side.
                buf.addVertex(pose, p1.x, p1.y, p1.z).setColor(r, g, b, a1 * baseShare);
                buf.addVertex(pose, q1.x, q1.y, q1.z).setColor(r, g, b, a1);
                buf.addVertex(pose, q0.x, q0.y, q0.z).setColor(r, g, b, a0);
                buf.addVertex(pose, p0.x, p0.y, p0.z).setColor(r, g, b, a0 * baseShare);
            }
        });
    }

    /**
     * Many thin streaks at once (sparks), tail to head, camera-facing: each bright at its head and gone at its tail.
     * {@code solid}: alpha-blended in their own colour instead of added, so they show against a bright sky.
     */
    static void streaks(net.minecraft.client.renderer.OrderedSubmitNodeCollector c, PoseStack ps, Vector3f[] tail, Vector3f[] head, float[] width, float[][] col,
                        boolean solid) {
        if (Cubes.on()) {
            Cubes.draw(c, ps, pen -> {
                for (int i = 0; i < head.length; i++) {
                    if (width[i] <= 0) continue;
                    float[] k = col[i];
                    int rgb = Cubes.rgb(k[0], k[1], k[2]);
                    for (int j = 0; j < 3; j++) {
                        Vector3f p = new Vector3f(head[i]).lerp(tail[i], j / 3f);
                        pen.cube(p.x, p.y, p.z, width[i] * (1 - j * 0.3f) * Mth.sqrt(Mth.clamp(k[3], 0, 1)), rgb);
                    }
                }
            });
            return;
        }
        Vector3f cam = cameraLocal(ps);
        SubmitNodeCollector.CustomGeometryRenderer geo = (pose, buf) -> {
            for (int i = 0; i < head.length; i++) {
                if (width[i] <= 0) continue;
                Vector3f a = tail[i], b = head[i], s = new Vector3f(b).sub(a).cross(new Vector3f(cam).sub(b));
                if (s.lengthSquared() < 1e-10f) continue;
                s.normalize().mul(width[i]);
                float[] k = col[i];
                for (int g = -1; g <= 1; g += 2) {
                    float x = s.x * g, y = s.y * g, z = s.z * g;
                    buf.addVertex(pose, a.x, a.y, a.z).setColor(k[0], k[1], k[2], 0f);
                    buf.addVertex(pose, b.x, b.y, b.z).setColor(k[0], k[1], k[2], k[3]);
                    buf.addVertex(pose, b.x + x, b.y + y, b.z + z).setColor(k[0], k[1], k[2], solid ? k[3] : 0f);
                    buf.addVertex(pose, a.x, a.y, a.z).setColor(k[0], k[1], k[2], 0f);
                }
            }
        };
        if (solid) c.submitCustomGeometry(ps, INK, geo);
        else submit(c, ps, geo);
    }

    static Vector3f cameraLocal(PoseStack ps) {
        return new org.joml.Matrix4f(ps.last().pose()).invert().transformPosition(new Vector3f());
    }

    /**
     * A soft ribbon through {@code pts} (pose-local), turned to face the camera all along its length: bright down its
     * middle, feathered to its edges. Each point has its own half-width and brightness, so a ribbon can taper and fade.
     */
    public static void ribbon(net.minecraft.client.renderer.OrderedSubmitNodeCollector c, PoseStack ps, Vector3f[] pts, float[] widths, float[] alphas, float r, float g, float b) {
        if (Cubes.on()) {
            Cubes.path(c, ps, pts, widths, alphas, r, g, b, true);
            return;
        }
        if (pts.length < 2) return;
        Vector3f cam = cameraLocal(ps);
        Vector3f[] side = new Vector3f[pts.length];
        for (int i = 0; i < pts.length; i++) {
            Vector3f t = new Vector3f(pts[Math.min(pts.length - 1, i + 1)]).sub(pts[Math.max(0, i - 1)]);
            Vector3f v = new Vector3f(cam).sub(pts[i]);
            Vector3f s = t.cross(v, new Vector3f());
            if (s.lengthSquared() < 1e-10f) s.set(0, 1, 0);
            side[i] = s.normalize().mul(widths[i]);
        }
        submit(c, ps, (pose, buf) -> {
            for (int i = 0; i + 1 < pts.length; i++) {
                Vector3f p0 = pts[i], p1 = pts[i + 1], s0 = side[i], s1 = side[i + 1];
                float a0 = alphas[i], a1 = alphas[i + 1];
                buf.addVertex(pose, p0.x - s0.x, p0.y - s0.y, p0.z - s0.z).setColor(r, g, b, 0f);
                buf.addVertex(pose, p0.x, p0.y, p0.z).setColor(r, g, b, a0);
                buf.addVertex(pose, p1.x, p1.y, p1.z).setColor(r, g, b, a1);
                buf.addVertex(pose, p1.x - s1.x, p1.y - s1.y, p1.z - s1.z).setColor(r, g, b, 0f);
                buf.addVertex(pose, p0.x, p0.y, p0.z).setColor(r, g, b, a0);
                buf.addVertex(pose, p0.x + s0.x, p0.y + s0.y, p0.z + s0.z).setColor(r, g, b, 0f);
                buf.addVertex(pose, p1.x + s1.x, p1.y + s1.y, p1.z + s1.z).setColor(r, g, b, 0f);
                buf.addVertex(pose, p1.x, p1.y, p1.z).setColor(r, g, b, a1);
            }
        });
    }

    /**
     * A hard-edged, camera-facing band along {@code pts}, alpha-blended (so it can be black): fully opaque across the inner
     * {@code solid} share of each half-width, feathered to nothing at its edge. Black lightning's core and its crimson rim.
     */
    public static void inkBand(net.minecraft.client.renderer.OrderedSubmitNodeCollector c, PoseStack ps, Vector3f[] pts, float[] widths, float solid, float r, float g, float b, float[] alphas) {
        if (Cubes.on()) {
            Cubes.path(c, ps, pts, widths, alphas, r, g, b, false);
            return;
        }
        if (pts.length < 2) return;
        Vector3f cam = cameraLocal(ps);
        Vector3f[] side = new Vector3f[pts.length];
        for (int i = 0; i < pts.length; i++) {
            Vector3f t = new Vector3f(pts[Math.min(pts.length - 1, i + 1)]).sub(pts[Math.max(0, i - 1)]);
            Vector3f v = new Vector3f(cam).sub(pts[i]);
            Vector3f sd = t.cross(v, new Vector3f());
            if (sd.lengthSquared() < 1e-10f) sd.set(0, 1, 0);
            side[i] = sd.normalize().mul(widths[i]);
        }
        c.submitCustomGeometry(ps, INK, (pose, buf) -> {
            for (int i = 0; i + 1 < pts.length; i++) {
                Vector3f p0 = pts[i], p1 = pts[i + 1], s0 = side[i], s1 = side[i + 1];
                float a0 = alphas[i], a1 = alphas[i + 1];
                for (int sign = -1; sign <= 1; sign += 2) {
                    // Solid inner strip.
                    float k = sign * solid;
                    buf.addVertex(pose, p0.x, p0.y, p0.z).setColor(r, g, b, a0);
                    buf.addVertex(pose, p1.x, p1.y, p1.z).setColor(r, g, b, a1);
                    buf.addVertex(pose, p1.x + s1.x * k, p1.y + s1.y * k, p1.z + s1.z * k).setColor(r, g, b, a1);
                    buf.addVertex(pose, p0.x + s0.x * k, p0.y + s0.y * k, p0.z + s0.z * k).setColor(r, g, b, a0);
                    // Feathered edge.
                    float e = sign;
                    buf.addVertex(pose, p0.x + s0.x * k, p0.y + s0.y * k, p0.z + s0.z * k).setColor(r, g, b, a0);
                    buf.addVertex(pose, p1.x + s1.x * k, p1.y + s1.y * k, p1.z + s1.z * k).setColor(r, g, b, a1);
                    buf.addVertex(pose, p1.x + s1.x * e, p1.y + s1.y * e, p1.z + s1.z * e).setColor(r, g, b, 0f);
                    buf.addVertex(pose, p0.x + s0.x * e, p0.y + s0.y * e, p0.z + s0.z * e).setColor(r, g, b, 0f);
                }
            }
        });
    }

    /** Takes the corners of quads, four at a time. */
    public interface Painter {
        void vertex(Vector3f p, float r, float g, float b, float a);
    }

    /** Free-form quads painted over what is behind them (alpha-blended, both sides). */
    public static void painted(net.minecraft.client.renderer.OrderedSubmitNodeCollector c, PoseStack ps, java.util.function.Consumer<Painter> quads) {
        c.submitCustomGeometry(ps, INK, (pose, buf) -> quads.accept((p, r, g, b, a) -> buf.addVertex(pose, p.x, p.y, p.z).setColor(r, g, b, a)));
    }

    /**
     * A band lying flat on the ground along {@code pts}, solid across the inner {@code solid} share of each half-width and
     * feathered to nothing at its edge: alpha-blended (a mark in the earth), or added as light.
     */
    public static void groundBand(net.minecraft.client.renderer.OrderedSubmitNodeCollector c, PoseStack ps, Vector3f[] pts, float[] widths, float solid, float r, float g, float b, float[] alphas, boolean light) {
        if (Cubes.on()) {
            Cubes.path(c, ps, pts, widths, alphas, r, g, b, light);
            return;
        }
        if (pts.length < 2) return;
        Vector3f[] side = new Vector3f[pts.length];
        for (int i = 0; i < pts.length; i++) {
            Vector3f t = new Vector3f(pts[Math.min(pts.length - 1, i + 1)]).sub(pts[Math.max(0, i - 1)]);
            Vector3f sd = new Vector3f(-t.z, 0, t.x);
            if (sd.lengthSquared() < 1e-10f) sd.set(0, 0, 0);
            else sd.normalize();
            side[i] = sd.mul(widths[i]);
        }
        SubmitNodeCollector.CustomGeometryRenderer geo = (pose, buf) -> {
            for (int i = 0; i + 1 < pts.length; i++) {
                if (widths[i] <= 0 && widths[i + 1] <= 0 || alphas[i] <= 0 && alphas[i + 1] <= 0) continue;
                Vector3f p0 = pts[i], p1 = pts[i + 1], s0 = side[i], s1 = side[i + 1];
                for (int sign = -1; sign <= 1; sign += 2) {
                    float k = sign * solid;
                    buf.addVertex(pose, p0.x, p0.y, p0.z).setColor(r, g, b, alphas[i]);
                    buf.addVertex(pose, p1.x, p1.y, p1.z).setColor(r, g, b, alphas[i + 1]);
                    buf.addVertex(pose, p1.x + s1.x * k, p1.y, p1.z + s1.z * k).setColor(r, g, b, alphas[i + 1]);
                    buf.addVertex(pose, p0.x + s0.x * k, p0.y, p0.z + s0.z * k).setColor(r, g, b, alphas[i]);
                    buf.addVertex(pose, p0.x + s0.x * k, p0.y, p0.z + s0.z * k).setColor(r, g, b, alphas[i]);
                    buf.addVertex(pose, p1.x + s1.x * k, p1.y, p1.z + s1.z * k).setColor(r, g, b, alphas[i + 1]);
                    buf.addVertex(pose, p1.x + s1.x * sign, p1.y, p1.z + s1.z * sign).setColor(r, g, b, 0f);
                    buf.addVertex(pose, p0.x + s0.x * sign, p0.y, p0.z + s0.z * sign).setColor(r, g, b, 0f);
                }
            }
        };
        if (light) submit(c, ps, geo);
        else c.submitCustomGeometry(ps, INK, geo);
    }

    /**
     * Black lightning from {@code a} to {@code b} (pose-local): many short jagged segments, a solid black core with hard
     * edges and only a thin crimson rim (both alpha-blended, so it stays black on sky or snow), with {@code forks} short
     * branches. Change {@code seed} every tick and it re-jags, so it crackles. {@code jag} 0 draws a straight streak.
     */
    public static void blackBolt(SubmitNodeCollector c, PoseStack ps, Vector3f a, Vector3f b, float width, float jag, int forks, float[] core,
                                 float[] rim, float alpha, long seed) {
        java.util.Random rnd = new java.util.Random(seed);
        float len = new Vector3f(b).sub(a).length();
        if (len < 1e-3f) return;
        int segs = jag <= 0 ? 2 : Mth.clamp(Math.round(len * 7f), 6, 32);
        Vector3f[] main = jag <= 0 ? new Vector3f[] {new Vector3f(a), new Vector3f(a).lerp(b, 0.5f), new Vector3f(b)} : zigzag(a, b, segs, len * jag, rnd);
        // A straight streak (jag 0) is a plain black speed line: no crimson rim.
        inkChannel(c, ps, main, width, core, jag <= 0 ? null : rim, alpha);
        for (int f = 0; f < forks; f++) {
            int at = 1 + rnd.nextInt(Math.max(1, main.length - 2));
            Vector3f from = main[at];
            Vector3f dir = new Vector3f(b).sub(a).normalize().add((rnd.nextFloat() - 0.5f) * 0.9f, (rnd.nextFloat() - 0.5f) * 0.9f, (rnd.nextFloat() - 0.5f) * 0.9f)
                    .normalize();
            float fl = len * (0.2f + rnd.nextFloat() * 0.25f) * (1f - (float) at / main.length * 0.5f);
            Vector3f to = new Vector3f(from).add(dir.mul(fl));
            inkChannel(c, ps, zigzag(from, to, Math.max(3, Math.round(fl * 7f)), fl * jag, rnd), width * 0.55f, core, rim, alpha * 0.9f);
        }
    }

    private static void inkChannel(SubmitNodeCollector c, PoseStack ps, Vector3f[] pts, float width, float[] core, float[] rim, float alpha) {
        if (Cubes.on()) {
            Cubes.lightning(c, ps, pts, width, core, rim, alpha);
            return;
        }
        int n = pts.length;
        float[] wr = new float[n], wc = new float[n], a = new float[n], ar = new float[n];
        for (int i = 0; i < n; i++) {
            float t = (float) i / (n - 1);
            // Thick at the root, thinning to a point at the tip.
            float taper = Math.max(0.15f, 1f - t * 0.85f) * Math.min(1f, 0.6f + t * 8f);
            wc[i] = width * taper;
            wr[i] = width * taper * 1.6f;
            a[i] = alpha;
            ar[i] = alpha * 0.9f;
        }
        if (rim != null) inkBand(c, ps, pts, wr, 0.5f, rim[0], rim[1], rim[2], ar);
        inkBand(c, ps, pts, wc, 0.75f, core[0], core[1], core[2], a);
    }

    /** Points from {@code a} to {@code b}, each knocked sideways: sharp zigzags along the whole length, pinned at the ends. */
    private static Vector3f[] zigzag(Vector3f a, Vector3f b, int segments, float jag, java.util.Random rnd) {
        Vector3f d = new Vector3f(b).sub(a);
        Vector3f u = Math.abs(d.y) < 0.9f * d.length() ? d.cross(0, 1, 0, new Vector3f()) : d.cross(1, 0, 0, new Vector3f());
        u.normalize();
        Vector3f w = d.cross(u, new Vector3f()).normalize();
        Vector3f[] pts = new Vector3f[segments + 1];
        float side = 1;
        for (int i = 0; i <= segments; i++) {
            float t = (float) i / segments;
            float amp = i == 0 || i == segments ? 0 : jag * (0.4f + rnd.nextFloat() * 0.9f) * Math.min(1f, Math.min(t, 1 - t) * 6f);
            side = -side;
            float ang = rnd.nextFloat() * Mth.TWO_PI;
            float along = (rnd.nextFloat() - 0.5f) * 0.6f / segments;
            pts[i] = new Vector3f(a).lerp(b, Mth.clamp(t + (i == 0 || i == segments ? 0 : along), 0, 1))
                    .add(new Vector3f(u).mul(side * Math.abs(Mth.cos(ang)) * amp)).add(new Vector3f(w).mul(Mth.sin(ang) * amp));
        }
        return pts;
    }

    /**
     * A sharp, thin ring in the XZ plane, alpha-blended (it can be dark): a band of {@code width} at {@code radius}, solid in
     * its middle and feathered at both edges. The pressure rings of a punch, a shockwave's front.
     */
    public static void inkRing(SubmitNodeCollector c, PoseStack ps, float radius, float width, float r, float g, float b, float a) {
        if (Cubes.on()) {
            Cubes.ring(c, ps, radius, width * 1.4f, 0, 1, r, g, b, a, false);
            return;
        }
        final int n = 48;
        float in = Math.max(0, radius - width), mid0 = Math.max(0, radius - width * 0.35f), mid1 = radius + width * 0.35f, out = radius + width;
        c.submitCustomGeometry(ps, INK, (pose, buf) -> {
            for (int i = 0; i < n; i++) {
                float t0 = Mth.TWO_PI * i / n, t1 = Mth.TWO_PI * (i + 1) / n;
                float c0 = Mth.cos(t0), s0 = Mth.sin(t0), c1 = Mth.cos(t1), s1 = Mth.sin(t1);
                float[][] bands = {{in, 0f, mid0, a}, {mid0, a, mid1, a}, {mid1, a, out, 0f}};
                for (float[] q : bands) {
                    // Both windings: the ring is seen from either side.
                    buf.addVertex(pose, c0 * q[0], 0, s0 * q[0]).setColor(r, g, b, q[1]);
                    buf.addVertex(pose, c1 * q[0], 0, s1 * q[0]).setColor(r, g, b, q[1]);
                    buf.addVertex(pose, c1 * q[2], 0, s1 * q[2]).setColor(r, g, b, q[3]);
                    buf.addVertex(pose, c0 * q[2], 0, s0 * q[2]).setColor(r, g, b, q[3]);
                    buf.addVertex(pose, c0 * q[2], 0, s0 * q[2]).setColor(r, g, b, q[3]);
                    buf.addVertex(pose, c1 * q[2], 0, s1 * q[2]).setColor(r, g, b, q[3]);
                    buf.addVertex(pose, c1 * q[0], 0, s1 * q[0]).setColor(r, g, b, q[1]);
                    buf.addVertex(pose, c0 * q[0], 0, s0 * q[0]).setColor(r, g, b, q[1]);
                }
            }
        });
    }

    /**
     * A ring of pushed air in the XZ plane (the impact kit's shockwave): a soft translucent band round {@code radius},
     * {@code width} wide, with a bright inner lip and a ragged, wispy outer edge (each of its points reaches out by its own
     * amount, from {@code seed}). Alpha-blended, both sides.
     */
    public static void airRing(SubmitNodeCollector c, PoseStack ps, float radius, float width, float r, float g, float b, float alpha, long seed) {
        if (Cubes.on()) {
            Cubes.ring(c, ps, radius, width * 1.6f, (seed & 7) * 0.8f, 1, r, g, b, alpha * 0.7f, false);
            return;
        }
        final int n = 40;
        java.util.Random rnd = new java.util.Random(seed);
        float[] reach = new float[n + 1];
        for (int i = 0; i < n; i++) reach[i] = i % 2 == 0 ? 0.5f + rnd.nextFloat() * 0.5f : 1.1f + rnd.nextFloat() * 1.3f;
        reach[n] = reach[0];
        Vector3f x = new Vector3f(1, 0, 0), z = new Vector3f(0, 0, 1);
        c.submitCustomGeometry(ps, INK, (pose, buf) -> {
            for (int i = 0; i < n; i++) {
                float a0 = Mth.TWO_PI * i / n, a1 = Mth.TWO_PI * (i + 1) / n;
                Vector3f in0 = onCircle(x, z, radius - width * 0.35f, a0), in1 = onCircle(x, z, radius - width * 0.35f, a1);
                Vector3f lip0 = onCircle(x, z, radius, a0), lip1 = onCircle(x, z, radius, a1);
                Vector3f out0 = onCircle(x, z, radius + width * reach[i], a0), out1 = onCircle(x, z, radius + width * reach[i + 1], a1);
                quad(buf, pose, in0, lip0, lip1, in1, alpha * 0.25f, alpha, alpha, alpha * 0.25f, r, g, b);
                quad(buf, pose, lip0, out0, out1, lip1, alpha, 0f, 0f, alpha, r, g, b);
            }
        });
    }

    private static Vector3f onCircle(Vector3f u, Vector3f v, float radius, float ang) {
        return new Vector3f(u).mul(Mth.cos(ang) * radius).add(new Vector3f(v).mul(Mth.sin(ang) * radius));
    }

    /** A quad with per-corner alpha, both windings. */
    private static void quad(VertexConsumer buf, PoseStack.Pose pose, Vector3f p0, Vector3f p1, Vector3f p2, Vector3f p3, float a0, float a1, float a2,
                             float a3, float r, float g, float b) {
        buf.addVertex(pose, p0.x, p0.y, p0.z).setColor(r, g, b, a0);
        buf.addVertex(pose, p1.x, p1.y, p1.z).setColor(r, g, b, a1);
        buf.addVertex(pose, p2.x, p2.y, p2.z).setColor(r, g, b, a2);
        buf.addVertex(pose, p3.x, p3.y, p3.z).setColor(r, g, b, a3);
        buf.addVertex(pose, p3.x, p3.y, p3.z).setColor(r, g, b, a3);
        buf.addVertex(pose, p2.x, p2.y, p2.z).setColor(r, g, b, a2);
        buf.addVertex(pose, p1.x, p1.y, p1.z).setColor(r, g, b, a1);
        buf.addVertex(pose, p0.x, p0.y, p0.z).setColor(r, g, b, a0);
    }

    /** Points from {@code a} to {@code b} knocked sideways at random, hardly at the ends and most in the middle. */
    public static Vector3f[] jagged(Vector3f a, Vector3f b, int segments, float jag, java.util.Random rnd) {
        Vector3f d = new Vector3f(b).sub(a);
        Vector3f u = Math.abs(d.y) < 0.9f * d.length() ? d.cross(0, 1, 0, new Vector3f()) : d.cross(1, 0, 0, new Vector3f());
        u.normalize();
        Vector3f w = d.cross(u, new Vector3f()).normalize();
        Vector3f[] pts = new Vector3f[segments + 1];
        for (int i = 0; i <= segments; i++) {
            float t = (float) i / segments;
            float amp = jag * Mth.sin(Mth.PI * t) * (0.5f + rnd.nextFloat() * 0.8f);
            float ang = rnd.nextFloat() * Mth.TWO_PI;
            pts[i] = new Vector3f(a).lerp(b, t).add(new Vector3f(u).mul(Mth.cos(ang) * amp)).add(new Vector3f(w).mul(Mth.sin(ang) * amp));
        }
        return pts;
    }

    /**
     * Lightning from {@code a} to {@code b} (pose-local): a jagged coloured channel with a white-hot core and a couple of
     * forks. Pass a {@code seed} that changes every tick or two and it crackles.
     */
    public static void bolt(net.minecraft.client.renderer.OrderedSubmitNodeCollector c, PoseStack ps, Vector3f a, Vector3f b, float width, float r, float g, float bl, float alpha, long seed) {
        java.util.Random rnd = new java.util.Random(seed);
        float len = new Vector3f(b).sub(a).length();
        int segs = Mth.clamp(Math.round(len * 2.2f), 4, 18);
        Vector3f[] main = jagged(a, b, segs, len * 0.16f, rnd);
        channel(c, ps, main, width, r, g, bl, alpha);
        int forks = len > 2 ? 1 + rnd.nextInt(3) : 0;
        for (int f = 0; f < forks; f++) {
            Vector3f from = main[1 + rnd.nextInt(Math.max(1, main.length - 2))];
            Vector3f dir = new Vector3f(b).sub(a).normalize().add(rnd.nextFloat() - 0.5f, rnd.nextFloat() - 0.5f, rnd.nextFloat() - 0.5f).normalize();
            Vector3f to = new Vector3f(from).add(dir.mul(len * (0.2f + rnd.nextFloat() * 0.25f)));
            channel(c, ps, jagged(from, to, Math.max(3, segs / 3), len * 0.06f, rnd), width * 0.55f, r, g, bl, alpha * 0.75f);
        }
    }

    private static void channel(net.minecraft.client.renderer.OrderedSubmitNodeCollector c, PoseStack ps, Vector3f[] pts, float width, float r, float g, float b, float alpha) {
        if (Cubes.on()) {
            Cubes.lightning(c, ps, pts, width * 0.6f, new float[] {1f, 1f, 1f}, new float[] {r, g, b}, alpha);
            return;
        }
        float[] w = new float[pts.length], a = new float[pts.length], wc = new float[pts.length];
        for (int i = 0; i < pts.length; i++) {
            float t = (float) i / (pts.length - 1);
            float taper = 0.35f + 0.65f * Mth.sin(Mth.PI * Math.min(1f, t * 1.15f + 0.05f));
            w[i] = width * taper;
            wc[i] = width * 0.3f * taper;
            a[i] = alpha;
        }
        ribbon(c, ps, pts, w, a, r, g, b);
        ribbon(c, ps, pts, wc, a, 1f, 1f, 1f);
    }

    /**
     * A comet-tailed arc in the XZ plane of the current pose (tilt the pose to tilt it): its head at {@code head}
     * radians, sweeping back {@code sweep} radians to a faded, thinned tail. Wind and energy whipping round something.
     */
    public static void swirl(SubmitNodeCollector c, PoseStack ps, float radius, float head, float sweep, float width, float r, float g, float b,
                             float alpha, float rise) {
        final int n = 18;
        Vector3f[] pts = new Vector3f[n];
        float[] w = new float[n], a = new float[n];
        for (int i = 0; i < n; i++) {
            float t = (float) i / (n - 1);
            float ang = head - sweep * t;
            float rad = radius * (1 + 0.08f * t);
            pts[i] = new Vector3f(Mth.cos(ang) * rad, -rise * t, Mth.sin(ang) * rad);
            w[i] = width * (1 - 0.75f * t);
            a[i] = alpha * (1 - t) * (1 - t) * Math.min(1f, (1 - t) * 6f);
        }
        ribbon(c, ps, pts, w, a, r, g, b);
    }

    /**
     * A blot of dark, dense energy facing the camera (alpha-blended, so it can be darker than what's behind it): a solid
     * body with a ragged, churning edge. Blue's dark-blue ink, Purple's magenta mass, smoke.
     */
    public static void inkBlob(SubmitNodeCollector c, PoseStack ps, Quaternionf camRot, float radius, float r, float g, float b, float alpha,
                               long seed, float time) {
        if (Cubes.on()) {
            Cubes.cloud(c, ps, radius, r, g, b, alpha * insideFade(ps, radius), seed, time);
            return;
        }
        java.util.Random rnd = new java.util.Random(seed);
        float s1 = rnd.nextFloat() * 10, s2 = rnd.nextFloat() * 10, s3 = rnd.nextFloat() * 10;
        float a = alpha * insideFade(ps, radius);
        ps.pushPose();
        ps.rotate(camRot);
        final int seg = 28;
        float[] edge = new float[seg + 1];
        for (int i = 0; i <= seg; i++) {
            float th = Mth.TWO_PI * i / seg;
            edge[i] = radius * (0.8f + 0.16f * Mth.sin(3 * th + s1 + time * 0.13f) + 0.1f * Mth.sin(5 * th + s2 - time * 0.21f)
                    + 0.06f * Mth.sin(9 * th + s3 + time * 0.37f));
        }
        edge[seg] = edge[0];
        c.submitCustomGeometry(ps, INK, (pose, buf) -> {
            for (int i = 0; i < seg; i++) {
                float a0 = Mth.TWO_PI * i / seg, a1 = Mth.TWO_PI * (i + 1) / seg;
                float c0 = Mth.cos(a0), n0 = Mth.sin(a0), c1 = Mth.cos(a1), n1 = Mth.sin(a1);
                float i0 = edge[i] * 0.72f, i1 = edge[i + 1] * 0.72f;
                buf.addVertex(pose, 0, 0, 0).setColor(r, g, b, a);
                buf.addVertex(pose, c0 * i0, n0 * i0, 0).setColor(r, g, b, a * 0.92f);
                buf.addVertex(pose, c1 * i1, n1 * i1, 0).setColor(r, g, b, a * 0.92f);
                buf.addVertex(pose, 0, 0, 0).setColor(r, g, b, a);
                buf.addVertex(pose, c0 * i0, n0 * i0, 0).setColor(r, g, b, a * 0.92f);
                buf.addVertex(pose, c0 * edge[i], n0 * edge[i], 0).setColor(r, g, b, 0f);
                buf.addVertex(pose, c1 * edge[i + 1], n1 * edge[i + 1], 0).setColor(r, g, b, 0f);
                buf.addVertex(pose, c1 * i1, n1 * i1, 0).setColor(r, g, b, a * 0.92f);
            }
        });
        ps.popPose();
    }

    /**
     * A ragged ring of dark energy facing the camera, clear in the middle so whatever burns inside it shows through: the
     * dark rim of Hollow Purple's mass around its white-hot core.
     */
    public static void inkRing(SubmitNodeCollector c, PoseStack ps, Quaternionf camRot, float inner, float outer, float r, float g, float b,
                               float alpha, long seed, float time) {
        if (Cubes.on()) {
            ps.pushPose();
            ps.rotate(camRot);
            ps.rotate(com.mojang.math.Axis.XP.rotationDegrees(90));
            Cubes.ring(c, ps, (inner + outer) / 2, outer - inner, time * 0.05f, 1, r, g, b, alpha * insideFade(ps, outer), false);
            ps.popPose();
            return;
        }
        java.util.Random rnd = new java.util.Random(seed);
        float s1 = rnd.nextFloat() * 10, s2 = rnd.nextFloat() * 10, s3 = rnd.nextFloat() * 10;
        float a = alpha * insideFade(ps, outer);
        ps.pushPose();
        ps.rotate(camRot);
        final int seg = 36;
        float[] out = new float[seg + 1], in = new float[seg + 1];
        for (int i = 0; i <= seg; i++) {
            float th = Mth.TWO_PI * (i % seg) / seg;
            out[i] = outer * (0.84f + 0.1f * Mth.sin(4 * th + s1 + time * 0.11f) + 0.07f * Mth.sin(7 * th + s2 - time * 0.23f)
                    + 0.05f * Mth.sin(13 * th + s3 + time * 0.41f));
            in[i] = inner * (0.95f + 0.05f * Mth.sin(5 * th + s2 + time * 0.3f));
        }
        c.submitCustomGeometry(ps, INK, (pose, buf) -> {
            for (int i = 0; i < seg; i++) {
                float a0 = Mth.TWO_PI * i / seg, a1 = Mth.TWO_PI * (i + 1) / seg;
                float c0 = Mth.cos(a0), n0 = Mth.sin(a0), c1 = Mth.cos(a1), n1 = Mth.sin(a1);
                float[] r0 = {in[i] * 0.78f, in[i], Mth.lerp(0.72f, in[i], out[i]), out[i]};
                float[] r1 = {in[i + 1] * 0.78f, in[i + 1], Mth.lerp(0.72f, in[i + 1], out[i + 1]), out[i + 1]};
                float[] al = {0f, a, a * 0.9f, 0f};
                for (int k = 0; k < 3; k++) {
                    buf.addVertex(pose, c0 * r0[k], n0 * r0[k], 0).setColor(r, g, b, al[k]);
                    buf.addVertex(pose, c0 * r0[k + 1], n0 * r0[k + 1], 0).setColor(r, g, b, al[k + 1]);
                    buf.addVertex(pose, c1 * r1[k + 1], n1 * r1[k + 1], 0).setColor(r, g, b, al[k + 1]);
                    buf.addVertex(pose, c1 * r1[k], n1 * r1[k], 0).setColor(r, g, b, al[k]);
                }
            }
        });
        ps.popPose();
    }

    /**
     * A shock shell: a sphere lit only at its very silhouette, a crisp bright outline around a faint body (space being
     * shoved outward or dragged in), where {@link #sphere} with {@code rim} is a soft, wide glassy rim.
     */
    public static void shell(SubmitNodeCollector c, PoseStack ps, float radius, float r, float g, float b, float alpha, Vector3f toCamera) {
        if (Cubes.on()) {
            Cubes.bubble(c, ps, radius, r, g, b, alpha, toCamera);
            return;
        }
        final int lat = 16, lon = 32;
        float a = alpha * insideFade(ps, radius);
        Vector3f cam = new Vector3f(toCamera).normalize();
        submit(c, ps, (pose, buf) -> {
            for (int i = 0; i < lat; i++) {
                float t0 = Mth.PI * i / lat, t1 = Mth.PI * (i + 1) / lat;
                for (int j = 0; j < lon; j++) {
                    float p0 = Mth.TWO_PI * j / lon, p1 = Mth.TWO_PI * (j + 1) / lon;
                    shellVert(buf, pose, radius, t0, p0, r, g, b, a, cam);
                    shellVert(buf, pose, radius, t1, p0, r, g, b, a, cam);
                    shellVert(buf, pose, radius, t1, p1, r, g, b, a, cam);
                    shellVert(buf, pose, radius, t0, p1, r, g, b, a, cam);
                }
            }
        });
    }

    private static void shellVert(VertexConsumer buf, PoseStack.Pose pose, float radius, float theta, float phi, float r, float g, float b, float a,
                                  Vector3f cam) {
        float nx = Mth.sin(theta) * Mth.cos(phi), ny = Mth.cos(theta), nz = Mth.sin(theta) * Mth.sin(phi);
        float edge = 1 - Math.abs(nx * cam.x + ny * cam.y + nz * cam.z);
        float e2 = edge * edge, k = e2 * e2 * edge * 1.15f + edge * 0.06f;
        buf.addVertex(pose, nx * radius, ny * radius, nz * radius).setColor(r, g, b, a * k);
    }

    /** {@link #sphere}, alpha-blended instead of added: a dark mass or a dark shell (with {@code rim}) that shows on anything. */
    public static void inkSphere(SubmitNodeCollector c, PoseStack ps, float radius, float r, float g, float b, float alpha, Vector3f toCamera, boolean rim) {
        if (Cubes.on()) {
            if (rim) Cubes.bubble(c, ps, radius, Math.max(r, 0.02f), g, b, alpha * 4, toCamera);
            else Cubes.ball(c, ps, radius, r, g, b, alpha * insideFade(ps, radius));
            return;
        }
        final int lat = 14, lon = 26;
        float a = alpha * insideFade(ps, radius);
        Vector3f cam = new Vector3f(toCamera).normalize();
        c.submitCustomGeometry(ps, INK, (pose, buf) -> {
            for (int i = 0; i < lat; i++) {
                float t0 = Mth.PI * i / lat, t1 = Mth.PI * (i + 1) / lat;
                for (int j = 0; j < lon; j++) {
                    float p0 = Mth.TWO_PI * j / lon, p1 = Mth.TWO_PI * (j + 1) / lon;
                    vert(buf, pose, radius, t0, p0, r, g, b, a, cam, rim);
                    vert(buf, pose, radius, t1, p0, r, g, b, a, cam, rim);
                    vert(buf, pose, radius, t1, p1, r, g, b, a, cam, rim);
                    vert(buf, pose, radius, t0, p1, r, g, b, a, cam, rim);
                }
            }
        });
    }

    /** Layered energy orb: white-hot core, colored body, soft outer glow, halo. */
    public static void orb(SubmitNodeCollector c, PoseStack ps, Quaternionf camOrientation, Vector3f toCamera, float radius, float[] color,
                           float intensity) {
        if (Cubes.on()) {
            Cubes.ball(c, ps, radius * 0.72f, 1f, 1f, 1f, Math.min(1, 1.2f * intensity));
            Cubes.ball(c, ps, radius, color[0], color[1], color[2], 0.62f * Math.min(1, intensity));
            Cubes.halo(c, ps, radius * 2.4f, color[0], color[1], color[2], 0.3f * intensity);
            return;
        }
        sphere(c, ps, radius * 0.45f, 1f, 1f, 1f, 0.9f * intensity, toCamera, false);
        sphere(c, ps, radius, color[0], color[1], color[2], 0.75f * intensity, toCamera, false);
        sphere(c, ps, radius * 1.6f, color[0], color[1], color[2], 0.25f * intensity, toCamera, false);
        halo(c, ps, camOrientation, radius * 3.2f, color[0], color[1], color[2], 0.28f * intensity);
    }

    /** A beam's radius at a distance along it (for {@link #tube}). */
    public interface Radius {
        double at(double s);
    }

    /**
     * A glowing tube from the origin along {@code n} ({@code u}, {@code v} complete the frame), {@code length} long, its
     * radius given along it. Each vertex is as bright as the surface faces the camera ({@code cam}, relative to the
     * origin), so it reads as a volume with soft edges from any side rather than as crossed ribbons.
     */
    public static void tube(SubmitNodeCollector c, PoseStack ps, Vector3f n, Vector3f u, Vector3f v, float length, Radius radius,
                            int rings, int sides, float r, float g, float b, float a, Vector3f cam, float edge) {
        tube(c, ps, n, u, v, length, radius, rings, sides, r, g, b, a, cam, edge, false);
    }

    /**
     * As {@link #tube}; {@code solid} draws it alpha-blended instead of as added light, densest where it faces the camera,
     * so a beam's body reads as a solid mass of energy even against a bright sky (additive light alone washes out there).
     */
    public static void tube(SubmitNodeCollector c, PoseStack ps, Vector3f n, Vector3f u, Vector3f v, float length, Radius radius,
                            int rings, int sides, float r, float g, float b, float a, Vector3f cam, float edge, boolean solid) {
        if (Cubes.on()) {
            Cubes.prism(c, ps, n, u, v, 0, length, radius, s -> 1, null, r, g, b, a);
            return;
        }
        if (length <= 0.01f || a <= 0.003f) return;
        SubmitNodeCollector.CustomGeometryRenderer geo = (pose, buf) -> {
            float[][] px = new float[rings + 1][], py = new float[rings + 1][], pz = new float[rings + 1][], al = new float[rings + 1][];
            for (int i = 0; i <= rings; i++) {
                float sAt = length * i / rings;
                float rad = (float) radius.at(sAt);
                px[i] = new float[sides]; py[i] = new float[sides]; pz[i] = new float[sides]; al[i] = new float[sides];
                for (int j = 0; j < sides; j++) {
                    float ang = Mth.TWO_PI * j / sides;
                    float cs = Mth.cos(ang), sn = Mth.sin(ang);
                    float nx = u.x * cs + v.x * sn, ny = u.y * cs + v.y * sn, nz = u.z * cs + v.z * sn;
                    float x = n.x * sAt + nx * rad, y = n.y * sAt + ny * rad, z = n.z * sAt + nz * rad;
                    px[i][j] = x; py[i][j] = y; pz[i][j] = z;
                    float tx = cam.x - x, ty = cam.y - y, tz = cam.z - z;
                    float inv = Mth.invSqrt(tx * tx + ty * ty + tz * tz + 1e-6f);
                    float face = Math.abs((nx * tx + ny * ty + nz * tz) * inv);
                    al[i][j] = rad < 0.01f ? 0f : a * (edge + (1 - edge) * (solid ? face : face * face));
                }
            }
            for (int i = 0; i < rings; i++) {
                for (int j = 0; j < sides; j++) {
                    int k = (j + 1) % sides;
                    buf.addVertex(pose, px[i][j], py[i][j], pz[i][j]).setColor(r, g, b, al[i][j]);
                    buf.addVertex(pose, px[i + 1][j], py[i + 1][j], pz[i + 1][j]).setColor(r, g, b, al[i + 1][j]);
                    buf.addVertex(pose, px[i + 1][k], py[i + 1][k], pz[i + 1][k]).setColor(r, g, b, al[i + 1][k]);
                    buf.addVertex(pose, px[i][k], py[i][k], pz[i][k]).setColor(r, g, b, al[i][k]);
                    // Both sides: seen end-on (or from inside its aura) a beam is mostly the far side of its walls.
                    buf.addVertex(pose, px[i][k], py[i][k], pz[i][k]).setColor(r, g, b, al[i][k]);
                    buf.addVertex(pose, px[i + 1][k], py[i + 1][k], pz[i + 1][k]).setColor(r, g, b, al[i + 1][k]);
                    buf.addVertex(pose, px[i + 1][j], py[i + 1][j], pz[i + 1][j]).setColor(r, g, b, al[i + 1][j]);
                    buf.addVertex(pose, px[i][j], py[i][j], pz[i][j]).setColor(r, g, b, al[i][j]);
                }
            }
        };
        if (solid) c.submitCustomGeometry(ps, INK, geo);
        else submit(c, ps, geo);
    }

    /** A dark (alpha-blended) band wrapped round a beam, {@code from} to {@code to} along it at radius {@code rad}. */
    public static void inkBand(SubmitNodeCollector c, PoseStack ps, Vector3f n, Vector3f u, Vector3f v, float from, float to, float rad,
                               int sides, float r, float g, float b, float a) {
        if (Cubes.on()) {
            Cubes.prism(c, ps, n, u, v, from, to, s -> rad, s -> 1, null, Math.max(r, 0.05f), g, b, 1);
            return;
        }
        if (rad <= 0.02f || a <= 0.01f) return;
        c.submitCustomGeometry(ps, INK, (pose, buf) -> {
            for (int j = 0; j < sides; j++) {
                float a0 = Mth.TWO_PI * j / sides, a1 = Mth.TWO_PI * (j + 1) / sides;
                float x0 = (u.x * Mth.cos(a0) + v.x * Mth.sin(a0)) * rad, y0 = (u.y * Mth.cos(a0) + v.y * Mth.sin(a0)) * rad,
                        z0 = (u.z * Mth.cos(a0) + v.z * Mth.sin(a0)) * rad;
                float x1 = (u.x * Mth.cos(a1) + v.x * Mth.sin(a1)) * rad, y1 = (u.y * Mth.cos(a1) + v.y * Mth.sin(a1)) * rad,
                        z1 = (u.z * Mth.cos(a1) + v.z * Mth.sin(a1)) * rad;
                buf.addVertex(pose, n.x * from + x0, n.y * from + y0, n.z * from + z0).setColor(r, g, b, a);
                buf.addVertex(pose, n.x * to + x0, n.y * to + y0, n.z * to + z0).setColor(r, g, b, a);
                buf.addVertex(pose, n.x * to + x1, n.y * to + y1, n.z * to + z1).setColor(r, g, b, a);
                buf.addVertex(pose, n.x * from + x1, n.y * from + y1, n.z * from + z1).setColor(r, g, b, a);
                buf.addVertex(pose, n.x * from + x1, n.y * from + y1, n.z * from + z1).setColor(r, g, b, a);
                buf.addVertex(pose, n.x * to + x1, n.y * to + y1, n.z * to + z1).setColor(r, g, b, a);
                buf.addVertex(pose, n.x * to + x0, n.y * to + y0, n.z * to + z0).setColor(r, g, b, a);
                buf.addVertex(pose, n.x * from + x0, n.y * from + y0, n.z * from + z0).setColor(r, g, b, a);
            }
        });
    }

    /** A glowing strip through {@code pts} (relative to the pose), always turned to face {@code cam}: arcs and spirals. */
    public static void strip(SubmitNodeCollector c, PoseStack ps, Vector3f[] pts, float width, float r, float g, float b, float a, Vector3f cam) {
        if (Cubes.on()) {
            if (pts.length < 2 || a <= 0.003f) return;
            float[] w = new float[pts.length], al = new float[pts.length];
            for (int i = 0; i < pts.length; i++) {
                w[i] = width;
                al[i] = a * Mth.sin(Mth.PI * i / (pts.length - 1));
            }
            Cubes.path(c, ps, pts, w, al, r, g, b, true);
            return;
        }
        if (pts.length < 2 || a <= 0.003f) return;
        submit(c, ps, (pose, buf) -> {
            // One edge direction for each point, shared by the two pieces that meet there: with one for each piece, every bend was a crack.
            Vector3f[] sides = new Vector3f[pts.length];
            Vector3f last = null;
            for (int i = 0; i < pts.length; i++) {
                Vector3f p = pts[i], toCam = new Vector3f(cam).sub(p);
                Vector3f in = i == 0 ? null : edge(pts[i - 1], p, toCam), out = i + 1 == pts.length ? null : edge(p, pts[i + 1], toCam);
                Vector3f one = in == null ? out : in;
                if (one == null) {
                    sides[i] = last == null ? new Vector3f() : new Vector3f(last);
                    continue;
                }
                Vector3f side = new Vector3f(one);
                if (in != null && out != null) {
                    side.add(in.dot(out) < 0 ? new Vector3f(out).negate() : out).normalize();
                    // (As wide across each piece as it was, but no long spikes.)
                    side.mul(1 / Math.max(0.6f, side.dot(in)));
                }
                side.mul(width);
                if (last != null && last.dot(side) < 0) side.negate();
                sides[i] = last = side;
            }
            for (int i = 0; i + 1 < pts.length; i++) {
                Vector3f p0 = pts[i], p1 = pts[i + 1], s0 = sides[i], s1 = sides[i + 1];
                float a0 = a * (float) Math.sin(Math.PI * i / (pts.length - 1)), a1 = a * (float) Math.sin(Math.PI * (i + 1) / (pts.length - 1));
                buf.addVertex(pose, p0.x - s0.x, p0.y - s0.y, p0.z - s0.z).setColor(r, g, b, 0f);
                buf.addVertex(pose, p0.x, p0.y, p0.z).setColor(r, g, b, a0);
                buf.addVertex(pose, p1.x, p1.y, p1.z).setColor(r, g, b, a1);
                buf.addVertex(pose, p1.x - s1.x, p1.y - s1.y, p1.z - s1.z).setColor(r, g, b, 0f);
                buf.addVertex(pose, p0.x, p0.y, p0.z).setColor(r, g, b, a0);
                buf.addVertex(pose, p0.x + s0.x, p0.y + s0.y, p0.z + s0.z).setColor(r, g, b, 0f);
                buf.addVertex(pose, p1.x + s1.x, p1.y + s1.y, p1.z + s1.z).setColor(r, g, b, 0f);
                buf.addVertex(pose, p1.x, p1.y, p1.z).setColor(r, g, b, a1);
            }
        });
    }

    /** Which way is across, for a piece of a strip seen from {@code toCam}; null: it is seen end on, or is no length at all. */
    private static Vector3f edge(Vector3f from, Vector3f to, Vector3f toCam) {
        Vector3f side = new Vector3f(to).sub(from).cross(toCam);
        return side.lengthSquared() < 1e-8f ? null : side.normalize();
    }

    /** Brightness along a beam, 0..1+, at a distance along it (for {@link #prism}). */
    public interface Shade {
        float at(double s);
    }

    /**
     * A glowing SQUARE prism from the origin along {@code n}: its sides along {@code u} (side) and {@code v} (up), its
     * half-width given along it, its brightness too. Each face is as bright as it faces the camera (so it reads as a
     * block of energy, its edges and corners crisp, not as a tube); {@code solid} draws it alpha-blended instead of as
     * added light, so its body holds up as a mass against a bright sky.
     */
    public static void prism(SubmitNodeCollector c, PoseStack ps, Vector3f n, Vector3f u, Vector3f v, float from, float to, Radius half, Shade shade,
                             int rings, float r, float g, float b, float a, Vector3f cam, float edge, boolean solid) {
        if (Cubes.on()) {
            if (to - from > 0.01f && a > 0.003f) Cubes.prism(c, ps, n, u, v, from, to, half, shade, bend, r, g, b, a);
            return;
        }
        final Bend way = bend;
        if (to - from <= 0.01f || a <= 0.003f) return;
        // The four faces: their outward normals, and the two corners each spans (as multiples of u and v).
        float[][] faces = {{1, 0, 1, -1, 1, 1}, {0, 1, 1, 1, -1, 1}, {-1, 0, -1, 1, -1, -1}, {0, -1, -1, -1, 1, -1}};
        SubmitNodeCollector.CustomGeometryRenderer geo = (pose, buf) -> {
            for (float[] f : faces) {
                float nx = u.x * f[0] + v.x * f[1], ny = u.y * f[0] + v.y * f[1], nz = u.z * f[0] + v.z * f[1];
                for (int i = 0; i < rings; i++) {
                    float s0 = from + (to - from) * i / rings, s1 = from + (to - from) * (i + 1) / rings;
                    float h0 = (float) half.at(s0), h1 = (float) half.at(s1);
                    if (h0 < 0.01f && h1 < 0.01f) continue;
                    float k0 = shade.at(s0), k1 = shade.at(s1);
                    float[][] q = {
                            corner(way, n, u, v, s0, h0, f[2], f[3]), corner(way, n, u, v, s1, h1, f[2], f[3]),
                            corner(way, n, u, v, s1, h1, f[4], f[5]), corner(way, n, u, v, s0, h0, f[4], f[5])};
                    float[] al = new float[4];
                    for (int k = 0; k < 4; k++) {
                        float tx = cam.x - q[k][0], ty = cam.y - q[k][1], tz = cam.z - q[k][2];
                        float inv = Mth.invSqrt(tx * tx + ty * ty + tz * tz + 1e-6f);
                        float face = Math.abs((nx * tx + ny * ty + nz * tz) * inv);
                        float kk = k == 0 || k == 3 ? k0 : k1;
                        al[k] = a * kk * (edge + (1 - edge) * (solid ? (float) Math.sqrt(face) : face));
                    }
                    for (int k = 0; k < 4; k++) buf.addVertex(pose, q[k][0], q[k][1], q[k][2]).setColor(r, g, b, Math.min(1f, al[k]));
                    for (int k = 3; k >= 0; k--) buf.addVertex(pose, q[k][0], q[k][1], q[k][2]).setColor(r, g, b, Math.min(1f, al[k]));
                }
            }
        };
        if (solid) c.submitCustomGeometry(ps, INK, geo);
        else submit(c, ps, geo);
    }

    /** How far off its straight line a beam's middle runs at a distance along it: a beam curving onto something. */
    interface Bend {
        Vector3f at(double s);
    }

    @org.jetbrains.annotations.Nullable private static Bend bend;

    /** The curve every beam shape submitted from now on follows (null: straight again). */
    static void bend(@org.jetbrains.annotations.Nullable Bend b) {
        bend = b;
    }

    private static float[] corner(@org.jetbrains.annotations.Nullable Bend b, Vector3f n, Vector3f u, Vector3f v, float s, float h, float cu, float cv) {
        Vector3f o = b == null ? null : b.at(s);
        float ox = o == null ? 0 : o.x, oy = o == null ? 0 : o.y, oz = o == null ? 0 : o.z;
        return new float[] {n.x * s + (u.x * cu + v.x * cv) * h + ox, n.y * s + (u.y * cu + v.y * cv) * h + oy, n.z * s + (u.z * cu + v.z * cv) * h + oz};
    }

    /**
     * A square sheet of light across a beam at {@code s} along it, {@code half} out each way: seen head-on, a stack of
     * them fills the square solid (a prism seen end-on is only its rim), from the side they are edge-on and all but vanish.
     */
    public static void slice(SubmitNodeCollector c, PoseStack ps, Vector3f n, Vector3f u, Vector3f v, float s, float half, float r, float g, float b,
                             float a, float centre) {
        // (A beam of cubes is filled already.)
        if (Cubes.on()) return;
        if (half <= 0.01f || a <= 0.003f) return;
        submit(c, ps, (pose, buf) -> {
            float cx = n.x * s, cy = n.y * s, cz = n.z * s;
            // Four triangles-as-quads from the bright middle out to the square's edge, so it glows from the centre.
            float[][] cs = {{1, 1}, {-1, 1}, {-1, -1}, {1, -1}};
            for (int i = 0; i < 4; i++) {
                float[] p0 = cs[i], p1 = cs[(i + 1) % 4];
                float x0 = cx + (u.x * p0[0] + v.x * p0[1]) * half, y0 = cy + (u.y * p0[0] + v.y * p0[1]) * half, z0 = cz + (u.z * p0[0] + v.z * p0[1]) * half;
                float x1 = cx + (u.x * p1[0] + v.x * p1[1]) * half, y1 = cy + (u.y * p1[0] + v.y * p1[1]) * half, z1 = cz + (u.z * p1[0] + v.z * p1[1]) * half;
                for (int side = 0; side < 2; side++) {
                    buf.addVertex(pose, cx, cy, cz).setColor(r, g, b, Math.min(1f, a * centre));
                    if (side == 0) {
                        buf.addVertex(pose, x0, y0, z0).setColor(r, g, b, a);
                        buf.addVertex(pose, x1, y1, z1).setColor(r, g, b, a);
                    } else {
                        buf.addVertex(pose, x1, y1, z1).setColor(r, g, b, a);
                        buf.addVertex(pose, x0, y0, z0).setColor(r, g, b, a);
                    }
                    buf.addVertex(pose, cx, cy, cz).setColor(r, g, b, Math.min(1f, a * centre));
                }
            }
        });
    }

    /** A square outline frame (a shock front, a flare) at {@code s} along {@code n}, {@code half} out, {@code width} thick. */
    public static void squareRing(SubmitNodeCollector c, PoseStack ps, Vector3f n, Vector3f u, Vector3f v, float s, float half, float width, float spin,
                                  float r, float g, float b, float a) {
        if (Cubes.on()) {
            float cs = Mth.cos(spin), sn = Mth.sin(spin);
            Vector3f uu = new Vector3f(u).mul(cs).add(new Vector3f(v).mul(sn)), vv = new Vector3f(v).mul(cs).sub(new Vector3f(u).mul(sn));
            Vector3f[] pts = new Vector3f[5];
            float[] w = new float[5], al = new float[5];
            for (int i = 0; i < 5; i++) {
                float p = i % 4 == 0 || i == 3 ? 1 : -1, q = i % 4 < 2 ? 1 : -1;
                pts[i] = new Vector3f(n).mul(s).add(new Vector3f(uu).mul(p * half)).add(new Vector3f(vv).mul(q * half));
                w[i] = width * 0.5f;
                al[i] = a;
            }
            Cubes.path(c, ps, pts, w, al, r, g, b, true);
            return;
        }
        if (half <= 0.01f || a <= 0.003f) return;
        float cs = Mth.cos(spin), sn = Mth.sin(spin);
        Vector3f uu = new Vector3f(u).mul(cs).add(new Vector3f(v).mul(sn)), vv = new Vector3f(v).mul(cs).sub(new Vector3f(u).mul(sn));
        submit(c, ps, (pose, buf) -> {
            float[][] k = {{1, 1}, {-1, 1}, {-1, -1}, {1, -1}};
            float in = Math.max(0, half - width);
            for (int i = 0; i < 4; i++) {
                float[] p0 = k[i], p1 = k[(i + 1) % 4];
                float[][] q = new float[4][];
                q[0] = pt(n, uu, vv, s, p0[0] * half, p0[1] * half);
                q[1] = pt(n, uu, vv, s, p1[0] * half, p1[1] * half);
                q[2] = pt(n, uu, vv, s, p1[0] * in, p1[1] * in);
                q[3] = pt(n, uu, vv, s, p0[0] * in, p0[1] * in);
                float[] alpha = {a * 0.2f, a * 0.2f, a, a};
                for (int j = 0; j < 4; j++) buf.addVertex(pose, q[j][0], q[j][1], q[j][2]).setColor(r, g, b, alpha[j]);
                for (int j = 3; j >= 0; j--) buf.addVertex(pose, q[j][0], q[j][1], q[j][2]).setColor(r, g, b, alpha[j]);
            }
        });
    }

    private static float[] pt(Vector3f n, Vector3f u, Vector3f v, float s, float a, float b) {
        return new float[] {n.x * s + u.x * a + v.x * b, n.y * s + u.y * a + v.y * b, n.z * s + u.z * a + v.z * b};
    }
}
