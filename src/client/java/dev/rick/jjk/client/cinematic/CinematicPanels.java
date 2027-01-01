package dev.rick.jjk.client.cinematic;

import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import org.joml.Matrix3x2fStack;

/**
 * What the cut-ins of domain cinematics are made with besides their walls of blocks ({@link VoxelBands}): how they slant, the
 * sorcerer's close-up, and heavy outlined lettering.
 */
public final class CinematicPanels {
    /** Slope of every band edge (screen y per x): edges rise to the right. */
    public static final float SLOPE = -0.07f;

    private CinematicPanels() {}

    /** One band: its straight top and bottom at the screen's horizontal centre (the edges slope through these). */
    public record Band(float top, float bottom) {
        public float topAt(float x, int w) {
            return top + SLOPE * (x - w / 2f);
        }

        public float bottomAt(float x, int w) {
            return bottom + SLOPE * (x - w / 2f);
        }
    }

    public static int withAlpha(int c, float a) {
        return (c & 0xFFFFFF) | (Math.round(Mth.clamp(a, 0, 1) * 255) << 24);
    }

    /** A sorcerer's face and shoulders filling the box, looking straight out. */
    public static void closeUp(GuiGraphicsExtractor g, int entityId, int x0, int y0, int x1, int y1) {
        Minecraft mc = Minecraft.getInstance();
        Entity e = mc.level == null ? null : mc.level.getEntity(entityId);
        if (!(e instanceof LivingEntity le) || y1 - y0 < 8) return;
        int h = y1 - y0;
        float bbh = le.getBbHeight();
        // Head (a quarter of a humanoid) at ~60% of the band; its centre a little above the band's middle.
        int size = Math.round(h * 0.56f / (bbh * 0.28f));
        float headCenter = y0 + h * 0.52f;
        float centerY = headCenter + bbh * size * 0.5f - bbh * size * 0.13f;
        float cx = (x0 + x1) / 2f;
        g.enableScissor(x0, y0, x1, y1);
        Portraits.model(g, le, x0, y0, x1, Math.round(2 * centerY - y0), size, cx, headCenter);
        g.disableScissor();
    }

    /** From the waist up, so that the hands are seen, making {@code sign}. */
    public static void sign(GuiGraphicsExtractor g, int entityId, int x0, int y0, int x1, int y1, dev.rick.jjk.client.anim.PoseFrame pose, dev.rick.jjk.client.render.SignHands.Sign sign) {
        Minecraft mc = Minecraft.getInstance();
        Entity e = mc.level == null ? null : mc.level.getEntity(entityId);
        if (!(e instanceof LivingEntity le) || y1 - y0 < 8) return;
        int h = y1 - y0;
        float bbh = le.getBbHeight();
        int size = Math.round(h * 0.47f / (bbh * 0.28f));
        float headCenter = y0 + h * 0.34f, centerY = headCenter + bbh * size * 0.37f, cx = (x0 + x1) / 2f;
        g.enableScissor(x0, y0, x1, y1);
        Portraits.model(g, le, x0, y0, x1, Math.round(2 * centerY - y0), size, cx, headCenter, pose, sign);
        g.disableScissor();
    }

    /** {@link #label} centred on x. */
    public static void labelCentered(GuiGraphicsExtractor g, Font font, String text, float x, float y, float scale, int color, float alpha) {
        int tw = font.width(Component.literal(text).withStyle(ChatFormatting.BOLD));
        label(g, font, text, x - tw * scale / 2f, y, scale, color, alpha, false);
    }

    /** Heavy white lettering with a thick black outline. */
    public static void label(GuiGraphicsExtractor g, Font font, String text, float x, float y, float scale, int color, float alpha, boolean alignRight) {
        if (alpha <= 0.02f) return;
        Component c = Component.literal(text).withStyle(ChatFormatting.BOLD);
        int tw = font.width(c);
        int a = Math.round(Mth.clamp(alpha, 0, 1) * 255) << 24;
        Matrix3x2fStack pose = g.pose();
        pose.pushMatrix();
        pose.translate(x, y);
        pose.scale(scale);
        int ox = alignRight ? -tw : 0;
        for (int dx = -1; dx <= 1; dx++) {
            for (int dy = -1; dy <= 1; dy++) {
                if (dx != 0 || dy != 0) g.text(font, c, ox + dx, dy, a, false);
            }
        }
        g.text(font, c, ox, 0, (color & 0xFFFFFF) | a, false);
        pose.popMatrix();
    }

    /** The Jujutsu Shenanigans cut-in is steeper than the house style. */
    public static final float HELIX_SLOPE = -0.11f;

    /** Where a helix band edge (at height {@code y} in the middle of the screen) is at column {@code x}. */
    public static float helixEdge(float y, float x, int w) {
        return y + HELIX_SLOPE * (x - w / 2f);
    }

    public static int mix(int a, int b, float t) {
        int ar = a >> 16 & 255, ag = a >> 8 & 255, ab = a & 255;
        int br = b >> 16 & 255, bg = b >> 8 & 255, bb = b & 255;
        return 0xFF000000 | Math.round(ar + (br - ar) * t) << 16 | Math.round(ag + (bg - ag) * t) << 8 | Math.round(ab + (bb - ab) * t);
    }
}
