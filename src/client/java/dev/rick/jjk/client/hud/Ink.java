package dev.rick.jjk.client.hud;

import dev.rick.jjk.JJK;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FontDescription;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;

/** The brush the HUD is painted with: dabs, strokes, shapes and lettering (textures from tools/gen_ink_ui.py). */
public final class Ink {
    /** The palette, without alpha: ink, paper and the red of a seal. */
    public static final int BLACK = 0x0C0B0E, PAPER = 0xF1EAD9, RED = 0xCB261C;
    private static final FontDescription FONT = new FontDescription.Resource(JJK.id("ink"));
    private static final Identifier BAR = tex("bar"), FILL = tex("fill"), LINE = tex("line");
    private static final Identifier[] DABS = {tex("dab_0"), tex("dab_1"), tex("dab_2"), tex("dab_3"), tex("dab_4"), tex("dab_5")};

    private Ink() {}

    private static Identifier tex(String name) {
        return JJK.id("textures/gui/ink/" + name + ".png");
    }

    /** A texture of tw by th, the first {@code part} of its width, drawn w by h at any fraction of a pixel. */
    private static void draw(GuiGraphicsExtractor g, Identifier id, float x, float y, float w, float h, int tw, int th, float part, int color) {
        int cut = Math.round(tw * part);
        if (cut <= 0 || color >>> 24 == 0) return;
        var pose = g.pose();
        pose.pushMatrix();
        pose.translate(x, y);
        pose.scale(w / tw, h / th);
        g.blit(RenderPipelines.GUI_TEXTURED, id, 0, 0, 0, 0, cut, th, cut, th, tw, th, color);
        pose.popMatrix();
    }

    public static void dab(GuiGraphicsExtractor g, int which, float cx, float cy, float size, int color) {
        draw(g, DABS[Math.floorMod(which, DABS.length)], cx - size / 2, cy - size / 2, size, size, 72, 72, 1, color);
    }

    private static final java.util.Map<String, Identifier> MARKS = new java.util.HashMap<>();

    /** A move's symbol by its ability id, or a button's plain shape (skill_1 to skill_5, ultimate). */
    public static void mark(GuiGraphicsExtractor g, String name, float cx, float cy, float size, int color) {
        draw(g, MARKS.computeIfAbsent(name, n -> JJK.id("textures/gui/mark/" + n + ".png")), cx - size / 2, cy - size / 2, size, size, 48, 48, 1, color);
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
        draw(g, BAR, x, y, w, h, 552, 28, 1, 0xEB000000 | BLACK);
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
        Component c = styled(text);
        var pose = g.pose();
        pose.pushMatrix();
        pose.translate(x - font.width(c) * scale * (align + 1) / 2f, y);
        pose.scale(scale, scale);
        g.text(font, c, 0, 0, color, true);
        pose.popMatrix();
    }
}
