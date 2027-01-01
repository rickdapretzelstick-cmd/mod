package dev.rick.jjk.client.hud;

import dev.rick.jjk.client.ClientState;
import dev.rick.jjk.client.cinematic.CinematicPanels;
import dev.rick.jjk.core.net.GamblePayload;
import dev.rick.jjk.hakari.Gamble;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.util.Mth;

/**
 * The Idle Death Gamble HUD, for everyone in or near the domain (the gambler also sees his odds and bonus):
 * <ul>
 *   <li>A slot machine at the top of the screen: three reels, the visual moves toward the next Riichi, the attempt.</li>
 *   <li>A Riichi is a major event: a slanted cut-in band (the shared cinematic panels) with Hakari and the scenario's
 *   name slams across the screen, the signal colour lights the machine, the first two reels lock on the same number and
 *   the third spins, slows... and stops.</li>
 *   <li>The result: JACKPOT in flashing casino lettering, or a quiet miss.</li>
 * </ul>
 */
public final class GambleHud {
    private static final String[] SIGNAL_NAME = {"GREEN", "RED", "GOLD", "RAINBOW"};
    private static final int[] SIGNAL_COLOR = {0xFF3CE08A, 0xFFFF3040, 0xFFF0C040, 0xFFFF7FC0};

    private GambleHud() {}

    public static void render(GuiGraphicsExtractor g) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null || ClientState.GAMBLES.isEmpty()) return;
        if (dev.rick.jjk.client.clash.ClashClient.playing() || dev.rick.jjk.client.cinematic.DomainCinematic.fullscreen()) return;
        ClientState.Gamble gamble = pick(mc);
        if (gamble == null || gamble.p == null) return;
        GamblePayload p = gamble.p;
        Font font = mc.font;
        int w = g.guiWidth(), h = g.guiHeight();
        float partial = mc.getDeltaTracker().getGameTimeDeltaPartialTick(false);
        long now = mc.level.getGameTime();
        float age = now - gamble.stateStart + partial;
        float time = now + partial;
        boolean mine = p.ownerId() == mc.player.getId();

        if (p.state() == GamblePayload.RIICHI && age < 22) cutIn(g, font, p, w, h, age, time);
        machine(g, font, gamble, p, w, age, time, mine, now, partial);
        result(g, font, p, w, h, age, time);
    }

    /** The gamble that matters to this player: their own, or the domain they are standing in. */
    private static ClientState.Gamble pick(Minecraft mc) {
        ClientState.Gamble own = ClientState.gambleOf(mc.player.getId());
        if (own != null) return own;
        ClientState.Gamble best = null;
        double bd = Double.MAX_VALUE;
        for (ClientState.Gamble gm : ClientState.GAMBLES.values()) {
            ClientState.Domain d = ClientState.DOMAINS.get(gm.p.domainId());
            if (d == null || d.center == null) continue;
            double dist = mc.player.position().distanceTo(d.center);
            if (dist < d.radius + 4 && dist < bd) {
                bd = dist;
                best = gm;
            }
        }
        return best;
    }

    private static void machine(GuiGraphicsExtractor g, Font font, ClientState.Gamble gamble, GamblePayload p, int w, float age, float time,
                                boolean mine, long now, float partial) {
        int pw = 168, ph = 62, x = w / 2 - pw / 2, y = 6;
        boolean riichi = p.state() == GamblePayload.RIICHI;
        int signal = riichi && age >= 16 ? SIGNAL_COLOR[Mth.clamp(p.signal(), 0, 3)] : 0;
        // The cabinet: gold blocks with bulbs in them, lights chasing round it (in the signal's colour in a Riichi).
        Vox.panel(g, "hakari", x, y, pw, ph);
        int light = signal != 0 ? (p.signal() == 3 ? rainbow(time, 0) : pulseTo(signal, 0xFFFFFFFF, time)) : 0xFFFF7FC0;
        int round = 2 * (pw + ph), count = round / 6;
        for (int i = 0; i < count; i++) {
            if (Math.floorMod(i - (int) (time / 2), signal != 0 ? 2 : 4) != 0) continue;
            int at = i * 6 + 3;
            float lx = at < pw ? at : at < pw + ph ? pw - 1 : at < 2 * pw + ph ? 2 * pw + ph - at : 1;
            float ly = at < pw ? 1 : at < pw + ph ? at - pw : at < 2 * pw + ph ? ph - 1 : round - at;
            Vox.block(g, x + lx, y + ly - 2, 2, 2, light);
        }
        Vox.text(g, font, "IDLE DEATH GAMBLE", w / 2f, y + 5, 0.75f, 0xFFFF7FC0, 0);
        // Reels.
        int rw = 34, rh = 30, gap = 8, rx = w / 2 - (rw * 3 + gap * 2) / 2, ry = y + 14;
        boolean jolt = now - gamble.visualTick < 6;
        int[] reels = {p.reel0(), p.reel1(), p.reel2()};
        int reveal = GamblePayload.revealAt(p);
        for (int i = 0; i < 3; i++) {
            int x0 = rx + i * (rw + gap);
            boolean locked = riichi && i < 2 && age >= 8;
            boolean spinning = p.state() == GamblePayload.SPINNING || (riichi && (i == 2 ? age < reveal : age < 8 + i * 4));
            Vox.box(g, x0 - 2, ry - 2, x0 + rw + 2, ry + rh + 1, 0xFFFFFFFF, locked ? 0xFFF0C040 : 0xFF7A5A68);
            // (The reel is round: darker, row by row of blocks, as it turns away at the top and the bottom.)
            for (int row = 0; row < rh / 2; row++) {
                float far = Math.abs(row * 2 + 1 - rh / 2f) / (rh / 2f);
                g.fill(x0, ry + row * 2, x0 + rw, ry + row * 2 + 2, 0xFF000000 | Vox.shade(0xFCF6F0, 1 - 0.5f * far * far * far));
            }
            int digit;
            float scroll = 0;
            if (spinning) {
                // A blur of numbers; the third reel slows down toward the reveal.
                float speed = riichi && i == 2 ? Mth.lerp(Mth.clamp(age / reveal, 0, 1), 2.2f, 0.35f) : 1.6f;
                float t = time * speed + i * 3.3f;
                digit = 1 + Math.floorMod((int) t + reels[i], 7);
                scroll = (t - (int) t) * rh;
            } else {
                digit = reels[i] == 0 ? 7 : reels[i];
            }
            if (jolt && !riichi) scroll += (6 - (now - gamble.visualTick)) * 1.5f;
            g.enableScissor(x0, ry, x0 + rw, ry + rh);
            numeral(g, font, digit, x0 + rw / 2f, ry + rh / 2f - 8 + scroll);
            if (spinning) numeral(g, font, 1 + Math.floorMod(digit, 7), x0 + rw / 2f, ry + rh / 2f - 8 + scroll - rh);
            g.disableScissor();
        }
        // Visual moves toward the Riichi, and the attempt.
        int iy = y + ph - 12;
        StringBuilder pips = new StringBuilder();
        for (int i = 0; i < p.required(); i++) pips.append(i < p.progress() ? '●' : '○');
        String left = riichi ? (p.signal() == 3 ? "PITY JACKPOT" : Gamble.Scenario.values()[Mth.clamp(p.scenario(), 0, Gamble.Scenario.values().length - 1)].stars + " STAR RIICHI") : "VISUAL " + pips;
        Vox.text(g, font, left, x + 6, iy, 0.7f, faded(riichi && age >= 16 ? signal | 0xFF000000 : 0xFFFFFFFF, riichi && age < 16 ? 0 : 1f), -1);
        String right = "ATTEMPT " + Math.max(1, Math.min(p.maxAttempts(), p.attempt() + (p.state() == GamblePayload.SPINNING ? 1 : 0))) + "/" + p.maxAttempts();
        Vox.text(g, font, right, x + pw - 6, iy, 0.7f, faded(0xFFE8D8F0, 1f), 1);
        // The gambler's own odds and any carried bonus, just under the machine.
        if (mine && p.chance() >= 0) {
            String odds = (riichi ? "JACKPOT ODDS " : "EST. ODDS ") + Math.round(p.chance() * 100) + "%";
            if (p.bonus().isEmpty()) Vox.text(g, font, odds, w / 2f, y + ph + 5, 0.75f, faded(0xFFF0C040, 1f), 0);
            else Vox.text(g, font, odds, w / 2f - 4, y + ph + 5, 0.75f, faded(0xFFF0C040, 1f), 1);
            if (!p.bonus().isEmpty()) Vox.text(g, font, p.bonus(), w / 2f + 4, y + ph + 5, 0.75f, faded(0xFF5CFFA8, 1f), -1);
        }
        if (p.state() == GamblePayload.SPINNING && p.progress() >= p.required() - 1 && mine) {
            float a = 0.5f + 0.5f * Mth.sin(time * 0.4f);
            Vox.text(g, font, "ONE MORE VISUAL MOVE FOR RIICHI", w / 2f, y + ph + 16, 0.7f, faded(0xFFFF7FC0, a), 0);
        }
    }

    /** A big red or black number in a reel (7 is always red). */
    private static void numeral(GuiGraphicsExtractor g, Font font, int n, float cx, float cy) {
        Vox.text(g, font, String.valueOf(n), cx, cy, 2.4f, n == 7 ? 0xFFE8142E : 0xFF241A2C, 0);
    }

    /** The Riichi announcement: a slanted cut-in slams across the screen with Hakari and the scenario's name. */
    private static void cutIn(GuiGraphicsExtractor g, Font font, GamblePayload p, int w, int h, float age, float time) {
        float in = Mth.clamp(age / 5f, 0, 1), out = Mth.clamp((22 - age) / 5f, 0, 1);
        float slide = (1 - ease(in)) * w - (1 - out) * w;
        CinematicPanels.Band band = new CinematicPanels.Band(h * 0.36f, h * 0.64f);
        int color = p.signal() == 3 ? 0xFFFF3FA0 : p.signal() == 2 ? 0xFFC89020 : p.signal() == 1 ? 0xFFC01830 : 0xFFB0206C;
        dev.rick.jjk.client.cinematic.VoxelBands.band(g, dev.rick.jjk.client.cinematic.VoxelBands.Motif.PLAIN, band.top(), band.bottom(), CinematicPanels.SLOPE, w, color,
                p.ownerId(), w * 0.28f, slide, age, time, 0, 1);
        float a = Mth.clamp((age - 4) / 3f, 0, 1) * out;
        String title = Gamble.Scenario.values()[Mth.clamp(p.scenario(), 0, Gamble.Scenario.values().length - 1)].title;
        Vox.text(g, font, "RIICHI!", w * 0.58f + slide, band.topAt(w * 0.58f, w) + 15, 3f, faded(0xFFFFFFFF, a), 0);
        Vox.text(g, font, title, w * 0.58f + slide, band.bottomAt(w * 0.58f, w) - 27, 1.5f, faded(0xFFFFD860, a), 0);
    }

    /** JACKPOT, or the miss, in the middle of the screen. */
    private static void result(GuiGraphicsExtractor g, Font font, GamblePayload p, int w, int h, float age, float time) {
        int reveal = GamblePayload.revealAt(p);
        boolean jackpot = p.state() == GamblePayload.JACKPOT || p.state() == GamblePayload.RIICHI && age >= reveal && p.reel2() == p.reel0() && p.reel2() != 0;
        boolean miss = p.state() == GamblePayload.MISS || p.state() == GamblePayload.DONE && age < 30
                || p.state() == GamblePayload.RIICHI && age >= reveal && p.reel2() != 0 && p.reel2() != p.reel0();
        if (jackpot) {
            float pop = 3.6f + Math.max(0, 1.5f - (age - reveal) / 4f);
            String word = "JACKPOT!!";
            float size = Vox.fit(pop), cx = w / 2f - (font.width(word) - 1) * size / 2;
            for (int i = 0; i < word.length(); i++) {
                String ch = String.valueOf(word.charAt(i));
                Vox.text(g, font, ch, cx, h * 0.36f + Mth.sin(time * 0.6f + i) * 1.5f * size, pop, rainbow(time, i), -1);
                cx += font.width(ch) * size;
            }
            String line = p.reel0() + " " + p.reel1() + " " + p.reel2() + (p.reel0() % 2 == 1 ? "  -  PROBABILITY CHANGE" : "");
            Vox.text(g, font, line, w / 2f, h * 0.36f + 34, 1f, 0xFFF0C040, 0);
        } else if (miss) {
            float a = p.state() == GamblePayload.RIICHI ? 1f : Mth.clamp(1 - age / 24f, 0, 1);
            Vox.text(g, font, p.state() == GamblePayload.DONE ? "NO ATTEMPTS LEFT" : "MISS", w / 2f, h * 0.36f, 2.2f, faded(0xFFB0A8B8, a), 0);
            if (p.state() == GamblePayload.MISS) {
                Vox.text(g, font, "KEEP GAMBLING — USE YOUR TECHNIQUES", w / 2f, h * 0.36f + 24, 0.8f, faded(0xFFFF7FC0, a), 0);
            }
        }
    }

    private static int faded(int color, float alpha) {
        return Math.round((color >>> 24) * Mth.clamp(alpha, 0, 1)) << 24 | color & 0xFFFFFF;
    }

    private static float ease(float x) {
        return 1 - (1 - x) * (1 - x) * (1 - x);
    }

    private static int rainbow(float time, int i) {
        int[] cols = {0xFFFF3FA0, 0xFFF0C040, 0xFF5CFFA8, 0xFFFFFFFF, 0xFF7FD4FF};
        return cols[Math.floorMod((int) (time / 2) + i, cols.length)];
    }

    private static int pulseTo(int a, int b, float time) {
        float t = Mth.sin(time * 0.5f) * 0.5f + 0.5f;
        return 0xFF000000 | Math.round(Mth.lerp(t, a >> 16 & 255, b >> 16 & 255)) << 16 | Math.round(Mth.lerp(t, a >> 8 & 255, b >> 8 & 255)) << 8
                | Math.round(Mth.lerp(t, a & 255, b & 255));
    }
}
