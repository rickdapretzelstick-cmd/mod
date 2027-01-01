package dev.rick.jjk.client.hud;

import dev.rick.jjk.client.ClientState;
import dev.rick.jjk.client.fx.ScreenEffects;
import dev.rick.jjk.client.input.InputHandler;
import dev.rick.jjk.config.JJKConfig;
import dev.rick.jjk.core.ability.AbilitySlot;
import dev.rick.jjk.core.combat.Combat;
import dev.rick.jjk.core.combat.CombatState;
import dev.rick.jjk.core.combat.CombatStatus;
import dev.rick.jjk.core.net.CasterSyncPayload;
import dev.rick.jjk.gojo.HollowPurpleAbility;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;

/** Heads-up display for combat: the moves, the ultimate's meter, casts, statuses and full-screen feedback. */
public final class CombatHud {
    /** How each ability is presented: its display name and colour (which its key takes while it is being cast). */
    private record Meta(String name, int color) {}

    private static Meta meta(String name, int color) {
        return new Meta(dev.rick.jjk.core.Names.of(name), color);
    }

    /** Presentation per ability id. Infinity keeps its entry for when it returns to the moveset. */
    private static final java.util.Map<String, Meta> META = java.util.Map.ofEntries(
            // The Cursed Blade (a cursed tool's moveset, from the Cursed Item slot).
            java.util.Map.entry("cb_heavy_slash", meta("Heavy Slash", 0xFFE0304A)),
            java.util.Map.entry("cb_cursed_wave", meta("Cursed Wave", 0xFFFF4A5C)),
            java.util.Map.entry("cb_thorn_lunge", meta("Thorn Lunge", 0xFFD02840)),
            java.util.Map.entry("cb_thorn_guard", meta("Thorn Guard", 0xFFB8BEC8)),
            java.util.Map.entry("cb_rising_cut", meta("Rising Cut", 0xFFFF6A78)),
            java.util.Map.entry("cb_black_thorn", meta("Black Thorn", 0xFFFF2040)),
            java.util.Map.entry("blue", meta("Lapse Blue", 0xFF4F9BFF)),
            // The Cursed Rifle's moveset (drawn from the Cursed Item slot).
            java.util.Map.entry("rf_snap", meta("Snap Shot", 0xFFE6ECFF)),
            java.util.Map.entry("rf_aimed", meta("Aimed Shot", 0xFF3FA3AD)),
            java.util.Map.entry("rf_volley", meta("Suppressing Volley", 0xFF9A7BFF)),
            java.util.Map.entry("rf_flare", meta("Lens Flare", 0xFFE6ECFF)),
            java.util.Map.entry("rf_bash", meta("Stock Bash", 0xFFB07A4A)),
            java.util.Map.entry("rf_array", meta("Unfolding Array", 0xFFFF8A24)),
            java.util.Map.entry("red", meta("Reversal Red", 0xFFFF3B30)),
            java.util.Map.entry("rapid_punches", meta("Rapid Punches", 0xFFCFE8FF)),
            java.util.Map.entry("twofold_kick", meta("Twofold Kick", 0xFF8FC8FF)),
            java.util.Map.entry("infinity", meta("Infinity", 0xFFCFE8FF)),
            java.util.Map.entry("teleport", meta("Limitless", 0xFF9FE7FF)),
            java.util.Map.entry("awaken", meta("Six Eyes", 0xFFFFE08A)),
            java.util.Map.entry("max_blue", meta("Lapse Blue MAX", 0xFF4F9BFF)),
            java.util.Map.entry("max_red", meta("Reversal Red MAX", 0xFFFF3B30)),
            java.util.Map.entry("hollow_purple", meta("Hollow Purple", 0xFFA24DFF)),
            java.util.Map.entry("unlimited_void", meta("Infinite Void", 0xFFE8F0FF)),
            java.util.Map.entry("dash", meta("Dash", 0xFFB0B8C8)),
            java.util.Map.entry("guard", meta("Guard", 0xFFB0B8C8)),
            // Hakari: base kit, domain, and the Jackpot kit (gold frames like other awakened moves).
            java.util.Map.entry("reserve_balls", meta("Reserve Balls", 0xFFD8DEE8)),
            java.util.Map.entry("shutter_doors", meta("Shutter Doors", 0xFFB8C0CC)),
            java.util.Map.entry("rough_energy", meta("Rough Energy", 0xFF5CFFA8)),
            java.util.Map.entry("fever_breaker", meta("Fever Breaker", 0xFFFF3FA0)),
            java.util.Map.entry("door_guard", meta("Door Guard", 0xFFE8B840)),
            java.util.Map.entry("idle_death_gamble", meta("Idle Death Gamble", 0xFFFF3FA0)),
            java.util.Map.entry("lucky_volley", meta("Lucky Volley", 0xFF5CFFA8)),
            java.util.Map.entry("lucky_rushdown", meta("Lucky Rushdown", 0xFF5CFFA8)),
            java.util.Map.entry("overwhelming_luck", meta("Overwhelming Luck", 0xFF5CFFA8)),
            java.util.Map.entry("energy_surge", meta("Energy Surge", 0xFF5CFFA8)),
            java.util.Map.entry("rhythm", meta("Rhythm", 0xFFF0C040)),
            // Yuji: Vessel's base kit, and the King of Curses (awakened frames).
            java.util.Map.entry("cursed_strikes", meta("Cursed Strikes", 0xFFFF4A4A)),
            java.util.Map.entry("crushing_blow", meta("Crushing Blow", 0xFF5CE6FF)),
            java.util.Map.entry("divergent_fist", meta("Divergent Fist", 0xFF5CE6FF)),
            java.util.Map.entry("manji_kick", meta("Manji Kick", 0xFFE8ECF4)),
            java.util.Map.entry("combat_instincts", meta("Combat Instincts", 0xFFE8ECF4)),
            java.util.Map.entry("king_of_curses", meta("King of Curses", 0xFFE01020)),
            java.util.Map.entry("dismantle", meta("Dismantle", 0xFFF4F4FA)),
            java.util.Map.entry("open", meta("Open", 0xFFFF8A20)),
            java.util.Map.entry("rush", meta("Rush", 0xFFE01020)),
            java.util.Map.entry("malevolent_shrine", meta("Malevolent Shrine", 0xFFE01020)),
            java.util.Map.entry("cleave", meta("Cleave", 0xFFE01020)),
            // Yuta: Cursed Partners' base kit, Rika's movesets, and True Love (awakened frames).
            java.util.Map.entry("severing_path", meta("Severing Path", 0xFFF76BFF)),
            java.util.Map.entry("resolute_slash", meta("Resolute Slash", 0xFFF76BFF)),
            java.util.Map.entry("outburst", meta("Outburst", 0xFFF76BFF)),
            java.util.Map.entry("second_wind", meta("Second Wind", 0xFFFFC8F4)),
            java.util.Map.entry("rika", meta("Rika", 0xFFE8E8F0)),
            java.util.Map.entry("true_love", meta("True Love", 0xFFF76BFF)),
            java.util.Map.entry("rika_smash", meta("Rika Smash", 0xFFE8E8F0)),
            java.util.Map.entry("rika_launch", meta("Rika Launch", 0xFFE8E8F0)),
            java.util.Map.entry("rika_haymaker", meta("Rika Haymaker", 0xFFE8E8F0)),
            java.util.Map.entry("elbow_rush", meta("Elbow Rush", 0xFFF76BFF)),
            java.util.Map.entry("copy", meta("Copy", 0xFFFFFFFF)),
            java.util.Map.entry("energy_ripple", meta("Energy Ripple", 0xFFF76BFF)),
            java.util.Map.entry("authentic_mutual_love", meta("Authentic Mutual Love", 0xFFF76BFF)),
            java.util.Map.entry("copy_wheel", meta("Copy Wheel", 0xFFE8E8F0)),
            java.util.Map.entry("rika_downslam", meta("Rika Downslam", 0xFFE8E8F0)),
            java.util.Map.entry("rika_slam", meta("Rika Slam", 0xFFE8E8F0)),
            java.util.Map.entry("true_love_beam", meta("True Love Beam", 0xFFF76BFF)),
            java.util.Map.entry("rika_throw", meta("Rika Throw", 0xFFE8E8F0)),
            // Ryu (True Cannon)
            java.util.Map.entry("granite_blast", meta("Granite Blast", 0xFF5AB4FF)),
            java.util.Map.entry("unsatisfied", meta("Unsatisfied", 0xFF8AC8FF)),
            java.util.Map.entry("second_helping", meta("Second Helping", 0xFF8AC8FF)),
            java.util.Map.entry("appetizer", meta("Appetizer", 0xFF5AB4FF)),
            java.util.Map.entry("restyle", meta("Restyle", 0xFFD8ECFF)),
            java.util.Map.entry("every_last_drop", meta("Every Last Drop", 0xFF5AB4FF)),
            java.util.Map.entry("what_are_you_after", meta("What are you after?", 0xFFFFC04A)),
            java.util.Map.entry("no_idea", meta("I had no idea...", 0xFFFFC04A)),
            java.util.Map.entry("dessert", meta("This is what dessert is like!", 0xFFFFC04A)),
            java.util.Map.entry("not_invited", meta("You weren't invited.", 0xFFFFC04A)),
            // Mahito
            java.util.Map.entry("soul_wheel", meta("Soul Wheel", 0xFF8FB4CC)),
            java.util.Map.entry("idle_transfiguration", meta("Idle Transfiguration", 0xFF8FB4CC)),
            // Miwa (New Shadow Style)
            java.util.Map.entry("three_beat", meta("Three-Beat Form", 0xFFE6F0FF)),
            java.util.Map.entry("batto_circle", meta("Batto Circle", 0xFF9DB8F0)),
            java.util.Map.entry("piercing_advance", meta("Piercing Advance", 0xFFE6F0FF)),
            java.util.Map.entry("crosscut_pursuit", meta("Crosscut Pursuit", 0xFFE6F0FF)),
            java.util.Map.entry("perfect_draw", meta("Perfect Draw", 0xFFFFFFFF)),
            java.util.Map.entry("rising_moon", meta("Rising Moon", 0xFFE6F0FF)),
            java.util.Map.entry("batto_rush", meta("Batto Rush", 0xFFFFFFFF)),
            java.util.Map.entry("batto_parry", meta("Parry", 0xFF9DB8F0)),
            java.util.Map.entry("absolute_batto", meta("Never Again", 0xFFFFD98A)),
            java.util.Map.entry("evening_moon", meta("Evening Moon", 0xFFFFF2CF)),
            java.util.Map.entry("still_moon", meta("Moon on Still Water", 0xFFD6E4FF)));
    /** The moves, right of the hotbar (empty slots are skipped), and the pair everyone has, in the opposite corner. */
    private static final AbilitySlot[] TECHNIQUES = {AbilitySlot.SKILL_1, AbilitySlot.SKILL_2, AbilitySlot.SKILL_3, AbilitySlot.SKILL_4,
            AbilitySlot.SKILL_5, AbilitySlot.ULTIMATE};
    private static final AbilitySlot[] UTILITY = {AbilitySlot.GUARD, AbilitySlot.DASH};
    private static final RandomSource RNG = RandomSource.create();

    private CombatHud() {}

    public static void render(GuiGraphicsExtractor g, DeltaTracker delta) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) return;
        int w = g.guiWidth(), h = g.guiHeight();
        float partial = delta.getGameTimeDeltaPartialTick(false);
        CombatState state = Combat.stateOrNull(mc.player);

        boolean there = HudShow.frame(mc);
        if (dev.rick.jjk.client.CombatMode.enabled()) overlays(g, mc, state, w, h, partial);
        // The clash screen takes over while duelling.
        if (dev.rick.jjk.client.clash.ClashClient.playing() || dev.rick.jjk.client.cinematic.DomainCinematic.fullscreen()) return;
        if (!JJKConfig.get().client.showHud || !there) return;
        Font font = mc.font;
        abilityHud(g, font, mc, state, w, h, partial);
        awakeningBar(g, font, mc, w, h);
        RyuHud.render(g, font, mc, w, h, partial);
        // (On its way out, only what is always there is left to show.)
        if (!dev.rick.jjk.client.CombatMode.enabled()) return;
        awakeningBanner(g, font, mc, w, h, partial);
        castBar(g, font, w, h, partial);
        statusBanner(g, font, state, w, h);
        YutaHud.render(g, font, mc, w, h, partial);
    }

    // --- Abilities: one button each, with its key on it ---

    private static final long[] readyFlash = new long[AbilitySlot.values().length];
    private static final int[] lastCooldown = new int[AbilitySlot.values().length];
    /** Where the moves begin, from the top of the screen (the rifle's reserve sits above them). */
    public static int movesTop;

    /** What a slot holds (Mahito's wheel is no move, but it has his R). */
    private static String in(AbilitySlot s) {
        return s == AbilitySlot.SKILL_5 && dev.rick.jjk.client.mahito.SoulWheelKeys.active() ? "soul_wheel" : ClientState.abilityIn(s);
    }

    private static void abilityHud(GuiGraphicsExtractor g, Font font, Minecraft mc, CombatState state, int w, int h, float partial) {
        java.util.List<AbilitySlot> moves = new java.util.ArrayList<>();
        for (AbilitySlot s : TECHNIQUES) if (!in(s).isEmpty()) moves.add(s);
        long now = mc.level.getGameTime();
        float since = now - ClientState.awakenedChangedTick + partial;
        boolean justChanged = ClientState.awakenedChangedTick != 0 && since >= 0 && since < 70;

        // Rika's moves coming on to his keys, or going: the same flip, without the names.
        float swapped = now - YutaHud.rikaSince + partial;
        boolean flips = YutaHud.active() && swapped >= 0 && swapped < 20;

        // What vanilla draws beside the hotbar: the off hand's slot, and the attack indicator if it is kept there.
        boolean lefty = mc.options.mainHand().get() == net.minecraft.world.entity.HumanoidArm.LEFT;
        boolean offhand = !mc.player.getOffhandItem().isEmpty();
        int indicator = mc.options.attackIndicator().get() == net.minecraft.client.AttackIndicatorStatus.HOTBAR ? 24 : 0;
        int fromRight = w / 2 + 93 + (lefty ? offhand ? 29 : 0 : indicator);
        int toLeft = w / 2 - 93 - (lefty ? indicator : offhand ? 29 : 0);

        // The moves: one row, or two where the window is too narrow for it.
        int space = w - 5 - fromRight, rows = space < moves.size() * 18 ? 2 : 1;
        int perRow = Math.max(1, (moves.size() + rows - 1) / rows);
        float pitch = Mth.clamp(space / (float) perRow, 17, 22), left = w - 5 - pitch * perRow;
        movesTop = h - 25 - (rows - 1) * 24;
        HudShow.Spot last = null;
        // (What joins them goes under them.)
        Vox.alpha = HudShow.words();
        for (int i = 0; i < moves.size() - 1; i++) {
            if (i % perRow != perRow - 1) Vox.link(g, Vox.set(), left + pitch * (i % perRow + 1), h - 13 - (rows - 1 - i / perRow) * 24);
        }
        Vox.alpha = 1;
        for (int i = 0; i < moves.size(); i++) {
            float cx = left + pitch * (i % perRow + 0.5f), cy = h - 13 - (rows - 1 - i / perRow) * 24;
            last = new HudShow.Spot(i, moves.size(), cx, cy, left + pitch / 2, left + pitch * (perRow - 0.5f));
            slot(g, font, mc, state, moves.get(i), last, pitch, now, partial, justChanged ? since - i * 2.5f : flips ? Math.max(0, swapped - i * 1.5f) : -1);
            if (i % perRow == perRow - 1 || i == moves.size() - 1) HudShow.row(g, last);
        }
        // Block and dash: side by side, or one over the other.
        boolean stack = toLeft < 50;
        int n = 0;
        last = null;
        for (AbilitySlot s : UTILITY) {
            if (ClientState.abilityIn(s).isEmpty()) continue;
            last = new HudShow.Spot(n, UTILITY.length, stack ? 14 : 16 + n * 22, h - 13 - (stack ? (1 - n) * 24 : 0), stack ? 14 : 16, stack ? 14 : 38);
            slot(g, font, mc, state, s, last, 20, now, partial, -1);
            n++;
        }
        HudShow.row(g, last);
        // Right after Awakening starts or ends, the new moves by name, so the changed kit is obvious.
        if (justChanged && JJKConfig.get().client.moveList) {
            float a = since < 6 ? since / 6f : since > 55 ? 1 - (since - 55) / 15f : 1f;
            int al = Math.max(4, Math.round(Mth.clamp(a, 0, 1) * 255)) << 24;
            for (int i = 0; i < moves.size(); i++) {
                Meta m = META.get(in(moves.get(i)));
                if (m == null) continue;
                Vox.text(g, font, m.name + "   " + InputHandler.keyLabel(moves.get(i)), w - 6, (RyuHud.shows() ? RyuHud.top() - 9 : movesTop - 6) - (moves.size() - i) * 10, 0.9f, al | Vox.PAPER, 1);
            }
        }
    }

    /**
     * One ability: its key on a button built of the character's own cubes, standing up while it can be used and sunk in while it
     * can't. On cooldown the seconds left stand there instead; short of energy it says "low"; locked it is struck through; the
     * ultimate lights up when it can be used.
     *
     * @param flip ticks into this slot's awakening transition (it flips over as its move changes), or negative
     */
    private static void slot(GuiGraphicsExtractor g, Font font, Minecraft mc, CombatState state, AbilitySlot slot, HudShow.Spot spot,
                             float pitch, long now, float partial, float flip) {
        float cx = spot.cx(), cy = spot.cy();
        HudStyle style = HudShow.style();
        String id = in(slot);
        Meta m = META.get(id);
        JJKConfig cfg = JJKConfig.get();
        boolean noCost = ClientState.flag(CasterSyncPayload.FLAG_NO_COST);
        int cd = ClientState.cooldown(slot);
        boolean cooling = cd > 0;
        if (lastCooldown[slot.ordinal()] > 0 && cd == 0) readyFlash[slot.ordinal()] = now;
        lastCooldown[slot.ordinal()] = cd;
        boolean lackCe = !noCost && ClientState.energy < ceCost(id, cfg);
        // (Pressed again while it is up, the ultimate only lets go.)
        boolean up = id.equals("absolute_batto") && Combat.has(mc.player, CombatStatus.ABSOLUTE_BATTO);
        boolean lackMeter = !up && meterCost(id) > 0 && ClientState.awakening < meterCost(id) - 0.01f;
        boolean technique = !id.equals("dash") && !id.equals("guard") && !id.equals("awaken") && !id.equals("door_guard")
                && !id.equals("king_of_curses") && !id.equals("combat_instincts") && !id.equals("true_love") && !id.equals("copy_wheel")
                && !id.equals("rika_launch") && !id.equals("soul_wheel") && !id.equals("rika_throw");
        boolean locked = state != null && state.techniquesLocked() && technique;
        boolean casting = ClientState.activeCast.equals(id);
        boolean opensUp = id.equals("awaken") || id.equals("idle_death_gamble") || id.equals("king_of_curses") || id.equals("true_love");
        boolean full = ClientState.awakening >= ClientState.awakeningMax;
        boolean waiting = lackMeter || opensUp && !ClientState.awakened() && !full;
        boolean counter = opensUp && !ClientState.awakened() && full && now < ClientState.counterUntilTick;
        boolean ready = !cooling && !lackCe && !waiting && !locked;
        boolean ultimate = slot == AbilitySlot.ULTIMATE;
        float time = now + partial;

        var pose = g.pose();
        pose.pushMatrix();
        if (ultimate) pose.translate(0, -1);
        pose.translate(cx, cy);
        // Awakening swapped the moveset: each button flips over into its new move, one after another.
        if (flip >= 0 && flip < 8) pose.scale(Math.max(0.05f, flip / 8f), 1f);
        // (A flash stamped in another world, whose clock ran further, is stale: never use a negative age.)
        long flash = now - readyFlash[slot.ordinal()];
        if (flash < 0) readyFlash[slot.ordinal()] = Long.MIN_VALUE / 2;
        float pop = ready && flash >= 0 && flash < 6 ? 1 - (flash + partial) / 6f : 0;

        // Ready, it stands up and is lit; anything else, and it is sunk in and grey.
        String set = Vox.set();
        boolean lit = casting || ready || counter;
        Vox.Face face = casting || lit && ultimate ? Vox.Face.HOT : lit ? Vox.Face.ON : Vox.Face.OFF;
        char size = pitch >= 20 ? ultimate ? 'l' : 'm' : ultimate ? 'm' : 's';
        float across = size == 'l' ? 22 : size == 'm' ? 18 : 16;
        String key = InputHandler.keyLabel(slot);
        int keyColor = lit ? Vox.keyColor(set, face) : waiting && !cooling && !locked ? 0xB4B0AC : 0x85817E;
        int color = casting ? pulse(0xFF000000 | keyColor, m == null ? 0xFFFFFFFF : m.color, time, 0.4f) : counter ? pulse(0xFFFFFFFF, 0xFFFF5A4A, time, 0.5f) : 0xFF000000 | keyColor;
        HudShow.slot(g, spot, () -> {
            // (It jumps as it comes back, and goes down under a press.)
            float y = (casting ? 1 : 0) - 5 * pop * (2 - pop) * (pop > 0 ? 1 : 0);
            float top = y - Vox.button(g, set, size, face, spot.index(), 0, y, time);
            HudShow.face(g, spot, across, () -> {
                if (cooling) {
                    String left = String.format(java.util.Locale.ROOT, cd >= 200 ? "%.0f" : "%.1f", cd / 20f);
                    Vox.text(g, font, left, 0, top - 3.5f, 1f, 0xFFFFFFFF, 0);
                } else if (locked) {
                    Vox.text(g, font, key, 0, top - 3.5f, 1f, color, 0);
                    Vox.strike(g, 0, top, across * 0.6f, 0xFFE8484C);
                } else if (lackCe && !waiting) Vox.text(g, font, "low", 0, top - 3.5f, 1f, 0xFFFF7868, 0);
                else if (!key.isEmpty()) {
                    // (As big as fits; a long name gets what there is.)
                    float fit = Math.min(size == 's' ? 1.25f : 1.5f, across * 0.9f / Math.max(1, Vox.width(font, key)));
                    Vox.text(g, font, key, 0, top - 3.5f * fit, fit, color, 0);
                }
            }, symbol -> Vox.text(g, font, symbol, 0, top - 5, 1.5f, 0xFF000000 | keyColor, 0));
            if (pop > 0) HudStyle.spark(g, HudStyle.Light.RING, 0, top, across + 16 * (1 - pop), across + 16 * (1 - pop), style.accent, pop);
        });
        pose.popMatrix();

        Vox.alpha = HudShow.words();
        if (id.equals("authentic_mutual_love") && YutaHud.ladderHits > 0) {
            // Jacob's Ladder: direct katana hits toward it, gold once it's ready.
            Vox.text(g, font, YutaHud.ladderReady() ? "Ladder" : YutaHud.ladderLabel(), cx, cy - 20, 0.7f,
                    YutaHud.ladderReady() ? pulse(0xFFFDFA72, 0xFFFFFFFF, time, 0.4f) : 0xFFFDFA72, 0);
        }
        if (id.equals("copy")) {
            // The technique Copy will use.
            dev.rick.jjk.yuta.Copies.Technique t = dev.rick.jjk.yuta.Copies.ALL.get(YutaHud.selected);
            if (t != null) Vox.text(g, font, t.name(), Math.min(cx, g.guiWidth() - 4 - Vox.width(font, t.name()) * 0.35f), cy - 18, 0.7f, 0xFFF7C8FF, 0);
        }
        Vox.alpha = 1;
    }

    private static float ceCost(String id, JJKConfig cfg) {
        return switch (id) {
            case "idle_transfiguration" -> cfg.mahito.touchCost;
            case "blue" -> cfg.blue.cost;
            case "red" -> cfg.red.cost;
            case "teleport" -> cfg.teleport.cost;
            case "rapid_punches" -> cfg.gojo.punchesCost;
            case "twofold_kick" -> cfg.gojo.twofoldCost;
            case "hollow_purple" -> cfg.purple.cost;
            case "unlimited_void" -> cfg.domain.cost;
            case "reserve_balls" -> cfg.hakari.ballsCost;
            case "shutter_doors" -> cfg.hakari.shutterCost;
            case "rough_energy" -> cfg.hakari.roughCost;
            case "fever_breaker" -> cfg.hakari.feverCost;
            case "idle_death_gamble" -> cfg.hakari.domainCost;
            case "cursed_strikes" -> cfg.yuji.strikesCost;
            case "crushing_blow" -> cfg.yuji.crushingCost;
            case "divergent_fist" -> cfg.yuji.divergentCost;
            case "manji_kick" -> cfg.yuji.manjiCost;
            case "malevolent_shrine" -> cfg.yuji.shrineCost;
            case "severing_path" -> cfg.yuta.severingCost;
            case "resolute_slash" -> cfg.yuta.resoluteCost;
            case "outburst" -> cfg.yuta.outburstCost;
            case "second_wind" -> cfg.yuta.secondWindCost;
            case "authentic_mutual_love" -> cfg.yuta.domainCost;
            default -> 0;
        };
    }

    /** Blends between two colours on a slow sine, for pulsing states. */
    private static int pulse(int a, int b, float time, float speed) {
        float t = (float) Math.sin(time * speed) * 0.5f + 0.5f;
        int ar = a >> 16 & 255, ag = a >> 8 & 255, ab = a & 255, br = b >> 16 & 255, bg = b >> 8 & 255, bb = b & 255;
        return 0xFF000000 | Math.round(ar + (br - ar) * t) << 16 | Math.round(ag + (bg - ag) * t) << 8 | Math.round(ab + (bb - ab) * t);
    }

    private static float meterCost(String id) {
        var a = JJKConfig.get().awakening;
        return switch (id) {
            case "idle_death_gamble", "rf_array", "absolute_batto" -> a.max;
            default -> 0;
        };
    }

    /** Seconds of the awakened state left (the meter is its timer, drained at the character's own rate). */
    private static float awakenedSecondsLeft() {
        var ch = dev.rick.jjk.core.character.Characters.get(ClientState.character);
        float drain = ch != null ? ch.awakeningDrainPerSecond() : JJKConfig.get().awakening.drainPerSecond;
        return ClientState.awakening / Math.max(0.01f, drain);
    }

    /** The Awakening meter: builds through combat, then becomes the timer once awakened. Over the hearts, in the character's colour, without words. */
    private static void awakeningBar(GuiGraphicsExtractor g, Font font, Minecraft mc, int w, int h) {
        CharacterTheme theme = CharacterTheme.of(ClientState.character);
        boolean awakened = ClientState.awakened();
        long now = mc.level.getGameTime();
        float partial = mc.getDeltaTracker().getGameTimeDeltaPartialTick(false);
        if (awakened && theme.bigTimer()) {
            if (HudShow.leaving()) return;
            jackpotTimer(g, font, theme, w, h, now + partial);
            return;
        }
        // A kit with nothing on the Awakening key (Miwa, for now) shows no meter: there is nothing to fill it for.
        if (!awakened && ClientState.abilityIn(AbilitySlot.ULTIMATE).isEmpty() && !ClientState.usingTool()) return;
        float frac = Mth.clamp(ClientState.awakening / ClientState.awakeningMax, 0, 1);
        boolean ready = !awakened && frac >= 1f, counter = ready && now < ClientState.counterUntilTick;
        float time = now + partial;
        float y = barTop(mc, h);
        // Laid over the full part: a counter's red, or a beat of light once it is full, or grey while it can't fill.
        int beat = Math.round(40 + 40 * Mth.sin(time * 0.2f));
        int over = counter ? pulse(0xFFFF4A3A, 0xFFFFFFFF, time, 0.5f) : ready ? beat << 24 | 0xFFFFFF
                : !awakened && ClientState.flag(CasterSyncPayload.FLAG_REFILL_LOCKED) ? 0xE86E6862 : 0;
        HudShow.meter(g, w / 2f, y + 4.5f, frac, f -> Vox.meter(g, Vox.set(), "meter", w / 2f, y + 4.5f, f, over, time));
        if (counter && !HudShow.leaving()) {
            // Someone nearby is opening a domain: the same button answers it, for as long as this lasts.
            float left = (ClientState.counterUntilTick - now) / (float) Math.max(1, ClientState.counterWindow);
            Vox.bar(g, w / 2f - 46, y - 7, 92, 5, left, 0xFFFF6A5A);
            Vox.text(g, font, "Counter " + ClientState.counterDomain + "   " + InputHandler.keyLabel(AbilitySlot.ULTIMATE), w / 2f, y - 20, 1.1f, pulse(0xFFFF6A5A, 0xFFFFFFFF, time, 0.5f), 0);
        }
    }

    /** Just above whatever vanilla has over the hotbar: hearts (however many rows), armour, air. */
    private static float barTop(Minecraft mc, int h) {
        var p = mc.player;
        if (p.isCreative() || p.isSpectator()) return h - 52.5f;
        int rows = Math.max(1, Mth.ceil((p.getMaxHealth() + p.getAbsorptionAmount()) / 20f));
        int left = 39 + (rows - 1) * Math.max(10 - (rows - 2), 3) + (p.getArmorValue() > 0 ? 10 : 0);
        int right = p.getAirSupply() < p.getMaxAirSupply() || p.isUnderWater() ? 49 : 39;
        return h - Math.max(left, right) - 13.5f;
    }

    /**
     * The Jackpot timer: a major element at the top of the screen while it runs — big lettering that cycles like
     * casino lights, the time left, and a wide bar that drains (flashing red in the last few seconds).
     */
    private static void jackpotTimer(GuiGraphicsExtractor g, Font font, CharacterTheme theme, int w, int h, float time) {
        float secs = awakenedSecondsLeft();
        float frac = Mth.clamp(ClientState.awakening / ClientState.awakeningMax, 0, 1);
        boolean ending = secs < 6;
        // (Its rail is 248 across; in a narrow window, as much smaller as it must be.)
        float fit = Math.min(1, (w - 24) / 254f);
        int cy = 34, beat = ending ? pulse(0xFFFF4040, 0xFFFFFFFF, time, 0.6f) : 0;
        g.pose().pushMatrix();
        g.pose().translate(w / 2f, cy);
        if (fit < 1) g.pose().scale(fit, fit);
        Vox.meter(g, "hakari_awake", "timer", 0, 0, frac, beat, time);
        g.pose().popMatrix();
        // Each letter its own casino light.
        String word = theme.awakenedName();
        float size = Vox.fit(2), cx = w / 2f - (font.width(word) - 1) * size / 2;
        for (int i = 0; i < word.length(); i++) {
            String ch = String.valueOf(word.charAt(i));
            Vox.text(g, font, ch, cx, 5 - Math.max(0, Mth.sin(time * 0.35f - i * 0.7f)) * 1.5f, 2, rainbow(time, i), -1);
            cx += font.width(ch) * size;
        }
        String t = String.format("%d:%02d", (int) secs / 60, (int) secs % 60);
        Vox.text(g, font, t, w / 2f, cy + 13, 1.25f, ending ? pulse(0xFFFF6060, 0xFFFFFFFF, time, 0.6f) : 0xFFE8FFF0, 0);
    }

    /** Casino lights: a hue that walks through pink, gold and green. */
    private static int rainbow(float time, int i) {
        int[] cols = {0xFFFF3FA0, 0xFFF0C040, 0xFF5CFFA8, 0xFFFFFFFF, 0xFF7FD4FF};
        return cols[(int) Math.floorMod((int) (time / 3) + i, cols.length)];
    }

    /** Big announcement when entering Awakening, and a quieter one when it ends. */
    private static void awakeningBanner(GuiGraphicsExtractor g, Font font, Minecraft mc, int w, int h, float partial) {
        float age = mc.level.getGameTime() - ClientState.awakenedChangedTick + partial;
        if (ClientState.awakenedChangedTick == 0 || age > 50) return;
        float alpha = age < 5 ? age / 5 : age > 35 ? 1 - (age - 35) / 15 : 1;
        int a = Math.round(Mth.clamp(alpha, 0, 1) * 255) << 24;
        CharacterTheme theme = CharacterTheme.of(ClientState.character);
        String name = theme.awakenedName();
        if (!ClientState.awakened()) {
            Vox.text(g, font, name.charAt(0) + name.substring(1).toLowerCase(java.util.Locale.ROOT) + " ended", w / 2f, h / 2f - 60, 1.5f, a | 0xC0C6D8, 0);
            return;
        }
        // Each letter drops into place, a block of its own.
        float size = Vox.fit(3.2f), x = w / 2f - (font.width(name) - 1) * size / 2;
        for (int i = 0; i < name.length(); i++) {
            String ch = String.valueOf(name.charAt(i));
            float t = Mth.clamp((age - i * 0.5f) / 5f, 0, 1), off = (1 - t) * (1 - t) * -26;
            if (t > 0) Vox.text(g, font, ch, x, h / 2f - 60 + off, 3.2f, (Math.round((a >>> 24) * t) << 24) | theme.timerFrom() & 0xFFFFFF, -1);
            x += font.width(ch) * size;
        }
    }

    /** The cast under way, under the crosshair. */
    private static void castBar(GuiGraphicsExtractor g, Font font, int w, int h, float partial) {
        String cast = ClientState.activeCast;
        if (cast.isEmpty() || cast.equals("guard")) return;
        JJKConfig cfg = JJKConfig.get();
        float t = ClientState.castTicks + partial;
        String label;
        float frac;
        int color;
        switch (cast) {
            case "red", "max_red" -> {
                boolean max = cast.equals("max_red");
                frac = Mth.clamp(t / (max ? cfg.maxRed.charge : cfg.red.windup), 0, 1);
                label = max ? "REVERSAL RED MAX" : "REVERSAL RED";
                color = 0xFFFF3B30;
            }
            case "max_blue" -> {
                frac = Mth.clamp(t / cfg.maxBlue.startup, 0, 1);
                label = "LAPSE BLUE MAX";
                color = 0xFF4F9BFF;
            }
            case "hollow_purple" -> {
                int b = cfg.purple.blueFormTicks, r = b + cfg.purple.redFormTicks, f = r + cfg.purple.fusionTicks;
                frac = Mth.clamp(t / f, 0, 1);
                label = t < b ? "LAPSE: BLUE" : t < r ? "REVERSAL: RED" : "HOLLOW PURPLE";
                color = t < b ? 0xFF4F9BFF : t < r ? 0xFFFF3B30 : 0xFFA24DFF;
            }
            case "unlimited_void" -> {
                frac = Mth.clamp(t / cfg.domain.startup, 0, 1);
                label = "DOMAIN EXPANSION: INFINITE VOID";
                color = 0xFFFFFFFF;
            }
            case "idle_death_gamble" -> {
                frac = Mth.clamp(t / cfg.hakari.domainStartup, 0, 1);
                label = "DOMAIN EXPANSION: IDLE DEATH GAMBLE";
                color = 0xFFFF7FC0;
            }
            case "rough_energy" -> {
                frac = Mth.clamp(t / cfg.hakari.roughWindup, 0, 1);
                label = "ROUGH ENERGY";
                color = 0xFF5CFFA8;
            }
            case "blue" -> {
                frac = Mth.clamp(t / cfg.gojo.blueWindup, 0, 1);
                label = "LAPSE BLUE";
                color = 0xFF4F9BFF;
            }
            case "malevolent_shrine" -> {
                frac = Mth.clamp(t / cfg.yuji.shrineStartup, 0, 1);
                label = "DOMAIN EXPANSION: MALEVOLENT SHRINE";
                color = 0xFFFF3040;
            }
            case "still_moon" -> {
                // (The same id is the sheathing at its end, which needs no bar.)
                if (dev.rick.jjk.client.ClientState.domainOwnedBy(Minecraft.getInstance().player.getId()) != null) return;
                frac = Mth.clamp(t / cfg.miwa.stillStartup, 0, 1);
                label = "DOMAIN EXPANSION: MOON ON STILL WATER";
                color = 0xFFD6E4FF;
            }
            case "open" -> {
                frac = Mth.clamp(t / cfg.yuji.openWindup, 0, 1);
                label = "OPEN";
                color = 0xFFFF8A20;
            }
            case "divergent_fist" -> {
                // The white flash in the bar is the Black Flash window.
                frac = Mth.clamp(t / cfg.yuji.divergentWindup, 0, 1);
                boolean window = t >= cfg.yuji.blackFlashWindowStart && t <= cfg.yuji.blackFlashWindowEnd + 1;
                label = window ? "BLACK FLASH!" : "DIVERGENT FIST";
                color = window ? 0xFFFFFFFF : 0xFF5CE6FF;
            }
            case "authentic_mutual_love" -> {
                frac = Mth.clamp(t / cfg.yuta.domainStartup, 0, 1);
                label = "DOMAIN EXPANSION: AUTHENTIC MUTUAL LOVE";
                color = 0xFFF76BFF;
            }
            case "resolute_slash" -> {
                // The moment he reappears is the window for the Black Flash.
                frac = Mth.clamp(t / cfg.yuta.resoluteVanishTicks, 0, 1);
                boolean window = t >= cfg.yuta.resoluteVanishTicks - 2 && t <= cfg.yuta.resoluteVanishTicks + cfg.yuta.resoluteAgainWindow;
                label = window ? "BLACK FLASH!" : "RESOLUTE SLASH";
                color = window ? 0xFFFFFFFF : 0xFFF76BFF;
            }
            case "energy_ripple" -> {
                frac = Mth.clamp(t / cfg.yuta.rippleWindup, 0, 1);
                label = "ENERGY RIPPLE";
                color = 0xFFF76BFF;
            }
            case "true_love_beam" -> {
                frac = Mth.clamp(t / cfg.yuta.beamWindup, 0, 1);
                label = "TRUE LOVE BEAM";
                color = 0xFFF76BFF;
            }
            default -> {
                return;
            }
        }
        Vox.bar(g, w / 2f - 50, h / 2f + 20, 100, 6, frac, color);
        Vox.text(g, font, label, w / 2f, h / 2f + 31, 0.9f, color, 0);
    }

    private static void statusBanner(GuiGraphicsExtractor g, Font font, CombatState state, int w, int h) {
        if (state == null) return;
        String text = null;
        int color = 0xFFFFFFFF;
        if (state.has(CombatStatus.OVERLOAD)) {
            text = "INFORMATION OVERLOAD";
        } else if (state.has(CombatStatus.GUARD_BROKEN)) {
            text = "GUARD BROKEN";
            color = 0xFFFF8060;
        } else if (state.isDowned()) {
            text = "KNOCKED DOWN";
            color = 0xFFFFB060;
        } else if (state.has(CombatStatus.HITSTUN)) {
            text = "STUNNED";
            color = 0xFFFF6060;
        } else if (state.has(CombatStatus.BURNOUT)) {
            text = String.format("TECHNIQUE BURNOUT %.0fs", Math.ceil(state.get(CombatStatus.BURNOUT) / 20f));
            color = 0xFFFF9050;
        }
        if (text != null) Vox.text(g, font, text, w / 2f, h / 2f - 41, 1.1f, color, 0);
    }

    private static void overlays(GuiGraphicsExtractor g, Minecraft mc, CombatState state, int w, int h, float partial) {
        JJKConfig.Client cfg = JJKConfig.get().client;
        boolean insideDomain = false;
        if (mc.player != null) {
            for (ClientState.Domain d : ClientState.DOMAINS.values()) {
                if (d.center != null && mc.player.position().distanceTo(d.center) < d.radius) insideDomain = true;
            }
        }
        if (insideDomain) {
            // Vignette: the edges of vision sink into the void.
            g.fillGradient(0, 0, w, h / 4, 0x90000008, 0x00000000);
            g.fillGradient(0, h - h / 4, w, h, 0x00000000, 0x90000008);
        }
        if (ClientState.awakened()) {
            // Awakened: a faint cold glow at the edges of vision.
            int pulse = 0x18 + (int) (0x10 * Math.sin((mc.level.getGameTime() + partial) * 0.15));
            g.fillGradient(0, 0, w, h / 6, (pulse << 24) | 0x9FD8FF, 0x009FD8FF);
            g.fillGradient(0, h - h / 6, w, h, 0x009FD8FF, (pulse << 24) | 0x9FD8FF);
        }
        if (cfg.overloadOverlay && state != null && state.has(CombatStatus.OVERLOAD)) {
            // Too much information: flickering white noise and streaks across the screen.
            int intensity = 40 + RNG.nextInt(60);
            g.fill(0, 0, w, h, (intensity << 24) | 0xFFFFFF);
            for (int i = 0; i < 40; i++) {
                int y = RNG.nextInt(h), x = RNG.nextInt(w), len = 20 + RNG.nextInt(w / 2);
                g.fill(x, y, Math.min(w, x + len), y + 1, ((80 + RNG.nextInt(150)) << 24) | 0xFFFFFF);
            }
            for (int i = 0; i < 12; i++) {
                g.text(mc.font, randomGlyphs(), RNG.nextInt(w), RNG.nextInt(h), 0x80FFFFFF, false);
            }
        }
        dev.rick.jjk.client.render.NeverStill.hud(g, w, h);
        int impact = ScreenEffects.impactColor();
        float fa = ScreenEffects.flashAlpha();
        int tint = ScreenEffects.tintColor();
        if (dev.rick.jjk.client.clash.ClashFocus.active()) {
            // Mid-clash the lanes must stay readable: flashes glow in from the edges of the screen instead.
            if (tint != 0) edgeFlash(g, w, h, tint & 0xFFFFFF, (tint >>> 24) / 255f);
            if (impact != 0) edgeFlash(g, w, h, impact & 0xFFFFFF, (impact >>> 24) / 255f);
            if (fa > 0.01f) edgeFlash(g, w, h, ScreenEffects.flashColor(), fa);
            return;
        }
        if (tint != 0) g.fill(0, 0, w, h, tint);
        if (impact != 0) g.fill(0, 0, w, h, impact);
        if (fa > 0.01f) g.fill(0, 0, w, h, (Math.round(fa * 255) << 24) | ScreenEffects.flashColor());
    }

    /** A flash confined to a frame around the edges of the screen, fading to nothing toward the middle. */
    private static void edgeFlash(GuiGraphicsExtractor g, int w, int h, int rgb, float alpha) {
        int a = Math.round(Math.min(1, alpha * 1.2f) * 255) << 24;
        int band = h / 7, side = w / 9;
        g.fillGradient(0, 0, w, band, a | rgb, rgb);
        g.fillGradient(0, h - band, w, h, rgb, a | rgb);
        // Sides, as strips (fillGradient runs top to bottom).
        for (int i = 0; i < 8; i++) {
            int sa = Math.round((a >>> 24) * (1 - i / 8f)) << 24;
            g.fill(side * i / 8, band, side * (i + 1) / 8, h - band, sa | rgb);
            g.fill(w - side * (i + 1) / 8, band, w - side * i / 8, h - band, sa | rgb);
        }
    }

    private static String randomGlyphs() {
        StringBuilder sb = new StringBuilder();
        String pool = "01∞∆Ωλ∑∫≈≠±÷∂π";
        for (int i = 0; i < 6 + RNG.nextInt(10); i++) sb.append(pool.charAt(RNG.nextInt(pool.length())));
        return sb.toString();
    }
}
