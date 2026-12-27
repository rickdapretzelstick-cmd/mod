package dev.rick.jjk.client.firstdeath;

import dev.rick.jjk.client.cinematic.CinematicPanels;
import dev.rick.jjk.client.fx.ClientFx;
import dev.rick.jjk.firstdeath.Staging;
import dev.rick.jjk.firstdeath.Thought;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.util.Mth;
import org.jetbrains.annotations.Nullable;

/**
 * What is written over a first death, for the one having it: six thoughts hanging in the space around the blow (looked at,
 * not scrolled through), the reels Hakari bets on, the dark Miwa cuts in, and the blink on the way back into one's own eyes.
 */
public final class FirstDeathHud {
    /** Where each thought hangs, degrees right and down from the blow. */
    private static final float[][] AT = {{-23, -13}, {23, -13}, {27, 1}, {-27, 1}, {-23, 15}, {23, 15}};
    private static final float SEE = 11;
    private static final float[] LIT = new float[6];
    /** Carrying only one, it hangs alone, over the blow. */
    private static final float[] ALONE = {0, -13};
    private static int looking = -1, heard;
    private static long beat;

    private FirstDeathHud() {}

    static void reset() {
        java.util.Arrays.fill(LIT, 0);
        looking = -1;
        beat = 0;
    }

    /** The thought being looked at, or null. */
    @Nullable
    static Thought looking() {
        return looking < 0 ? null : Thought.at(looking);
    }

    private static float[] at(FirstDeathClient.View v, int i) {
        return Integer.bitCount(v.p.open()) == 1 ? ALONE : AT[i];
    }

    static void tick(Minecraft mc, FirstDeathClient.View v) {
        boolean one = Integer.bitCount(v.p.open()) == 1;
        float t = v.t(0);
        long now = mc.level.getGameTime();
        // The heart: slower the longer it goes on.
        if (now >= beat && t > 12) {
            ClientFx.sound("miwa_abs_pulse", mc.player.position(), 0.55f, 0.55f);
            beat = now + 26 + Math.min(16, (int) (t / 20));
        }
        int was = looking;
        looking = -1;
        float best = SEE;
        if (t > 26) for (int i = 0; i < 6; i++) {
            if ((v.p.taken() & 1 << i) != 0 || (v.p.open() & 1 << i) == 0) continue;
            if (one) {
                looking = i;
                break;
            }
            float dx = Mth.wrapDegrees(mc.player.getYRot() - v.yaw - at(v, i)[0]), dy = mc.player.getXRot() - v.pitch - at(v, i)[1];
            float d = Mth.sqrt(dx * dx + dy * dy * 1.6f);
            if (d < best) {
                best = d;
                looking = i;
            }
        }
        for (int i = 0; i < 6; i++) LIT[i] = Mth.clamp(LIT[i] + (i == looking ? 0.25f : -0.18f), 0, 1);
        if (looking >= 0 && looking != was) {
            whisper(mc, Thought.at(looking));
            heard = 0;
        }
        // Looked at, a thought is said: in the voice of whoever would think it.
        if (looking >= 0) {
            String line = Thought.at(looking).line;
            dev.rick.jjk.client.sanctum.Voices.say(mc.level, Thought.at(looking), null, line, 0, 46, heard, ++heard);
        }
    }

    /** A breath of whoever it is. */
    private static void whisper(Minecraft mc, Thought t) {
        String s = switch (t) {
            case GOJO -> "infinity_hold";
            case YUJI -> "swing_heavy";
            case HAKARI -> "gamble_visual";
            case YUTA -> "rika_move";
            case RYU -> "ryu_invited_windup";
            case MIWA -> "miwa_sheath";
        };
        ClientFx.sound(s, mc.player.position().add(mc.player.getLookAngle()), 0.4f, 0.8f);
    }

    public static void render(GuiGraphicsExtractor g, float partial) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null) return;
        FirstDeathClient.View v = FirstDeathClient.own();
        int w = g.guiWidth(), h = g.guiHeight();
        long now = mc.level.getGameTime();
        if (v == null) {
            float k = (now - FirstDeathClient.woke + partial) / 9f;
            if (FirstDeathClient.woke > Long.MIN_VALUE && k >= 0 && k < 1) blink(g, w, h, 1 - k);
            return;
        }
        if (!v.scene()) {
            thoughts(g, mc, v, w, h, v.t(partial), partial);
            return;
        }
        Staging s = v.p.staging();
        float t = v.t(partial), left = v.p.ticks() - t;
        bars(g, w, h, Mth.clamp((t + s.thought().lead) / 6, 0, 1) * Mth.clamp((left - 2) / 8, 0, 1));
        if (s.thought() == Thought.HAKARI && t >= 0) reels(g, mc.font, w, h, t);
        if (s.thought() == Thought.MIWA && t >= 39 && t < 44) line(g, w, h, t);
        for (SceneScript.Said l : SceneScript.lines(s)) {
            if (t < l.from() || t >= l.to()) continue;
            // (Written out as it is said, from where the whole of it will begin.)
            float x = w / 2f - mc.font.width(net.minecraft.network.chat.Component.literal(l.text()).withStyle(net.minecraft.ChatFormatting.BOLD)) / 2f;
            CinematicPanels.label(g, mc.font, l.text().substring(0, dev.rick.jjk.client.sanctum.Voices.said(l.text(), l.from(), l.to(), t)), x, h - Math.round(h * 0.09f) - 18, 1f,
                    0xFF000000 | CinematicPanels.mix(0xFFFFFFFF, 0xFF000000 | s.thought().color, 0.35f), Mth.clamp(Math.min(t - l.from() + 1, (l.to() - t) / 5), 0, 1), false);
        }
        if (left < 6) blink(g, w, h, 1 - Math.max(0, left) / 6);
    }

    private static void bars(GuiGraphicsExtractor g, int w, int h, float k) {
        int b = Math.round(h * 0.09f * k * k * (3 - 2 * k));
        if (b <= 0) return;
        g.fill(0, 0, w, b, 0xFF000000);
        g.fill(0, h - b, w, h, 0xFF000000);
    }

    /** Eyelids, {@code k} of the way down. */
    private static void blink(GuiGraphicsExtractor g, int w, int h, float k) {
        k = Mth.clamp(k, 0, 1);
        int d = Math.round(h * 0.52f * k * k * (3 - 2 * k));
        g.fill(0, 0, w, d, 0xFF000000);
        g.fill(0, h - d, w, h, 0xFF000000);
        g.fill(0, 0, w, h, (int) (k * 150) << 24);
    }

    private static void thoughts(GuiGraphicsExtractor g, Minecraft mc, FirstDeathClient.View v, int w, int h, float t, float partial) {
        float yaw = Mth.rotLerp(partial, mc.player.yRotO, mc.player.getYRot()), pitch = Mth.lerp(partial, mc.player.xRotO, mc.player.getXRot());
        double px = h / 2.0 / Math.tan(Math.toRadians(mc.options.fov().get()) / 2);
        for (int i = 0; i < 6; i++) {
            if ((v.p.open() & 1 << i) == 0) continue;
            Thought th = Thought.at(i);
            float dx = Mth.wrapDegrees(v.yaw + at(v, i)[0] - yaw), dy = v.pitch + at(v, i)[1] - pitch;
            if (Math.abs(dx) > 75 || Math.abs(dy) > 70) continue;
            float in = Mth.clamp((t - 18 - i * 3) / 12f, 0, 1), lit = LIT[i];
            if (in <= 0) continue;
            boolean taken = (v.p.taken() & 1 << i) != 0;
            // They drift, barely, the way things do under water.
            float x = (float) (w / 2.0 + px * Math.tan(Math.toRadians(dx))) + Mth.sin(t * 0.04f + i * 2) * 2;
            float y = (float) (h / 2.0 + px * Math.tan(Math.toRadians(dy))) + Mth.cos(t * 0.05f + i) * 2;
            float dim = looking >= 0 ? 0.32f : 0.62f;
            float a = in * Mth.lerp(lit, taken ? 0.18f : dim, 1f);
            int color = 0xFF000000 | CinematicPanels.mix(0xFFD8DCE4, 0xFF000000 | th.color, lit);
            CinematicPanels.labelCentered(g, mc.font, th.line, x, y, Mth.lerp(lit, 1.25f, 1.8f), color, a);
            if (taken) g.fill((int) x - mc.font.width(th.line) * 5 / 8, (int) y + 5, (int) x + mc.font.width(th.line) * 5 / 8, (int) y + 6, 0x60B0B0B0);
        }
        if (looking >= 0) {
            // The light takes its colour, from the edges.
            int c = Thought.at(looking).color, a = Math.round(70 * LIT[looking]);
            g.fillGradient(0, 0, w, h / 4, a << 24 | c, c);
            g.fillGradient(0, h - h / 4, w, h, c, a << 24 | c);
        }
        if (t > 60 && Integer.bitCount(v.p.open()) > 1) CinematicPanels.labelCentered(g, mc.font, "Look at a thought. Click to answer.", w / 2f, h - 22, 0.8f, 0xFFB8BCC6, 0.55f * Mth.clamp((t - 60) / 20, 0, 1));
        if (v.p.ticks() > 0) {
            float left = Mth.clamp(1 - t / v.p.ticks(), 0, 1);
            int half = Math.round(w * 0.16f * left);
            g.fill(w / 2 - half, h - 34, w / 2 + half, h - 33, left < 0.3f ? 0xFFFF5040 : 0xFFD8DCE4);
        }
    }

    // ---------------------------------------------------------------- Hakari's reels

    private static final int[] STOP = {20, 34, 80};

    private static void reels(GuiGraphicsExtractor g, Font font, int w, int h, float t) {
        if (t < 9 || t > 92) return;
        float in = Mth.clamp((t - 9) / 5, 0, 1), out = Mth.clamp((92 - t) / 5, 0, 1);
        float size = h / 270f * Mth.lerp(Mth.clamp((t - 79) / 3, 0, 1), 1.9f, 1.35f), drop = (1 - in * in * (3 - 2 * in)) * -h * 0.6f;
        // The last one holds the whole screen's breath.
        float close = Mth.clamp((t - 48) / 26, 0, 1);
        int rw = Math.round(38 * size), rh = Math.round(48 * size), gap = Math.round(8 * size);
        // Beside him while they turn (his face is the other half of it); the middle of everything when they land.
        float mid = Mth.lerp(Mth.clamp((t - 78) / 3, 0, 1), SceneCamera.mirrored() ? 0.69f : 0.31f, 0.5f);
        int x0 = Math.round(w * mid) - (rw * 3 + gap * 2) / 2, y0 = Math.round(h * Mth.lerp(Mth.clamp((t - 78) / 3, 0, 1), 0.5f - 0.5f * rh / h, 0.15f) + drop);
        for (int i = 0; i < 3; i++) {
            int x = x0 + i * (rw + gap);
            boolean set = t >= STOP[i];
            float since = t - STOP[i], pop = set ? Math.max(0, 1 - since / 5) : 0;
            float dim = i < 2 && set && t < 80 ? 1 - 0.35f * close : 1;
            int up = Math.round(pop * 5 * size), a = Math.round(255 * in * out * dim);
            g.fill(x - 3 - up, y0 - 3 - up, x + rw + 3 + up, y0 + rh + 3 + up, a << 24 | (set ? 0xF0C040 : 0x7A5A30));
            g.fillGradient(x, y0, x + rw, y0 + rh, a << 24 | 0xFFFFFF, a << 24 | 0xCFC8DC);
            g.enableScissor(x, y0, x + rw, y0 + rh);
            float at = roll(i, t);
            int n = Mth.floor(at);
            float part = at - n;
            for (int k = -1; k <= 1; k++) digit(g, font, 1 + Math.floorMod(n + k, 7), x + rw / 2f, y0 + rh / 2f + (part - k) * rh * -1 * -1, 4.2f * size, a);
            g.disableScissor();
            // The glass: dark at the top and bottom, where the drum turns away.
            g.fillGradient(x, y0, x + rw, y0 + rh / 4, a * 2 / 3 << 24, 0);
            g.fillGradient(x, y0 + rh - rh / 4, x + rw, y0 + rh, 0, a * 2 / 3 << 24);
            if (pop > 0) g.fill(x, y0, x + rw, y0 + rh, Math.round(200 * pop) << 24 | 0xFFF6D0);
        }
        if (t >= 80) {
            float k = t - 80, pop = 4.2f + Math.max(0, 2.5f - k / 2);
            CinematicPanels.labelCentered(g, font, "JACKPOT", w / 2f, h * 0.72f, pop, CinematicPanels.mix(0xFFF0C040, 0xFF4CF0A0, 0.5f + 0.5f * Mth.sin(k)) | 0xFF000000, out);
        }
    }

    /** Which number is in the window (a whole number: dead centre), counting down to the 7 it stops on. */
    private static float roll(int i, float t) {
        float stop = STOP[i], left = stop - t;
        // 6 is the seventh number, "7".
        if (left <= 0) return 6;
        if (i < 2) return 6 - left * 0.85f;
        // The last: fast, slower, a 6 almost past, hanging between the two for longer than anyone can stand, then over.
        if (left > 26) return 6 - 0.52f - (left - 26) * (left - 26) * 0.03f - (left - 26) * 0.02f;
        return 6 - 0.52f + 0.05f * Mth.sin(left * 0.35f) * Math.min(1, left / 8);
    }

    private static void digit(GuiGraphicsExtractor g, Font font, int n, float cx, float cy, float scale, int a) {
        var pose = g.pose();
        pose.pushMatrix();
        pose.translate(cx, cy);
        pose.scale(scale, scale);
        String s = String.valueOf(n);
        g.text(font, s, -font.width(s) / 2, -4, Math.max(8, a) << 24 | (n == 7 ? 0xE0102A : 0x141018), false);
        pose.popMatrix();
    }

    // ---------------------------------------------------------------- Miwa's one line

    private static void line(GuiGraphicsExtractor g, int w, int h, float t) {
        g.fill(0, 0, w, h, 0xFF000000);
        float k = Mth.clamp((t - 39) / 1.4f, 0, 1), thin = 1 - Mth.clamp((t - 41.5f) / 2.5f, 0, 1);
        var pose = g.pose();
        pose.pushMatrix();
        pose.translate(w / 2f, h / 2f);
        pose.rotate(-0.42f);
        int half = Math.round(w * 0.75f);
        g.fill(-half, -1, Math.round(-half + 2 * half * k), Math.max(0, Math.round(2 * thin)), 0xFFFFFFFF);
        pose.popMatrix();
    }
}
