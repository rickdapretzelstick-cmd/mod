package dev.rick.jjk.client.wounds;

import dev.rick.jjk.core.wounds.Wound;
import net.minecraft.util.Mth;

/**
 * What each kind of mark looks like, a point at a time. A cut is a thin dark line with wet red lips and runs down from
 * itself; a bruise is blotches going from purple to a sick yellow, split open if it was hard enough; a graze is a handful of
 * thin parallel scratches with dirt in them; a hole is small, dark and bleeds; a burn is char with raw skin round it, and
 * cracks that go on glowing.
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
            case CUT -> 2.6f + 11 * k;
            case BRUISE -> 1.3f + 4.6f * k;
            case HOLE -> 0.6f + 1.5f * k;
            case SCRAPE -> 1.8f + 6 * k;
            case BURN -> 1.7f + 9.5f * k;
        };
        far = reach + 7;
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

    /** Darker, with what was there still showing through. */
    private void stain(int color, float a) {
        a = Mth.clamp(a, 0, 1);
        if (a <= 0) return;
        r *= 1 - a + a * (color >> 16 & 255) / 255f;
        g *= 1 - a + a * (color >> 8 & 255) / 255f;
        b *= 1 - a + a * (color & 255) / 255f;
        cover = Math.max(cover, a * 0.8f);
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
        int s = w.seed();
        float grain = noise(x * 2.1f, y * 2.1f, z * 2.1f, s), d = Mth.sqrt(across * across + down * down + in * in);
        float show = Math.min(1, left * 2.2f);
        int wet = mix(0xA80E14, 0x4E0C0C, dry), deep = mix(0x5C050A, 0x2A0607, dry);
        switch (w.kind()) {
            case CUT -> {
                float along = across * cos + down * sin, off = Math.abs(-across * sin + down * cos + 0.5f * (noise(along * 0.8f, s, 0, 3) - 0.5f)), out = (Math.abs(along) + Math.max(0, in) * 0.6f) / reach;
                if (out < 1) {
                    float wide = (0.28f + 0.85f * Mth.sqrt(w.size())) * Mth.sqrt(1 - out * out) * (0.5f + 0.5f * left);
                    lay(wet, 0.5f * show * Mth.clamp(1 - (off - wide) / (0.7f + 0.9f * grain), 0, 1));
                    if (off < wide + 0.22f) lay(wet, 0.95f * show);
                    if (off < wide * 0.62f) lay(deep, show);
                }
                float edge = Mth.abs(cos) < 0.25f ? reach * 0.9f * Math.abs(sin) : across / cos * sin;
                if (Math.abs(across) < Math.max(0.5f, Math.abs(cos) * reach * 0.85f)) run(x, z, down - edge, 1, wet, show);
            }
            case BRUISE -> {
                float q = d / reach + 0.55f * (grain - 0.5f);
                if (q < 1.15f) {
                    stain(0xC9B26A, 0.45f * show * Mth.clamp((1.15f - q) * 2.5f, 0, 1));
                    stain(mix(0x9A4A62, 0x5C4F86, noise(x * 0.9f, y * 0.9f, z * 0.9f, s + 7)), 0.85f * show * Mth.clamp((0.85f - q) * 2.2f, 0, 1));
                }
                // Hard enough, and the skin goes.
                if (w.size() > 0.05f) {
                    float along = across * cos + down * sin, off = Math.abs(-across * sin + down * cos + 0.6f * (grain - 0.5f)), len = reach * 0.5f;
                    if (Math.abs(along) < len && in < 1.2f) {
                        float wide = 0.2f + 0.9f * w.size();
                        if (off < wide + 0.3f) lay(wet, 0.85f * show);
                        if (off < wide * 0.6f) lay(deep, show);
                    }
                    if (hash(Mth.floor(x * 2), Mth.floor(y * 2), Mth.floor(z * 2), s) > 0.93f && d < reach * 1.5f) lay(wet, 0.8f * show);
                    if (Math.abs(across) < 0.8f + 4 * w.size()) run(x, z, down, 0.8f, wet, show);
                }
            }
            case HOLE -> {
                float q = d + 0.5f * (grain - 0.5f);
                lay(wet, 0.55f * show * Mth.clamp(1 - (q - reach) / 1.3f, 0, 1));
                if (q < reach) lay(wet, show);
                if (q < reach * 0.6f) lay(0x1C0406, show);
                if (Math.abs(across) < reach) run(x, z, down, 1.3f, wet, show);
            }
            case SCRAPE -> {
                float along = across * cos + down * sin, off = -across * sin + down * cos, out = (Math.abs(along) + Math.max(0, in) * 0.7f) / reach;
                if (out < 1 && Math.abs(off) < reach * 0.55f) {
                    stain(0xB08E78, 0.6f * show * (1 - out));
                    float line = off * 1.25f, one = Math.abs(line - Math.round(line));
                    int row = Math.round(line);
                    if (one < 0.24f && Math.abs(along + (hash(row, s, 0, 5) - 0.5f) * reach * 0.6f) < reach * (0.35f + 0.5f * hash(row, s, 1, 5))) lay(grain > 0.4f ? wet : deep, 0.9f * show);
                }
            }
            case BURN -> {
                float q = d / reach + 0.75f * (noise(x * 0.75f, y * 0.75f, z * 0.75f, s) - 0.5f) + 0.25f * (grain - 0.5f);
                if (q >= 1.2f) return;
                stain(0xD8705A, 0.75f * show * Mth.clamp((1.2f - q) * 3, 0, 1));
                if (q < 0.92f) lay(mix(0x7A2A1C, 0x3A1812, grain), 0.75f * show * Mth.clamp((0.92f - q) * 5, 0, 1));
                float char_ = Mth.clamp((0.72f - q) * 5, 0, 1);
                lay(mix(0x120D0C, 0x2B211D, grain), 0.94f * show * char_);
                // Through the char, cracks: raw where they have cooled.
                float crack = Math.abs(noise(x * 1.15f + 9, y * 1.15f, z * 1.15f, s + 3) - 0.5f) + 0.35f * Math.abs(grain - 0.5f);
                float open = Mth.clamp((0.13f - crack) * 14, 0, 1) * Mth.clamp((0.95f - q) * 4, 0, 1);
                burnt = char_ > 0.5f;
                lay(0x6E1A12, 0.7f * show * open * char_);
                float rim = Mth.clamp(1 - Math.abs(q - 0.74f) * 9, 0, 1) * (grain > 0.42f ? 1 : 0.15f);
                ember = Math.max(ember, show * Math.max(open, 0.8f * rim));
            }
        }
    }

    /** Blood running down from it: each thread its own length, and no further yet than it has had time to. */
    private void run(float x, float z, float below, float much, int wet, float show) {
        if (below <= 0 || side == 2 || in > 1.5f) return;
        int col = Mth.floor((side == 1 ? z : x) * 2);
        float h = hash(col, w.seed(), 2, 11);
        if (h < 0.52f) return;
        float len = (h - 0.45f) * (3 + 26 * Mth.sqrt(w.size())) * much * 0.5f * (0.4f + 0.6f * left);
        if (below < Math.min(len, 6.8f)) lay(wet, 0.92f * show);
    }

    /** Whether it has taken this block of the body out (its middle at x, y, z). Never much deeper than the clothes. */
    boolean takes(float x, float y, float z, int part, int seed) {
        float size = w.size();
        if (Math.abs(x - w.x()) > far || Math.abs(y - w.y()) > far || Math.abs(z - w.z()) > far) return false;
        boolean head = part == Skin.HEAD;
        if (head && w.from() == 0) return false;
        frame(x, y, z);
        if (in < 0) return false;
        boolean out = switch (w.kind()) {
            case CUT -> size > 0.09f && in < 1 && Math.abs(-across * sin + down * cos) < 0.62f && Math.abs(across * cos + down * sin) < reach * 0.55f;
            case HOLE -> size > 0.07f && in < 1 && Math.abs(across) < 0.6f && Math.abs(down) < 0.6f;
            case BRUISE -> size > 0.17f && in < 1 && across * across + down * down < 2.2f + 6 * size;
            case BURN -> {
                float q = Mth.sqrt(across * across + down * down) / (0.6f + 5.4f * Mth.sqrt(size));
                yield size > 0.045f && (in < 1 && q < 1 || !head && size > 0.09f && in < 2 && q < 0.5f);
            }
            case SCRAPE -> false;
        };
        // They come back one at a time.
        float h = hash(Mth.floor(x), Mth.floor(y), Mth.floor(z), w.seed());
        return out && h > 0.16f && h < 0.1f + 1.1f * left;
    }
}
