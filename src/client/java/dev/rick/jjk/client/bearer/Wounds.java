package dev.rick.jjk.client.bearer;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.rick.jjk.client.fx.Voxels;
import dev.rick.jjk.client.model.BbModel;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.BitSet;
import java.util.Deque;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

/**
 * What you have done to it. Where a blow lands the cubes there come off, the way they were struck, and fall about the place; what is left
 * is a hole in that part of it, dark and raw inside, which goes where that part goes and closes up again from the edges. Another one in
 * the same place goes deeper.
 */
public final class Wounds {
    /** A blow: where, which way it was going, and how hard (damage). */
    public record Blow(Vec3 at, Vec3 dir, float power) {}

    /** Said by the server, and not yet seen to. */
    private static final Map<Integer, Deque<Blow>> TOLD = new HashMap<>();

    public static void tell(int id, Vec3 at, Vec3 dir, float power) {
        if (TOLD.size() > 32) TOLD.clear();
        var q = TOLD.computeIfAbsent(id, i -> new ArrayDeque<>());
        if (q.size() < 6) q.add(new Blow(at, dir, power));
    }

    @Nullable
    public static Blow told(int id) {
        var q = TOLD.get(id);
        return q == null ? null : q.poll();
    }

    /** A cube of what is under its skin, in its model's pixels. */
    private static final float CELL = 0.46f;
    /** How long a hole stays as it is, and how long it takes to close (ticks). */
    private static final float STAYS = 50, CLOSES = 90;

    private static final class Hole {
        final String bone;
        /** Its middle, and the way in, in that bone's own space. */
        final Vector3f at, in;
        float size, since;
        /** It doesn't close. */
        final boolean open;
        /** The same place, as the bones next to it have it. */
        final Map<String, Vector3f> beside = new HashMap<>();
        List<float[]> cells = List.of();
        float made = -1;

        Hole(String bone, Vector3f at, Vector3f in, float size, float since, boolean open) {
            this.bone = bone;
            this.at = at;
            this.in = in;
            this.size = size;
            this.since = since;
            this.open = open;
        }

        float now(float t) {
            if (open) return size;
            float k = Mth.clamp((t - since - STAYS) / CLOSES, 0, 1);
            return size * (1 - k * k);
        }
    }

    /** Whose: its model's pixels to blocks; what its skin is, what is under that, and what is at the bottom. Three of its skin, two of its blood, three of its inside. */
    public record Flesh(float scale, int[] skin, int[] blood, int[] deep) {
        static final Flesh BEARER = new Flesh(Alive.SCALE, new int[] {0xE8EFEC, 0xB9C6C4, 0x1A2450}, new int[] {0x7A1422, 0x6A2430}, new int[] {0x6C1622, 0x3A1024, 0x10122A});
    }

    private final Flesh flesh;

    public Wounds() {
        this(Flesh.BEARER);
    }

    public Wounds(Flesh flesh) {
        this.flesh = flesh;
    }

    private final List<Hole> holes = new ArrayList<>();
    private Map<String, BitSet> gone = Map.of();
    private float done = -99;
    private final Random random = new Random();

    /** How deep a part of it can be opened (pixels): no further than there is of it. */
    private static float most(String bone) {
        return switch (bone.startsWith("finger_") || bone.startsWith("claw_") ? "finger" : bone.replaceAll("_(left|right|low|\\d)$", "")) {
            case "torso", "body" -> 3.3f;
            case "head" -> 2.1f;
            case "neck" -> 1.3f;
            case "leg" -> 1.7f;
            case "arm" -> 1.35f;
            case "forearm", "shin" -> 1.1f;
            case "jaw", "foot", "hand" -> 0.9f;
            default -> 0;
        };
    }

    private record Spot(String bone, Vector3f at, Vector3f normal, float along) {}

    /** The bit of it that is in the way of that first, as it stands; or else what comes nearest. */
    @Nullable
    private static Spot find(BbModel model, BbModel.Posing pose, Vector3f from, Vector3f dir) {
        Spot hit = null, near = null;
        float best = Float.MAX_VALUE, miss = Float.MAX_VALUE;
        for (var g : model.bones.values()) {
            if (g.cubes.isEmpty() || most(g.name) <= 0) continue;
            Matrix4f m = model.frame(g.name, pose);
            if (m == null) continue;
            Matrix4f in = new Matrix4f(m).invert();
            Vector3f o = in.transformPosition(from, new Vector3f()), d = in.transformDirection(dir, new Vector3f()).normalize();
            for (int i = 0; i < g.cubes.size(); i++) {
                var c = g.cubes.get(i);
                float x = (c.from().x + c.to().x) / 2 - o.x, y = (c.from().y + c.to().y) / 2 - o.y, z = (c.from().z + c.to().z) / 2 - o.z;
                float along = x * d.x + y * d.y + z * d.z, off = x * x + y * y + z * z - along * along;
                if (off < 0.16f && along < best) {
                    best = along;
                    hit = new Spot(g.name, new Vector3f(x + o.x, y + o.y, z + o.z), new Vector3f(d), along);
                }
                if (off < miss) {
                    miss = off;
                    near = new Spot(g.name, new Vector3f(x + o.x, y + o.y, z + o.z), new Vector3f(d), along);
                }
            }
        }
        return hit != null ? hit : near;
    }

    /** From the world to its model's pixels, with it standing there. */
    private static Matrix4f inside(Vec3 stands, float yaw, Vec3 about, float scale) {
        return new Matrix4f().translate((float) (stands.x - about.x), (float) (stands.y - about.y), (float) (stands.z - about.z))
                .rotateY((180 - yaw) * Mth.DEG_TO_RAD).scale(scale).invert();
    }

    /** That went in: a hole where it did, and what was there is all over the place. Where that is. */
    public Vec3 struck(BbModel model, BbModel.Posing pose, Vec3 stands, float yaw, Blow b, float now) {
        Matrix4f in = inside(stands, yaw, b.at, flesh.scale), out = new Matrix4f(in).invert();
        float hard = Mth.clamp(b.power / 14, 0, 1);
        Vector3f dir = in.transformDirection(b.dir.toVector3f()).normalize(), from = in.transformPosition(new Vector3f()).sub(new Vector3f(dir).mul(30));
        Spot s = find(model, pose, from, dir);
        if (s == null) return b.at;
        Matrix4f frame = model.frame(s.bone, pose);
        Vector3f w = out.transformPosition(frame.transformPosition(s.at, new Vector3f()));
        Vec3 place = b.at.add(w.x, w.y, w.z);
        float size = Math.min(most(s.bone), 1.05f + 2.0f * hard);
        Hole old = null;
        for (Hole h : holes) if (!h.open && h.bone.equals(s.bone) && h.at.distance(s.at) < Math.max(h.now(now), size)) old = h;
        if (old != null) {
            old.size = Math.min(most(s.bone), Math.max(old.now(now), size) + 0.45f);
            old.at.lerp(s.at, 0.3f);
            old.since = now;
            old.made = -1;
            beside(model, pose, old, frame);
        } else {
            Hole h = new Hole(s.bone, s.at, s.normal, size, now, false);
            beside(model, pose, h, frame);
            holes.add(h);
            if (holes.size() > 9) holes.removeFirst();
        }
        done = -99;
        burst(place, b.dir, hard);
        return place;
    }

    /** The ring in its chest, open for good. */
    void open(BbModel model, float now) {
        for (Hole h : holes) if (h.open) return;
        var g = model.bones.get("orb");
        if (g == null) return;
        Hole h = new Hole("torso", new Vector3f(g.origin.x, g.origin.y, g.origin.z - 0.4f), new Vector3f(0, 0, 1), 2.3f, now, true);
        Matrix4f frame = model.frame("torso", BbModel.Posing.REST);
        if (frame == null) return;
        beside(model, BbModel.Posing.REST, h, frame);
        holes.add(h);
        done = -99;
    }

    private static void beside(BbModel model, BbModel.Posing pose, Hole h, Matrix4f frame) {
        Vector3f w = frame.transformPosition(h.at, new Vector3f());
        h.beside.clear();
        h.beside.put(h.bone, h.at);
        for (var g : model.bones.values()) {
            // (Its eyes, its teeth and its cloth hang by themselves, and what is behind the ring is what you are after.)
            if (g.cubes.isEmpty() || g.name.equals(h.bone) || most(g.name) <= 0) continue;
            Matrix4f m = model.frame(g.name, pose);
            if (m != null) h.beside.put(g.name, m.invert().transformPosition(w, new Vector3f()));
        }
    }

    /** What came off: mostly on past where it was struck and out to the sides, heavy, and in no order at all. */
    private void burst(Vec3 at, Vec3 dir, float hard) {
        int n = 12 + Math.round(38 * hard);
        for (int i = 0; i < n; i++) {
            Vec3 o = new Vec3(random.nextGaussian(), random.nextGaussian(), random.nextGaussian()).normalize();
            // (None of it goes on through it: it comes off the face of it.)
            double into = o.dot(dir);
            if (into > 0) o = o.subtract(dir.scale(1.7 * into));
            double fast = (0.07 + 0.17 * random.nextDouble()) * (0.8 + 0.9 * hard);
            float big = random.nextFloat();
            int color = i % 7 == 0 ? flesh.blood[0] : i % 5 == 0 ? flesh.skin[2] : i % 3 == 0 ? flesh.skin[1] : flesh.skin[0];
            Voxels.chip(at.add(o.scale(0.08)), o.scale(fast).add(0, 0.10 + 0.09 * random.nextDouble(), 0), 0.028f + (0.045f + 0.05f * hard) * big * big, color, 50 + random.nextInt(60));
        }
    }

    /** One of the others coming apart: each bit of it in the colour it was, or in one of {@code to}, rising or falling. */
    public static void scatter(BbModel model, BbModel.Posing pose, Vec3 stands, float yaw, float scale, int most, float high, java.util.function.ToIntFunction<String> color, boolean falls) {
        Random r = new Random();
        Matrix4f out = inside(stands, yaw, stands, scale).invert();
        int all = 0;
        for (var g : model.bones.values()) all += g.cubes.size();
        int step = Math.max(1, all / most);
        for (var g : model.bones.values()) {
            if (g.cubes.isEmpty()) continue;
            Matrix4f m = new Matrix4f(out).mul(model.frame(g.name, pose));
            for (int i = r.nextInt(step); i < g.cubes.size(); i += step) {
                var c = g.cubes.get(i);
                Vector3f p = m.transformPosition(new Vector3f(c.from()).add(c.to()).mul(0.5f));
                int wait = Math.max(0, 2 + Math.round((high - p.y) * 9)), rgb = color.applyAsInt(g.name);
                Vec3 v = new Vec3(p.x, 0.3, p.z).normalize().scale(0.03 + 0.10 * r.nextDouble()).add(0, 0.05 + 0.14 * r.nextDouble(), 0);
                float size = 0.07f + 0.09f * r.nextFloat() * r.nextFloat();
                if (falls) Voxels.chip(stands.add(p.x, p.y, p.z), v, size, rgb, 60 + r.nextInt(70), wait);
                else Voxels.loose(stands.add(p.x, p.y, p.z), v.scale(0.4), size, rgb, rgb, 40 + r.nextInt(40), -0.004f, null, wait);
            }
        }
    }

    /** All of it at once, as it stands: that was it. */
    static void end(BbModel model, BbModel.Posing pose, Vec3 stands, float yaw) {
        Random r = new Random();
        Matrix4f out = inside(stands, yaw, stands, Alive.SCALE).invert();
        for (var g : model.bones.values()) {
            if (g.cubes.isEmpty()) continue;
            Matrix4f m = new Matrix4f(out).mul(model.frame(g.name, pose));
            boolean red = g.name.startsWith("hand_") || g.name.startsWith("finger_") || g.name.startsWith("claw_"), black = g.name.startsWith("cloth");
            int step = Math.max(6, g.cubes.size() / (g.cubes.size() > 900 ? 150 : g.cubes.size() > 300 ? 60 : 5)) * (red ? 3 : 1);
            for (int i = r.nextInt(step); i < g.cubes.size(); i += step) {
                var c = g.cubes.get(i);
                Vector3f p = m.transformPosition(new Vector3f(c.from()).add(c.to()).mul(0.5f));
                // (From the top down; it holds together a moment longer below.)
                int wait = 3 + Math.round((1.9f - p.y) * 9);
                Vec3 v = new Vec3(p.x, 0.3, p.z).normalize().scale(0.03 + 0.10 * r.nextDouble());
                Voxels.chip(stands.add(p.x, p.y, p.z), v.add(0, 0.05 + 0.16 * r.nextDouble(), 0), g.cubes.size() < 300 ? 0.05f : 0.07f + 0.09f * r.nextFloat() * r.nextFloat(), red ? 0x8E1626 : black ? 0x14141C : i % 11 == 0 ? 0x1A2450 : i % 3 == 0 ? 0xB9C6C4 : 0xE8EFEC, 60 + r.nextInt(70), Math.max(0, wait));
            }
        }
    }

    public boolean any() {
        return !holes.isEmpty();
    }

    // ---------------------------------------------------------------- what is to be seen of it

    /** The same, without what has come off it. */
    public BbModel.Posing over(BbModel model, BbModel.Posing p, float now) {
        holes.removeIf(h -> h.now(now) < 0.25f || now < h.since - 5);
        if (holes.isEmpty()) return p;
        if (now - done > 2 || now < done) {
            done = now;
            Map<String, BitSet> out = new HashMap<>();
            for (Hole h : holes) {
                float r = h.now(now);
                h.beside.forEach((bone, at) -> {
                    var g = model.bones.get(bone);
                    for (int i = 0; i < g.cubes.size(); i++) {
                        var c = g.cubes.get(i);
                        float x = (c.from().x + c.to().x) / 2 - at.x, y = (c.from().y + c.to().y) / 2 - at.y, z = (c.from().z + c.to().z) / 2 - at.z;
                        // (A ragged edge: it breaks where the cubes do.)
                        float q = r * (0.90f + 0.16f * Phase.hash(Mth.floor(x / CELL) * 31 + Mth.floor(y / CELL), Mth.floor(z / CELL)));
                        if (x * x + y * y + z * z < q * q) out.computeIfAbsent(bone, b -> new BitSet()).set(i);
                    }
                });
                if (Math.abs(r - h.made) > 0.06f) cells(h, r);
            }
            gone = out;
        }
        Map<String, BitSet> g = gone;
        return new BbModel.Posing() {
            @Override
            public float @Nullable [] rot(String bone) {
                return p.rot(bone);
            }

            @Override
            public float @Nullable [] pos(String bone) {
                return p.pos(bone);
            }

            @Override
            public float @Nullable [] scale(String bone) {
                return p.scale(bone);
            }

            @Override
            public BbModel.@Nullable Warp warp(String bone) {
                return p.warp(bone);
            }

            @Override
            public @Nullable BitSet gone(String bone) {
                return g.get(bone);
            }
        };
    }

    /** What the hole is lined with: a bowl of cubes, paler at the edge. */
    private void cells(Hole h, float r) {
        h.made = r;
        List<float[]> out = new ArrayList<>();
        int n = Mth.ceil(r / CELL) + 1;
        for (int x = -n; x <= n; x++) for (int y = -n; y <= n; y++) for (int z = -n; z <= n; z++) {
            float px = x * CELL, py = y * CELL, pz = z * CELL, d = (float) Math.sqrt(px * px + py * py + pz * pz), deep = px * h.in.x + py * h.in.y + pz * h.in.z;
            if (d < r - 0.55f * CELL || d > r + 0.75f * CELL || deep < 0.22f * r + 0.2f * CELL) continue;
            float k = deep / r, j = Phase.hash(x * 31 + y * 7, z);
            int c = k < 0.42f ? j < 0.6f ? Voxels.mix(flesh.skin[1], 0x404448, 0.2f) : flesh.blood[1] : k < 0.75f ? j < 0.55f ? flesh.deep[0] : flesh.deep[1] : j < 0.3f ? flesh.deep[0] : flesh.deep[2];
            out.add(new float[] {px, py, pz, c});
        }
        h.cells = out;
    }

    /** Another hole has that place already: there is nothing left there to line. */
    private boolean inOther(Hole h, float[] c) {
        for (Hole o : holes) {
            Vector3f at = o == h ? null : o.beside.get(h.bone);
            if (at == null) continue;
            float r = o.made - 0.4f * CELL;
            if (r > 0 && at.distanceSquared(h.at.x + c[0], h.at.y + c[1], h.at.z + c[2]) < r * r) return true;
        }
        return false;
    }

    /** The inside of it, to go with its skin ({@code skin}: a spot on that that is plain white). */
    public void line(PoseStack.Pose base, VertexConsumer buf, BbModel model, BbModel.Posing pose, int light, float u, float v) {
        Vector3f p = new Vector3f();
        for (Hole h : holes) {
            Matrix4f m = model.frame(h.bone, pose);
            if (m == null) continue;
            float e = CELL / 2;
            for (float[] c : h.cells) {
                if (inOther(h, c)) continue;
                int rgb = (int) c[3];
                for (int f = 0; f < 6; f++) {
                    float lit = f == 4 ? 1 : f == 5 ? 0.62f : f < 2 ? 0.86f : 0.74f;
                    int col = 0xFF000000 | (int) ((rgb >> 16 & 255) * lit) << 16 | (int) ((rgb >> 8 & 255) * lit) << 8 | (int) ((rgb & 255) * lit);
                    for (int q : BbModel.CORNERS[f]) {
                        m.transformPosition(p.set(h.at.x + c[0] + ((q & 1) != 0 ? e : -e), h.at.y + c[1] + ((q & 2) != 0 ? e : -e), h.at.z + c[2] + ((q & 4) != 0 ? e : -e)));
                        buf.addVertex(base, p.x, p.y, p.z).setColor(col).setUv(u, v).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(0, -1, 0);
                    }
                }
            }
        }
    }
}
