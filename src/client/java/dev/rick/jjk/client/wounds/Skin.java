package dev.rick.jjk.client.wounds;

/**
 * Where every point of a player's skin is on their body, at four points to a pixel: standing straight, arms down, in the
 * model's own pixels (the space a {@link dev.rick.jjk.core.wounds.Wound} is placed in). Painted there and not on the flat
 * skin, a mark goes round an edge, or from an arm on to the chest beside it, the way it would.
 */
final class Skin {
    /** Points to a pixel, and across the whole skin. */
    static final int FINE = 4, SIZE = 64 * FINE;
    static final int HEAD = 0, BODY = 1, RIGHT_ARM = 2, LEFT_ARM = 3, RIGHT_LEG = 4, LEFT_LEG = 5;

    /** One box of the body, and its places on the skin: under, and over (hat, jacket, sleeves, trousers). */
    static final class Box {
        final int part, w, h, d;
        final float x, y, z;
        /** For each point: where it is on the skin, where on the body, and which pixel-sized block of the body is under it. */
        final int[] at, block;
        final float[] px, py, pz;
        final boolean[] over;
        /** For each block on the outside: a point of the skin on it (-1: it is inside). */
        final int[] face;
        private int n;

        Box(int part, float x, float y, float z, int w, int h, int d, int u, int v, int ou, int ov) {
            this.part = part;
            this.x = x;
            this.y = y;
            this.z = z;
            this.w = w;
            this.h = h;
            this.d = d;
            int all = 2 * 2 * (w * h + h * d + w * d) * FINE * FINE;
            at = new int[all];
            block = new int[all];
            px = new float[all];
            py = new float[all];
            pz = new float[all];
            over = new boolean[all];
            face = new int[w * h * d];
            java.util.Arrays.fill(face, -1);
            wrap(u, v, false);
            wrap(ou, ov, true);
        }

        int block(int i, int j, int k) {
            return i + w * (j + h * k);
        }

        private void wrap(int u, int v, boolean over) {
            // As the game lays a box out: right side, front, left side, back along the bottom row; top and bottom above them.
            for (int j = 0; j < h * FINE; j++) {
                float y = mid(j);
                for (int i = 0; i < d * FINE; i++) {
                    float t = mid(i);
                    put(u, v + d, i, j, 0, y, d - t, over);
                    put(u + d + w, v + d, i, j, w, y, t, over);
                }
                for (int i = 0; i < w * FINE; i++) {
                    float t = mid(i);
                    put(u + d, v + d, i, j, t, y, 0, over);
                    put(u + d + w + d, v + d, i, j, w - t, y, d, over);
                }
            }
            for (int j = 0; j < d * FINE; j++) {
                for (int i = 0; i < w * FINE; i++) {
                    float t = mid(i), s = d - mid(j);
                    put(u + d, v, i, j, t, 0, s, over);
                    put(u + d + w, v, i, j, t, h, s, over);
                }
            }
        }

        private void put(int u, int v, int i, int j, float bx, float by, float bz, boolean on) {
            at[n] = u * FINE + i + (v * FINE + j) * SIZE;
            px[n] = x + bx;
            py[n] = y + by;
            pz[n] = z + bz;
            over[n] = on;
            int b = block(Math.min(w - 1, (int) bx), Math.min(h - 1, (int) by), Math.min(d - 1, (int) bz));
            block[n] = b;
            if (!on && face[b] < 0) face[b] = at[n];
            n++;
        }
    }

    static final Box[] WIDE = boxes(false), SLIM = boxes(true);

    /** Marks are as coarse as the skin itself: every point in a pixel is painted as its middle. */
    private static float mid(int i) {
        return i / FINE + 0.5f;
    }

    private Skin() {}

    private static Box[] boxes(boolean slim) {
        int a = slim ? 3 : 4;
        return new Box[] {
                new Box(HEAD, -4, -8, -4, 8, 8, 8, 0, 0, 32, 0),
                new Box(BODY, -4, 0, -2, 8, 12, 4, 16, 16, 16, 32),
                new Box(RIGHT_ARM, -4 - a, 0, -2, a, 12, 4, 40, 16, 40, 32),
                new Box(LEFT_ARM, 4, 0, -2, a, 12, 4, 32, 48, 48, 48),
                new Box(RIGHT_LEG, -4, 12, -2, 4, 12, 4, 0, 16, 0, 32),
                new Box(LEFT_LEG, 0, 12, -2, 4, 12, 4, 16, 48, 0, 48)};
    }
}
