package dev.rick.jjk.client.guide;

import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.blaze3d.platform.cursor.CursorTypes;
import dev.rick.jjk.JJK;
import dev.rick.jjk.config.JJKConfig;
import dev.rick.jjk.core.Names;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.List;

/**
 * The guide book, open: two pages, a tab for every chapter at its edges (the fighters on the left), and leaves that turn. The
 * text is laid out here, so it always fits whatever the player's keys are called. It opens where it was shut.
 */
public class GuideScreen extends Screen {
    private static final Identifier BOOK = JJK.id("textures/gui/guide/book.png");
    private static final int W = 356, H = 224, SPINE = W / 2, TAB = 22;
    /** A page's own room: how wide its text runs, from where, and how far down. */
    private static final int TEXT = 144, TOP = 17, BOTTOM = 197, LEFT = 19, RIGHT = SPINE + 15;
    private static final int LINE = 10;
    private static final int INK = 0xFF2E2620, FAINT = 0xFF85765F, RULE = 0x50806A48;
    private static final float TURN = 260;

    /** What is drawn at a height of a page; and what a click on it does. */
    private interface Draw {
        void at(GuiGraphicsExtractor g, int x, int y, boolean hover);
    }

    private record Piece(int y, int height, Draw draw, String link) {}

    private record Page(Guide.Chapter chapter, List<Piece> pieces) {}

    /** The left page last looked at. */
    private static int last;

    private List<Guide.Chapter> chapters = List.of();
    private final List<Page> pages = new ArrayList<>();
    private int open, from;
    private long turned;
    private float scale = 1, left, top;

    public GuideScreen() {
        super(Component.literal("Sorcerer's Guide"));
    }

    public static void show() {
        net.minecraft.client.Minecraft.getInstance().gui.setScreen(new GuideScreen());
    }

    @Override
    protected void init() {
        chapters = Guide.read();
        pages.clear();
        for (Guide.Chapter c : chapters) {
            // Every chapter begins on a left page.
            if (pages.size() % 2 != 0) pages.add(new Page(pages.getLast().chapter, List.of()));
            lay(c);
        }
        if (pages.size() % 2 != 0) pages.add(new Page(pages.getLast().chapter, List.of()));
        open = from = Mth.clamp(last, 0, Math.max(0, pages.size() - 2)) & ~1;
        turned = 0;
        scale = Math.min(1, Math.min((width - 4f) / (W + 2 * TAB), (height - 4f) / H));
        left = (width - W * scale) / 2;
        top = (height - H * scale) / 2;
    }

    // ---------------------------------------------------------------- laying it out

    private final class Flow {
        final Guide.Chapter chapter;
        List<Piece> on = new ArrayList<>();
        int y = TOP;

        Flow(Guide.Chapter chapter) {
            this.chapter = chapter;
        }

        /** {@code keep}: what has to follow it on the same page (a heading is never the last thing on one). */
        void add(int height, int keep, String link, Draw d) {
            if (y + height + keep > BOTTOM && !on.isEmpty()) next();
            on.add(new Piece(y, height, d, link));
            y += height;
        }

        void gap(int by) {
            if (y > TOP) y += by;
        }

        void next() {
            pages.add(new Page(chapter, on));
            on = new ArrayList<>();
            y = TOP;
        }
    }

    private void lay(Guide.Chapter c) {
        Flow f = new Flow(c);
        int accent = ink(c.color());
        for (int i = 0; i < c.blocks().size(); i++) {
            Guide.Block b = c.blocks().get(i), after = i + 1 < c.blocks().size() ? c.blocks().get(i + 1) : b;
            if (b.has("title")) {
                f.add(20, 0, null, (g, x, y, h) -> {
                    big(g, b.text("title"), x, y, accent, TEXT);
                    g.fill(x, y + 15, x + TEXT, y + 16, 0xFF000000 | accent);
                    g.fill(x, y + 17, x + TEXT / 3, y + 18, RULE);
                });
                f.gap(3);
            } else if (b.has("hero")) hero(f, b, accent);
            else if (b.has("toc")) contents(f, c);
            else if (b.has("h")) {
                f.gap(4);
                // (With the whole of what it is over.)
                f.add(13, after.has("p") && !after.has("move") ? font.split(Guide.text(after.text("p"), accent), TEXT).size() * LINE : 42, null, (g, x, y, h) -> {
                    g.text(font, bold(b.text("h")), x, y, accent, false);
                    int w = font.width(bold(b.text("h"))) + 4;
                    if (w < TEXT) g.fill(x + w, y + 4, x + TEXT, y + 5, RULE);
                });
            } else if (b.has("move")) move(f, b, accent);
            else if (b.has("kv")) known(f, b, accent);
            else if (b.has("step")) {
                var lines = font.split(Guide.text(b.text("p"), accent), TEXT - 16);
                f.gap(2);
                f.add(Math.max(13, lines.size() * LINE), 0, null, (g, x, y, h) -> {
                    g.fill(x, y - 1, x + 11, y + 10, accent);
                    g.text(font, b.text("step"), x + 3, y + 1, 0xFFFFFFFF, false);
                    lines(g, lines, x + 16, y, INK);
                });
                f.gap(2);
            } else if (b.has("list")) for (String s : b.list("list")) {
                var lines = font.split(Guide.text(s, accent), TEXT - 8);
                f.add(lines.size() * LINE, 0, null, (g, x, y, h) -> {
                    g.fill(x + 1, y + 3, x + 4, y + 6, accent);
                    lines(g, lines, x + 8, y, INK);
                });
                f.gap(2);
            }
            else if (b.has("recipe")) recipe(f, b);
            else if (b.has("tip")) {
                var lines = font.split(Guide.text(b.text("tip"), accent), TEXT - 12);
                int tall = lines.size() * LINE + 7;
                f.gap(4);
                f.add(tall, 0, null, (g, x, y, h) -> {
                    g.fill(x, y, x + TEXT, y + tall, accent & 0xFFFFFF | 0x1E000000);
                    g.fill(x, y, x + 2, y + tall, accent);
                    lines(g, lines, x + 7, y + 4, INK);
                });
                f.gap(3);
            } else if (b.has("link")) {
                f.gap(2);
                f.add(11, 0, b.text("link"), (g, x, y, h) -> g.text(font, Component.literal("> " + b.text("p")).withStyle(s -> s.withUnderlined(h)), x, y, accent, false));
            } else if (b.has("p") && !b.text("p").isEmpty()) {
                var lines = font.split(Guide.text(b.text("p"), accent), TEXT);
                f.add(lines.size() * LINE, 0, null, (g, x, y, h) -> lines(g, lines, x, y, INK));
                f.gap(3);
            }
        }
        if (!f.on.isEmpty()) f.next();
    }

    private void hero(Flow f, Guide.Block b, int accent) {
        f.add(46, 0, null, (g, x, y, h) -> {
            g.fill(x - 1, y - 1, x + 43, y + 43, accent);
            g.fillGradient(x, y, x + 42, y + 42, 0xFFF6EFDC, accent);
            g.enableScissor(x, y, x + 42, y + 42);
            portrait(g, b.text("hero"), x - 3, y - 2, 48);
            g.disableScissor();
            String name = b.text("name");
            int cut = name.lastIndexOf(' ');
            big(g, name.substring(0, cut), x + 48, y + 1, accent, TEXT - 48);
            big(g, name.substring(cut + 1), x + 48, y + 15, accent, TEXT - 48);
            g.text(font, Component.literal(Names.of(b.text("sub"))).withStyle(ChatFormatting.ITALIC), x + 48, y + 32, FAINT, false);
        });
        f.gap(2);
    }

    /** A key, what it does, and a line on it. */
    private void move(Flow f, Guide.Block b, int accent) {
        String key = Guide.key(b.text("move"));
        int badge = Math.max(13, font.width(key) + 6);
        var name = font.split(bold(Names.of(b.text("name"))), TEXT - badge - 5);
        var lines = b.text("p").isEmpty() ? List.<FormattedCharSequence>of() : font.split(Guide.text(b.text("p"), accent), TEXT - 6);
        f.add(name.size() * LINE + 3 + lines.size() * LINE, 0, null, (g, x, y, h) -> {
            badge(g, key, x, y, badge);
            lines(g, name, x + badge + 5, y + 1, accent);
            lines(g, lines, x + 6, y + name.size() * LINE + 3, INK);
        });
        f.gap(3);
    }

    private void badge(GuiGraphicsExtractor g, String key, int x, int y, int w) {
        g.fill(x + 1, y - 1, x + w - 1, y + 11, 0xFF231D2E);
        g.fill(x, y, x + w, y + 10, 0xFF231D2E);
        g.fill(x + 1, y, x + w - 1, y + 9, 0xFF453C5C);
        g.text(font, key, x + (w - font.width(key) + 1) / 2, y + 1, 0xFFFFFFFF, false);
    }

    /** Something with its picture: an item, or a face. */
    private void known(Flow f, Guide.Block b, int accent) {
        var lines = font.split(Component.empty().append(Component.literal(b.text("kv") + "  ").withStyle(s -> s.withBold(true).withColor(accent & 0xFFFFFF)))
                .append(Guide.text(b.text("p"), accent)), TEXT - 22);
        int tall = Math.max(18, lines.size() * LINE);
        ItemStack it = b.has("item") ? Guide.item(b.text("item")) : ItemStack.EMPTY;
        f.add(tall, 0, null, (g, x, y, h) -> {
            if (it.isEmpty()) {
                g.fill(x, y, x + 18, y + 18, accent);
                g.fill(x + 1, y + 1, x + 17, y + 17, 0xFFF6EFDC);
                portrait(g, b.text("portrait"), x + 1, y + 1, 16);
            } else g.item(it, x + 1, y);
            lines(g, lines, x + 22, y + Math.max(0, (18 - lines.size() * LINE) / 2) + 1, INK);
        });
        f.gap(2);
    }

    private void recipe(Flow f, Guide.Block b) {
        List<ItemStack> in = b.list("recipe").stream().map(Guide::item).toList();
        ItemStack out = b.has("result") ? Guide.item(b.text("result")) : ItemStack.EMPTY;
        if (b.has("count")) out.setCount(b.is().get("count").getAsInt());
        int n = in.size(), w = n * 20 + (out.isEmpty() ? 0 : 40), at = (TEXT - w) / 2;
        f.gap(1);
        f.add(24, 0, null, (g, x, y, h) -> {
            for (int i = 0; i < n; i++) slot(g, in.get(i), x + at + i * 20, y + 1);
            if (out.isEmpty()) return;
            int ax = x + at + n * 20 + 3, ay = y + 10;
            g.fill(ax, ay - 1, ax + 9, ay + 1, FAINT);
            for (int i = 0; i < 4; i++) g.fill(ax + 8 + i, ay - 4 + i, ax + 9 + i, ay + 4 - i, FAINT);
            slot(g, out, x + at + n * 20 + 20, y + 1);
        });
        f.gap(2);
    }

    private ItemStack pointed = ItemStack.EMPTY;
    private float mx, my;

    private void slot(GuiGraphicsExtractor g, ItemStack s, int x, int y) {
        g.fill(x, y, x + 18, y + 18, 0xFF8F7F63);
        g.fill(x + 1, y + 1, x + 18, y + 18, 0xFFFBF5E6);
        g.fill(x + 1, y + 1, x + 17, y + 17, 0xFFD5C7A8);
        g.item(s, x + 1, y + 1);
        g.itemDecorations(font, s, x + 1, y + 1);
        if (mx >= x && my >= y && mx < x + 18 && my < y + 18) pointed = s;
    }

    private void contents(Flow f, Guide.Chapter here) {
        boolean fighters = false;
        for (int pass = 0; pass < 2; pass++) for (Guide.Chapter c : chapters) {
            if (c == here || c.left() != (pass == 1)) continue;
            if (pass == 1 && !fighters) {
                fighters = true;
                f.next();
                f.add(16, 0, null, (g, x, y, h) -> {
                    g.text(font, bold("The six"), x, y, ink(here.color()), false);
                    g.fill(x, y + 11, x + TEXT, y + 12, RULE);
                });
            }
            int row = pass == 1 ? 26 : 16, size = pass == 1 ? 24 : 16;
            f.add(row, 0, c.id(), (g, x, y, h) -> {
                if (h) g.fill(x - 2, y - 1, x + TEXT + 2, y + row - 1, c.color() & 0xFFFFFF | 0x28000000);
                if (c.left()) {
                    g.fill(x, y, x + size, y + size, ink(c.color()));
                    g.fillGradient(x + 1, y + 1, x + size - 1, y + size - 1, 0xFFF6EFDC, c.color());
                    portrait(g, c.portrait(), x + 4, y + 7, 16);
                } else g.item(Guide.item(c.icon()), x, y);
                g.text(font, c.left() ? bold(c.title()) : Component.literal(c.title()), x + size + 6, y + (size - 8) / 2, ink(c.color()), false);
            });
        }
    }

    // ---------------------------------------------------------------- pieces of drawing

    private static Component bold(String s) {
        return Component.literal(s).withStyle(ChatFormatting.BOLD);
    }

    /** A chapter's colour, dark enough to read on paper. */
    private static int ink(int color) {
        return 0xFF000000 | Math.round((color >> 16 & 255) * 0.72f) << 16 | Math.round((color >> 8 & 255) * 0.72f) << 8 | Math.round((color & 255) * 0.72f);
    }

    private static void portrait(GuiGraphicsExtractor g, String who, int x, int y, int size) {
        g.blit(RenderPipelines.GUI_TEXTURED, JJK.id("textures/gui/guide/" + who + ".png"), x, y, 0, 0, size, size, 16, 16, 16, 16, 0xFFFFFFFF);
    }

    private void lines(GuiGraphicsExtractor g, List<FormattedCharSequence> lines, int x, int y, int color) {
        for (int i = 0; i < lines.size(); i++) g.text(font, lines.get(i), x, y + i * LINE, color, false);
    }

    /** Half as big again, or as big as there is room for. */
    private void big(GuiGraphicsExtractor g, String s, int x, int y, int color, int room) {
        float k = Math.min(1.5f, (float) room / font.width(bold(s)));
        g.pose().pushMatrix();
        g.pose().translate(x, y + (1.5f - k) * 4);
        g.pose().scale(k);
        g.text(font, bold(s), 0, 0, color, false);
        g.pose().popMatrix();
    }

    // ---------------------------------------------------------------- the book

    @Override
    public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float a) {
        super.extractRenderState(g, mouseX, mouseY, a);
        if (pages.isEmpty()) return;
        mx = (mouseX - left) / scale;
        my = (mouseY - top) / scale;
        pointed = ItemStack.EMPTY;
        var pose = g.pose();
        pose.pushMatrix();
        pose.translate(left, top);
        pose.scale(scale);
        Guide.Chapter here = pages.get(open).chapter;
        Guide.Chapter over = null;
        for (Guide.Chapter c : chapters) if (tab(g, c, c == here)) over = c;
        book(g, 0, W);
        float t = turned == 0 ? 1 : Mth.clamp((System.nanoTime() / 1000000L - turned) / TURN, 0, 1);
        if (t >= 1) {
            page(g, open, false);
            page(g, open + 1, false);
        } else {
            // The leaf lifts off one side, and comes down on the other with the next page on its back.
            boolean on = open > from;
            float k = t * t * (3 - 2 * t);
            page(g, on ? from : open, true);
            page(g, on ? open + 1 : from + 1, true);
            boolean front = k < 0.5f;
            float wide = Math.abs(1 - 2 * k);
            boolean right = on == front;
            int shown = on ? front ? from + 1 : open : front ? from : open + 1;
            pose.pushMatrix();
            pose.translate(SPINE, 0);
            pose.scale(Math.max(0.02f, wide), 1);
            pose.translate(-SPINE, 0);
            book(g, right ? SPINE : 6, right ? W - 6 : SPINE);
            page(g, shown, true);
            int dim = Math.round(70 * (1 - wide)) << 24;
            g.fill(right ? SPINE : 6, 6, right ? W - 6 : SPINE, H - 6, dim);
            pose.popMatrix();
        }
        arrow(g, false);
        arrow(g, true);
        pose.popMatrix();
        if (over != null) g.setTooltipForNextFrame(Component.literal(over.title()), mouseX, mouseY);
        else if (!pointed.isEmpty() && t >= 1) g.setTooltipForNextFrame(font, pointed, mouseX, mouseY);
        if (over != null || t >= 1 && link(mx, my) != null || turn(mx, my) != 0) g.requestCursor(CursorTypes.POINTING_HAND);
    }

    /** The empty book, from one x of it to another. */
    private static void book(GuiGraphicsExtractor g, int x0, int x1) {
        int y0 = x0 == 0 ? 0 : 6;
        g.blit(RenderPipelines.GUI_TEXTURED, BOOK, x0, y0, x0, y0, x1 - x0, H - 2 * y0, 512, 256);
    }

    private void page(GuiGraphicsExtractor g, int i, boolean moving) {
        if (i < 0 || i >= pages.size()) return;
        Page p = pages.get(i);
        boolean right = i % 2 == 1;
        int x = right ? RIGHT : LEFT;
        for (Piece b : p.pieces) b.draw.at(g, x, b.y, !moving && b.link != null && over(b, x));
        String n = String.valueOf(i + 1);
        g.text(font, n, x + (TEXT - font.width(n)) / 2, H - 21, FAINT, false);
    }

    private boolean over(Piece b, int x) {
        return mx >= x - 2 && mx < x + TEXT + 2 && my >= b.y - 1 && my < b.y + b.height - 1;
    }

    private int tabY(Guide.Chapter c) {
        int n = 0, i = 0;
        for (Guide.Chapter o : chapters) {
            if (o.left() != c.left()) continue;
            if (o == c) i = n;
            n++;
        }
        return 12 + i * (c.left() ? 27 : Math.min(25, (H - 24) / n));
    }

    /** Whether it is being pointed at. */
    private boolean tab(GuiGraphicsExtractor g, Guide.Chapter c, boolean here) {
        boolean hover = tabAt(mx, my) == c;
        int y = tabY(c), out = here ? TAB : hover ? TAB - 2 : TAB - 4;
        int x0 = c.left() ? -out : W - 4, x1 = c.left() ? 4 : W + out;
        g.fill(x0, y + 1, x1, y + 20, 0xFF16111E);
        g.fill(x0 + 1, y, x1 - 1, y + 21, 0xFF16111E);
        g.fill(x0 + 1, y + 1, x1 - 1, y + 20, here ? c.color() : ink(c.color()));
        g.fill(x0 + 1, y + 1, x1 - 1, y + 2, 0x40FFFFFF);
        int x = c.left() ? x0 + 2 : x1 - 18;
        if (c.left()) portrait(g, c.portrait(), x, y + 2, 16);
        else g.item(Guide.item(c.icon()), x, y + 2);
        return hover;
    }

    private Guide.Chapter tabAt(double x, double y) {
        for (Guide.Chapter c : chapters) {
            int at = tabY(c);
            if (y >= at && y < at + 21 && (c.left() ? x >= -TAB && x < 2 : x >= W - 2 && x < W + TAB)) return c;
        }
        return null;
    }

    private boolean can(boolean on) {
        return on ? open + 2 < pages.size() : open > 0;
    }

    private void arrow(GuiGraphicsExtractor g, boolean on) {
        if (!can(on)) return;
        int color = turn(mx, my) == (on ? 1 : -1) ? 0xFFB02832 : FAINT;
        int x = on ? W - 36 : 20, y = H - 21;
        g.fill(x + (on ? 0 : 5), y + 3, x + (on ? 10 : 15), y + 5, color);
        for (int i = 0; i < 5; i++) {
            int ax = on ? x + 10 + i : x + 4 - i;
            g.fill(ax, y - 1 + i, ax + 1, y + 9 - i, color);
        }
    }

    /** Which way a click there turns the leaf: 1 on, -1 back, 0 not at all. */
    private int turn(double x, double y) {
        if (y < H - 28 || y > H - 5) return 0;
        return x > W - 48 && x < W - 6 && can(true) ? 1 : x > 6 && x < 48 && can(false) ? -1 : 0;
    }

    private String link(double x, double y) {
        for (int i = open; i <= open + 1 && i < pages.size(); i++) for (Piece b : pages.get(i).pieces) if (b.link != null && over(b, i % 2 == 1 ? RIGHT : LEFT)) return b.link;
        return null;
    }

    // ---------------------------------------------------------------- turning it

    private void to(int page) {
        page = Mth.clamp(page, 0, pages.size() - 2) & ~1;
        if (page == open) return;
        from = open;
        open = last = page;
        turned = JJKConfig.get().client.reducedCameraMotion ? 0 : System.nanoTime() / 1000000L;
        minecraft.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.BOOK_PAGE_TURN, 1f));
    }

    /** To the first page of a chapter. */
    public void chapter(String id) {
        for (int i = 0; i < pages.size(); i++) if (pages.get(i).chapter.id().equals(id)) {
            to(i);
            return;
        }
    }

    public int pages() {
        return pages.size();
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        mx = (float) ((event.x() - left) / scale);
        my = (float) ((event.y() - top) / scale);
        Guide.Chapter c = tabAt(mx, my);
        String link = c != null ? c.id() : link(mx, my);
        if (link != null) chapter(link);
        else if (turn(mx, my) != 0) to(open + 2 * turn(mx, my));
        else return super.mouseClicked(event, doubleClick);
        return true;
    }

    @Override
    public boolean mouseScrolled(double x, double y, double dx, double dy) {
        if (dy == 0) return false;
        to(open + (dy < 0 ? 2 : -2));
        return true;
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        switch (event.key()) {
            case InputConstants.KEY_RIGHT, InputConstants.KEY_PAGEDOWN -> to(open + 2);
            case InputConstants.KEY_LEFT, InputConstants.KEY_PAGEUP -> to(open - 2);
            case InputConstants.KEY_HOME -> to(0);
            default -> {
                if (!minecraft.options.keyInventory.matches(event)) return super.keyPressed(event);
                onClose();
            }
        }
        return true;
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
