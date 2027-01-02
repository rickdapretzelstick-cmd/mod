package dev.rick.jjk.client.model;

import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.rick.jjk.client.render.Cubes;
import net.minecraft.util.Mth;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/**
 * Something putting itself together: a model of cubes drawn into this comes in from all round it in lumps, turning about it as they come, from its
 * feet up, and white-hot; each goes on where it belongs, and there it cools till it is what it is.
 */
public final class Gathers extends Faces {
    /**
     * @param high  how tall it is (blocks)
     * @param built 0 nothing of it is there, 1 all of it
     * @param wide  from how far off it comes (blocks)
     * @param hot   what it is made of: as it comes, when it is on, and just before it is itself
     * @param u     a spot of its skin that is white
     */
    public record Look(float high, float built, float wide, int[] hot, float u, float v, int seed) {}

    /** How large a lump is (blocks), and how much of it all one of them is on its way, and cooling. */
    private static final float LUMP = 0.16f, COMES = 0.13f, COOLS = 0.17f;
    private static final int BRIGHT = 0xF000F0;

    private final Look look;
    private final Matrix4f here, back;
    private final Vector3f p = new Vector3f();

    /** {@code here}: as it was where the thing stands, before it was turned or scaled. */
    public Gathers(VertexConsumer out, Matrix4f here, Look look) {
        super(out);
        this.look = look;
        this.here = here;
        back = new Matrix4f(here).invert();
    }

    @Override
    protected void face() {
        float x = 0, y = 0, z = 0;
        for (float[] c : v) {
            back.transformPosition(p.set(c[0], c[1], c[2]));
            x += p.x / 4;
            y += p.y / 4;
            z += p.z / 4;
        }
        int lump = Mth.floor(x / LUMP) * 73 + Mth.floor(y / LUMP) * 179 + Mth.floor(z / LUMP) * 283 + look.seed;
        float own = Cubes.hash(lump, 1), from = Mth.clamp(y / look.high, 0, 1) * 0.56f + own * 0.14f, in = (look.built - from) / COMES;
        if (in <= 0) return;
        int colour = color, lit = light;
        boolean plain = true;
        float cool = (look.built - from - COMES) / COOLS;
        if (cool < 1) {
            // (White where it has only just closed; and it goes out a lump at a time.)
            plain = cool > 0 && Cubes.hash(lump, 2) < cool * cool;
            if (!plain) {
                int[] h = look.hot;
                colour = 0xFF000000 | h[cool <= 0 ? own < 0.3f ? 0 : 1 : cool < 0.35f ? 0 : cool < 0.7f ? 1 : 2];
                lit = BRIGHT;
            }
        }
        if (in >= 1) {
            if (!looks(v)) return;
            for (float[] c : v) as(c, c[0], c[1], c[2], plain, colour, lit);
            return;
        }
        float left = (1 - in) * (1 - in), turn = left * (1.6f + 1.4f * own), far = look.wide * left * (0.5f + own), cos = Mth.cos(turn), sin = Mth.sin(turn), r = Math.max(0.05f, Mth.sqrt(x * x + z * z)), size = 0.35f + 0.65f * in;
        float gx = x * (1 + far / r), gz = z * (1 + far / r), nx = gx * cos - gz * sin, nz = gx * sin + gz * cos, ny = y + (Cubes.hash(lump, 3) - 0.65f) * far * 0.9f;
        for (float[] c : v) {
            back.transformPosition(p.set(c[0], c[1], c[2]));
            float ox = (p.x - x) * size, oy = (p.y - y) * size, oz = (p.z - z) * size;
            here.transformPosition(p.set(nx + ox * cos - oz * sin, ny + oy, nz + ox * sin + oz * cos));
            as(c, p.x, p.y, p.z, plain, colour, lit);
        }
    }

    private void as(float[] c, float x, float y, float z, boolean plain, int colour, int lit) {
        put(c, x, y, z, colour, plain ? c[3] : look.u, plain ? c[4] : look.v, lit);
    }
}
