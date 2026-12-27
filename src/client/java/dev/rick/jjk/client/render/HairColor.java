package dev.rick.jjk.client.render;

import java.util.Arrays;
import java.util.function.IntBinaryOperator;

/**
 * What colour somebody's hair is, going by their skin alone: what grows on the crown, the back and over the brow, that is not the
 * colour of their face. A cap or a hood (the skin's outer layer) counts only if there is no hair to be seen under it.
 */
public final class HairColor {
    /** Nobody's: for somebody with none at all. */
    static final int[] PLAIN = {0x1A1210, 0x2E211B, 0x54402F};
    /** Where hair is on a head (x, y, width, height on the skin): the crown, the back, the tops of the sides, over the brow. */
    private static final int[][] GROWS = {{8, 0, 8, 8}, {24, 8, 8, 6}, {0, 8, 8, 3}, {16, 8, 8, 3}, {8, 8, 8, 1}};

    private HairColor() {}

    /** Its shadow, itself and its shine (0xRRGGBB). {@code skin}: the ARGB of a pixel of a 64 wide skin. */
    public static int[] of(IntBinaryOperator skin) {
        int face = face(skin);
        int[] own = strands(skin, 0, face), over = own == null ? strands(skin, 32, face) : null;
        return own != null ? own : over != null ? over : PLAIN;
    }

    /** What colour they are: the middle one of the cheeks, the nose and the chin. */
    private static int face(IntBinaryOperator skin) {
        int[] all = new int[8];
        int n = 0;
        for (int x : new int[] {9, 10, 13, 14}) for (int y : new int[] {13, 14}) all[n++] = skin.applyAsInt(x, y);
        return middle(all, n);
    }

    private static int[] strands(IntBinaryOperator skin, int layer, int face) {
        int[] all = new int[200];
        int n = 0, seen = 0;
        for (int[] g : GROWS) for (int x = g[0]; x < g[0] + g[2]; x++) for (int y = g[1]; y < g[1] + g[3]; y++) {
            int c = skin.applyAsInt(x + layer, y);
            seen++;
            if ((c >>> 24) < 128 || like(c, face)) continue;
            all[n++] = c;
        }
        if (n < seen / 5) return null;
        // Most of it: a ribbon or a clip in it is not what colour it is.
        int best = 0, most = -1;
        for (int i = 0; i < n; i++) {
            int near = 0;
            for (int j = 0; j < n; j++) if (apart(all[i], all[j]) < 60) near++;
            if (near > most) {
                most = near;
                best = all[i];
            }
        }
        int[] hair = new int[n];
        int m = 0;
        for (int i = 0; i < n; i++) if (apart(all[i], best) < 90) hair[m++] = all[i];
        int mid = middle(hair, m);
        return new int[] {shade(mid, 0.62f, 0), mid & 0xFFFFFF, shade(mid, 1.18f, 26)};
    }

    /** Whether it is only skin, in more light or less. */
    private static boolean like(int c, int face) {
        float lc = light(c), lf = light(face);
        if (lf < 8 || lc < 8) return apart(c, face) < 24;
        float k = lf / lc;
        if (k > 1.45f || k < 0.7f) return false;
        double off = 0;
        for (int s = 0; s <= 16; s += 8) off += Math.pow((c >> s & 255) * k - (face >> s & 255), 2);
        return Math.sqrt(off) < 26;
    }

    private static float light(int c) {
        return 0.30f * (c >> 16 & 255) + 0.59f * (c >> 8 & 255) + 0.11f * (c & 255);
    }

    private static double apart(int a, int b) {
        double d = 0;
        for (int s = 0; s <= 16; s += 8) d += Math.pow((a >> s & 255) - (b >> s & 255), 2);
        return Math.sqrt(d);
    }

    /** The one in the middle, by how light it is. */
    private static int middle(int[] all, int n) {
        Integer[] by = new Integer[n];
        for (int i = 0; i < n; i++) by[i] = all[i];
        Arrays.sort(by, (a, b) -> Float.compare(light(a), light(b)));
        return by[n / 2];
    }

    private static int shade(int c, float k, int more) {
        int out = 0;
        for (int s = 0; s <= 16; s += 8) out |= Math.min(255, Math.round((c >> s & 255) * k) + more) << s;
        return out;
    }
}
