package dev.rick.jjk.client.hud;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.rick.jjk.JJK;
import dev.rick.jjk.client.ClientState;
import net.fabricmc.fabric.api.resource.v1.ResourceLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.resources.ResourceManagerReloadListener;
import net.minecraft.util.Mth;
import org.jetbrains.annotations.Nullable;

import java.io.Reader;
import java.util.HashMap;
import java.util.Map;

/**
 * What the HUD is built with: every fighter's own cubes (buttons, meter, bars), loose cubes, and lettering with the depth of a
 * block. The cubes are baked, lit, by {@code tools/gen_voxel_ui.py}, once for each GUI scale, and drawn one picture each at whole
 * screen pixels, so they cost next to nothing and no cube is ever a blurred or a lopsided one.
 */
public final class Vox {
    /** The palette, without alpha: near-black, the white of lettering, and a warning's red. */
    public static final int BLACK = 0x0E0D12, PAPER = 0xF4F1EA, RED = 0xE02A30;
    /** The scales there are sheets for: 1 to this. */
    private static final int SHEETS = 5;
    private static final Identifier CUBE = JJK.id("textures/gui/voxel/cube.png");

    /** One picture on a sheet, in its own pixels. {@code up}: how far up a button's face is; from, to, step: a bar's cubes. */
    private record Pic(int x, int y, int w, int h, int up, int from, int to, int step) {}

    private record Sheet(Identifier texture, int w, int h, Map<String, Pic> at) {}

    @Nullable
    private static Map<String, Sheet> sheets;
    /** How much of everything drawn is there, 0 to 1 (the HUD coming and going, {@link HudShow}). */
    static float alpha = 1;

    /** Where each bit of a picture is just now, while it is in bits (the HUD coming and going). */
    interface Bits {
        /**
         * @param u    where the bit belongs, from -1 (left) to 1, and {@code v} from -1 (top) to 1
         * @param luck its own number from 0 to 1, always the same
         * @param to   to be filled in: how far off it is, x and y, and how much of it is there
         */
        void at(float u, float v, float luck, float[] to);
    }

    /** While set, pictures are drawn as so many loose blocks (see {@link HudStyle}); lettering only as much as {@link #lettering}. */
    @Nullable
    static Bits bits;
    static float lettering = 1;
    private static final float[] TO = new float[3];

    private Vox() {}

    public static void init() {
        ResourceLoader.get(PackType.CLIENT_RESOURCES).registerReloadListener(JJK.id("voxel_ui"), (ResourceManagerReloadListener) m -> sheets = null);
    }

    // ---------------------------------------------------------------- the sheets

    private static Map<String, Sheet> sheets() {
        if (sheets != null) return sheets;
        Map<String, Sheet> all = new HashMap<>();
        try (Reader in = Minecraft.getInstance().getResourceManager().openAsReader(JJK.id("voxel_ui.json"))) {
            for (var set : JsonParser.parseReader(in).getAsJsonObject().getAsJsonObject("sets").entrySet()) {
                for (var scale : set.getValue().getAsJsonObject().entrySet()) {
                    JsonObject o = scale.getValue().getAsJsonObject();
                    Map<String, Pic> at = new HashMap<>();
                    for (var e : o.getAsJsonObject("at").entrySet()) {
                        JsonObject p = e.getValue().getAsJsonObject();
                        at.put(e.getKey(), new Pic(num(p, "x"), num(p, "y"), num(p, "w"), num(p, "h"), num(p, "up"), num(p, "from"), num(p, "to"), num(p, "step")));
                    }
                    String name = set.getKey() + "_" + scale.getKey();
                    all.put(name, new Sheet(JJK.id("textures/gui/voxel/" + name + ".png"), num(o, "w"), num(o, "h"), at));
                }
            }
        } catch (java.io.IOException | RuntimeException e) {
            JJK.LOGGER.error("The HUD's cubes could not be read", e);
        }
        return sheets = all;
    }

    private static int num(JsonObject o, String key) {
        return o.has(key) ? o.get(key).getAsInt() : 0;
    }

    private static int guiScale() {
        return Math.max(1, Minecraft.getInstance().getWindow().getGuiScale());
    }

    /** The sheet that suits this GUI scale: its own, or the one that fits into it a whole number of times. */
    private static int sheetScale(int gui) {
        if (gui <= SHEETS) return gui;
        for (int s = SHEETS; s > 1; s--) if (gui % s == 0) return s;
        return SHEETS;
    }

    @Nullable
    private static Sheet sheet(String set) {
        return sheets().get(set + "_" + sheetScale(guiScale()));
    }

    /** Whose cubes: the fighter's own, and another set of them once awakened (Miwa: bound by her vow), or Rika's. */
    public static String set() {
        // (While her moves are on his keys, it is Rika's.)
        if (ClientState.character.equals("yuta") && YutaHud.rikaMode) return "rika";
        boolean awake = ClientState.awakened();
        var me = Minecraft.getInstance().player;
        if (!awake && me != null && ClientState.character.equals("miwa"))
            awake = dev.rick.jjk.core.combat.Combat.has(me, dev.rick.jjk.core.combat.CombatStatus.ABSOLUTE_BATTO);
        return HudStyle.of(ClientState.character).id + (awake ? "_awake" : "");
    }

    /** The same for a screen: stone for somebody who is no fighter. */
    public static String dress() {
        return ClientState.hasCharacter() ? set() : "plain";
    }

    static int faded(int color) {
        return alpha >= 1 ? color : Math.round((color >>> 24) * Mth.clamp(alpha, 0, 1)) << 24 | color & 0xFFFFFF;
    }

    // ---------------------------------------------------------------- pictures

    /** To the nearest whole screen pixel, as long as nothing is turned or stretched. */
    private static void moveTo(GuiGraphicsExtractor g, float x, float y) {
        var pose = g.pose();
        if (pose.m00() == 1 && pose.m11() == 1 && pose.m01() == 0) {
            float s = guiScale();
            x = Math.round((pose.m20() + x) * s) / s - pose.m20();
            y = Math.round((pose.m21() + y) * s) / s - pose.m21();
        }
        pose.translate(x, y);
    }

    /** A picture with its middle at cx, cy; only its columns from {@code x0} to {@code x1}. */
    private static void draw(GuiGraphicsExtractor g, Sheet s, Pic p, float cx, float cy, int x0, int x1, int color) {
        color = faded(color);
        x0 = Math.max(0, x0);
        x1 = Math.min(p.w, x1);
        if (x1 <= x0 || color >>> 24 == 0) return;
        float one = 1f / sheetScale(guiScale());
        var pose = g.pose();
        pose.pushMatrix();
        moveTo(g, cx - p.w * one / 2, cy - p.h * one / 2);
        pose.scale(one, one);
        if (bits == null) g.blit(RenderPipelines.GUI_TEXTURED, s.texture, x0, 0, p.x + x0, p.y, x1 - x0, p.h, s.w, s.h, color);
        else {
            // (Six GUI pixels a block: three cubes of most fighters', two of Yuji's.)
            int side = Math.round(6 / one);
            for (int bx = x0 / side * side; bx < x1; bx += side) for (int by = 0; by < p.h; by += side) {
                int n = (bx / side * 73856093 ^ by / side * 19349663) * 1274126177;
                TO[0] = TO[1] = 0;
                TO[2] = 1;
                bits.at((bx + side / 2f) / p.w * 2 - 1, (by + side / 2f) / p.h * 2 - 1, (n >>> 12 & 1023) / 1023f, TO);
                int c = Math.round((color >>> 24) * Mth.clamp(TO[2], 0, 1)) << 24 | color & 0xFFFFFF;
                int a = Math.max(x0, bx), w = Math.min(x1, bx + side) - a;
                if (c >>> 24 < 4 || w <= 0) continue;
                g.blit(RenderPipelines.GUI_TEXTURED, s.texture, a + Math.round(TO[0] / one), by + Math.round(TO[1] / one), p.x + a, p.y + by, w, Math.min(side, p.h - by), s.w, s.h, c);
            }
        }
        pose.popMatrix();
    }

    /** What a button looks like: ready, gone out (sunk in and grey), or lit right up. */
    public enum Face {ON, OFF, HOT}

    /**
     * A button about cx, cy. {@code size} 's', 'm' or 'l' (16, 18 or 22 across); {@code which}: its place in the row, as no two of
     * some fighters' are alike. Returns how far above cy the middle of its face is.
     */
    public static float button(GuiGraphicsExtractor g, String set, char size, Face face, int which, float cx, float cy, float time) {
        Sheet s = sheet(set);
        if (s == null) return 0;
        String name = size + "_" + face.name().toLowerCase(java.util.Locale.ROOT) + "_";
        Pic p = s.at.get(name + which % 3);
        if (p == null) p = s.at.get(name + 0);
        if (p != null) draw(g, s, p, cx, cy, 0, p.w, -1);
        else {
            // Loose pieces, drifting: they never quite touch.
            for (int i = 0; ; i++) {
                p = s.at.get(name + "0." + i);
                if (p == null) break;
                float out = face == Face.OFF || i == 0 ? 0 : 0.5f + 0.5f * Mth.sin(time * 0.09f + which * 1.3f + i * 0.8f);
                float bob = face == Face.OFF ? 0 : 0.5f * Mth.sin(time * 0.07f + which * 0.9f);
                draw(g, s, p, cx + (i == 0 ? 0 : i % 2 == 0 ? out : -out), cy + bob + (i == 0 ? 0 : i > 2 ? out : -out), 0, p.w, -1);
            }
            p = s.at.get(name + "0.0");
        }
        return p == null ? 0 : p.up / (float) sheetScale(guiScale());
    }

    /** The colour of the key on a button (no alpha): dark on the pale ones, white on the rest. */
    static int keyColor(String set, Face face) {
        return switch (set) {
            case "gojo" -> face == Face.HOT ? 0x4A1C94 : 0x1A2C55;
            case "gojo_awake" -> face == Face.HOT ? 0x4A1C94 : 0x0C4A86;
            case "hakari" -> 0xA01038;
            case "hakari_awake" -> face == Face.HOT ? 0x7A4A00 : 0x0B6A3A;
            case "miwa_awake" -> face == Face.HOT ? 0xFFFFFF : 0x1C2A55;
            case "yuji_awake" -> face == Face.HOT ? 0xFFFFFF : 0xFF6A62;
            default -> 0xFFFFFF;
        };
    }

    /** Struck out, corner to corner, in cubes. */
    static void strike(GuiGraphicsExtractor g, float cx, float cy, float across, int color) {
        int n = Math.max(3, Math.round(across / 2));
        for (int i = 0; i < n; i++) {
            float at = (i - (n - 1) / 2f) * 2;
            block(g, cx + at, cy - at + 1, 2, 2, 0xFF000000 | shade(color, 0.4f));
            block(g, cx + at, cy - at, 2, 2, color);
        }
    }

    /** What joins two buttons, if anything does. */
    public static void link(GuiGraphicsExtractor g, String set, float cx, float cy) {
        Sheet s = sheet(set);
        Pic p = s == null ? null : s.at.get("link");
        if (p != null) draw(g, s, p, cx, cy, 0, p.w, -1);
    }

    /** A long meter ("meter", or the Jackpot's "timer"), full as far as {@code frac}; {@code over}: a colour laid over the full part, or 0. */
    public static void meter(GuiGraphicsExtractor g, String set, String what, float cx, float cy, float frac, int over, float time) {
        Sheet s = sheet(set);
        Pic empty = s == null ? null : s.at.get(what + "_empty"), full = s == null ? null : s.at.get(what + "_full"), white = s == null ? null : s.at.get(what + "_white");
        if (empty == null || full == null || white == null) return;
        draw(g, s, empty, cx, cy, 0, empty.w, -1);
        frac = Mth.clamp(frac, 0, 1);
        // Cube by cube, the next one coming up as it fills.
        float cubes = (full.to - full.from) / (float) full.step * frac;
        int whole = (int) cubes, end = frac >= 1 ? full.w : full.from + whole * full.step;
        if (frac > 0) draw(g, s, full, cx, cy, full.from, end, -1);
        if (frac < 1) draw(g, s, full, cx, cy, end, end + full.step, Math.round(255 * (cubes - whole)) << 24 | 0xFFFFFF);
        if (over != 0) draw(g, s, white, cx, cy, full.from, Math.min(end, full.to), over);
        if (frac >= 1) {
            // Full: a light runs along it.
            int wide = full.step * 6, at = full.from + Math.round((time * 0.035f % 1.6f) * (full.to - full.from));
            for (int i = 0; i < 3; i++) draw(g, s, white, cx, cy, Math.max(full.from, at - wide + i * wide / 3), Math.min(full.to, at + wide - i * wide / 3), 0x38FFFFFF);
        }
    }

    public static void bar(GuiGraphicsExtractor g, float x, float y, float w, float h, float frac, int color) {
        bar(g, set(), x, y, w, h, frac, color);
    }

    /** A small bar in the fighter's own make, its middle level with the middle of the box it is given; {@code color}: its light. */
    public static void bar(GuiGraphicsExtractor g, String set, float x, float y, float w, float h, float frac, int color) {
        Sheet s = sheet(set);
        Pic empty = s == null ? null : s.at.get("bar_empty"), full = s == null ? null : s.at.get("bar_white");
        if (empty == null || full == null) return;
        int one = sheetScale(guiScale()), pad = empty.from, wide = Math.min(Math.round(w * one / empty.step) * empty.step, empty.to - empty.from);
        float cx = x + empty.w / 2f / one - pad / (float) one, cy = y + h / 2, skip = (empty.to - empty.from - wide) / (float) one;
        // Its left part, and the last few cubes of the right.
        int cut = pad + wide - 2 * empty.step;
        draw(g, s, empty, cx, cy, 0, cut, -1);
        draw(g, s, empty, cx - skip, cy, empty.to - 2 * empty.step, empty.w, -1);
        float cubes = wide / (float) empty.step * Mth.clamp(frac, 0, 1);
        int whole = (int) cubes, end = pad + whole * empty.step;
        if (frac > 0) draw(g, s, full, cx, cy, pad, end, color);
        if (whole * empty.step < wide) draw(g, s, full, cx, cy, end, end + empty.step, Math.round((color >>> 24) * (cubes - whole)) << 24 | color & 0xFFFFFF);
    }

    // ---------------------------------------------------------------- frames

    /** A picture's part from u, v, w by h GUI pixels, to x, y (all in GUI pixels; {@code pad} is where its model begins). */
    private static void part(GuiGraphicsExtractor g, Sheet s, Pic p, float x, float y, int u, int v, int w, int h) {
        if (w <= 0 || h <= 0) return;
        int one = sheetScale(guiScale());
        var pose = g.pose();
        pose.pushMatrix();
        moveTo(g, x, y);
        pose.scale(1f / one, 1f / one);
        g.blit(RenderPipelines.GUI_TEXTURED, s.texture, 0, 0, p.x + u * one, p.y + v * one, w * one, h * one, s.w, s.h, faded(-1));
        pose.popMatrix();
    }

    /** How far round a model its picture goes (PAD in the script), and how often a frame's pattern comes round. */
    private static final int PAD = 5, TURN = 24;

    /** A frame in a fighter's own make round a dark floor, at least 48 each way. */
    public static void panel(GuiGraphicsExtractor g, String set, int x, int y, int w, int h) {
        Sheet s = sheet(set);
        Pic p = s == null ? null : s.at.get("panel");
        if (p == null) return;
        // (Corners, and between them as much of the pattern as there is room for. The far corners go over the last of it.)
        int far = PAD + 2 * TURN;
        for (int py = TURN; py < h - TURN; py += TURN) {
            int ph = Math.min(TURN, h - TURN - py);
            for (int px = TURN; px < w - TURN; px += TURN) part(g, s, p, x + px, y + py, PAD + TURN, PAD + TURN, Math.min(TURN, w - TURN - px), ph);
            part(g, s, p, x - PAD, y + py, 0, PAD + TURN, PAD + TURN, ph);
            part(g, s, p, x + w - TURN, y + py, far, PAD + TURN, TURN + PAD, ph);
        }
        for (int px = TURN; px < w - TURN; px += TURN) {
            int pw = Math.min(TURN, w - TURN - px);
            part(g, s, p, x + px, y - PAD, PAD + TURN, 0, pw, PAD + TURN);
            part(g, s, p, x + px, y + h - TURN, PAD + TURN, far, pw, TURN + PAD);
        }
        part(g, s, p, x - PAD, y - PAD, 0, 0, PAD + TURN, PAD + TURN);
        part(g, s, p, x + w - TURN, y - PAD, far, 0, TURN + PAD, PAD + TURN);
        part(g, s, p, x - PAD, y + h - TURN, 0, far, PAD + TURN, TURN + PAD);
        part(g, s, p, x + w - TURN, y + h - TURN, far, far, TURN + PAD, TURN + PAD);
    }

    /** A slab to press, 20 high: gone out, there, or under the pointer. */
    public static void slab(GuiGraphicsExtractor g, String set, Face face, int x, int y, int w) {
        Sheet s = sheet(set);
        Pic p = s == null ? null : s.at.get("slab_" + face.name().toLowerCase(java.util.Locale.ROOT));
        if (p == null) return;
        int high = 20 + 2 * PAD;
        for (int px = TURN; px < w - TURN; px += TURN) part(g, s, p, x + px, y - PAD, PAD + TURN, 0, Math.min(TURN, w - TURN - px), high);
        part(g, s, p, x - PAD, y - PAD, 0, 0, PAD + TURN, high);
        part(g, s, p, x + w - TURN, y - PAD, PAD + 2 * TURN, 0, TURN + PAD, high);
    }

    /** A fighter's portrait in cubes, 32 across (or 64, {@code big}). */
    public static void face(GuiGraphicsExtractor g, String set, boolean big, float cx, float cy, int color) {
        Sheet s = sheet(set);
        Pic p = s == null ? null : s.at.get(big ? "face_2" : "face_1");
        if (p != null) draw(g, s, p, cx, cy, 0, p.w, color);
    }

    // ---------------------------------------------------------------- loose cubes

    /** One cube, {@code size} across, turned by {@code turn} (a quarter is 1). */
    public static void cube(GuiGraphicsExtractor g, float cx, float cy, float size, float turn, int color) {
        color = faded(color);
        if (size < 0.4f || color >>> 24 < 4) return;
        int frame = Math.floorMod(Math.round(turn * 6), 6);
        var pose = g.pose();
        pose.pushMatrix();
        pose.translate(cx, cy);
        pose.scale(size / 24f, size / 24f);
        g.blit(RenderPipelines.GUI_TEXTURED, CUBE, -16, -16, frame * 32, 0, 32, 32, 192, 32, color);
        pose.popMatrix();
    }

    /** One block of a wall, 12 across with its near side under it, its corner at x, y; {@code which}: one of three. */
    public static void brick(GuiGraphicsExtractor g, int which, float x, float y, int rgb) {
        Sheet s = sheet("plain");
        Pic p = s == null ? null : s.at.get("brick_" + which);
        if (p != null) draw(g, s, p, x + 6, y + 6, 0, p.w, 0xFF000000 | rgb);
    }

    /** One of the set pieces that stand in a domain's band: its middle at cx, its foot (or, {@code hangs}, its top) at y. */
    public static void prop(GuiGraphicsExtractor g, String name, float cx, float y, boolean hangs, int rgb) {
        Sheet s = sheet("props");
        Pic p = s == null ? null : s.at.get(name);
        if (p == null) return;
        float half = p.h / 2f / sheetScale(guiScale()) - PAD;
        draw(g, s, p, cx, hangs ? y + half : y - half, 0, p.w, 0xFF000000 | rgb);
    }

    /** A flat block of light. */
    static void block(GuiGraphicsExtractor g, float cx, float cy, float w, float h, int color) {
        color = faded(color);
        if (w < 0.3f || h < 0.3f || color >>> 24 < 4) return;
        var pose = g.pose();
        pose.pushMatrix();
        pose.translate(cx - w / 2, cy - h / 2);
        pose.scale(w / 16f, h / 16f);
        g.fill(0, 0, 16, 16, color);
        pose.popMatrix();
    }

    /** A box of blocks with an edge: lit from above, its near side showing under it. What panels and small frames are made of. */
    public static void box(GuiGraphicsExtractor g, float x0, float y0, float x1, float y1, int face, int edge) {
        face = faded(face);
        edge = faded(edge);
        int a = edge & 0xFF000000;
        int ix0 = Math.round(x0), iy0 = Math.round(y0), ix1 = Math.round(x1), iy1 = Math.round(y1);
        g.fill(ix0 + 1, iy1 + 2, ix1 + 2, iy1 + 3, (a >>> 1 & 0xFF000000));
        g.fill(ix0, iy1, ix1, iy1 + 2, a | shade(edge, 0.5f));
        g.fill(ix0, iy0, ix1, iy1, edge);
        g.fill(ix0, iy0, ix1, iy0 + 1, a | shade(edge, 1.35f));
        g.fill(ix0 + 2, iy0 + 2, ix1 - 2, iy1 - 2, face);
        g.fill(ix0 + 2, iy0 + 2, ix1 - 2, iy0 + 3, (face & 0xFF000000) | shade(face, 0.6f));
        g.fill(ix0 + 2, iy0 + 3, ix0 + 3, iy1 - 2, (face & 0xFF000000) | shade(face, 0.75f));
    }

    /** A colour, darker or lighter (no alpha). */
    public static int shade(int color, float by) {
        int r = Math.min(255, Math.round((color >> 16 & 255) * by)), gr = Math.min(255, Math.round((color >> 8 & 255) * by)), b = Math.min(255, Math.round((color & 255) * by));
        return r << 16 | gr << 8 | b;
    }

    // ---------------------------------------------------------------- lettering

    /** The size lettering really gets: every dot of it a whole number of screen pixels, and never less than asked by much. */
    public static float fit(float scale) {
        int s = guiScale();
        return Math.max(1, Mth.ceil(scale * s - 0.25f)) / (float) s;
    }

    public static float width(Font font, String text) {
        return font.width(text);
    }

    /** Lettering cut out of blocks; {@code align} -1 starts at x, 0 is centred on it, 1 ends there. */
    public static void text(GuiGraphicsExtractor g, Font font, String text, float x, float y, float scale, int color, int align) {
        color = faded(color);
        if (bits != null) color = Math.round((color >>> 24) * Mth.clamp(lettering, 0, 1)) << 24 | color & 0xFFFFFF;
        if (color >>> 24 < 8) return;
        float size = fit(scale), deep = Math.max(1, Math.round(size * guiScale() * 0.6f)) / size / guiScale();
        int a = color & 0xFF000000;
        boolean dark = (color >> 16 & 255) * 3 + (color >> 8 & 255) * 6 + (color & 255) < 1000;
        var pose = g.pose();
        pose.pushMatrix();
        moveTo(g, x - (font.width(text) - 1) * size * (align + 1) / 2f, y + (scale - size) * 3.5f);
        pose.scale(size, size);
        if (dark) {
            // Dark on something light: pressed into it.
            layer(g, font, text, 0, deep, (a >>> 1 & 0x7F000000) | 0xFFFFFF);
        } else {
            layer(g, font, text, deep, deep * 2, (a >>> 1 & 0x7F000000) | 0x050308);
            layer(g, font, text, 0, deep * 2, a | shade(color, 0.16f));
            layer(g, font, text, 0, deep, a | shade(color, 0.42f));
        }
        layer(g, font, text, 0, 0, color);
        pose.popMatrix();
    }

    private static void layer(GuiGraphicsExtractor g, Font font, String text, float dx, float dy, int color) {
        g.pose().pushMatrix();
        g.pose().translate(dx, dy);
        g.text(font, text, 0, 0, color, false);
        g.pose().popMatrix();
    }
}
