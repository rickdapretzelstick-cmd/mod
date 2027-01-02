package dev.rick.jjk.client.cinematic;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.util.Mth;

/** Somebody's name across the lower half of the picture, a letter at a time, with a line under it that says what it is. */
public final class TitleCard {
    private TitleCard() {}

    /** The black above and below; {@code k}: how far in. */
    public static void bars(GuiGraphicsExtractor g, float k) {
        int w = g.guiWidth(), h = g.guiHeight(), bar = Math.round(h * 0.11f * Mth.clamp(k, 0, 1));
        if (bar <= 0) return;
        g.fill(0, 0, w, bar, 0xFF000000);
        g.fill(0, h - bar, w, h, 0xFF000000);
    }

    /** {@code t}: how long it has been up, of {@code lasts} (ticks). */
    public static void draw(GuiGraphicsExtractor g, String name, String says, int color, float t, float lasts) {
        if (t < 0 || t > lasts) return;
        Font font = Minecraft.getInstance().font;
        int w = g.guiWidth(), h = g.guiHeight();
        float out = Mth.clamp((lasts - t) / 9, 0, 1), scale = Math.min(h * 0.17f / 9, w * 0.8f / (name.length() * 10f)), step = 9.5f * scale, x = w / 2f - step * (name.length() - 1) / 2, y = h * 0.60f;
        for (int i = 0; i < name.length(); i++) {
            // (Each comes down on its place, large, and is there.)
            float k = Mth.clamp((t - i * 1.1f) / 3.5f, 0, 1), s = scale * (1 + 0.9f * (1 - k) * (1 - k));
            CinematicPanels.labelCentered(g, font, name.substring(i, i + 1), x + step * i, y - 4.5f * (s - scale), s, 0xFFFFFF, k * out);
        }
        float u = Mth.clamp((t - 9) / 9, 0, 1), small = Math.max(1, scale * 0.34f), ty = y + 10.5f * scale;
        u = 1 - (1 - u) * (1 - u);
        int half = Math.round(w * 0.27f * u), ly = Math.round(ty - 1.5f * small), thick = Math.max(1, Math.round(small * 0.7f));
        g.fill(w / 2 - half - 1, ly - 1, w / 2 + half + 1, ly + thick + 1, CinematicPanels.withAlpha(0, out * u));
        g.fill(w / 2 - half, ly, w / 2 + half, ly + thick, CinematicPanels.withAlpha(color, out * u));
        CinematicPanels.labelCentered(g, font, says, w / 2f, ty + 2.5f * small, small, color, Mth.clamp((t - 13) / 7, 0, 1) * out);
    }
}
