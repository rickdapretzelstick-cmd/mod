package dev.rick.jjk.client.mahito;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.Model;
import net.minecraft.client.renderer.OrderedSubmitNodeCollector;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.texture.UvMapping;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import org.joml.Vector3f;

import java.lang.reflect.InvocationHandler;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Any creature, cut into cubes the size of a pixel of its skin: drawn once, exactly as it stands, into {@link Cells}. Each
 * cube knows its place on the body (from the feet), its place on the texture, and its place on the ball of flesh they are
 * all kneaded into ({@code dx, dy, dz}), given out so that what is close on the body stays close on the ball.
 */
final class Body {
    /** Over this many cubes, a body is cut coarser. */
    private static final int MOST = 4200;

    static final class Cell {
        float x, y, z, ax, ay, az, bx, by, bz, nx, ny, nz, u, v, half;
        float dx, dy, dz, far, rnd;
        int seed, look;
        /** Clothes painted over another cube: this one goes where that one goes, and has no flesh of its own. */
        Cell under;
    }

    static final class Skin {
        final RenderType type;
        final UvMapping uv;
        final List<Cell> cells = new ArrayList<>();

        Skin(RenderType type, UvMapping uv) {
            this.type = type;
            this.uv = uv;
        }
    }

    final List<Skin> skins = new ArrayList<>();
    final List<Cell> all = new ArrayList<>();
    final float width, height;

    private Body(float width, float height) {
        this.width = width;
        this.height = height;
    }

    /** Set while a body is being read, so nothing hides it from us. */
    static boolean reading;

    static Body of(Entity e, float partial) {
        Body b = null;
        for (int step = 1; step <= 4; step++) {
            b = read(e, partial, step);
            if (b.all.size() <= MOST) break;
        }
        b.knead();
        return b;
    }

    private static Body read(Entity e, float partial, int step) {
        Body b = new Body(e.getBbWidth(), e.getBbHeight());
        var dispatcher = Minecraft.getInstance().getEntityRenderDispatcher();
        reading = true;
        try {
            EntityRenderState state = dispatcher.extractEntity(e, partial);
            dispatcher.submit(state, new CameraRenderState(), 0, 0, 0, new PoseStack(), (SubmitNodeCollector) Proxy.newProxyInstance(
                    SubmitNodeCollector.class.getClassLoader(), new Class<?>[] {SubmitNodeCollector.class}, b.reader(step)));
        } finally {
            reading = false;
        }
        Map<Long, Cell> there = new HashMap<>();
        for (Skin s : b.skins) for (Cell c : s.cells) {
            long key = (Math.round(c.x * 200) & 0x3FFFL) << 34 | (Math.round(c.y * 200) & 0x3FFFL) << 20 | (Math.round(c.z * 200) & 0x3FFFL) << 6
                    | Math.round(c.nx + 1) * 9L + Math.round(c.ny + 1) * 3L + Math.round(c.nz + 1);
            c.under = s == b.skins.getFirst() ? null : there.get(key);
            if (c.under == null) {
                there.put(key, c);
                b.all.add(c);
            }
        }
        return b;
    }

    private InvocationHandler reader(int step) {
        return (proxy, method, args) -> {
            String name = method.getName();
            if (name.equals("submitModel") && args.length == 9) {
                read(args, step);
                return null;
            }
            if (name.equals("order")) return proxy;
            if (method.getDeclaringClass() == Object.class) {
                try {
                    return method.invoke(this, args);
                } catch (InvocationTargetException e) {
                    throw e.getCause();
                }
            }
            if (method.isDefault() && method.getDeclaringClass() == OrderedSubmitNodeCollector.class) return InvocationHandler.invokeDefault(proxy, method, args);
            return null;
        };
    }

    @SuppressWarnings("unchecked")
    private void read(Object[] a, int step) {
        RenderType type = (RenderType) a[3];
        // (Its name only: the rest of the text names its settings and textures.)
        String what = type.toString();
        what = what.contains(":") ? what.substring(0, what.indexOf(':')) : what;
        // (Light on top of a body isn't body.)
        if (what.contains("glint") || what.contains("eyes") || what.contains("swirl") || what.contains("outline")) return;
        Model<Object> model = (Model<Object>) a[0];
        UvMapping uv = (UvMapping) a[7];
        Skin skin = null;
        for (Skin s : skins) if (s.type == type && s.uv == uv) skin = s;
        if (skin == null) skins.add(skin = new Skin(type, uv));
        model.setupAnim(a[1]);
        PoseStack ps = (PoseStack) a[2];
        float px = ps.last().pose().transformDirection(new Vector3f(0, 1, 0)).length() / 16;
        model.renderToBuffer(ps, new Cells(skin.cells, px * step), 0, 0, -1);
    }

    /** Takes a model's quads and cuts them into pixels. */
    private static final class Cells implements VertexConsumer {
        private final List<Cell> out;
        private final float px;
        private final float[][] q = new float[4][];
        private int i;
        private float[] cur;

        Cells(List<Cell> out, float px) {
            this.out = out;
            this.px = px;
        }

        @Override
        public void addVertex(float x, float y, float z, int color, float u, float v, int overlay, int light, float nx, float ny, float nz) {
            q[i] = new float[] {x, y, z, u, v};
            if (++i < 4) return;
            i = 0;
            Vector3f a = p(0), ex = p(1).sub(a), ey = p(3).sub(a);
            float lx = ex.length() / px, ly = ey.length() / px;
            if (lx < 0.4f || ly < 0.4f) return;
            int nX = Math.max(1, Mth.floor(lx + 0.4f)), nY = Math.max(1, Mth.floor(ly + 0.4f));
            Vector3f sx = new Vector3f(ex).div(nX), sy = new Vector3f(ey).div(nY), n = new Vector3f(nx, ny, nz).normalize();
            for (int j = 0; j < nX; j++) for (int k = 0; k < nY; k++) {
                float fx = (j + 0.5f) / nX, fy = (k + 0.5f) / nY;
                Cell c = new Cell();
                c.half = px / 2;
                c.x = a.x + ex.x * fx + ey.x * fy - n.x * c.half;
                c.y = a.y + ex.y * fx + ey.y * fy - n.y * c.half;
                c.z = a.z + ex.z * fx + ey.z * fy - n.z * c.half;
                c.ax = sx.x / 2;
                c.ay = sx.y / 2;
                c.az = sx.z / 2;
                c.bx = sy.x / 2;
                c.by = sy.y / 2;
                c.bz = sy.z / 2;
                c.nx = n.x;
                c.ny = n.y;
                c.nz = n.z;
                c.u = q[0][3] + (q[1][3] - q[0][3]) * fx + (q[3][3] - q[0][3]) * fy;
                c.v = q[0][4] + (q[1][4] - q[0][4]) * fx + (q[3][4] - q[0][4]) * fy;
                c.seed = out.size() * 7919 + 13;
                c.rnd = Flesh.rnd(c.seed, 1);
                out.add(c);
            }
        }

        private Vector3f p(int k) {
            return new Vector3f(q[k][0], q[k][1], q[k][2]);
        }

        @Override public VertexConsumer addVertex(float x, float y, float z) { cur = new float[] {x, y, z, 0, 0}; return this; }
        @Override public VertexConsumer setColor(int r, int g, int b, int a) { return this; }
        @Override public VertexConsumer setColor(int c) { return this; }
        @Override public VertexConsumer setUv(float u, float v) { cur[3] = u; cur[4] = v; return this; }
        @Override public VertexConsumer setUv1(int u, int v) { return this; }
        @Override public VertexConsumer setUv2(int u, int v) { return this; }
        @Override public VertexConsumer setUv3(float u, float v) { return this; }
        @Override public VertexConsumer setLineWidth(float w) { return this; }
        @Override public VertexConsumer setNormal(float x, float y, float z) { addVertex(cur[0], cur[1], cur[2], -1, cur[3], cur[4], 0, 0, x, y, z); return this; }
    }

    /** Gives every cube its place on the ball: rings from the top down, and round each ring in the order they stood. */
    private void knead() {
        int n = all.size();
        if (n == 0) return;
        float mid = height / 2, most = 0.01f;
        for (Cell c : all) {
            c.far = Mth.sqrt(c.x * c.x + (c.y - mid) * (c.y - mid) + c.z * c.z);
            most = Math.max(most, c.far);
        }
        for (Cell c : all) c.far /= most;
        Cell[] order = all.toArray(new Cell[0]);
        Arrays.sort(order, Comparator.comparingDouble(c -> -c.y));
        int rings = Math.max(3, Math.round(Mth.sqrt(n * Mth.PI) / 2)), at = 0;
        for (int r = 0; r < rings; r++) {
            float y0 = Mth.cos(Mth.PI * r / rings), y1 = Mth.cos(Mth.PI * (r + 1) / rings);
            int to = r == rings - 1 ? n : Math.min(n, Math.round(n * (1 - y1) / 2));
            Cell[] ring = Arrays.copyOfRange(order, at, Math.max(at, to));
            Arrays.sort(ring, Comparator.comparingDouble(c -> Math.atan2(c.z, c.x)));
            float y = (y0 + y1) / 2, w = Mth.sqrt(1 - y * y);
            for (int k = 0; k < ring.length; k++) {
                float a = Mth.TWO_PI * (k + 0.5f) / ring.length - Mth.PI;
                ring[k].dx = w * Mth.cos(a);
                ring[k].dy = y;
                ring[k].dz = w * Mth.sin(a);
                ring[k].look = Flesh.look(ring[k].dx, y, ring[k].dz, ring[k].seed);
            }
            at = Math.max(at, to);
        }
        for (Skin s : skins) for (Cell c : s.cells) if (c.under != null) {
            Cell o = c.under;
            c.dx = o.dx;
            c.dy = o.dy;
            c.dz = o.dz;
            c.far = o.far;
            c.rnd = o.rnd;
            c.seed = o.seed;
            c.x = o.x + o.nx * 0.004f;
            c.y = o.y + o.ny * 0.004f;
            c.z = o.z + o.nz * 0.004f;
        }
    }
}
