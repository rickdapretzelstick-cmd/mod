package dev.rick.jjk.client.hud;

import dev.rick.jjk.JJK;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FontDescription;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;

/** The brush the HUD is painted with: buttons, strokes, shapes and lettering (textures from tools/gen_ink_ui.py). */
public final class Ink {
    /** The palette, without alpha: ink, paper and the red of a seal. */
    public static final int BLACK = 0x0C0B0E, PAPER = 0xF1EAD9, RED = 0xCB261C;
    private static final FontDescription FONT = new FontDescription.Resource(JJK.id("ink"));
    private static final Identifier BAR = tex("bar"), FILL = tex("fill"), LINE = tex("line"), PLATE = tex("plate"), RIM = tex("rim"), GLOW = tex("glow");

    /** How much of everything painted is there, 0 to 1 (the HUD coming and going, {@link HudShow}). */
    static float alpha = 1;

    private Ink() {}

    static int faded(int color) {
        return alpha >= 1 ? color : Math.round((color >>> 24) * Mth.clamp(alpha, 0, 1)) << 24 | color & 0xFFFFFF;
    }

    private static Identifier tex(String name) {
        return JJK.id("textures/gui/ink/" + name + ".png");
    }

    /** A texture of tw by th, the first {@code part} of its width, drawn w by h at any fraction of a pixel. */
    private static void draw(GuiGraphicsExtractor g, Identifier id, float x, float y, float w, float h, int tw, int th, float part, int color) {
        color = faded(color);
        int cut = Math.round(tw * part);
        if (cut <= 0 || color >>> 24 == 0) return;
        var pose = g.pose();
        pose.pushMatrix();
        pose.translate(x, y);
        pose.scale(w / tw, h / th);
        g.blit(RenderPipelines.GUI_TEXTURED, id, 0, 0, 0, 0, cut, th, cut, th, tw, th, color);
        pose.popMatrix();
    }

    /** A button's ink. */
    public static void plate(GuiGraphicsExtractor g, float cx, float cy, float size, int color) {
        draw(g, PLATE, cx - size / 2, cy - size / 2, size, size, 96, 96, 1, color);
    }

    /** A button's ink, turned a little by {@code which} so that a row of them isn't all the one blot. */
    public static void dab(GuiGraphicsExtractor g, int which, float cx, float cy, float size, int color) {
        var pose = g.pose();
        pose.pushMatrix();
        pose.translate(cx, cy);
        pose.rotate(which * 2.4f);
        plate(g, 0, 0, size, color);
        pose.popMatrix();
    }

    /** The circle round a button. */
    public static void rim(GuiGraphicsExtractor g, float cx, float cy, float w, float h, int color) {
        draw(g, RIM, cx - w / 2, cy - h / 2, w, h, 96, 96, 1, color);
    }

    /** Soft light; pulled out long and thin, a streak. */
    public static void glow(GuiGraphicsExtractor g, float cx, float cy, float w, float h, int color) {
        draw(g, GLOW, cx - w / 2, cy - h / 2, w, h, 64, 64, 1, color);
    }

    /** A stroke across, corner to corner, about the origin. */
    public static void strike(GuiGraphicsExtractor g, float length, int color) {
        var pose = g.pose();
        pose.pushMatrix();
        pose.rotate((float) Math.toRadians(-45));
        draw(g, LINE, -length / 2, -1.5f, length, 3, 128, 12, 1, color);
        pose.popMatrix();
    }

    /** A bar: a black stroke, painted over in {@code color} as far as {@code frac}. */
    public static void bar(GuiGraphicsExtractor g, float x, float y, float w, float h, float frac, int color) {
        bar(g, x, y, w, h, frac, color, BLACK);
    }

    /** The same, on ink of another colour. */
    public static void bar(GuiGraphicsExtractor g, float x, float y, float w, float h, float frac, int color, int ink) {
        draw(g, BAR, x, y, w, h, 552, 28, 1, 0xEB000000 | ink);
        draw(g, FILL, x, y, w, h, 552, 28, Mth.clamp(frac, 0, 1), color);
    }

    private static Component styled(String text) {
        return Component.literal(text).withStyle(s -> s.withFont(FONT));
    }

    public static float width(Font font, String text) {
        return font.width(styled(text));
    }

    /** Lettering; {@code align} -1 starts at x, 0 is centred on it, 1 ends there. */
    public static void text(GuiGraphicsExtractor g, Font font, String text, float x, float y, float scale, int color, int align) {
        color = faded(color);
        if (color >>> 24 < 8) return;
        Component c = styled(text);
        var pose = g.pose();
        pose.pushMatrix();
        pose.translate(x - font.width(c) * scale * (align + 1) / 2f, y);
        pose.scale(scale, scale);
        g.text(font, c, 0, 0, color, true);
        pose.popMatrix();
    }
}
