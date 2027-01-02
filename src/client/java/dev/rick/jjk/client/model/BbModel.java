package dev.rick.jjk.client.model;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.mojang.blaze3d.ProjectionType;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * A Blockbench model ({@code .bbmodel}, any format) drawn as it is in Blockbench: its bone hierarchy with pivots and rest
 * rotations, cubes with their own rotations, and per-face UVs. Coordinates stay Blockbench's (pixels, y up, the model's
 * front toward -z); the renderer turns the whole model to face where its entity faces.
 *
 * <p>Bones are posed with Blockbench's animator convention, so animations made in Blockbench play back the same: a
 * bone's rotation is added to its rest rotation with x and y negated (Bedrock style: x -90 swings a hanging arm forward),
 * its offset is in pixels with x negated, and its scale scales the bone and everything under it.
 */
public final class BbModel {
    /** One cube: corners, pivot, rest rotation (radians, applied Z then Y then X), and UVs per face (null = no face). */
    public record Cube(Vector3f from, Vector3f to, Vector3f origin, Vector3f rot, float[][] uv) {}

    /** A bone: pivot, rest rotation (radians), cubes and child bones. */
    public static final class Group {
        public final String name;
        public final Vector3f origin;
        public final Vector3f rot;
        public final List<Cube> cubes = new ArrayList<>();
        public final List<Group> children = new ArrayList<>();
        @Nullable public final Group parent;
        @Nullable private Flat flat;

        /** All of this bone's own faces, ready to be drawn. */
        public Flat flat() {
            if (flat == null) flat = new Flat(cubes);
            return flat;
        }

        Group(String name, Vector3f origin, Vector3f rot, @Nullable Group parent) {
            this.name = name;
            this.origin = origin;
            this.rot = rot;
            this.parent = parent;
        }
    }

    /** A bone's pose for one frame: rotation (radians, animator axes), offset (pixels), scale; any may be null. */
    /** Moves the corners of a bone's own cubes about, before the bone itself is turned: the i-th one drawn of them, always the same one. */
    public interface Warp {
        void at(int i, Vector3f corner);
    }

    public interface Posing {
        @Nullable float[] rot(String bone);

        @Nullable float[] pos(String bone);

        @Nullable float[] scale(String bone);

        /** How what hangs on this bone is bent out of shape, if it is. */
        @Nullable
        default Warp warp(String bone) {
            return null;
        }

        /** Which of this bone's own cubes aren't there, if any. */
        @Nullable
        default java.util.BitSet gone(String bone) {
            return null;
        }

        Posing REST = new Posing() {
            public float[] rot(String bone) {
                return null;
            }

            public float[] pos(String bone) {
                return null;
            }

            public float[] scale(String bone) {
                return null;
            }
        };
    }

    // Face order: north, south, east, west, up, down.
    private static final String[] FACES = {"north", "south", "east", "west", "up", "down"};

    public final String name;
    public final List<Group> roots = new ArrayList<>();
    public final Map<String, Group> bones = new HashMap<>();
    public final float texW, texH;
    /** Model extents (pixels): min and max corner of every cube at rest. */
    public final Vector3f min = new Vector3f(Float.MAX_VALUE), max = new Vector3f(-Float.MAX_VALUE);

    private BbModel(String name, float texW, float texH) {
        this.name = name;
        this.texW = texW;
        this.texH = texH;
    }

    public static BbModel parse(String name, JsonObject o) {
        float tw = 16, th = 16;
        if (o.has("resolution")) {
            tw = o.getAsJsonObject("resolution").get("width").getAsFloat();
            th = o.getAsJsonObject("resolution").get("height").getAsFloat();
        }
        BbModel m = new BbModel(name, tw, th);
        Map<String, JsonObject> elements = new HashMap<>();
        for (JsonElement e : o.getAsJsonArray("elements")) {
            JsonObject eo = e.getAsJsonObject();
            elements.put(eo.get("uuid").getAsString(), eo);
        }
        for (JsonElement e : o.getAsJsonArray("outliner")) {
            if (e.isJsonObject()) m.roots.add(m.group(e.getAsJsonObject(), null, elements));
        }
        return m;
    }

    private Group group(JsonObject o, @Nullable Group parent, Map<String, JsonObject> elements) {
        Group g = new Group(o.get("name").getAsString(), vec(o, "origin", 0), rad(vec(o, "rotation", 0)), parent);
        bones.put(g.name, g);
        for (JsonElement c : o.getAsJsonArray("children")) {
            if (c.isJsonObject()) {
                g.children.add(group(c.getAsJsonObject(), g, elements));
            } else {
                JsonObject eo = elements.get(c.getAsString());
                if (eo == null || eo.has("type") && !eo.get("type").getAsString().equals("cube")) continue;
                if (eo.has("visibility") && !eo.get("visibility").getAsBoolean()) continue;
                g.cubes.add(cube(eo));
            }
        }
        return g;
    }

    private Cube cube(JsonObject o) {
        Vector3f from = vec(o, "from", 0), to = vec(o, "to", 0);
        float inflate = o.has("inflate") ? o.get("inflate").getAsFloat() : 0;
        from.sub(inflate, inflate, inflate);
        to.add(inflate, inflate, inflate);
        min.min(from);
        max.max(to);
        float[][] uv = new float[6][];
        JsonObject faces = o.getAsJsonObject("faces");
        for (int i = 0; i < 6; i++) {
            if (faces == null || !faces.has(FACES[i])) continue;
            JsonObject f = faces.getAsJsonObject(FACES[i]);
            if (!f.has("uv") || f.has("texture") && f.get("texture").isJsonNull()) continue;
            JsonArray a = f.getAsJsonArray("uv");
            uv[i] = new float[]{a.get(0).getAsFloat() / texW, a.get(1).getAsFloat() / texH, a.get(2).getAsFloat() / texW, a.get(3).getAsFloat() / texH,
                    f.has("rotation") ? f.get("rotation").getAsFloat() : 0};
        }
        return new Cube(from, to, vec(o, "origin", 0), rad(vec(o, "rotation", 0)), uv);
    }

    private static Vector3f vec(JsonObject o, String key, float def) {
        if (!o.has(key)) return new Vector3f(def);
        JsonArray a = o.getAsJsonArray(key);
        return new Vector3f(a.get(0).getAsFloat(), a.get(1).getAsFloat(), a.get(2).getAsFloat());
    }

    private static Vector3f rad(Vector3f deg) {
        return deg.mul((float) (Math.PI / 180));
    }

    // ---------------------------------------------------------------- posing

    /** A bone's local transform for a frame: T(pivot + offset) R(rest + pose) S T(-pivot). */
    private static void apply(Matrix4f m, Group g, Posing pose) {
        float[] p = pose.pos(g.name), r = pose.rot(g.name), s = pose.scale(g.name);
        m.translate(g.origin.x + (p == null ? 0 : -p[0]), g.origin.y + (p == null ? 0 : p[1]), g.origin.z + (p == null ? 0 : p[2]));
        float rx = g.rot.x, ry = g.rot.y, rz = g.rot.z;
        if (r != null) {
            rx -= r[0];
            ry -= r[1];
            rz += r[2];
        }
        if (rx != 0 || ry != 0 || rz != 0) m.rotate(new Quaternionf().rotationZYX(rz, ry, rx));
        if (s != null) m.scale(s[0], s[1], s[2]);
        m.translate(-g.origin.x, -g.origin.y, -g.origin.z);
    }

    /**
     * Where a bone's pivot is, in the model's space (pixels) with the given pose, or null for an unknown bone. The pivot
     * is moved by {@code offset} (pixels, in the bone's own frame) first, for points like a fingertip or an eye.
     */
    @Nullable
    public Vector3f locate(String bone, Posing pose, Vector3f offset) {
        Matrix4f m = frame(bone, pose);
        return m == null ? null : m.transformPosition(new Vector3f(bones.get(bone).origin).add(offset));
    }

    /** Where a bone turns, and how it is turned at rest (radians); null for an unknown bone. */
    public Vector3f @Nullable [] bone(String name) {
        Group g = bones.get(name);
        return g == null ? null : new Vector3f[] {new Vector3f(g.origin), new Vector3f(g.rot)};
    }

    /** Where a bone's own space is in the model's, with the given pose; null for an unknown bone. */
    @Nullable
    public Matrix4f frame(String bone, Posing pose) {
        Group g = bones.get(bone);
        if (g == null) return null;
        List<Group> chain = new ArrayList<>();
        for (Group c = g; c != null; c = c.parent) chain.addFirst(c);
        Matrix4f m = new Matrix4f();
        for (Group c : chain) apply(m, c, pose);
        return m;
    }

    // ---------------------------------------------------------------- drawing

    /** Draws the model through {@code base} (already placed, turned and scaled to pixels) with the given pose. */
    public void render(PoseStack.Pose base, VertexConsumer buf, Posing pose, int light, int argb) {
        render(base, buf, pose, light, argb, OverlayTexture.NO_OVERLAY);
    }

    /** As {@link #render(PoseStack.Pose, VertexConsumer, Posing, int, int)}, with an overlay (a white or red flash). */
    public void render(PoseStack.Pose base, VertexConsumer buf, Posing pose, int light, int argb, int overlay) {
        render(base, buf, pose, light, argb, overlay, false);
    }

    /**
     * As above; {@code unshaded} writes one fixed normal for every face, so the entity shader lights every face
     * alike at its brightest (no darker sides or underside): a model that should always look bright, like Rika.
     */
    public void render(PoseStack.Pose base, VertexConsumer buf, Posing pose, int light, int argb, int overlay, boolean unshaded) {
        Matrix4f m = new Matrix4f();
        for (Group g : roots) draw(base, buf, g, m, pose, light, argb, overlay, unshaded);
    }

    /** As above, each bone into a place of its own. */
    public void render(PoseStack.Pose base, java.util.function.Function<String, VertexConsumer> into, Posing pose, int light, int argb) {
        Matrix4f m = new Matrix4f();
        for (Group g : roots) draw(base, into, g, m, pose, light, argb);
    }

    private void draw(PoseStack.Pose base, java.util.function.Function<String, VertexConsumer> into, Group g, Matrix4f parent, Posing pose, int light, int argb) {
        float[] size = pose.scale(g.name);
        if (size != null && Math.max(Math.abs(size[0]), Math.max(Math.abs(size[1]), Math.abs(size[2]))) < 0.01f) return;
        Matrix4f m = new Matrix4f(parent);
        apply(m, g, pose);
        if (!g.cubes.isEmpty()) faces(base, into.apply(g.name), g.flat(), m, pose.warp(g.name), pose.gone(g.name), light, argb, OverlayTexture.NO_OVERLAY, true);
        for (Group child : g.children) draw(base, into, child, m, pose, light, argb);
    }

    private void draw(PoseStack.Pose base, VertexConsumer buf, Group g, Matrix4f parent, Posing pose, int light, int argb, int overlay, boolean unshaded) {
        // (Shrunk to nothing: not there.)
        float[] size = pose.scale(g.name);
        if (size != null && Math.max(Math.abs(size[0]), Math.max(Math.abs(size[1]), Math.abs(size[2]))) < 0.01f) return;
        Matrix4f m = new Matrix4f(parent);
        apply(m, g, pose);
        if (!g.cubes.isEmpty()) faces(base, buf, g.flat(), m, pose.warp(g.name), pose.gone(g.name), light, argb, overlay, unshaded);
        for (Group child : g.children) draw(base, buf, child, m, pose, light, argb, overlay, unshaded);
    }

    private static final Vector3f[] NORMALS = {new Vector3f(0, 0, -1), new Vector3f(0, 0, 1), new Vector3f(1, 0, 0), new Vector3f(-1, 0, 0),
            new Vector3f(0, 1, 0), new Vector3f(0, -1, 0)};

    /** Each face's corners in UV order (top left, top right, bottom right, bottom left, seen from outside): bits 1 x, 2 y, 4 z at their far end. */
    public static final int[][] CORNERS = {{3, 2, 0, 1}, {6, 7, 5, 4}, {7, 3, 1, 5}, {2, 6, 4, 0}, {2, 3, 7, 6}, {4, 5, 1, 0}};

    /**
     * A bone's faces laid end to end, worked out once: tens of thousands of them are gone through every frame.
     * All of it is in the bone's own space, its cubes already turned the way they are.
     */
    public static final class Flat {
        /** Each face: four corners of x y z u v. */
        public final float[] at;
        /** Each face: which way it looks, and how far out that way it lies: what is further out than that sees it. */
        public final float[] out;
        /** Each face: the cube it is of, which way that has it look (as {@link #CORNERS}), and whether it is only to be seen from outside. */
        final int[] cube, side;
        final boolean[] shut;
        /** As they are before their cubes are turned (the same one if none of them is), and how each cube is. */
        final float[] raw;
        final Matrix4f @Nullable [] turned;
        public final int faces;

        Flat(List<Cube> cubes) {
            int n = 0;
            boolean turns = false, single = true;
            for (Cube c : cubes) {
                int own = 0;
                for (float[] uv : c.uv) if (uv != null) own++;
                n += own;
                single &= own <= 1;
                turns |= turned(c);
            }
            faces = n;
            at = new float[n * 20];
            raw = turns ? new float[n * 20] : at;
            out = new float[n * 4];
            cube = new int[n];
            side = new int[n];
            shut = new boolean[n];
            turned = turns ? new Matrix4f[cubes.size()] : null;
            Vector3f v = new Vector3f();
            int f = 0;
            for (int i = 0; i < cubes.size(); i++) {
                Cube c = cubes.get(i);
                Matrix4f m = null;
                if (turned(c)) m = turned[i] = new Matrix4f().translate(c.origin).rotate(new Quaternionf().rotationZYX(c.rot.z, c.rot.y, c.rot.x)).translate(-c.origin.x, -c.origin.y, -c.origin.z);
                for (int k = 0; k < 6; k++) {
                    float[] uv = c.uv[k];
                    if (uv == null) continue;
                    int turn = Math.floorMod(Math.round(uv[4] / 90f), 4);
                    for (int j = 0; j < 4; j++) {
                        int q = CORNERS[k][j], t = (j + turn) % 4, o = (f * 4 + j) * 5;
                        v.set((q & 1) != 0 ? c.to.x : c.from.x, (q & 2) != 0 ? c.to.y : c.from.y, (q & 4) != 0 ? c.to.z : c.from.z);
                        raw[o] = v.x;
                        raw[o + 1] = v.y;
                        raw[o + 2] = v.z;
                        if (m != null) m.transformPosition(v);
                        at[o] = v.x;
                        at[o + 1] = v.y;
                        at[o + 2] = v.z;
                        raw[o + 3] = at[o + 3] = uv[t == 1 || t == 2 ? 2 : 0];
                        raw[o + 4] = at[o + 4] = uv[t > 1 ? 3 : 1];
                    }
                    v.set(NORMALS[k]);
                    if (m != null) m.transformDirection(v);
                    out[f * 4] = v.x;
                    out[f * 4 + 1] = v.y;
                    out[f * 4 + 2] = v.z;
                    out[f * 4 + 3] = v.x * at[f * 20] + v.y * at[f * 20 + 1] + v.z * at[f * 20 + 2];
                    cube[f] = i;
                    side[f] = k;
                    // (The sculpted ones are all skin, a face at a time, and closed; of the others a sheet with nothing behind it is seen from both sides.)
                    float thick = k < 2 ? c.to.z - c.from.z : k < 4 ? c.to.x - c.from.x : c.to.y - c.from.y;
                    shut[f] = single && cubes.size() > 1 || thick > 1e-4f;
                    f++;
                }
            }
        }

        /** Which of its bone's cubes a face is of. */
        public int cube(int face) {
            return cube[face];
        }

        private static boolean turned(Cube c) {
            return c.rot.x != 0 || c.rot.y != 0 || c.rot.z != 0;
        }
    }

    /** Whether what is drawn now is seen from where the eye is (0, 0, 0): a picture of something on a screen isn't. */
    public static boolean fromEye() {
        return RenderSystem.isOnRenderThread() && RenderSystem.getProjectionType() == ProjectionType.PERSPECTIVE;
    }

    /**
     * A bone's faces as they are, none of them shaded, and only those that {@code eye} sees (both in the space {@code m} puts them in; none: all of them).
     * (By itself, and short: it is most of what is drawn of anything big, and the compiler makes far more of it like that.)
     */
    public static void plain(Matrix4f m, VertexConsumer buf, Flat flat, @Nullable Vector3f eye, java.util.@Nullable BitSet gone, int light, int argb, int overlay) {
        float a00 = m.m00(), a01 = m.m01(), a02 = m.m02(), a10 = m.m10(), a11 = m.m11(), a12 = m.m12(), a20 = m.m20(), a21 = m.m21(), a22 = m.m22(), a30 = m.m30(), a31 = m.m31(), a32 = m.m32();
        boolean half = eye != null && Math.abs(m.determinant3x3()) > 1e-12f;
        Vector3f e = half ? new Matrix4f(m).invertAffine().transformPosition(new Vector3f(eye)) : new Vector3f();
        float ex = e.x, ey = e.y, ez = e.z;
        float[] at = flat.at, out = flat.out;
        boolean[] shut = flat.shut;
        for (int f = 0, n = flat.faces, o = 0; f < n; f++, o += 4) {
            if (half && shut[f] && out[o] * ex + out[o + 1] * ey + out[o + 2] * ez <= out[o + 3]) continue;
            if (gone != null && gone.get(flat.cube[f])) continue;
            for (int p = f * 20, end = p + 20; p < end; p += 5) {
                float x = at[p], y = at[p + 1], z = at[p + 2];
                buf.addVertex(a00 * x + a10 * y + a20 * z + a30, a01 * x + a11 * y + a21 * z + a31, a02 * x + a12 * y + a22 * z + a32, argb, at[p + 3], at[p + 4], overlay, light, 0, -1, 0);
            }
        }
    }

    private static final Vector3f HERE = new Vector3f();

    private static void faces(PoseStack.Pose base, VertexConsumer buf, Flat flat, Matrix4f bone, @Nullable Warp warp, java.util.@Nullable BitSet gone, int light, int argb, int overlay, boolean unshaded) {
        if (gone != null && gone.isEmpty()) gone = null;
        Matrix4f m = new Matrix4f(base.pose()).mul(bone);
        if (unshaded && warp == null) {
            plain(m, buf, flat, fromEye() && !(buf instanceof Moves) ? HERE : null, gone, light, argb, overlay);
            return;
        }
        float a00 = m.m00(), a01 = m.m01(), a02 = m.m02(), a10 = m.m10(), a11 = m.m11(), a12 = m.m12(), a20 = m.m20(), a21 = m.m21(), a22 = m.m22(), a30 = m.m30(), a31 = m.m31(), a32 = m.m32();
        // What looks away from the eye nobody sees: that is half of it. Where the eye is, to this bone, says which.
        boolean half = fromEye() && !(buf instanceof Moves) && Math.abs(m.determinant3x3()) > 1e-12f;
        Vector3f eye = half ? new Matrix4f(m).invertAffine().transformPosition(new Vector3f()) : null, v = new Vector3f();
        float ex = half ? eye.x : 0, ey = half ? eye.y : 0, ez = half ? eye.z : 0;
        // (Bent, a face may have come round to look at you that didn't: those are asked again once they are where they go.)
        boolean late = half && warp != null, early = half && warp == null;
        float mirror = m.determinant3x3() < 0 ? -1 : 1;
        Matrix3f nm = unshaded ? null : new Matrix3f(bone).invert().transpose();
        float[] ways = null;
        if (nm != null) {
            ways = new float[18];
            for (int k = 0; k < 6; k++) {
                nm.transform(NORMALS[k], v).normalize();
                base.transformNormal(v.x, v.y, v.z, v);
                ways[k * 3] = v.x;
                ways[k * 3 + 1] = v.y;
                ways[k * 3 + 2] = v.z;
            }
        }
        float[] at = warp == null ? flat.at : flat.raw, out = flat.out;
        int[] cube = flat.cube;
        boolean[] shut = flat.shut;
        float nx = 0, ny = -1, nz = 0;
        for (int f = 0, n = flat.faces; f < n; f++) {
            int o = f * 4;
            if (early && shut[f] && out[o] * ex + out[o + 1] * ey + out[o + 2] * ez <= out[o + 3]) continue;
            if (gone != null && gone.get(cube[f])) continue;
            int p = f * 20;
            float x0 = at[p], y0 = at[p + 1], z0 = at[p + 2], x1 = at[p + 5], y1 = at[p + 6], z1 = at[p + 7], x2 = at[p + 10], y2 = at[p + 11], z2 = at[p + 12], x3 = at[p + 15], y3 = at[p + 16], z3 = at[p + 17];
            if (warp != null) {
                Matrix4f t = flat.turned == null ? null : flat.turned[cube[f]];
                warp.at(o, v.set(x0, y0, z0));
                if (t != null) t.transformPosition(v);
                x0 = v.x;
                y0 = v.y;
                z0 = v.z;
                warp.at(o + 1, v.set(x1, y1, z1));
                if (t != null) t.transformPosition(v);
                x1 = v.x;
                y1 = v.y;
                z1 = v.z;
                warp.at(o + 2, v.set(x2, y2, z2));
                if (t != null) t.transformPosition(v);
                x2 = v.x;
                y2 = v.y;
                z2 = v.z;
                warp.at(o + 3, v.set(x3, y3, z3));
                if (t != null) t.transformPosition(v);
                x3 = v.x;
                y3 = v.y;
                z3 = v.z;
            }
            float ax = a00 * x0 + a10 * y0 + a20 * z0 + a30, ay = a01 * x0 + a11 * y0 + a21 * z0 + a31, az = a02 * x0 + a12 * y0 + a22 * z0 + a32;
            float bx = a00 * x1 + a10 * y1 + a20 * z1 + a30, by = a01 * x1 + a11 * y1 + a21 * z1 + a31, bz = a02 * x1 + a12 * y1 + a22 * z1 + a32;
            float cx = a00 * x2 + a10 * y2 + a20 * z2 + a30, cy = a01 * x2 + a11 * y2 + a21 * z2 + a31, cz = a02 * x2 + a12 * y2 + a22 * z2 + a32;
            float dx = a00 * x3 + a10 * y3 + a20 * z3 + a30, dy = a01 * x3 + a11 * y3 + a21 * z3 + a31, dz = a02 * x3 + a12 * y3 + a22 * z3 + a32;
            if (late && shut[f] && Moves.away(ax, ay, az, bx, by, bz, cx, cy, cz, dx, dy, dz) * mirror < 0) continue;
            if (ways != null) {
                int k = flat.side[f] * 3;
                nx = ways[k];
                ny = ways[k + 1];
                nz = ways[k + 2];
                if (flat.turned != null && flat.turned[cube[f]] != null) {
                    nm.transform(v.set(out[o], out[o + 1], out[o + 2])).normalize();
                    base.transformNormal(v.x, v.y, v.z, v);
                    nx = v.x;
                    ny = v.y;
                    nz = v.z;
                }
            }
            // (Measured: the level's two diffuse lights reach a raw normal of straight down at full strength; straight up gets
            // only the ambient floor, darker than normal shading. So that is what a thing that isn't shaded is given.)
            buf.addVertex(ax, ay, az, argb, at[p + 3], at[p + 4], overlay, light, nx, ny, nz);
            buf.addVertex(bx, by, bz, argb, at[p + 8], at[p + 9], overlay, light, nx, ny, nz);
            buf.addVertex(cx, cy, cz, argb, at[p + 13], at[p + 14], overlay, light, nx, ny, nz);
            buf.addVertex(dx, dy, dz, argb, at[p + 18], at[p + 19], overlay, light, nx, ny, nz);
        }
    }
}
