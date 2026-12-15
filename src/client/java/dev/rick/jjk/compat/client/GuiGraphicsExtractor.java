package dev.rick.jjk.compat.client;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.FormattedCharSequence;
import org.joml.Matrix3x2f;
import org.joml.Matrix4f;
import org.joml.Vector2f;
import org.joml.Vector3f;

/** 1.21.6+'s GUI drawing API (2D pose, ARGB text that fades to nothing) over 1.20.1's GuiGraphics. */
public final class GuiGraphicsExtractor {
    private final GuiGraphics g;
    private final Pose pose;

    public GuiGraphicsExtractor(GuiGraphics g) {
        this.g = g;
        this.pose = new Pose(g.pose());
    }

    public GuiGraphics vanilla() {
        return g;
    }

    public Pose pose() {
        return pose;
    }

    public int guiWidth() {
        return g.guiWidth();
    }

    public int guiHeight() {
        return g.guiHeight();
    }

    public void fill(int x0, int y0, int x1, int y1, int argb) {
        g.fill(x0, y0, x1, y1, argb);
    }

    public void fillGradient(int x0, int y0, int x1, int y1, int top, int bottom) {
        g.fillGradient(x0, y0, x1, y1, top, bottom);
    }

    public void enableScissor(int x0, int y0, int x1, int y1) {
        g.enableScissor(x0, y0, x1, y1);
    }

    public void disableScissor() {
        g.disableScissor();
    }

    /** 1.20.1 draws text with (almost) no alpha as opaque; here it is invisible, as in 1.21.6+. */
    private static boolean invisible(int argb) {
        return (argb >>> 24) < 4;
    }

    public void text(Font font, String s, int x, int y, int argb, boolean shadow) {
        if (!invisible(argb)) g.drawString(font, s, x, y, argb, shadow);
    }

    public void text(Font font, Component s, int x, int y, int argb, boolean shadow) {
        if (!invisible(argb)) g.drawString(font, s, x, y, argb, shadow);
    }

    public void text(Font font, FormattedCharSequence s, int x, int y, int argb, boolean shadow) {
        if (!invisible(argb)) g.drawString(font, s, x, y, argb, shadow);
    }

    public void text(Font font, String s, int x, int y, int argb) {
        text(font, s, x, y, argb, true);
    }

    public void text(Font font, Component s, int x, int y, int argb) {
        text(font, s, x, y, argb, true);
    }

    public void centeredText(Font font, String s, int x, int y, int argb) {
        if (!invisible(argb)) g.drawCenteredString(font, s, x, y, argb);
    }

    public void centeredText(Font font, Component s, int x, int y, int argb) {
        if (!invisible(argb)) g.drawCenteredString(font, s, x, y, argb);
    }

    public void centeredText(Font font, FormattedCharSequence s, int x, int y, int argb) {
        if (!invisible(argb)) g.drawCenteredString(font, s, x, y, argb);
    }

    public void blit(RenderPipelines.Pipeline p, ResourceLocation tex, int x, int y, float u, float v, int w, int h, int texW, int texH) {
        blit(p, tex, x, y, u, v, w, h, w, h, texW, texH, 0xFFFFFFFF);
    }

    public void blit(RenderPipelines.Pipeline p, ResourceLocation tex, int x, int y, float u, float v, int w, int h, int texW, int texH, int argb) {
        blit(p, tex, x, y, u, v, w, h, w, h, texW, texH, argb);
    }

    public void blit(RenderPipelines.Pipeline p, ResourceLocation tex, int x, int y, float u, float v, int w, int h, int regionW, int regionH, int texW, int texH) {
        blit(p, tex, x, y, u, v, w, h, regionW, regionH, texW, texH, 0xFFFFFFFF);
    }

    public void blit(RenderPipelines.Pipeline p, ResourceLocation tex, int x, int y, float u, float v, int w, int h, int regionW, int regionH, int texW, int texH, int argb) {
        RenderSystem.enableBlend();
        RenderSystem.setShaderColor((argb >> 16 & 255) / 255f, (argb >> 8 & 255) / 255f, (argb & 255) / 255f, (argb >>> 24) / 255f);
        g.blit(tex, x, y, w, h, u, v, regionW, regionH, texW, texH);
        RenderSystem.setShaderColor(1f, 1f, 1f, 1f);
    }

    /** 1.21.6+'s Matrix3x2fStack-style GUI pose over 1.20.1's PoseStack. */
    public static final class Pose {
        private final PoseStack ps;

        Pose(PoseStack ps) {
            this.ps = ps;
        }

        public PoseStack vanilla() {
            return ps;
        }

        public Pose pushMatrix() {
            ps.pushPose();
            return this;
        }

        public Pose popMatrix() {
            ps.popPose();
            return this;
        }

        public Pose translate(float x, float y) {
            ps.translate(x, y, 0);
            return this;
        }

        public Pose scale(float x, float y) {
            ps.scale(x, y, 1);
            return this;
        }

        public Pose scale(float s) {
            return scale(s, s);
        }

        /** Radians, about the screen's z (clockwise on screen for positive, as Matrix3x2f.rotate). */
        public Pose rotate(float radians) {
            ps.mulPose(Axis.ZP.rotation(radians));
            return this;
        }

        public Pose mul(Matrix3x2f m) {
            ps.last().pose().mul(new Matrix4f(m.m00(), m.m01(), 0, 0, m.m10(), m.m11(), 0, 0, 0, 0, 1, 0, m.m20(), m.m21(), 0, 1));
            return this;
        }

        public Vector2f getTranslation(Vector2f out) {
            Vector3f t = ps.last().pose().getTranslation(new Vector3f());
            return out.set(t.x, t.y);
        }
    }
}
