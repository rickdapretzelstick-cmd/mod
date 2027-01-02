package dev.rick.jjk.client.cinematic;

import dev.rick.jjk.client.anim.PoseFrame;
import dev.rick.jjk.client.hud.Vox;
import dev.rick.jjk.client.render.SignHands;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.util.Mth;

/**
 * The cut-in band of a domain as a wall of blocks: its rows slide in one by one and lock together, stepping up along the slant,
 * with loose cubes torn off ahead of it. What the wall shows is the domain's own ({@link Motif}), and it moves: blocks light up,
 * stand out and sink back. The sorcerer stands in a hollow in the middle of it.
 */
public final class VoxelBands {
    /** A block, in GUI pixels. */
    private static final int B = 12;

    private VoxelBands() {}

    public enum Motif {
        /** Infinite Void: near-black, stars in it, and information running along the rows. */
        VOID(0xEAF4FF) {
            @Override
            int block(int c, int r, int rows, float time, int color) {
                float run = Mth.frac(c * 0.021f * (r % 2 == 0 ? 1 : -1) - time * (0.012f + 0.01f * hash(r, 3)) + hash(r, 1));
                if (run > 0.86f) return CinematicPanels.mix(0x1A3A7A, 0xBFEFFF, (run - 0.86f) / 0.14f);
                float star = hash(c * 31 + r, 7);
                if (star > 0.9f) return CinematicPanels.mix(0x10183A, 0xFFFFFF, 0.35f + 0.65f * Math.abs(Mth.sin(time * 0.12f + star * 90)));
                return CinematicPanels.mix(0x060816, 0x141C44, hash(c, r));
            }
        },
        /** Malevolent Shrine: black beams between blood-red posts, and fire climbing up from under it. */
        SHRINE(0xE8DCC8) {
            @Override
            int block(int c, int r, int rows, float time, int color) {
                int post = Math.floorMod(c, 7);
                float fire = (rows - 1 - r) / (float) rows, high = 0.18f + 0.3f * hash(c, (int) (time * 0.35f)) + 0.1f * Mth.sin(time * 0.3f + c);
                if (fire < high) return CinematicPanels.mix(0xFFC040, 0xC01010, fire / high);
                if (post == 0) return r % 3 == 0 ? 0xE02838 : 0xB81424;
                if (r == 1 || r == 2 && post % 2 == 0) return 0x3A2428;
                return CinematicPanels.mix(0x120A0C, 0x2A1418, hash(c, r));
            }

            @Override
            void props(Stage at, float age, float time) {
                at.stands("shrine", -NEAR);
                at.stands("shrine", NEAR);
            }
        },
        /** Authentic Mutual Love: the ring, swords left standing, and her hands. */
        LOVE(0xFFD8FA) {
            @Override
            int block(int c, int r, int rows, float time, int color) {
                return CinematicPanels.mix(0x2A0E34, 0x6A2478, 0.7f * r / rows + 0.3f * hash(c, r));
            }

            @Override
            void props(Stage at, float age, float time) {
                at.hangs("claws", -FAR);
                at.floats("ring", -NEAR, 0.05f * Mth.sin(time * 0.1f));
                at.stands("katana_pink", NEAR - 0.05f);
                at.stands("katana_pink", NEAR + 0.05f);
                at.hangs("claws", FAR);
            }
        },
        /** Idle Death Gamble: his machines, in a row, on teal. */
        GAMBLE(0xF0B93C) {
            @Override
            int block(int c, int r, int rows, float time, int color) {
                // (Calm, for what stands in front of it: wide slanting stripes, going by.)
                return Math.floorMod(c + r - (int) (time * 0.25f), 6) < 3 ? 0x1F8084 : 0x2A979B;
            }

            @Override
            void props(Stage at, float age, float time) {
                // (The reels stop one machine after another.)
                float[] where = {-FAR, -NEAR, NEAR, FAR};
                for (int i = 0; i < where.length; i++) at.stands(age > 10 + i * 2.5f ? "slot_win" : "slot_" + Math.floorMod((int) (time / 1.5f) + i, 2), where[i]);
            }
        },
        /** Moon on Still Water: night over its own reflection, broken by slow ripples. */
        MOON(0xE6F0FF) {
            @Override
            int block(int c, int r, int rows, float time, int color) {
                float line = rows * 0.62f;
                if (r >= line) {
                    float wave = Mth.sin(c * 0.5f + r * 1.7f - time * 0.1f);
                    return wave > 0.75f ? 0xC8DCFF : CinematicPanels.mix(0x0C1838, 0x2A4684, 0.5f + 0.4f * wave);
                }
                return hash(c * 17 + r, 5) > 0.94f ? 0xD6E4FF : CinematicPanels.mix(0x0A1028, 0x1A2A58, r / line);
            }

            @Override
            void props(Stage at, float age, float time) {
                at.stands("reeds", -FAR);
                at.floats("moon", -NEAR, 0);
                at.stands("katana", NEAR);
                at.stands("reeds", FAR);
            }
        },
        /** Any other, and the Riichi: its colour, in waves. */
        PLAIN(0xF4F4F4) {
            @Override
            int block(int c, int r, int rows, float time, int color) {
                float wave = 0.5f + 0.5f * Mth.sin(c * 0.55f + r * 0.8f - time * 0.3f);
                return CinematicPanels.mix(CinematicPanels.mix(color, 0x000000, 0.72f), color, 0.55f * wave * wave + 0.15f * hash(c, r));
            }
        };

        /** The blocks along its edges. */
        final int edge;

        Motif(int edge) {
            this.edge = edge;
        }

        /** The colour of the block in column {@code c} and row {@code r}. */
        abstract int block(int c, int r, int rows, float time, int color);

        /** The sign it is opened with, or null. */
        @org.jetbrains.annotations.Nullable
        SignHands.Sign sign() {
            return switch (this) {
                case VOID -> SignHands.Sign.VOID;
                case SHRINE -> SignHands.Sign.SHRINE;
                case LOVE -> SignHands.Sign.LOVE;
                case GAMBLE -> SignHands.Sign.GAMBLE;
                case MOON -> SignHands.Sign.MOON;
                case PLAIN -> null;
            };
        }

        /** What stands in it, {@code age} ticks after it began. */
        void props(Stage at, float age, float time) {}

        public static Motif of(String domain) {
            if (dev.rick.jjk.yuji.MalevolentShrine.INSTANCE.displayName().equals(domain)) return SHRINE;
            if (dev.rick.jjk.hakari.IdleDeathGamble.INSTANCE.displayName().equals(domain)) return GAMBLE;
            if (dev.rick.jjk.miwa.StillMoon.INSTANCE.displayName().equals(domain)) return MOON;
            if (dev.rick.jjk.gojo.UnlimitedVoid.INSTANCE.displayName().equals(domain)) return VOID;
            if (dev.rick.jjk.yuta.AuthenticMutualLove.INSTANCE.displayName().equals(domain)) return LOVE;
            return PLAIN;
        }
    }

    /** How far from the sorcerer things stand, in screen widths. */
    private static final float NEAR = 0.21f, FAR = 0.4f;

    /** Places things along a band, from its sorcerer's place; nothing under the lettering of a clash ({@code from} to {@code to} is clear). */
    private record Stage(GuiGraphicsExtractor g, float top, float bottom, float slope, float slide, int w, float face, float from, float to) {
        private void put(String what, float off, float y, boolean hangs) {
            float x = face + off * w;
            if (x < from * w || x > to * w) return;
            // (A little slower than the wall behind: they are nearer.)
            Vox.prop(g, what, x + slide * 1.15f, y + Math.round(slope * (x - w / 2f) / 3) * 3, hangs, 0xFFFFFF);
        }

        void stands(String what, float off) {
            put(what, off, bottom, false);
        }

        void hangs(String what, float off) {
            put(what, off, top, true);
        }

        /** In the middle of it, {@code up} a part of its height higher. */
        void floats(String what, float off, float up) {
            float high = switch (what) {
                case "ring" -> 40;
                case "moon" -> 44;
                default -> 36;
            };
            put(what, off, (top + bottom + high) / 2 - up * (bottom - top) * 0.5f, false);
        }
    }

    private static float hash(int a, int b) {
        int n = (a * 374761393 + b * 668265263) * 1274126177;
        return ((n ^ n >>> 15) & 1023) / 1023f;
    }

    /**
     * The band, {@code slide} off its place, with the sorcerer's close-up about {@code faceX} ({@code faceX} negative: nobody).
     *
     * @param age   ticks since it began (its set pieces have things to do)
     * @param clearFrom with {@code clearTo}, the part of the screen (0 to 1) its set pieces may stand in
     * @param slope how it slants ({@link CinematicPanels#SLOPE} or steeper)
     */
    public static void band(GuiGraphicsExtractor g, Motif motif, float top, float bottom, float slope, int w, int color, int entity, float faceX, float slide, float age, float time, float clearFrom, float clearTo) {
        int rows = Math.round((bottom - top) / B);
        if (rows < 1) return;
        float high = rows * B, from = (top + bottom - high) / 2, hollow = (bottom - top) * 0.62f;
        int first = -2, last = w / B + 2;
        for (int r = 0; r < rows; r++) {
            boolean edge = r == 0 || r == rows - 1;
            // (Every row at its own pace: they only come level as it stops.)
            float off = slide * (1 + 0.5f * hash(r, 11));
            for (int c = first; c <= last; c++) {
                float x = c * B + off;
                if (x < -B || x > w) continue;
                // (In steps of a quarter of a block along the slant.)
                float y = from + r * B + Math.round(slope * (c * B + B / 2f - w / 2f) / 3) * 3;
                int tint = edge ? motif.edge : motif.block(c, r, rows, time, color) & 0xFFFFFF;
                float near = Math.abs(c * B + B / 2f - faceX) / hollow, lift = edge ? 2 : hash(c, r) > 0.72f ? 1.5f + 1.5f * Mth.sin(time * 0.15f + c * 0.7f + r) : 0;
                // (Further back, and darker, behind them.)
                if (!edge && faceX >= 0 && near < 1) {
                    tint = Vox.shade(tint, 0.45f + 0.4f * near);
                    lift = 0;
                }
                Vox.brick(g, Math.floorMod(c * 7 + r * 3, 3), x, y - lift, tint);
            }
        }
        if (faceX >= 0) motif.props(new Stage(g, from + B - 2, from + high - B + 1, slope, slide, w, faceX, clearFrom, clearTo), age, time);
        if (faceX >= 0) {
            int half = Math.round((bottom - top) * 0.75f), x0 = Math.round(faceX + slide) - half, x1 = Math.round(faceX + slide) + half;
            float a = slope * (faceX - half - w / 2f), b = slope * (faceX + half - w / 2f);
            int y0 = (int) Math.ceil(from + B - 2 + Math.max(a, b)), y1 = (int) Math.floor(from + high - B + Math.min(a, b));
            SignHands.Sign sign = motif.sign();
            if (sign == null) CinematicPanels.closeUp(g, entity, x0, y0, x1, y1);
            else {
                // (The hands come up into it as the band arrives.)
                float up = Mth.clamp((age - 3) / 6f, 0, 1);
                CinematicPanels.sign(g, entity, x0, y0, x1, y1, PoseFrame.between(null, sign.pose(), 1 - (1 - up) * (1 - up) * (1 - up)), up > 0.35f ? sign : null);
            }
        }
        // What is torn off it on its way, and flies ahead and behind.
        float torn = Math.min(1, Math.abs(slide) / (w * 0.2f));
        for (int i = 0; torn > 0.02f && i < 34; i++) {
            float end = i % 2 == 0 ? w + slide : slide, far = (10 + 120 * hash(i, 21)) * torn * (i % 2 == 0 ? 1 : -1);
            float x = end + far, y = from + high * hash(i, 23) + slope * (x - w / 2f) + Mth.sin(time + i) * 3;
            Vox.cube(g, x, y, 4 + 8 * hash(i, 25), time * 0.15f + i * 0.3f, 0xFF000000 | (i % 3 == 0 ? motif.edge : motif.block(i * 3, 1 + i % Math.max(1, rows - 2), rows, time, color)));
        }
    }

    /** Lettering of blocks, every letter dropping into its place after the one before; {@code t}: ticks since the first began. */
    public static void word(GuiGraphicsExtractor g, Font font, String text, float x, float y, float scale, int color, float t, float alpha, int align) {
        float size = Vox.fit(scale), at = x - (font.width(text) - 1) * size * (align + 1) / 2f;
        for (int i = 0; i < text.length(); i++) {
            String ch = String.valueOf(text.charAt(i));
            float in = Mth.clamp((t - i * 0.35f) / 3f, 0, 1), up = (1 - in) * (1 - in);
            Vox.text(g, font, ch, at, y - 24 * up, scale, Math.round(255 * Mth.clamp(in * alpha, 0, 1)) << 24 | color & 0xFFFFFF, -1);
            at += font.width(ch) * size;
        }
    }

    /** Two of them landing against each other: blocks burst out of the seam. */
    public static void burst(GuiGraphicsExtractor g, float cx, float cy, float reach, float done, int a, int b) {
        float out = 1 - (1 - done) * (1 - done);
        for (int i = 0; i < 46; i++) {
            float turn = hash(i, 31) * Mth.TWO_PI, far = reach * (0.25f + 0.75f * hash(i, 33)) * out;
            int color = i % 3 == 0 ? 0xFFFFFF : i % 3 == 1 ? a : b;
            Vox.cube(g, cx + Mth.cos(turn) * far * 1.5f, cy + Mth.sin(turn) * far * 0.7f, (5 + 11 * hash(i, 35)) * (1 - 0.6f * done), done * 2 + i * 0.2f,
                    Math.round(255 * Math.min(1, (1 - done) * 2)) << 24 | color & 0xFFFFFF);
        }
    }
}
