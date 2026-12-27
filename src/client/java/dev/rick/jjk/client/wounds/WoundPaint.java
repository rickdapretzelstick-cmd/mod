package dev.rick.jjk.client.wounds;

import dev.rick.jjk.core.wounds.Wound;
import net.minecraft.util.Mth;

/**
 * What each kind of mark looks like, a pixel of the skin at a time, in flat colours: a blade leaves two or three small
 * square nicks with a blot of blood round each; a graze is a scatter of it; a bruise is a darker patch with a little blood in it; a burn is
 * blackened pixels, a few of which go on glowing. The hardest blows leave a small square hole.
 */
final class WoundPaint {
    /** The point being painted, 0..1 each; how much of a mark is on it at all; and how much of it can glow. */
    float r, g, b, cover, ember;
    /** Charred here, by this one. */
    boolean burnt;

    private final Wound w;
    private final float left, far, cos, sin, dry;
    /** Across and down the side it came in by, and into the body. */
    private final int side;
    private final float reach;

    WoundPaint(Wound w, long now) {
        this.w = w;
        left = w.left();
        side = w.from() < 2 ? 0 : w.from() < 4 ? 1 : 2;
        float a = w.angle() * Mth.PI / 32, k = Mth.sqrt(w.size());
        cos = Mth.cos(a);
        sin = Mth.sin(a);
        // It draws in as it heals.
        float shrink = 0.45f + 0.55f * left;
        reach = shrink * switch (w.kind()) {
            case CUT -> 1.6f + 3.4f * k;
            case BRUISE -> 1.2f + 3.6f * k;
            case HOLE -> 1 + 1.8f * k;
            case SCRAPE -> 1.6f + 4.5f * k;
            case BURN -> 1.4f + 5.4f * k;
        };
        far = reach + 3;
        dry = Mth.clamp((now - w.born()) / 900f, 0, 1);
    }

    /** Whether any of it can be on a box. */
    boolean near(Skin.Box o) {
        return w.x() + far > o.x && w.x() - far < o.x + o.w && w.y() + far > o.y && w.y() - far < o.y + o.h && w.z() + far > o.z && w.z() - far < o.z + o.d;
    }

    private void lay(int color, float a) {
        a = Mth.clamp(a, 0, 1);
        if (a <= 0) return;
        r += ((color >> 16 & 255) / 255f - r) * a;
        g += ((color >> 8 & 255) / 255f - g) * a;
        b += ((color & 255) / 255f - b) * a;
        cover = Math.max(cover, a);
    }

    private static int mix(int a, int b, float t) {
        int o = 0;
        for (int s = 16; s >= 0; s -= 8) o = o << 8 | Math.round((a >> s & 255) * (1 - t) + (b >> s & 255) * t);
        return o;
    }

    static float hash(int x, int y, int z, int s) {
        int n = x * 374761393 + y * 668265263 + z * 1274126177 + s * 1103515245;
        n = (n ^ n >>> 13) * 1274126177;
        return ((n ^ n >>> 16) & 0xFFFF) / 65535f;
    }

    /** Smooth, 0..1. */
    static float noise(float x, float y, float z, int s) {
        int i = Mth.floor(x), j = Mth.floor(y), k = Mth.floor(z);
        float u = x - i, v = y - j, t = z - k;
        u = u * u * (3 - 2 * u);
        v = v * v * (3 - 2 * v);
        t = t * t * (3 - 2 * t);
        float a = Mth.lerp(v, Mth.lerp(u, hash(i, j, k, s), hash(i + 1, j, k, s)), Mth.lerp(u, hash(i, j + 1, k, s), hash(i + 1, j + 1, k, s)));
        float c = Mth.lerp(v, Mth.lerp(u, hash(i, j, k + 1, s), hash(i + 1, j, k + 1, s)), Mth.lerp(u, hash(i, j + 1, k + 1, s), hash(i + 1, j + 1, k + 1, s)));
        return Mth.lerp(t, a, c);
    }

    private float across, down, in;

    private void frame(float x, float y, float z) {
        float dx = x - w.x(), dy = y - w.y(), dz = z - w.z();
        across = side == 1 ? dz : dx;
        down = side == 2 ? dz : dy;
        in = switch (w.from()) {
            case 0 -> dz;
            case 1 -> -dz;
            case 2 -> dx;
            case 3 -> -dx;
            case 4 -> dy;
            default -> -dy;
        };
    }

    /** Adds this mark at one point of the body. */
    void at(float x, float y, float z) {
        if (Math.abs(x - w.x()) > far || Math.abs(y - w.y()) > far || Math.abs(z - w.z()) > far) return;
        frame(x, y, z);
        // Not out through the other side of them.
        if (in > 3.4f || in < -1) return;
        int s = w.seed(), i = Mth.floor(x), j = Mth.floor(y), k = Mth.floor(z);
        float d = Mth.sqrt(across * across + down * down + in * in), own = hash(i, j, k, s), patch = noise(x * 0.55f, y * 0.55f, z * 0.55f, s);
        // Its edge is uneven, by whole pixels, and it goes the way it came: pixel by pixel, from the outside in.
        float rough = 0.7f * (patch - 0.5f) + 0.35f * (own - 0.5f);
        if (own > 0.25f + 1.4f * left) return;
        int blood = own > 0.7f ? mix(0x9E1B1B, 0x5A1614, dry) : own > 0.3f ? mix(0x861616, 0x4C1211, dry) : mix(0x6C1010, 0x3E0E0D, dry);
        switch (w.kind()) {
            case CUT -> {
                for (int n = 0; n < nicks(); n++) {
                    float a = across - nick(n, cos), b = down - nick(n, sin);
                    if (Mth.sqrt(a * a + b * b + in * in) / (1.25f + 1.4f * w.size()) + rough < 0.95f) lay(blood, 0.85f);
                }
                if (nicked(x, y, z)) lay(0x2A0A0A, 1);
            }
            case BRUISE -> {
                float q = d / reach + rough;
                if (q < 1.05f) lay(own > 0.5f ? 0x6B4560 : 0x5A3B58, 0.5f);
                if (w.size() > 0.05f && q < 0.5f) lay(blood, 0.85f);
            }
            case HOLE -> {
                float q = d / reach + rough;
                if (q < 0.9f) lay(blood, 0.88f);
                if (Math.abs(across) < 0.51f && Math.abs(down) < 0.51f && in < 0.6f) lay(0x2A0A0A, 1);
            }
            case SCRAPE -> {
                if (d < reach && own > 0.62f) lay(blood, 0.75f);
            }
            case BURN -> {
                float q = d / reach + rough;
                if (q >= 1.05f) return;
                if (q > 0.8f) lay(0x6B3A2C, 0.6f);
                else {
                    lay(own > 0.66f ? 0x332824 : own > 0.33f ? 0x261D1A : 0x1C1513, 0.92f);
                    burnt = true;
                    // One pixel in four or so still has fire in it.
                    float hot = hash(i, j, k, s + 31);
                    if (hot > 0.7f) ember = 0.55f + 1.5f * (hot - 0.7f);
                }
            }
        }
    }

    private int nicks() {
        return w.size() < 0.08f ? 1 : w.size() < 0.2f ? 2 : 3;
    }

    /** How far along from the middle one of them is, across or down. */
    private float nick(int n, float way) {
        int all = nicks();
        return all == 1 ? 0 : way * reach * (2f * n / (all - 1) - 1);
    }

    /** Whether one of them is this very pixel. */
    private boolean nicked(float x, float y, float z) {
        if (in > 1) return false;
        float a = side == 1 ? z : x, d = side == 2 ? z : y, wa = side == 1 ? w.z() : w.x(), wd = side == 2 ? w.z() : w.y();
        for (int n = 0; n < nicks(); n++) if (Mth.floor(a) == Mth.floor(wa + nick(n, cos)) && Mth.floor(d) == Mth.floor(wd + nick(n, sin))) return true;
        return false;
    }

    /** Whether it has taken this block of the body out (its middle at x, y, z). Never deeper than a pixel. */
    boolean takes(float x, float y, float z, int part) {
        float size = w.size();
        if (Math.abs(x - w.x()) > far || Math.abs(y - w.y()) > far || Math.abs(z - w.z()) > far) return false;
        if (part == Skin.HEAD && w.from() == 0 || w.kind() == Wound.Kind.SCRAPE) return false;
        frame(x, y, z);
        if (in < 0 || in > 1) return false;
        if (w.kind() == Wound.Kind.CUT) return size > 0.12f && left > 0.4f && nicked(x, y, z);
        // A square, one or two across, that closes a size at a time.
        float least = w.kind() == Wound.Kind.BURN ? 0.05f : w.kind() == Wound.Kind.BRUISE ? 0.2f : 0.1f;
        if (size < least) return false;
        int side = Math.round(Math.min(2, 1 + (size - least) * 8) * left);
        float a = this.side == 1 ? z : x, d = this.side == 2 ? z : y, wa = this.side == 1 ? w.z() : w.x(), wd = this.side == 2 ? w.z() : w.y();
        float a0 = Math.round(wa - side / 2f), d0 = Math.round(wd - side / 2f);
        return a > a0 && a < a0 + side && d > d0 && d < d0 + side;
    }
}
