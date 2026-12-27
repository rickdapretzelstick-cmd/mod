package dev.rick.jjk.client.hud;

import dev.rick.jjk.client.hud.HudShow.Spot;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.util.Mth;

import java.util.function.Consumer;

/**
 * A character's colours, and how their HUD comes and goes. The HUD itself is the same for everybody (the same buttons, meter and
 * places); only the colours differ, and the moment it turns up and leaves.
 */
enum HudStyle {
    /** Limitless: everything comes out of one blue point, and is drawn back into it, which goes purple. */
    GOJO(0x0A1226, 0x7FD4FF, 0x6A35E0) {
        @Override
        void slot(GuiGraphicsExtractor g, Spot s, float p, boolean in, Runnable body) {
            float q = turn(s, p, 0.65f), out = in ? 1 - easeOut(q) : q * q * q;
            float dx = (s.middle() - s.cx()) * out, a = out * 2.8f;
            // (Round the point as it nears it: a spiral, flattened to stay on the screen.)
            float x = dx * Mth.cos(a), y = -Math.abs(dx * Mth.sin(a)) * 0.6f - 10 * Mth.sin(out * Mth.PI);
            at(g, x, y, 1 - 0.85f * out, 1 - 0.85f * out, 1 - out * out, body);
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
            float e = in ? easeOut(p) : 1 - p * p * p;
            around(g, cx, cy, 0, 0, e, 1, Math.min(1, e * 2), () -> body.accept(frac));
        }
    },
    /** The house always wins: a slot machine pops up, its reels stop one by one on his moves; they leave as pachinko balls. */
    HAKARI(0x0A1A12, 0x3EE08C, 0x128A50) {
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
            float left = (7 + s.index() * 2) * (1 - overshoot(p / stop(s))), cell = size * 0.62f;
            int half = Math.round(size / 2), window = Math.round(size * 0.4f), first = Mth.floor(left);
            g.enableScissor(-half, -window, half, window);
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
            around(g, cx, cy, 0, in ? 0 : 60 * p * p, 1, 1, in ? Math.min(1, p * 5) : 1 - p, () -> body.accept(in ? up : frac));
        }
    },
    /** Fists: each move is punched on to the screen. And Sukuna's way out: one cut through all of it. */
    YUJI(0x14090B, 0xFF3A44, 0xB5121C) {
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
            float t = Mth.clamp((p - 0.22f - 0.12f * share(s)) / 0.62f, 0, 1), away = t * t;
            half(g, true, 9 * easeOut(t), -5 * easeOut(t) + 8 * away, 1 - away, body);
            half(g, false, -7 * easeOut(t), 26 * away, 1 - away, body);
        }

        @Override
        void row(GuiGraphicsExtractor g, Spot s, float p, boolean in) {
            if (in || p > 0.6f) return;
            float wide = s.right() - s.left() + 50, a = p < 0.16f ? 1 : 1 - (p - 0.16f) / 0.44f, go = easeOut(Math.min(1, p / 0.16f));
            spark(g, Light.GLOW, s.left() - 25 + wide * go / 2, s.cy(), wide * go, 26 * a, accent, a);
            spark(g, Light.GLOW, s.left() - 25 + wide * go / 2, s.cy(), wide * go, 9 * a, 0xFFFFFF, a);
        }

        @Override
        void meter(GuiGraphicsExtractor g, float cx, float cy, float p, boolean in, float frac, Consumer<Float> body) {
            if (in) {
                float q = Mth.clamp((p - 0.35f) / 0.3f, 0, 1), e = q * q * q;
                around(g, cx, cy, 0, 0, 1 + 0.5f * (1 - e), 1 + 3 * (1 - e), e, () -> body.accept(frac));
            } else around(g, cx, cy, 24 * p * p, 10 * p * p, 1, 1 - 0.7f * p, 1 - p, () -> body.accept(frac));
        }
    },
    /** Rika: it all climbs up out of a pool of shadow, as she does, and goes back down into it. */
    YUTA(0x150D1A, 0xF79BFF, 0xA834B4) {
        @Override
        void slot(GuiGraphicsExtractor g, Spot s, float p, boolean in, Runnable body) {
            float q = turn(s, p, 0.6f), up = in ? overshoot(Mth.clamp((q - 0.2f) / 0.8f, 0, 1)) : 1 - q * q * q;
            float pool = Mth.sin(Math.min(1, q) * Mth.PI);
            spark(g, Light.GLOW, 0, 11, 40 * pool, 13 * pool, accent, 0.9f);
            g.pose().pushMatrix();
            g.pose().translate(0, 11);
            g.pose().scale(1, 0.26f);
            Ink.plate(g, 0, 0, 27 * pool, 0xFF000000 | 0x08040A);
            g.pose().popMatrix();
            // (Only what is above the pool is there.)
            g.enableScissor(-30, -40, 30, 12);
            at(g, 0, 27 * (1 - up), 1, 1 + 0.35f * Mth.sin(Mth.clamp(up, 0, 1) * Mth.PI), 1, body);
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
    RYU(0x1A1C22, 0x6FC0FF, 0x1D62B8) {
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
    MIWA(0x0E1630, 0xDCE8FF, 0x3D62B4) {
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
    MAHITO(0x1A2026, 0xA9CBE0, 0x4A7690) {
        @Override
        void slot(GuiGraphicsExtractor g, Spot s, float p, boolean in, Runnable body) {
            if (in) {
                float q = turn(s, p, 0.75f), grown = easeOut(Math.min(1, q * 2)), squirm = 0.65f * (1 - q) * Mth.sin(q * 17 + s.index());
                at(g, 0, 0, grown * (1 + squirm), grown * (1 - squirm), Math.min(1, q * 4), body);
                return;
            }
            float q = turn(s, p, 0.7f), run = q * q;
            at(g, 2.5f * Mth.sin(q * 11 + s.index() * 2) * (1 - q), 24 * run, 1 - 0.72f * run, 1 + 1.7f * run, 1 - run * run, body);
        }

        @Override
        void meter(GuiGraphicsExtractor g, float cx, float cy, float p, boolean in, float frac, Consumer<Float> body) {
            float squirm = 0.5f * (1 - p) * Mth.sin(p * 15);
            if (in) around(g, cx, cy, 0, 0, easeOut(p) * (1 - 0.3f * squirm), 1 + squirm * 1.6f, Math.min(1, p * 4), () -> body.accept(frac));
            else around(g, cx, cy, 0, 16 * p * p, 1 - 0.3f * p, 1 + 1.8f * p * p, 1 - p * p, () -> body.accept(frac));
        }
    };

    enum Light {RING, GLOW, GLINT}

    /** The buttons' ink (dark), their rim and the meter (light), and the ink of an ultimate that can be used. */
    final int ink, accent, hot;
    final String id;

    HudStyle(int ink, int accent, int hot) {
        this.ink = ink;
        this.accent = accent;
        this.hot = hot;
        id = name().toLowerCase(java.util.Locale.ROOT);
    }

    /** (Somebody new, with no colours yet, borrows Yuji's: plain ink and red.) */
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
        Ink.alpha = Math.min(1, alpha);
        body.run();
        Ink.alpha = 1;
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

    /** The upper or lower half of it, moved by itself. */
    static void half(GuiGraphicsExtractor g, boolean upper, float x, float y, float alpha, Runnable body) {
        at(g, x, y, 1, 1, alpha, () -> {
            g.enableScissor(-20, upper ? -20 : 0, 20, upper ? 0 : 20);
            body.run();
            g.disableScissor();
        });
    }

    /** Light. (Fainter with Reduced Flashes on.) */
    static void spark(GuiGraphicsExtractor g, Light what, float cx, float cy, float w, float h, int color, float alpha) {
        if (w < 0.5f || h < 0.5f) return;
        if (dev.rick.jjk.config.JJKConfig.get().client.reducedFlashes) alpha *= 0.4f;
        int c = Math.round(Mth.clamp(alpha, 0, 1) * 255) << 24 | color & 0xFFFFFF;
        switch (what) {
            case RING -> Ink.rim(g, cx, cy, w, h, c);
            case GLOW -> Ink.glow(g, cx, cy, w, h, c);
            // Two streaks, crossed.
            case GLINT -> {
                Ink.glow(g, cx, cy, w, h * 0.14f, c);
                Ink.glow(g, cx, cy, w * 0.14f, h, c);
                Ink.glow(g, cx, cy, w * 0.4f, h * 0.4f, c);
            }
        }
    }
}
