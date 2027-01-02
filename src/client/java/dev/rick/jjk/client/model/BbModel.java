package dev.rick.jjk.client.model;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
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

    private void draw(PoseStack.Pose base, VertexConsumer buf, Group g, Matrix4f parent, Posing pose, int light, int argb, int overlay, boolean unshaded) {
        // (Shrunk to nothing: not there.)
        float[] size = pose.scale(g.name);
        if (size != null && Math.max(Math.abs(size[0]), Math.max(Math.abs(size[1]), Math.abs(size[2]))) < 0.01f) return;
        Matrix4f m = new Matrix4f(parent);
        apply(m, g, pose);
        Warp warp = pose.warp(g.name);
        java.util.BitSet gone = pose.gone(g.name);
        int corner = 0;
        for (int i = 0; i < g.cubes.size(); i++) {
            Cube c = g.cubes.get(i);
            if (gone != null && gone.get(i)) {
                // (The corners after it stay who they were.)
                if (warp != null) for (float[] uv : c.uv) if (uv != null) corner += 4;
                continue;
            }
            Matrix4f cm = m;
            if (c.rot.x != 0 || c.rot.y != 0 || c.rot.z != 0) {
                cm = new Matrix4f(m).translate(c.origin).rotate(new Quaternionf().rotationZYX(c.rot.z, c.rot.y, c.rot.x)).translate(-c.origin.x, -c.origin.y, -c.origin.z);
            }
            corner = cube(base, buf, c, cm, light, argb, overlay, unshaded, warp, corner);
        }
        for (Group child : g.children) draw(base, buf, child, m, pose, light, argb, overlay, unshaded);
    }

    private static final Vector3f[] NORMALS = {new Vector3f(0, 0, -1), new Vector3f(0, 0, 1), new Vector3f(1, 0, 0), new Vector3f(-1, 0, 0),
            new Vector3f(0, 1, 0), new Vector3f(0, -1, 0)};

    /** Each face's corners in UV order (top left, top right, bottom right, bottom left, seen from outside): bits 1 x, 2 y, 4 z at their far end. */
    public static final int[][] CORNERS = {{3, 2, 0, 1}, {6, 7, 5, 4}, {7, 3, 1, 5}, {2, 6, 4, 0}, {2, 3, 7, 6}, {4, 5, 1, 0}};

    private static int cube(PoseStack.Pose base, VertexConsumer buf, Cube c, Matrix4f m, int light, int argb, int overlay, boolean unshaded, @Nullable Warp warp, int corner) {
        Matrix3f nm = unshaded ? null : new Matrix3f(m).invert().transpose();
        Vector3f v = new Vector3f(), n = new Vector3f();
        for (int f = 0; f < 6; f++) {
            float[] uv = c.uv[f];
            if (uv == null) continue;
            int turns = Math.floorMod(Math.round(uv[4] / 90f), 4);
            if (nm != null) nm.transform(NORMALS[f], n).normalize();
            for (int k = 0; k < 4; k++) {
                int q = CORNERS[f][k], t = (k + turns) % 4;
                v.set((q & 1) != 0 ? c.to.x : c.from.x, (q & 2) != 0 ? c.to.y : c.from.y, (q & 4) != 0 ? c.to.z : c.from.z);
                if (warp != null) warp.at(corner++, v);
                m.transformPosition(v);
                VertexConsumer vc = buf.addVertex(base, v.x, v.y, v.z).setColor(argb).setUv(uv[t == 1 || t == 2 ? 2 : 0], uv[t > 1 ? 3 : 1]).setOverlay(overlay).setLight(light);
                // (Measured: the level's two diffuse lights reach a raw normal of straight down at full strength; straight up gets
                // only the ambient floor, darker than normal shading.)
                if (unshaded) vc.setNormal(0, -1, 0);
                else vc.setNormal(base, n.x, n.y, n.z);
            }
        }
        return corner;
    }
}
