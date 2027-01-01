package dev.rick.jjk.client.hud;

import dev.rick.jjk.client.hud.HudShow.Spot;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.util.Mth;

import java.util.function.Consumer;

/**
 * How a character's HUD comes and goes, in cubes, and the colour of its light. What it is built of is in {@link Vox} (every
 * fighter's own cubes, from {@code tools/gen_voxel_ui.py}).
 */
enum HudStyle {
    /** Limitless: everything comes out of one blue point, and is drawn back into it, which goes purple. */
    GOJO(0x7FD4FF) {
        @Override
        void slot(GuiGraphicsExtractor g, Spot s, float p, boolean in, Runnable body) {
            float q = turn(s, p, 0.7f), middle = s.middle() - s.cx();
            // Every block by itself: round the point as it nears it, a spiral flattened to stay on the screen. Coming, each is
            // quick at first and slower the nearer it gets.
            inBits(in ? (q - 0.75f) * 4 : 1 - q * 4, (u, v, luck, to) -> {
                float t = Mth.clamp((q - 0.3f * luck) / 0.7f, 0, 1), out = in ? (1 - t) * (1 - t) * (1 - t) : t * t * t;
                float dx = middle - u * 14, a = out * (2.2f + 1.6f * luck);
                to[0] = dx * out * Mth.cos(a) + u * 7 * Mth.sin(out * Mth.PI);
                to[1] = -v * 14 * out - Math.abs(dx * out * Mth.sin(a)) * 0.5f - 12 * luck * Mth.sin(out * Mth.PI);
                to[2] = (1 - out) * 3;
            }, body);
        }

        @Override
        void row(GuiGraphicsExtractor g, Spot s, float p, boolean in) {
            float near = in ? 1 - easeOut(p) : p * p;
            int color = in ? 0x4FA8FF : 0xA24DFF;
            spark(g, Light.GLOW, s.middle(), s.cy(), 46 * near, 46 * near, color, 0.9f);
            spark(g, Light.GLOW, s.middle(), s.cy(), 14 * near, 14 * near, 0xFFFFFF, near);
            float burst = in ? p / 0.6f : (p - 0.72f) / 0.28f;
            if (burst > 0 && burst < 1) spark(g, Light.RING, s.middle(), s.cy(), 16 + 90 * easeOut(burst), (16 + 90 * easeOut(burst)) * 0.6f, color, 1 - burst);
        }

        @Override
        void meter(GuiGraphicsExtractor g, float cx, float cy, float p, boolean in, float frac, Consumer<Float> body) {
            inBits(1, (u, v, luck, to) -> {
                float t = Mth.clamp((p - 0.25f * luck) / 0.75f, 0, 1), out = in ? (1 - t) * (1 - t) * (1 - t) : t * t * t;
                to[0] = -u * 97 * out;
                to[1] = (luck - 0.5f) * 50 * Mth.sin(out * Mth.PI) * 0.6f;
                to[2] = (1 - out) * 3;
            }, () -> body.accept(frac));
        }
    },
    /** The house always wins: a slot machine pops up, its reels stop one by one on his moves; they leave as pachinko balls. */
    HAKARI(0xFF5CB0) {
        @Override
        void slot(GuiGraphicsExtractor g, Spot s, float p, boolean in, Runnable body) {
            if (in) {
                // The machine pops up, its reels already turning; and each button jumps as its own reel stops.
                float up = overshoot(Mth.clamp((p - 0.1f * share(s)) / 0.2f, 0, 1));
                float since = p - stop(s), pop = since > 0 && since < 0.12f ? 1 - since / 0.12f : 0;
                at(g, 0, 26 * (1 - up), 1 + 0.22f * pop, 1 + 0.22f * pop, Math.min(1, p * 8), body);
                if (pop > 0) spark(g, Light.RING, 0, 0, 44 - 14 * pop, 44 - 14 * pop, 0xFFD050, pop);
                return;
            }
            // Up a little, then down and out, knocked about by the pins.
            float t = Math.max(0, p * 1.35f - 0.35f * share(s)), y = -46 * t + 150 * t * t;
            float x = Mth.sin(t * 9 + s.index() * 2) * 7 * Math.min(1, t * 3), size = 1 - 0.5f * Math.min(1, t * 2.5f);
            spin(g, x, y, size, t * 7 * (s.index() % 2 == 0 ? 1 : -1), 1, body);
        }

        /** When this one's reel stops: left to right. */
        private float stop(Spot s) {
            return 0.45f + 0.4f * share(s);
        }

        @Override
        void face(GuiGraphicsExtractor g, Spot s, float p, boolean in, float size, Runnable real, Consumer<String> other) {
            if (!in || p >= stop(s)) {
                real.run();
                return;
            }
            // How many symbols are still to come by; a little too far at the end, and back.
            float left = (7 + s.index() * 2) * (1 - overshoot(p / stop(s))), cell = size * 0.95f;
            int half = Math.round(size / 2), window = Math.round(size * 0.42f), first = Mth.floor(left);
            g.enableScissor(-half, -window - 1, half, window - 1);
            for (int k = first - 1; k <= first + 2; k++) {
                g.pose().pushMatrix();
                g.pose().translate(0, (k - left) * cell);
                if (k == 0) real.run();
                else other.accept(String.valueOf(1 + Math.floorMod(k * 3 + s.index(), 7)));
                g.pose().popMatrix();
            }
            g.disableScissor();
        }

        @Override
        void row(GuiGraphicsExtractor g, Spot s, float p, boolean in) {
            // Lights running along over the reels while they turn.
            if (!in) return;
            float a = Math.min(1, (1 - p) * 4);
            for (float x = s.left(); x <= s.right(); x += 6) {
                boolean lit = ((int) (p * 26) + (int) ((x - s.left()) / 6)) % 3 == 0;
                spark(g, Light.GLOW, x, s.cy() - 16, lit ? 7 : 4, lit ? 7 : 4, lit ? 0xFFD050 : accent, a);
            }
        }

        @Override
        void meter(GuiGraphicsExtractor g, float cx, float cy, float p, boolean in, float frac, Consumer<Float> body) {
            // It pays out all the way up, and runs back to what he has.
            float up = p < 0.6f ? p / 0.6f : Mth.lerp((p - 0.6f) / 0.4f, 1, frac);
            if (in) around(g, cx, cy, 0, 0, 1, 1, Math.min(1, p * 5), () -> body.accept(up));
            else inBits(1, (u, v, luck, to) -> {
                // (Spilled, a ball at a time, hopping once.)
                float t = Math.max(0, p - 0.3f * (1 - u) / 2);
                to[0] = (luck - 0.5f) * 40 * t;
                to[1] = -60 * luck * t + 150 * t * t;
                to[2] = 1 - Math.max(0, t - 0.45f) * 4;
            }, () -> body.accept(frac));
        }
    },
    /** Fists: each move is punched on to the screen. And Sukuna's way out: one cut through all of it. */
    YUJI(0x52E4FF) {
        @Override
        void slot(GuiGraphicsExtractor g, Spot s, float p, boolean in, Runnable body) {
            if (in) {
                float q = turn(s, p, 0.3f), hit = Mth.clamp((q - 0.6f) / 0.4f, 0, 1), fall = Math.min(1, q / 0.6f);
                if (q <= 0) return;
                float size = 1 + 1.7f * (1 - fall * fall * fall), jolt = (1 - hit) * (q > 0.6f ? 1 : 0);
                at(g, jolt * 2.5f * Mth.sin(p * 90), jolt * 3, size * (1 + 0.22f * jolt), size * (1 - 0.22f * jolt), fall, body);
                if (jolt > 0) {
                    spark(g, Light.GLINT, 0, 0, 30 + 34 * hit, 30 + 34 * hit, 0xFFFFFF, 1 - hit);
                    spark(g, Light.RING, 0, 0, 22 + 26 * hit, 22 + 26 * hit, accent, 1 - hit);
                }
                return;
            }
            // Cut up: along the slant first, every slice sliding off the one under it, and then down it all comes.
            float t = Mth.clamp((p - 0.16f - 0.1f * share(s)) / 0.7f, 0, 1), slid = easeOut(Math.min(1, t * 2.2f));
            inBits(1 - t * 5, (u, v, luck, to) -> {
                float slice = Mth.floor((v + u * 0.45f) * 2.4f), fall = Math.max(0, t - 0.25f - 0.2f * luck);
                to[0] = slice * 4.5f * slid + (luck - 0.5f) * 26 * fall;
                to[1] = -slice * 1.5f * slid + 90 * fall * fall;
                to[2] = 1 - Math.max(0, t - 0.6f) * 2.6f;
            }, body);
        }

        @Override
        void row(GuiGraphicsExtractor g, Spot s, float p, boolean in) {
            if (in || p > 0.6f) return;
            float wide = s.right() - s.left() + 50, a = p < 0.16f ? 1 : 1 - (p - 0.16f) / 0.44f, go = easeOut(Math.min(1, p / 0.16f));
            spark(g, Light.GLOW, s.left() - 25 + wide * go / 2, s.cy(), wide * go, 26 * a, 0xFF3A44, a);
            spark(g, Light.GLOW, s.left() - 25 + wide * go / 2, s.cy(), wide * go, 9 * a, 0xFFFFFF, a);
        }

        @Override
        void meter(GuiGraphicsExtractor g, float cx, float cy, float p, boolean in, float frac, Consumer<Float> body) {
            if (in) {
                float q = Mth.clamp((p - 0.35f) / 0.3f, 0, 1), e = q * q * q;
                around(g, cx, cy, 0, 0, 1 + 0.15f * (1 - e), 1 + 1.2f * (1 - e), e, () -> body.accept(frac));
                return;
            }
            inBits(1, (u, v, luck, to) -> {
                float slice = Mth.floor(u * 7 + v * 0.8f), t = Math.max(0, p - 0.18f - 0.1f * (u + 1) / 2), fall = Math.max(0, t - 0.15f * luck);
                to[0] = slice * 1.5f * Math.min(1, t * 5);
                to[1] = (Math.floorMod((int) slice, 2) == 0 ? -3 : 3) * Math.min(1, t * 5) + 70 * fall * fall;
                to[2] = 1 - Math.max(0, t - 0.4f) * 3;
            }, () -> body.accept(frac));
        }
    },
    /** Rika: it all climbs up out of a pool of shadow, as she does, and goes back down into it. */
    YUTA(0xF79BFF) {
        @Override
        void slot(GuiGraphicsExtractor g, Spot s, float p, boolean in, Runnable body) {
            float q = turn(s, p, 0.6f), up = in ? overshoot(Mth.clamp((q - 0.2f) / 0.8f, 0, 1)) : 1 - q * q * q;
            float pool = Mth.sin(Math.min(1, q) * Mth.PI);
            spark(g, Light.GLOW, 0, 11, 40 * pool, 13 * pool, accent, 0.9f);
            for (int i = -1; i <= 1; i++) Vox.block(g, 0, 11 + i * 2, (i == 0 ? 28 : 20) * pool, 2, 0xFF08040A);
            // (Only what is above the pool is there.)
            g.enableScissor(-30, -40, 30, 12);
            // The ring turns on itself as it comes, like a coin, and slows to face you.
            float turning = in ? Mth.cos((1 - easeOut(q)) * 11) : Mth.cos(q * q * 5);
            at(g, 0, 27 * (1 - up), Math.abs(turning) < 0.12f ? 0.12f : Math.abs(turning), 1, 1, body);
            g.disableScissor();
        }

        @Override
        void meter(GuiGraphicsExtractor g, float cx, float cy, float p, boolean in, float frac, Consumer<Float> body) {
            // The blade is drawn, from the guard on; and put away.
            float e = in ? easeOut(Mth.clamp((p - 0.2f) / 0.6f, 0, 1)) : 1 - p * p;
            g.enableScissor(Math.round(cx - 94), Math.round(cy - 10), Math.round(cx - 94 + 188 * e), Math.round(cy + 10));
            body.accept(frac);
            g.disableScissor();
            if (e > 0.02f && e < 0.98f) spark(g, Light.GLINT, cx - 94 + 188 * e, cy, 22, 22, 0xFFFFFF, 1);
        }
    },
    /** True Cannon: one shot along the row leaves his moves standing in its wake; too hot, they are fired off the screen. */
    RYU(0x6FC0FF) {
        @Override
        void slot(GuiGraphicsExtractor g, Spot s, float p, boolean in, Runnable body) {
            if (in) {
                float q = Mth.clamp((p - 0.45f * (1 - share(s)) - 0.06f) / 0.38f, 0, 1);
                if (q <= 0) return;
                float kick = (1 - q) * (1 - q);
                at(g, -16 * kick * Mth.cos(q * 9), 0, 1 + 0.5f * kick, 1 - 0.35f * kick, Math.min(1, q * 5), body);
                spark(g, Light.GLOW, 0, 0, 40, 40, 0xBFE4FF, kick);
                return;
            }
            float hot = Math.min(1, p / 0.35f), t = Mth.clamp((p - 0.3f - 0.2f * (1 - share(s))) / 0.45f, 0, 1), go = t * t * t;
            // (Off the side it is nearest to.)
            boolean right = s.cx() > g.guiWidth() / 2f;
            float far = (right ? g.guiWidth() - s.cx() : s.cx()) + 60;
            float shake = t > 0 ? 0 : hot * 1.6f * Mth.sin(p * 140 + s.index());
            at(g, shake + (right ? far : -far) * go, 0, 1 + 1.6f * go, 1 - 0.4f * go, 1, body);
            spark(g, Light.GLOW, (right ? far : -far) * go, 0, 34 + 60 * go, 34, 0xFF8A2A, hot * 0.75f);
        }

        @Override
        void row(GuiGraphicsExtractor g, Spot s, float p, boolean in) {
            if (!in || p > 0.75f) return;
            float from = s.right() + 40, wide = s.right() - s.left() + 80, go = Math.min(1, p / 0.45f), thin = p < 0.45f ? 1 : 1 - (p - 0.45f) / 0.3f;
            float x = from - wide * go / 2;
            spark(g, Light.GLOW, x, s.cy(), wide * go * 1.3f, 46 * thin, accent, thin);
            spark(g, Light.GLOW, x, s.cy(), wide * go * 1.2f, 20 * thin, 0xFFFFFF, thin);
            if (go < 1) spark(g, Light.GLOW, from - wide * go, s.cy(), 44, 44, 0xBFE4FF, 1);
        }

        @Override
        void meter(GuiGraphicsExtractor g, float cx, float cy, float p, boolean in, float frac, Consumer<Float> body) {
            float q = in ? overshoot(Mth.clamp((p - 0.25f) / 0.6f, 0, 1)) : 1 - p * p * p;
            around(g, cx, cy, (1 - q) * 120, 0, 1, 1, in ? Math.min(1, p * 2.5f) : 1 - p * p, () -> body.accept(frac));
        }
    },
    /** One draw: a single white line, a breath, and everything opens from it. Sheathed, it closes to the line again. */
    MIWA(0xDCE8FF) {
        @Override
        void slot(GuiGraphicsExtractor g, Spot s, float p, boolean in, Runnable body) {
            float open = in ? easeOut(Mth.clamp((p - 0.34f - 0.2f * share(s)) / 0.42f, 0, 1)) : 1 - easeOut(Mth.clamp((p - 0.15f * (1 - share(s))) / 0.35f, 0, 1));
            if (open > 0.01f) at(g, 0, 0, 1, open, 1, body);
        }

        @Override
        void row(GuiGraphicsExtractor g, Spot s, float p, boolean in) {
            float x0 = s.left() - 14, wide = s.right() - s.left() + 28;
            if (in) {
                float go = easeOut(Math.min(1, p / 0.18f)), a = p < 0.4f ? 1 : 1 - (p - 0.4f) / 0.35f;
                if (a <= 0) return;
                spark(g, Light.GLOW, x0 + wide * go / 2, s.cy(), wide * go * 1.5f, 11, accent, a);
                if (p < 0.34f) spark(g, Light.GLINT, x0 + wide * go, s.cy(), 26 * (1 - p / 0.34f), 26 * (1 - p / 0.34f), 0xFFFFFF, 1);
                return;
            }
            float a = Math.min(1, p * 5), back = Mth.clamp((p - 0.55f) / 0.35f, 0, 1), left = wide * (1 - easeOut(back));
            spark(g, Light.GLOW, x0 + left / 2, s.cy(), left * 1.4f, 10, accent, a);
            float glint = Mth.clamp((p - 0.8f) / 0.2f, 0, 1);
            if (glint > 0) spark(g, Light.GLINT, x0 + 4, s.cy(), 30 * Mth.sin(glint * Mth.PI), 30 * Mth.sin(glint * Mth.PI), 0xFFFFFF, 1);
        }

        @Override
        void meter(GuiGraphicsExtractor g, float cx, float cy, float p, boolean in, float frac, Consumer<Float> body) {
            float wide = in ? easeOut(Math.min(1, p / 0.3f)) : 1 - easeOut(Mth.clamp((p - 0.5f) / 0.4f, 0, 1));
            float open = in ? easeOut(Mth.clamp((p - 0.4f) / 0.4f, 0, 1)) : 1 - easeOut(Math.min(1, p / 0.4f));
            if (wide > 0.01f) around(g, cx, cy, 0, 0, wide, 0.12f + 0.88f * open, 1, () -> body.accept(frac));
        }
    },
    /** Idle Transfiguration: it squirms into shape, and in the end it runs. */
    MAHITO(0x8CD0FF) {
        @Override
        void slot(GuiGraphicsExtractor g, Spot s, float p, boolean in, Runnable body) {
            if (in) {
                // Patches from all over, drawn together by a thread one after another; and it squirms until it has the shape.
                float q = turn(s, p, 0.75f), squirm = 0.3f * (1 - q) * Mth.sin(q * 20 + s.index());
                at(g, 0, 0, 1 + squirm, 1 - squirm, 1, () -> inBits((q - 0.7f) * 4, (u, v, luck, to) -> {
                    int patch = (u > 0.1f ? 1 : 0) + (v > -0.1f ? 2 : 0);
                    float t = Mth.clamp((q - 0.16f * patch) / 0.4f, 0, 1), out = 1 - overshoot(t);
                    to[0] = (patch % 2 == 0 ? -1 : 1) * (18 + 8 * patch) * out;
                    to[1] = (patch < 2 ? -30 : 16) * out;
                    to[2] = t * 4;
                }, body));
                return;
            }
            // It runs: every column of it at its own pace, the lowest first.
            float q = turn(s, p, 0.75f);
            inBits(1 - q * 4, (u, v, luck, to) -> {
                float own = 0.5f + 0.5f * Mth.sin(u * 7 + s.index() * 2), t = Math.max(0, q - 0.18f * own - 0.12f * (1 - v));
                to[0] = Mth.sin(q * 14 + v * 3) * 1.5f * (1 - q) * Math.min(1, q * 6);
                to[1] = 62 * t * t * (0.6f + own);
                to[2] = 1 - Math.max(0, t - 0.35f) * 3;
            }, body);
        }

        @Override
        void meter(GuiGraphicsExtractor g, float cx, float cy, float p, boolean in, float frac, Consumer<Float> body) {
            float squirm = 0.5f * (1 - p) * Mth.sin(p * 15);
            if (in) around(g, cx, cy, 0, 0, 1, 1 + squirm * 0.8f, 1, () -> inBits(1, (u, v, luck, to) -> {
                int patch = Mth.floor((u + 1) * 4);
                float t = Mth.clamp((p - 0.07f * Math.floorMod(patch * 5, 8)) / 0.4f, 0, 1);
                to[1] = (patch % 2 == 0 ? -26 : 20) * (1 - overshoot(t));
                to[2] = t * 4;
            }, () -> body.accept(frac)));
            else inBits(1, (u, v, luck, to) -> {
                float own = 0.5f + 0.5f * Mth.sin(u * 31), t = Math.max(0, p - 0.25f * own);
                to[1] = 60 * t * t;
                to[2] = 1 - Math.max(0, t - 0.35f) * 3;
            }, () -> body.accept(frac));
        }
    };

    enum Light {RING, GLOW, GLINT}

    /** The colour of their light. */
    final int accent;
    final String id;

    HudStyle(int accent) {
        this.accent = accent;
        id = name().toLowerCase(java.util.Locale.ROOT);
    }

    /** (Somebody new, with no cubes yet, borrows Yuji's: plain blocks.) */
    static HudStyle of(String character) {
        for (HudStyle s : values()) if (s.id.equals(character)) return s;
        return YUJI;
    }

    /** One move, about the origin: {@code p} from 0 to 1 is how far it has come (or gone). */
    abstract void slot(GuiGraphicsExtractor g, Spot s, float p, boolean in, Runnable body);

    /** What is written on a button ({@code size} across): {@code real}, or, on the way there, anything else. */
    void face(GuiGraphicsExtractor g, Spot s, float p, boolean in, float size, Runnable real, Consumer<String> other) {
        real.run();
    }

    /** How long the entrance takes, in seconds. */
    float entrance() {
        return this == HAKARI ? 1.2f : 0.8f;
    }

    /** Over a whole row of moves. */
    void row(GuiGraphicsExtractor g, Spot s, float p, boolean in) {}

    /** The meter, its middle at cx, cy. */
    abstract void meter(GuiGraphicsExtractor g, float cx, float cy, float p, boolean in, float frac, Consumer<Float> body);

    // ---------------------------------------------------------------- the ways things move

    /** Where in the row it is, 0 to 1. */
    static float share(Spot s) {
        return s.count() < 2 ? 0 : s.index() / (float) (s.count() - 1);
    }

    /** Its own 0 to 1, each a little after the one before, taking {@code length} of the whole. */
    static float turn(Spot s, float p, float length) {
        return Mth.clamp((p - (1 - length) * share(s)) / length, 0, 1);
    }

    static float easeOut(float t) {
        return 1 - (1 - t) * (1 - t) * (1 - t);
    }

    /** Past where it belongs, and back. */
    static float overshoot(float t) {
        float u = t - 1;
        return 1 + 2.4f * u * u * u + 1.4f * u * u;
    }

    static void at(GuiGraphicsExtractor g, float x, float y, float sx, float sy, float alpha, Runnable body) {
        if (alpha <= 0.02f || Math.abs(sx) < 0.01f || Math.abs(sy) < 0.01f) return;
        var pose = g.pose();
        pose.pushMatrix();
        pose.translate(x, y);
        pose.scale(sx, sy);
        Vox.alpha = Math.min(1, alpha);
        body.run();
        Vox.alpha = 1;
        pose.popMatrix();
    }

    static void around(GuiGraphicsExtractor g, float cx, float cy, float x, float y, float sx, float sy, float alpha, Runnable body) {
        at(g, cx + x, cy + y, sx, sy, alpha, () -> {
            g.pose().translate(-cx, -cy);
            body.run();
        });
    }

    static void spin(GuiGraphicsExtractor g, float x, float y, float size, float turn, float alpha, Runnable body) {
        at(g, x, y, size, size, alpha, () -> {
            g.pose().rotate(turn);
            body.run();
        });
    }

    /** All of it in loose blocks, each where {@code where} has it; of the lettering, only {@code letters}. */
    static void inBits(float letters, Vox.Bits where, Runnable body) {
        Vox.bits = where;
        Vox.lettering = letters;
        body.run();
        Vox.bits = null;
        Vox.lettering = 1;
    }

    /** Light, in blocks of it. (Fainter with Reduced Flashes on.) */
    static void spark(GuiGraphicsExtractor g, Light what, float cx, float cy, float w, float h, int color, float alpha) {
        if (w < 0.5f || h < 0.5f) return;
        if (dev.rick.jjk.config.JJKConfig.get().client.reducedFlashes) alpha *= 0.4f;
        alpha = Mth.clamp(alpha, 0, 1);
        int c = Math.round(alpha * 255) << 24 | color & 0xFFFFFF, faint = Math.round(alpha * 90) << 24 | color & 0xFFFFFF;
        switch (what) {
            // Cubes thrown outward, turning.
            case RING -> {
                for (int i = 0; i < 12; i++) {
                    float a = i * Mth.TWO_PI / 12 + 0.2f, far = i % 2 == 0 ? 0.5f : 0.42f;
                    Vox.cube(g, cx + Mth.cos(a) * w * far, cy + Mth.sin(a) * h * far, (i % 3 == 0 ? 4.5f : 3) * (0.5f + 0.5f * alpha), w * 0.05f + i * 0.3f, c);
                }
            }
            case GLOW -> {
                if (w > h * 2 || h > w * 2) {
                    // A beam: a block inside a fainter one.
                    Vox.block(g, cx, cy, w * 0.72f, h * 0.5f, faint);
                    Vox.block(g, cx, cy, w * 0.68f, h * 0.26f, c);
                } else {
                    Vox.cube(g, cx, cy, w * 0.62f, w * 0.03f, faint);
                    Vox.cube(g, cx, cy, w * 0.36f, 0.5f - w * 0.03f, c);
                }
            }
            // Two bars, crossed.
            case GLINT -> {
                Vox.block(g, cx, cy, w * 0.8f, h * 0.07f, c);
                Vox.block(g, cx, cy, w * 0.07f, h * 0.8f, c);
                Vox.block(g, cx, cy, w * 0.2f, h * 0.2f, c);
            }
        }
    }
}
