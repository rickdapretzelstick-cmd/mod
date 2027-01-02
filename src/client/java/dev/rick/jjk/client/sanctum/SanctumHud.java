package dev.rick.jjk.client.sanctum;

import dev.rick.jjk.client.cinematic.CinematicPanels;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;

import java.util.Locale;

/** Over a sanctum's scene: the bars, the black, the place's name and what they say; then whatever the scene adds of its own. */
public final class SanctumHud {
    private SanctumHud() {}

    static float window(float t, float from, float to, float in, float out) {
        return Mth.clamp(Math.min((t - from) / in, (to - t) / out), 0, 1);
    }

    static int tint(float a, int rgb) {
        return Math.round(Mth.clamp(a, 0, 1) * 255) << 24 | rgb;
    }

    public static void render(GuiGraphicsExtractor g, float partial) {
        Scene scene = SanctumClient.scene();
        if (scene == null) return;
        var sanctum = SanctumClient.stage().sanctum();
        float t = SanctumClient.t(partial);
        Font font = Minecraft.getInstance().font;
        int w = g.guiWidth(), h = g.guiHeight(), bar = Math.round(h * 0.1f), end = sanctum.length;
        float black = Math.max(scene.black(t), Math.max(1 - t / 14, (t - end + 8) / 8));
        g.fill(0, 0, w, h, tint(black, 0));
        scene.hud(g, font, t, w, h);
        g.fill(0, 0, w, bar, 0xFF000000);
        g.fill(0, h - bar, w, h, 0xFF000000);
        CinematicPanels.labelCentered(g, font, sanctum.title.toUpperCase(Locale.ROOT), w / 2f, h * 0.76f, 1.4f, 0xFFF4E6C0, window(t, 12, 62, 10, 12));
        for (Scene.Line l : scene.lines()) line(g, font, l, t, w, h - bar - 18);
        g.text(font, "Esc", w - 8 - font.width("Esc"), h - bar + (bar - 8) / 2, tint(0.45f * window(t, 20, end, 20, 20) + 0.02f, 0xFFFFFF));
    }

    /** Written out as it is said, from where the whole of it will begin. */
    static void line(GuiGraphicsExtractor g, Font font, Scene.Line l, float t, int w, int y) {
        float x = w / 2f - font.width(Component.literal(l.text()).withStyle(ChatFormatting.BOLD)) / 2f;
        CinematicPanels.label(g, font, l.text().substring(0, l.said(t)), x, y, 1f, l.color(), window(t, l.from(), l.to(), 1, 5), false);
    }
}
