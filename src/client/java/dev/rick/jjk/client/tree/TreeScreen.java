package dev.rick.jjk.client.tree;

import dev.rick.jjk.client.ClientState;
import dev.rick.jjk.client.hud.CharacterTheme;
import dev.rick.jjk.client.hud.Vox;
import dev.rick.jjk.client.input.InputHandler;
import dev.rick.jjk.core.Names;
import dev.rick.jjk.core.ability.AbilitySlot;
import dev.rick.jjk.core.character.Characters;
import dev.rick.jjk.progression.tree.TreeLearnPayload;
import dev.rick.jjk.progression.tree.TreeNode;
import dev.rick.jjk.progression.tree.TreeNode.Kind;
import dev.rick.jjk.progression.tree.TreeProgress;
import dev.rick.jjk.progression.tree.Trees;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.util.Util;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * A fighter's tree ({@link Trees}), built of the same cubes as their HUD ({@link Vox}), each fighter's in their own. What is learned
 * stands up and is lit, what isn't is sunk in and grey, and cubes run along the way to whatever can be had now. Hold a button down
 * to learn it: cubes fly into it, and it comes up. The tabs (or the arrow keys) turn to the other fighters' trees: to look at, and in Creative to learn on as well.
 */
public class TreeScreen extends Screen {
    /** How long a button has to be held down (ms), and how long it takes to come up. */
    private static final int HOLD = 700, RISE = 700;
    /** What links that are not lit are made of. */
    private static final int DARK = 0x5A5668;

    private final List<Trees.Tree> trees = new ArrayList<>(Trees.all());
    private Trees.Tree tree;
    private final long opened = Util.getMillis();
    private long turned = opened;
    @Nullable private TreeNode over, held, picked;
    private long heldSince;
    private boolean sent;
    /** What was learned when last looked at, and when each that has come since did. */
    private final Set<String> known = new HashSet<>();
    private final Map<String, Long> risen = new HashMap<>();

    public TreeScreen() {
        super(Component.literal("Tree"));
        Trees.Tree own = Trees.of(ClientState.character);
        tree = own != null ? own : trees.getFirst();
        remember();
    }

    /** Turns to another fighter's. */
    public void turn(String kit) {
        Trees.Tree t = Trees.of(kit);
        if (t == null || t == tree) return;
        tree = t;
        turned = Util.getMillis();
        over = held = picked = null;
        remember();
    }

    private void remember() {
        known.clear();
        risen.clear();
        TreeProgress at = progress();
        if (at != null) known.addAll(at.learned());
    }

    private boolean own() {
        return tree.kit().equals(ClientState.character);
    }

    /** How far they have come with this fighter (who they needn't be just now); null if there is nothing kept of that. */
    @Nullable
    private TreeProgress progress() {
        var me = Minecraft.getInstance().player;
        return me == null ? null : Trees.progress(me, tree.kit());
    }

    private boolean has(TreeNode n) {
        if (n.kind() == Kind.UNMADE) return false;
        TreeProgress at = progress();
        // (Somebody they have never been: in Survival that would begin with two moves, in Creative with all of it.)
        return at == null ? own() || creative() || n.kind() == Kind.START : Trees.has(at, n);
    }

    private boolean affordable(TreeNode n) {
        TreeProgress at = progress();
        if (at == null || Trees.has(at, n) || n.kind() == Kind.UNMADE) return false;
        return creative() || own() && Trees.open(tree, at, n) && at.free(tree) >= n.cost();
    }

    /** In Creative all of it is to be had for nothing, in any order. */
    private static boolean creative() {
        var me = Minecraft.getInstance().player;
        return me != null && me.isCreative();
    }

    /** Whether there is the button to begin again. */
    private boolean canStartOver() {
        return creative() && dev.rick.jjk.config.JJKConfig.get().tree.enabled;
    }

    private boolean onStartOver(double mx, double my) {
        return canStartOver() && mx >= width - 70 && mx < width - 8 && my >= 22 && my < 36;
    }

    // ---------------------------------------------------------------- where things are

    /** (A low window does without the line under the insight, and with a flatter box.) */
    private boolean low() {
        return height < 290;
    }

    private int top() {
        return low() ? 32 : 42;
    }

    private int panel() {
        return low() ? 42 : 50;
    }

    /** From the middle of the first row to the middle of the last, at most. */
    private float room() {
        return height - top() - panel() - 5 - 15 - 27;
    }

    private float pitchX() {
        return Mth.clamp((width - 70) / 5.3f, 40, 84);
    }

    private float pitchY() {
        return Mth.clamp(room() / 4f, 20, 48);
    }

    private float left() {
        return width / 2f - pitchX() * 2.6f;
    }

    private float x(TreeNode n) {
        return n.kind() == Kind.AWAKENING ? left() + pitchX() * 5.15f : left() + pitchX() * n.x();
    }

    private float y(TreeNode n) {
        return y(n.y());
    }

    private float y(float row) {
        return top() + 15 + Math.max(0, room() - pitchY() * 4) / 2 + pitchY() * row;
    }

    /** Where a button is on the screen, for the tests. */
    public int @Nullable [] at(String id) {
        TreeNode n = tree.node(id);
        return n == null ? null : new int[] {Math.round(x(n)), Math.round(y(n))};
    }

    private float across(TreeNode n) {
        return n.kind() == Kind.AWAKENING ? 44 : n.kind() == Kind.TWIST ? 16 : 22;
    }

    @Nullable
    private TreeNode pointed(double mx, double my) {
        for (TreeNode n : tree.nodes()) {
            float r = across(n) / 2 + 3;
            if (Math.abs(mx - x(n)) <= r && Math.abs(my - y(n)) <= r) return n;
        }
        return null;
    }

    private float tabWidth() {
        return Math.min(52, (width - 16f) / trees.size());
    }

    private int tab(double mx, double my) {
        if (my < 2 || my > 16) return -1;
        int i = Mth.floor((mx - (width - tabWidth() * trees.size()) / 2) / tabWidth());
        return i >= 0 && i < trees.size() ? i : -1;
    }

    // ---------------------------------------------------------------- drawing

    private static int alpha(float a, int rgb) {
        return Math.round(255 * Mth.clamp(a, 0, 1)) << 24 | rgb & 0xFFFFFF;
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float a) {
        long now = Util.getMillis();
        float time = (now - opened) / 50f;
        int accent = CharacterTheme.of(tree.kit()).accent() & 0xFFFFFF;
        TreeProgress at = progress();
        if (at != null) for (String s : at.learned()) if (known.add(s)) risen.put(s, now);
        over = pointed(mouseX, mouseY);
        if (over != null) picked = over;
        hold(now);

        wall(g, accent, time);
        tabs(g, mouseX, mouseY);
        head(g, at, accent, time);
        for (TreeNode n : tree.nodes()) if (n.kind() != Kind.AWAKENING) for (String s : n.needs()) {
            TreeNode from = tree.node(s);
            if (from != null) way(g, from, n, accent, time);
        }
        rail(g, accent, time);
        for (int i = 0; i < tree.nodes().size(); i++) node(g, tree.nodes().get(i), i, accent, now, time);
        panel(g, at, accent);
        if (canStartOver()) {
            boolean on = onStartOver(mouseX, mouseY);
            Vox.box(g, width - 70, 22, width - 8, 34, 0xFF16141C, 0xFF000000 | Vox.shade(accent, on ? 0.9f : 0.4f));
            Vox.text(g, font, "Start over", width - 39, 25, 0.75f, on ? 0xFFFFFFFF : 0xFFB8B4C0, 0);
        }
        super.extractRenderState(g, mouseX, mouseY, a);
    }

    /** What is behind it all: a dark wall of blocks with the fighter's colour low on it, and loose cubes going up. */
    private void wall(GuiGraphicsExtractor g, int accent, float time) {
        g.fill(0, 0, width, height, 0xD808070C);
        int side = 20;
        for (int i = 0; i * side < width; i++) for (int j = 0; j * side < height; j++) {
            int n = (i * 73856093 ^ j * 19349663) * 1274126177 >>> 13 & 255;
            float low = (float) j * side / height;
            int c = Vox.shade(accent, 0.25f + n / 1020f);
            int al = Math.round(n / 255f * 14 + low * low * 34);
            int x = i * side, y = j * side;
            g.fill(x, y, x + side - 1, y + side - 1, al << 24 | c);
            g.fill(x, y, x + side - 1, y + 1, al / 2 << 24 | 0xFFFFFF);
        }
        for (int i = 0; i < 26; i++) {
            float luck = (i * 0.61803f) % 1, far = 0.4f + (i * 0.377f) % 1 * 0.6f;
            float y = height + 10 - (time * 0.5f * far + luck * 900) % (height + 20);
            float x = (i * 0.7548f % 1) * width + 6 * Mth.sin(time * 0.02f + i);
            Vox.cube(g, x, y, 2 + 5 * far * luck, time * 0.01f * far + luck, alpha(0.28f * far * Mth.clamp(y / height, 0, 1), accent));
        }
    }

    private void tabs(GuiGraphicsExtractor g, int mx, int my) {
        int on = tab(mx, my);
        float w = tabWidth(), x = (width - w * trees.size()) / 2;
        for (int i = 0; i < trees.size(); i++) {
            String kit = trees.get(i).kit();
            int c = CharacterTheme.of(kit).accent() & 0xFFFFFF;
            boolean here = trees.get(i) == tree;
            Vox.box(g, x + i * w + 1, here ? 4 : 2, x + (i + 1) * w - 1, here ? 17 : 15, 0xFF000000 | Vox.shade(c, here ? 0.45f : 0.12f), 0xFF000000 | Vox.shade(c, here ? 1 : on == i ? 0.7f : 0.35f));
            Vox.text(g, font, name(kit), x + (i + 0.5f) * w, here ? 7.5f : 5.5f, 0.75f, here || on == i ? 0xFFFFFFFF : 0xFFA8A4B0, 0);
        }
    }

    private static String name(String kit) {
        var c = Characters.get(kit);
        return c == null ? kit : Names.of(c.displayName());
    }

    /** How much insight there is, as cubes and as a number, and where it comes from. */
    private void head(GuiGraphicsExtractor g, @Nullable TreeProgress at, int accent, float time) {
        float y = top() - (low() ? 11 : 14);
        if (at == null) {
            String s = own() || creative() ? "All of it is yours" : "What " + name(tree.kit()) + " could learn";
            Vox.text(g, font, s, width / 2f, y, 1, 0xFFC8C4D0, 0);
            return;
        }
        String s = at.free(tree) + " insight";
        float w = Vox.width(font, s) + 14, x = width / 2f - w / 2;
        Vox.cube(g, x + 4, y + 3.5f, 8, time * 0.02f, 0xFF000000 | accent);
        Vox.text(g, font, s, x + 14, y, 1, 0xFFFFFFFF, -1);
        if (!low()) Vox.text(g, font, creative() ? "Creative: hold anything down, it is free" : !own() ? "You have to be " + name(tree.kit()) + " to learn here" : "Beat a kind of foe you never have before to get more", width / 2f, y + 11, 0.7f, 0xFF9C98A8, 0);
    }

    /** The way from one button to the next, in cubes: lit once both are learned, and running towards one that can be had. */
    private void way(GuiGraphicsExtractor g, TreeNode from, TreeNode to, int accent, float time) {
        float x0 = x(from), y0 = y(from), x1 = x(to), y1 = y(to);
        float mid = Math.abs(x1 - x0) < 1 ? x0 : x1 > x0 ? x1 - pitchX() / 2 : x1 + pitchX() / 2;
        float[] px = {x0, mid, mid, x1}, py = {y0, y0, y1, y1};
        boolean lit = has(from) && has(to), next = affordable(to);
        float step = 5, done = 0, all = Math.abs(mid - x0) + Math.abs(y1 - y0) + Math.abs(x1 - mid);
        for (int i = 0; i < 3; i++) {
            float len = Math.abs(px[i + 1] - px[i]) + Math.abs(py[i + 1] - py[i]);
            for (float d = 0; d < len; d += step) {
                float k = d / len, run = done + d;
                // (Nothing under the buttons themselves.)
                if (run < across(from) / 2 + 2 || all - run < across(to) / 2 + 2) continue;
                float wave = next ? Math.max(0, 1 - Math.abs((time * 2.2f % (all + 30)) - run) / 14) : 0;
                int c = lit ? accent : wave > 0 ? mix(DARK, accent, wave) : DARK;
                Vox.cube(g, Mth.lerp(k, px[i], px[i + 1]), Mth.lerp(k, py[i], py[i + 1]) - wave * 1.5f, 4.2f + wave, 0, 0xFF000000 | c);
            }
            done += len;
        }
    }

    private static int mix(int a, int b, float k) {
        return Math.round(Mth.lerp(k, a >> 16 & 255, b >> 16 & 255)) << 16 | Math.round(Mth.lerp(k, a >> 8 & 255, b >> 8 & 255)) << 8 | Math.round(Mth.lerp(k, a & 255, b & 255));
    }

    /** What stands before the awakening: a wall of cubes, a third of it lit for each of the moves. */
    private void rail(GuiGraphicsExtractor g, int accent, float time) {
        TreeNode last = null;
        List<TreeNode> moves = new ArrayList<>();
        for (TreeNode n : tree.nodes()) {
            if (n.kind() == Kind.AWAKENING) last = n;
            if (n.kind() == Kind.MOVE) moves.add(n);
        }
        if (last == null) return;
        float x = left() + pitchX() * 4.5f, top = y(0) - 8, high = y(4) + 8 - top;
        int rows = Math.max(9, Math.round(high / 6) / 3 * 3);
        for (int i = 0; i < rows; i++) {
            boolean lit = has(moves.get(i * 3 / rows));
            float glow = lit ? 0.85f + 0.15f * Mth.sin(time * 0.1f - i * 0.5f) : 1;
            float gap = i % (rows / 3) == 0 && i > 0 ? 1 : 0;
            Vox.cube(g, x, top + high * (i + 0.5f) / rows + gap, 5, 0, 0xFF000000 | (lit ? Vox.shade(accent, glow) : DARK));
        }
        boolean all = moves.stream().allMatch(this::has);
        for (float d = x + 6; d < x(last) - 25; d += 5) Vox.cube(g, d, y(last), 4.2f, 0, 0xFF000000 | (all ? accent : DARK));
    }

    private void node(GuiGraphicsExtractor g, TreeNode n, int index, int accent, long now, float time) {
        // They come up one after another as the tree is turned to.
        float in = Mth.clamp((now - turned - index * 28) / 180f, 0, 1);
        if (in <= 0) return;
        boolean has = has(n), can = affordable(n), last = n.kind() == Kind.AWAKENING;
        float cx = x(n), cy = y(n) + (1 - in) * (1 - in) * 14, hold = held == n ? Mth.clamp((now - heldSince) / (float) HOLD, 0, 1) : 0;
        Long since = risen.get(n.id());
        float rise = since == null ? 1 : Mth.clamp((now - since) / (float) RISE, 0, 1);
        if (rise < 1) cy -= 9 * Mth.sin(rise * Mth.PI) * (1 - rise * 0.4f);
        if (held == n) cy += 1;

        String set = tree.kit() + (last ? "_awake" : "");
        Vox.Face face = !has ? Vox.Face.OFF : last || rise < 0.6f ? Vox.Face.HOT : Vox.Face.ON;
        float across = across(n), up;
        if (last) {
            // Twice as big as any other (whole cubes still).
            g.pose().pushMatrix();
            g.pose().translate(cx, cy);
            g.pose().scale(2, 2);
            up = Vox.button(g, set, 'l', face, 0, 0, 0, time) * 2;
            g.pose().popMatrix();
        } else up = Vox.button(g, set, n.kind() == Kind.TWIST ? 's' : 'l', face, index, cx, cy, time);

        // One that can be had is ringed by cubes, going round.
        if (can) for (int i = 0; i < 12; i++) {
            float t = (i / 12f + time * 0.006f) % 1 * 4, r = across / 2 + 3.5f, e = (t % 1 * 2 - 1) * r;
            int s = (int) t;
            Vox.cube(g, cx + (s == 0 ? e : s == 1 ? r : s == 2 ? -e : -r), cy + (s == 0 ? -r : s == 1 ? e : s == 2 ? r : -e), 3, 0, alpha(0.95f, accent));
        }
        // Held down, cubes fly in; learned, they burst out of it.
        if (hold > 0) for (int i = 0; i < 22; i++) {
            float luck = i * 0.61803f % 1, k = (hold * 2.4f + luck) % 1, turn = i * 2.39996f + hold * 2, r = (1 - k) * (30 + 26 * luck);
            Vox.cube(g, cx + Mth.cos(turn) * r, cy + Mth.sin(turn) * r, 2 + 3 * k, k, alpha(Math.min(1, hold * 3) * k, accent));
        }
        if (rise < 1) for (int i = 0; i < 30; i++) {
            float luck = i * 0.61803f % 1, turn = i * 2.39996f, r = across / 2 + (1 - (1 - rise) * (1 - rise)) * (18 + 44 * luck);
            Vox.cube(g, cx + Mth.cos(turn) * r, cy + Mth.sin(turn) * r + 30 * rise * rise, 5 * (1 - rise) + 1, rise * 2 + luck, alpha(1 - rise, i % 3 == 0 ? 0xFFFFFF : accent));
        }

        // On it: its key once it is theirs, and what it costs until then.
        String on = n.kind() == Kind.UNMADE ? "..." : has || n.cost() == 0 ? n.slot() == null ? "+" : InputHandler.keyLabel(n.slot()) : String.valueOf(n.cost());
        int ink = has ? key(tree.kit(), last || face == Vox.Face.HOT) : can ? 0xFFFFFF : 0x85817E;
        float big = last ? 2 : n.kind() == Kind.TWIST ? 1 : Math.min(1.5f, 17f / Math.max(1, Vox.width(font, on)));
        Vox.text(g, font, on, cx, cy - up - 3.5f * big, big, 0xFF000000 | ink, 0);
        if (hold > 0) {
            float w = across + 4;
            g.fill(Math.round(cx - w / 2), Math.round(cy + across / 2 + 3), Math.round(cx + w / 2), Math.round(cy + across / 2 + 6), 0xFF000000);
            g.fill(Math.round(cx - w / 2), Math.round(cy + across / 2 + 3), Math.round(cx - w / 2 + w * hold), Math.round(cy + across / 2 + 6), 0xFF000000 | accent);
        } else {
            String s = Names.of(n.name());
            // (As wide as there is room for to the next one.)
            float room = (last ? 1.1f : 0.94f) * pitchX(), size = Math.min(last ? 0.9f : 0.75f, Math.max(0.5f, room / Vox.width(font, s)));
            Vox.text(g, font, s, cx, cy + across / 2 + 6.5f, size, over == n ? 0xFFFFFFFF : has ? 0xFFE6E2EC : can ? 0xFFD0CCD8 : 0xFF8C8894, 0);
        }
    }

    /** The colour of what is on a lit button: dark on the pale ones. */
    private static int key(String kit, boolean hot) {
        return switch (kit) {
            case "gojo" -> hot ? 0x4A1C94 : 0x1A2C55;
            case "hakari" -> hot ? 0x7A4A00 : 0xA01038;
            default -> 0xFFFFFF;
        };
    }

    private void panel(GuiGraphicsExtractor g, @Nullable TreeProgress at, int accent) {
        float w = Math.min(width - 16, 360), x = (width - w) / 2, y = height - panel() - 5;
        Vox.box(g, x, y, x + w, height - 7, 0xF0100E16, 0xFF000000 | Vox.shade(accent, 0.6f));
        TreeNode n = picked;
        if (n == null) {
            Vox.text(g, font, at == null ? "Point at a move to see what it does" : "Point at a move. Hold it down to learn it", x + w / 2, y + 18, 1, 0xFFB8B4C0, 0);
            return;
        }
        Vox.text(g, font, Names.of(n.name()), x + 8, y + 7, 1.25f, 0xFF000000 | mix(accent, 0xFFFFFF, 0.35f), -1);
        String what = switch (n.kind()) {
            case START -> "From the start";
            case MOVE -> "Move";
            case TWIST -> "Twist";
            case AWAKENING -> "Awakening";
            case UNMADE -> "";
        };
        Vox.text(g, font, what, x + w - 8, y + 8, 0.75f, 0xFF9C98A8, 1);
        int ly = Math.round(y) + 20;
        for (var line : font.split(Component.literal(Names.of(n.text())), Math.round(w) - 16)) {
            g.text(font, line, Math.round(x) + 8, ly, 0xFFDCD8E4, false);
            ly += 10;
            if (ly > height - 22) break;
        }
        String s;
        int c = 0xFF9C98A8;
        if (n.kind() == Kind.UNMADE) s = "";
        else if (has(n)) s = own() || at != null || creative() ? "Yours" : "From the start";
        else if (at == null || !own() && !creative()) s = n.cost() + " insight";
        else if (creative()) {
            s = "Hold to take it: free in Creative";
            c = 0xFF000000 | mix(accent, 0xFFFFFF, 0.3f);
        } else if (!Trees.open(tree, at, n)) {
            List<String> first = new ArrayList<>();
            for (String id : n.needs()) {
                TreeNode b = tree.node(id);
                if (b != null && !has(b)) first.add(Names.of(b.name()));
            }
            s = "First: " + String.join(", ", first);
        } else if (at.free(tree) < n.cost()) s = (n.cost() - at.free(tree)) + " more insight";
        else {
            s = "Hold to learn (" + n.cost() + " insight)";
            c = 0xFF000000 | mix(accent, 0xFFFFFF, 0.3f);
        }
        Vox.text(g, font, s, x + w - 8, height - 18, 0.75f, c, 1);
    }

    // ---------------------------------------------------------------- the hand

    private void hold(long now) {
        if (held == null || sent) return;
        if (over != held || !affordable(held)) held = null;
        else if (now - heldSince >= HOLD) {
            sent = true;
            ClientPlayNetworking.send(new TreeLearnPayload(tree.kit(), held.id()));
            held = null;
        }
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent e, boolean twice) {
        if (e.button() != 0) return super.mouseClicked(e, twice);
        int t = tab(e.x(), e.y());
        if (t >= 0) {
            turn(trees.get(t).kit());
            return true;
        }
        if (onStartOver(e.x(), e.y())) {
            ClientPlayNetworking.send(new TreeLearnPayload(tree.kit(), ""));
            known.clear();
            risen.clear();
            return true;
        }
        TreeNode n = pointed(e.x(), e.y());
        if (n == null) return super.mouseClicked(e, twice);
        picked = n;
        if (affordable(n)) {
            held = n;
            heldSince = Util.getMillis();
            sent = false;
            if (minecraft.player != null) minecraft.player.playSound(SoundEvents.AMETHYST_BLOCK_RESONATE, 0.5f, 0.8f);
        }
        return true;
    }

    @Override
    public boolean mouseReleased(MouseButtonEvent e) {
        held = null;
        return super.mouseReleased(e);
    }

    @Override
    public boolean keyPressed(KeyEvent e) {
        if (InputHandler.treeKey().matches(e)) {
            onClose();
            return true;
        }
        int by = e.key() == com.mojang.blaze3d.platform.InputConstants.KEY_LEFT ? -1 : e.key() == com.mojang.blaze3d.platform.InputConstants.KEY_RIGHT ? 1 : 0;
        if (by != 0) {
            turn(trees.get(Math.floorMod(trees.indexOf(tree) + by, trees.size())).kit());
            return true;
        }
        return super.keyPressed(e);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
