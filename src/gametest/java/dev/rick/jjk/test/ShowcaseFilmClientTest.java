package dev.rick.jjk.test;

import dev.rick.jjk.core.ability.AbilitySlot;
import dev.rick.jjk.core.ability.Casters;
import dev.rick.jjk.core.combat.CombatStatus;
import dev.rick.jjk.core.combat.Hit;
import dev.rick.jjk.core.combat.HitResolver;
import dev.rick.jjk.core.combat.Knockback;
import dev.rick.jjk.core.combat.melee.MeleeSystem;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.client.CameraType;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * The full showcase (docs/SHOWCASE_RECORDING_PROMPT.md): every act of the script filmed from the real game, frame by
 * frame with the game frozen (see {@link DomainCinematicClientTest#film}), the sounds it plays logged for the soundtrack.
 * {@code JJK_SCENES} (space or comma separated) picks the scenes a run films: gojo, hakari, yuji, yuta, ryu, domains,
 * clash, beam, feel. Writes screenshots/frames.txt, screenshots/sounds.txt and screenshots/refused.txt (every cast the
 * game refused, so a run is checked, not assumed). Opt-in: not in the default client test list.
 */
public class ShowcaseFilmClientTest extends DomainCinematicClientTest {
    protected final StringBuilder refused = new StringBuilder();
    /** The shot being filmed: a new one at every staging. Section names carry it so captions change within a shot. */
    protected int shot;

    @Override
    protected void section(String name) {
        super.section(name.startsWith("SHOW") || name.startsWith("CLASH_") || name.startsWith("FINALE") || name.startsWith("FIRE")
                || name.startsWith("ENGULFED") ? name : "S" + shot + "_" + name);
    }

    // Camera recipes (ShowcaseCamera: angle round the hero from behind, distance, height, look-ahead).
    protected static final float[] SIDE = {62, 5.6f, 1.3f, 2.2f};
    protected static final float[] OTS = {18, 6.6f, 1.7f, 4f};
    protected static final float[] FRONT_LOW = {148, 5.2f, 0.5f, 2.4f};
    protected static final float[] QUARTER = {124, 5.4f, 1.0f, 1.4f};
    protected static final float[] WIDE = {80, 9f, 3f, 3.5f};

    @Override
    public void runTest(ClientGameTestContext context) {
        ctx = context;
        try (TestSingleplayerContext sp = ctx.worldBuilder().create()) {
            server = sp.getServer();
            in = ctx.getInput();
            String env = System.getenv().getOrDefault("JJK_SCENES", "gojo hakari yuji yuta ryu domains clash feel");
            List<String> scenes = Arrays.asList(env.trim().split("[\\s,]+"));
            // The Short is filmed upright: a 720x1280 window (the X display must be at least that tall) and a wider
            // field of view, since Minecraft's FOV is vertical and a portrait frame is narrow.
            boolean upright = scenes.contains("short");
            if (upright) in.resizeWindow(720, 1280);
            else {
                String[] size = System.getenv().getOrDefault("JJK_SIZE", "1280x720").split("x");
                in.resizeWindow(Integer.parseInt(size[0]), Integer.parseInt(size[1]));
            }
            ctx.runOnClient(mc -> {
                mc.options.fov().set(upright ? 96 : 78);
                // No speed-driven FOV: a cast's speed boost would otherwise swing the lens wide mid-shot.
                mc.options.fovEffectScale().set(0.0);
            });
            cmd("time set noon");
            cmd("gamerule advance_time false");
            cmd("gamerule send_command_feedback false");
            cmd("weather clear");
            ctx.waitTicks(40);
            cmd("execute as @a at @s run jjk arena");
            cmd("execute as @a run jjk nocooldown true");
            center = server.computeOnServer(s -> {
                ServerPlayer p = s.getPlayerList().getPlayers().getFirst();
                return new double[] {p.getX(), p.getY(), p.getZ()};
            });
            ctx.runOnClient(mc -> mc.options.setCameraType(CameraType.THIRD_PERSON_BACK));
            hud(false);
            // (JJK_SUB=1: a quick look, a frame a tick.)
            sub = Integer.parseInt(System.getenv().getOrDefault("JJK_SUB", "3"));
            SoundLog.recording = true;
            SoundLog.take();

            for (String s : scenes) {
                switch (s) {
                    case "gojo" -> gojo();
                    case "hakari" -> hakari();
                    case "yuji" -> yuji();
                    case "yuta" -> yuta();
                    case "ryu" -> ryu();
                    case "miwa" -> miwa();
                    case "miwault" -> miwaUltimate();
                    case "swell" -> swell();
                    case "point" -> point();
                    case "cuts" -> cuts();
                    case "swords" -> swords();
                    case "dodges" -> dodges();
                    case "dark" -> dark();
                    case "moon" -> moon();
                    case "helping" -> helping();
                    case "stomp" -> stomp();
                    case "openblast" -> openBlast();
                    case "live" -> live();
                    case "domains" -> domains();
                    case "clash" -> clash("gojo", "yuji", true, "DOMAIN CLASH", "255,225,140");
                    case "beam" -> finale();
                    case "feel" -> feel();
                    case "short" -> vertical();
                    case "bf" -> blackFlash();
                    default -> more(s);
                }
                save();
            }
            SoundLog.recording = false;
        }
    }

    @Override
    protected void save() {
        super.save();
        try {
            Files.writeString(Path.of("screenshots", "sounds.txt"), SoundLog.LINES.toString());
            Files.writeString(Path.of("screenshots", "refused.txt"), refused.toString());
        } catch (java.io.IOException e) {
            throw new RuntimeException(e);
        }
    }

    /** Scenes a longer script adds. */
    protected void more(String scene) {
        System.out.println("[showcase] unknown scene " + scene);
    }

    // --- Tools ---

    protected void cam(float[] c) {
        ShowcaseCamera.set(c[0], c[1], c[2], c[3]);
    }

    /** Eases the camera from {@code a} to {@code b} over {@code ticks} filmed ticks. */
    protected void move(float[] a, float[] b, int ticks) {
        for (int i = 0; i < ticks; i++) {
            float k = (i + 1) / (float) ticks;
            float e = k * k * (3 - 2 * k);
            ShowcaseCamera.set(Mth.lerp(e, a[0], b[0]), Mth.lerp(e, a[1], b[1]), Mth.lerp(e, a[2], b[2]), Mth.lerp(e, a[3], b[3]));
            film(1);
        }
    }

    /** Clears whatever the last shot left in the air (projectiles, orbs, debris), Rika aside. */
    protected void sweep() {
        cmd("execute as @a at @s run kill @e[type=!minecraft:player,type=!jjk:rika,distance=..120]");
        // Long enough for the last dummy's death animation to finish off camera.
        ctx.waitTicks(24);
    }

    protected void unfreeze() {
        cmd("tick unfreeze");
        ctx.waitTicks(2);
    }

    /** Clears the stage and puts one dummy {@code ahead} blocks in front of the hero (no AI, facing them). */
    protected void target(double ahead) {
        shot++;
        unfreeze();
        sweep();
        clearDummies();
        cmd("execute as @a run jjk restore now");
        resetPlayer();
        rival(null, ahead, false, 0);
        ctx.waitTicks(6);
    }

    /** Like {@link #target}, but out on the open grass past the arena wall (no pillars for the camera to hit). */
    protected void field(double ahead) {
        shot++;
        unfreeze();
        sweep();
        clearDummies();
        cmd("execute as @a run jjk restore now");
        resetPlayer();
        cmd("execute as @a at @s run tp @s ~90 ~ ~ -60 0");
        ctx.waitTicks(10);
        rival(null, ahead, false, 0);
        ctx.waitTicks(6);
    }

    /**
     * A dummy that can be moved: the cinematic's rivals have their AI off, and a mob with no AI ignores knockback and
     * pulls (Lapse Blue's vacuum, every launch). The training dummy's only goal is looking at the player, so it keeps
     * its AI here and still stands still. Clash bots (a character given) keep theirs off, as the cinematic films them.
     */
    @Override
    protected void rival(String character, double ahead, boolean awaken, float skill) {
        super.rival(character, ahead, awaken, skill);
        if (character != null) return;
        server.runOnServer(s -> {
            ServerPlayer p = hero(s);
            for (Entity e : p.level().getEntities(p, p.getBoundingBox().inflate(ahead + 3), e -> e instanceof dev.rick.jjk.entity.TrainingDummy)) {
                ((dev.rick.jjk.entity.TrainingDummy) e).setNoAi(false);
            }
        });
    }

    protected ServerPlayer hero(net.minecraft.server.MinecraftServer s) {
        return s.getPlayerList().getPlayers().getFirst();
    }

    protected static Entity nearestDummy(ServerPlayer p) {
        Entity best = null;
        for (Entity e : p.level().getEntities(p, p.getBoundingBox().inflate(40), e -> e instanceof dev.rick.jjk.entity.TrainingDummy || e instanceof net.minecraft.world.entity.monster.zombie.Zombie)) {
            if (best == null || e.distanceTo(p) < best.distanceTo(p)) best = e;
        }
        return best;
    }

    /** Presses (or releases) a move on the server, aimed at the nearest dummy; a refusal is logged. */
    protected void key(AbilitySlot slot, boolean down) {
        String sec = section;
        server.runOnServer(s -> {
            ServerPlayer p = hero(s);
            var c = Casters.get(p);
            boolean ok = c.input(slot, down, 0, 0, nearestDummy(p));
            if (down && !ok) refused.append(sec).append(' ').append(slot).append(' ').append(c.lastRefusal).append('\n');
        });
    }

    protected void tap(AbilitySlot slot) {
        key(slot, true);
        key(slot, false);
    }

    protected void m1() {
        server.runOnServer(s -> {
            ServerPlayer p = hero(s);
            Entity d = nearestDummy(p);
            MeleeSystem.light(p, Casters.get(p), 0, d == null ? -1 : d.getId());
        });
    }

    /** Into the Awakening (if not in it already), with a full meter. */
    protected void awaken() {
        server.runOnServer(s -> {
            var c = Casters.get(hero(s));
            c.setAwakening(c.maxAwakening());
            if (!c.isAwakened()) c.enterAwakening();
        });
    }

    /** Out of the Awakening, meter refilled: the base kit. */
    protected void calm() {
        server.runOnServer(s -> {
            var c = Casters.get(hero(s));
            if (c.isAwakened()) c.endAwakening("showcase");
            c.setAwakening(c.maxAwakening());
        });
    }

    /** Films until the hero's cast is over (at most {@code max} ticks), then {@code after} more. */
    protected void filmCast(int max, int after) {
        int t = 0;
        while (t < max && server.computeOnServer(s -> Casters.get(hero(s)).isCasting())) {
            film(1);
            t++;
        }
        film(after);
    }

    /** A caption: {@code NAME;TOP;sub;r,g,b;speed}. */
    protected void caption(String name, String top, String subLine, String rgb) {
        section(name + ";" + top + ";" + subLine + ";" + rgb + ";1");
    }

    protected void slow(String name, float speed) {
        section(name + ";;;;" + speed);
    }

    // --- Acts ---

    protected static final String GOJO = "140,200,255", HAKARI = "120,255,200", YUJI = "255,90,80", YUTA = "247,107,255", RYU = "120,170,255",
            MIWA = "157,184,240";

    protected void gojo() {
        stage("gojo");
        calm();
        // M1s into Twofold Kick.
        target(2.6);
        freeze();
        caption("GOJO_M1", "SATORU GOJO", "THE HONORED ONE", GOJO);
        cam(SIDE);
        film(10);
        for (int i = 0; i < 3; i++) {
            m1();
            film(7);
        }
        caption("GOJO_TWOFOLD", "TWOFOLD KICK", "", GOJO);
        tap(AbilitySlot.SKILL_4);
        filmCast(80, 12);
        // Lapse Blue.
        target(9);
        freeze();
        caption("GOJO_BLUE", "LAPSE BLUE", "", GOJO);
        cam(OTS);
        film(6);
        tap(AbilitySlot.SKILL_1);
        filmCast(90, 10);
        // Reversal Red, Limitless in the wind-up: behind them upside down.
        field(8);
        freeze();
        caption("GOJO_RED", "REVERSAL RED", "LIMITLESS", GOJO);
        cam(new float[] {72, 7.5f, 1.4f, 4f});
        film(6);
        tap(AbilitySlot.SKILL_2);
        film(4);
        tap(AbilitySlot.SKILL_5);
        filmCast(80, 14);
        // Six Eyes.
        target(6);
        unfreeze();
        clearDummies();
        ctx.waitTicks(24);
        freeze();
        caption("GOJO_SIXEYES", "SIX EYES", "AWAKENING", GOJO);
        cam(FRONT_LOW);
        film(4);
        tap(AbilitySlot.ULTIMATE);
        move(FRONT_LOW, new float[] {170, 3.2f, 0.9f, 0.2f}, 50);
        // Max Blue, steered through a line of dummies.
        shot++;
        unfreeze();
        sweep();
        clearDummies();
        resetPlayer();
        rival(null, 6, false, 0);
        rival(null, 9, false, 0);
        rival(null, 12, false, 0);
        awaken();
        ctx.waitTicks(6);
        freeze();
        caption("GOJO_MAXBLUE", "LAPSE BLUE MAX", "", GOJO);
        cam(WIDE);
        film(4);
        key(AbilitySlot.SKILL_1, true);
        film(40);
        key(AbilitySlot.SKILL_1, false);
        filmCast(60, 10);
        // Max Red.
        target(10);
        awaken();
        freeze();
        caption("GOJO_MAXRED", "REVERSAL RED MAX", "", GOJO);
        cam(OTS);
        film(4);
        tap(AbilitySlot.SKILL_2);
        move(OTS, new float[] {40, 6f, 1.8f, 5f}, 40);
        filmCast(60, 12);
        // Hollow Purple across the open grass past the arena wall, then the terrain coming back.
        shot++;
        unfreeze();
        sweep();
        clearDummies();
        resetPlayer();
        cmd("execute as @a at @s run tp @s ~90 ~ ~ -60 0");
        ctx.waitTicks(10);
        rival(null, 14, false, 0);
        awaken();
        ctx.waitTicks(6);
        freeze();
        caption("GOJO_PURPLE", "HOLLOW PURPLE", "", "200,120,255");
        cam(OTS);
        film(4);
        tap(AbilitySlot.SKILL_3);
        move(OTS, new float[] {70, 7f, 2f, 4f}, 50);
        filmCast(120, 36);
        caption("GOJO_RESTORE", "THE WORLD COMES BACK", "", GOJO);
        cam(new float[] {55, 10f, 3.5f, 6f});
        film(12);
        cmd("execute as @a run jjk restore now");
        film(20);
        unfreeze();
        resetPlayer();
    }

    protected void hakari() {
        stage("hakari");
        calm();
        target(2.6);
        freeze();
        caption("HAKARI_M1", "KINJI HAKARI", "THE RESTLESS GAMBLER", HAKARI);
        cam(QUARTER);
        film(10);
        for (int i = 0; i < 3; i++) {
            m1();
            film(7);
        }
        caption("HAKARI_ROUGH", "ROUGH ENERGY", "", HAKARI);
        cam(SIDE);
        tap(AbilitySlot.SKILL_3);
        filmCast(80, 12);
        target(6);
        freeze();
        caption("HAKARI_DOORS", "SHUTTER DOORS", "", HAKARI);
        cam(SIDE);
        film(4);
        tap(AbilitySlot.SKILL_2);
        filmCast(60, 16);
        target(3);
        freeze();
        caption("HAKARI_FEVER", "FEVER BREAKER", "", HAKARI);
        cam(QUARTER);
        film(4);
        tap(AbilitySlot.SKILL_4);
        filmCast(100, 14);
    }

    protected void yuji() {
        stage("yuji");
        calm();
        target(4);
        freeze();
        caption("YUJI_STRIKES", "YUJI ITADORI", "THE VESSEL", YUJI);
        cam(SIDE);
        film(8);
        caption("YUJI_STRIKES2", "CURSED STRIKES", "", YUJI);
        tap(AbilitySlot.SKILL_1);
        filmCast(120, 12);
        target(2.2);
        freeze();
        caption("YUJI_CRUSH", "CRUSHING BLOW", "", YUJI);
        cam(QUARTER);
        film(4);
        tap(AbilitySlot.SKILL_2);
        filmCast(100, 16);
        // Divergent Fist with the Black Flash press, in slow motion around the flash.
        target(2.6);
        freeze();
        caption("YUJI_DIVERGENT", "DIVERGENT FIST", "", YUJI);
        cam(new float[] {120, 4.2f, 0.7f, 1.6f});
        film(4);
        tap(AbilitySlot.SKILL_3);
        film(6);
        tap(AbilitySlot.SKILL_3);
        film(2);
        caption("YUJI_BLACKFLASH", "BLACK FLASH", "", "255,60,60");
        int was = sub;
        sub = 12;
        section("YUJI_BLACKFLASH;BLACK FLASH;;255,60,60;0.25");
        film(8);
        sub = was;
        caption("YUJI_BLACKFLASH2", "", "", YUJI);
        filmCast(40, 14);
        // King of Curses.
        target(6);
        unfreeze();
        clearDummies();
        ctx.waitTicks(24);
        freeze();
        caption("YUJI_SUKUNA", "KING OF CURSES", "SUKUNA", YUJI);
        cam(FRONT_LOW);
        film(4);
        tap(AbilitySlot.ULTIMATE);
        move(FRONT_LOW, new float[] {175, 3f, 1f, 0.2f}, 60);
        filmCast(80, 10);
        target(6);
        awaken();
        ctx.waitTicks(40);
        freeze();
        caption("YUJI_DISMANTLE", "DISMANTLE", "", YUJI);
        cam(SIDE);
        film(4);
        tap(AbilitySlot.SKILL_1);
        filmCast(80, 10);
        target(3);
        freeze();
        caption("YUJI_CLEAVE", "CLEAVE", "", YUJI);
        cam(QUARTER);
        film(4);
        tap(AbilitySlot.SKILL_5);
        filmCast(80, 14);
    }

    protected void yuta() {
        stage("yuta");
        calm();
        target(2.6);
        freeze();
        caption("YUTA_M1", "YUTA OKKOTSU", "CURSED PARTNERS", YUTA);
        cam(SIDE);
        film(10);
        for (int i = 0; i < 3; i++) {
            m1();
            film(8);
        }
        field(7);
        freeze();
        caption("YUTA_RESOLUTE", "RESOLUTE SLASH", "", YUTA);
        cam(new float[] {68, 8f, 1.6f, 3.5f});
        film(4);
        tap(AbilitySlot.SKILL_2);
        film(9);
        tap(AbilitySlot.SKILL_2);
        caption("YUTA_RESOLUTE_BF", "RESOLUTE BLACK FLASH", "", "255,60,60");
        filmCast(80, 14);
        // Rika: manifested, then her moveset.
        target(5);
        freeze();
        caption("YUTA_RIKA", "RIKA", "", YUTA);
        cam(new float[] {58, 6f, 1.5f, 1.2f});
        film(4);
        tap(AbilitySlot.SKILL_5);
        film(40);
        tap(AbilitySlot.SKILL_5);
        film(6);
        caption("YUTA_SMASH", "RIKA SMASH", "", YUTA);
        cam(WIDE);
        tap(AbilitySlot.SKILL_1);
        film(44);
        target(3);
        freeze();
        caption("YUTA_HAYMAKER", "RIKA HAYMAKER", "", YUTA);
        cam(WIDE);
        film(4);
        tap(AbilitySlot.SKILL_5);
        film(6);
        tap(AbilitySlot.SKILL_3);
        film(50);
        // True Love and Copy (Cursed Speech).
        target(6);
        unfreeze();
        clearDummies();
        ctx.waitTicks(24);
        freeze();
        caption("YUTA_TRUELOVE", "TRUE LOVE", "", YUTA);
        cam(FRONT_LOW);
        film(4);
        tap(AbilitySlot.ULTIMATE);
        move(FRONT_LOW, new float[] {175, 3f, 1f, 0.2f}, 60);
        filmCast(80, 10);
        target(6);
        awaken();
        freeze();
        caption("YUTA_COPY", "COPY", "CURSED SPEECH", YUTA);
        cam(SIDE);
        film(4);
        tap(AbilitySlot.SKILL_2);
        filmCast(80, 14);
    }

    protected void ryu() {
        stage("ryu");
        calm();
        target(9);
        freeze();
        caption("RYU_GRANITE", "RYU ISHIGORI", "THE TRUE CANNON", RYU);
        cam(OTS);
        film(8);
        caption("RYU_GRANITE2", "GRANITE BLAST", "", RYU);
        tap(AbilitySlot.SKILL_1);
        filmCast(40, 10);
        target(9);
        freeze();
        caption("RYU_APPETIZER", "APPETIZER", "", RYU);
        cam(SIDE);
        film(4);
        tap(AbilitySlot.SKILL_4);
        filmCast(100, 14);
        target(3);
        freeze();
        caption("RYU_UNSATISFIED", "UNSATISFIED", "", RYU);
        cam(QUARTER);
        film(4);
        tap(AbilitySlot.SKILL_2);
        filmCast(100, 12);
        // Every Last Drop, across the open grass.
        shot++;
        unfreeze();
        sweep();
        clearDummies();
        resetPlayer();
        cmd("execute as @a at @s run tp @s ~90 ~ ~ -60 0");
        ctx.waitTicks(10);
        rival(null, 14, false, 0);
        ctx.waitTicks(6);
        freeze();
        caption("RYU_ELD", "EVERY LAST DROP", "", RYU);
        cam(OTS);
        film(4);
        tap(AbilitySlot.ULTIMATE);
        move(OTS, new float[] {75, 8f, 2.2f, 5f}, 60);
        filmCast(200, 20);
        unfreeze();
        cmd("execute as @a run jjk restore now");
        resetPlayer();
    }

    /** Moves the nearest dummy to {@code ahead} blocks straight in front of the hero (someone rushing into her circle). */
    protected void bringDummy(double ahead) {
        server.runOnServer(s -> {
            ServerPlayer p = hero(s);
            Entity d = nearestDummy(p);
            if (d == null) return;
            net.minecraft.world.phys.Vec3 f = p.getLookAngle().multiply(1, 0, 1).normalize().scale(ahead);
            d.teleportTo(p.getX() + f.x, p.getY(), p.getZ() + f.z);
        });
    }

    /** The nearest dummy strikes the hero (a blow for her parry to catch). */
    protected void dummyStrikes() {
        server.runOnServer(s -> {
            ServerPlayer p = hero(s);
            if (!(nearestDummy(p) instanceof net.minecraft.world.entity.LivingEntity d)) return;
            dev.rick.jjk.core.combat.HitResolver.resolve(dev.rick.jjk.core.combat.Hit.builder(d, "showcase_blow")
                    .type(dev.rick.jjk.registry.ModDamageTypes.MELEE).damage(4f).tag(dev.rick.jjk.core.combat.AttackTag.MELEE)
                    .origin(d.getEyePosition()).hitstun(10).build(), p);
        });
    }

    protected void miwa() {
        stage("miwa");
        calm();
        target(2.4);
        ctx.waitTicks(30);
        freeze();
        caption("MIWA_INTRO", "KASUMI MIWA", "NEW SHADOW STYLE", MIWA);
        cam(NEAR);
        film(20);
        caption("MIWA_M1", "SWORDSMANSHIP", "", MIWA);
        for (int i = 0; i < 4; i++) {
            m1();
            film(i == 3 ? 16 : 8);
        }
        film(8);
        // Out of the stance: 1, 3, 4, R.
        miwaMove("MIWA_BEAT", "THREE-BEAT FORM", 2.6, AbilitySlot.SKILL_1, NEAR);
        miwaMove("MIWA_ADVANCE", "PIERCING ADVANCE", 5, AbilitySlot.SKILL_3, WIDE_SIDE);
        miwaMove("MIWA_CROSSCUT", "CROSSCUT PURSUIT", 5, AbilitySlot.SKILL_4, QUARTER);
        miwaMove("MIWA_MOON", "EVENING MOON", 3.8, AbilitySlot.SKILL_2, QUARTER);
        // Batto Circle, and someone walking into a true Perfect Draw.
        target(8);
        ctx.waitTicks(30);
        freeze();
        caption("MIWA_CIRCLE", "BATTO CIRCLE", "", MIWA);
        cam(QUARTER);
        film(3);
        tap(AbilitySlot.SKILL_5);
        film(26);
        caption("MIWA_PERFECT", "PERFECT DRAW", "", MIWA);
        bringDummy(2.6);
        film(2);
        tap(AbilitySlot.SKILL_1);
        filmCast(50, 16);
        miwaStance("MIWA_RISING", "RISING MOON", 2.4, AbilitySlot.SKILL_3, NEAR);
        miwaStance("MIWA_RUSH", "BATTO RUSH", 4, AbilitySlot.SKILL_4, QUARTER);
        // The parry, and its free follow-up.
        target(2.2);
        ctx.waitTicks(30);
        stanceUp();
        freeze();
        caption("MIWA_PARRY", "PARRY", "", MIWA);
        cam(NEAR);
        film(3);
        tap(AbilitySlot.SKILL_2);
        film(2);
        dummyStrikes();
        film(6);
        tap(AbilitySlot.SKILL_1);
        filmCast(50, 14);
        unfreeze();
        resetPlayer();
    }

    protected void stanceUp() {
        if (!server.computeOnServer(s -> dev.rick.jjk.miwa.MiwaState.of(hero(s)).batto)) tap(AbilitySlot.SKILL_5);
        ctx.waitTicks(10);
    }

    protected void stanceDown() {
        if (server.computeOnServer(s -> dev.rick.jjk.miwa.MiwaState.of(hero(s)).batto)) tap(AbilitySlot.SKILL_5);
        ctx.waitTicks(20);
    }

    protected void miwaMove(String name, String title, double ahead, AbilitySlot slot, float[] camera) {
        target(ahead);
        ctx.waitTicks(30);
        freeze();
        caption(name, title, "", MIWA);
        cam(camera);
        film(4);
        tap(slot);
        filmCast(90, 8);
    }

    /** Evening Moon, from the side and over her shoulder. */
    protected void moon() {
        stage("miwa");
        calm();
        for (float[] view : new float[][] {{100, 4.4f, 0.7f, 1.3f}, {35, 3.6f, 0.9f, 1.2f}, OTS}) {
            target(4);
            ctx.waitTicks(30);
            freeze();
            caption("MOON_" + Math.round(view[0]), "", "", MIWA);
            cam(view);
            film(1);
            tap(AbilitySlot.SKILL_2);
            film(16);
        }
        unfreeze();
        resetPlayer();
    }

    protected void miwaStance(String name, String title, double ahead, AbilitySlot slot, float[] camera) {
        target(ahead);
        ctx.waitTicks(30);
        stanceUp();
        freeze();
        caption(name, title, "", MIWA);
        cam(camera);
        film(4);
        tap(slot);
        filmCast(90, 8);
    }

    // --- Miwa's ultimate ---

    protected interface Act {
        void run(ServerPlayer hero, dev.rick.jjk.entity.TrainingDummy other);
    }

    protected void act(Act a) {
        server.runOnServer(s -> a.run(hero(s), (dev.rick.jjk.entity.TrainingDummy) nearestDummy(hero(s))));
    }

    /** What the server says about her ultimate right now (checked after each scene: a recording is not assumed). */
    protected void expect(String what, java.util.function.Predicate<dev.rick.jjk.miwa.MiwaState> ok) {
        String sec = section;
        server.runOnServer(s -> {
            var m = dev.rick.jjk.miwa.MiwaState.of(hero(s));
            if (!ok.test(m)) refused.append(sec).append(" EXPECTED ").append(what).append(" (absolute ").append(m.absolute).append(", spending ")
                    .append(m.spending).append(", batto ").append(m.batto).append(")\n");
        });
    }

    protected void fullMeter() {
        act((p, d) -> Casters.get(p).setAwakening(Casters.get(p).maxAwakening()));
    }

    protected void strike(LivingEntity from, LivingEntity to, String id, float damage, dev.rick.jjk.core.combat.AttackTag... tags) {
        HitResolver.resolve(Hit.builder(from, id).damage(damage).tag(tags).origin(from.getEyePosition()).build(), to);
    }

    protected static final float[] NEAR = {66, 4.3f, 1.2f, 1.3f}, WIDE_SIDE = {78, 6.4f, 1.5f, 3f}, LONG = {64, 9.5f, 2.6f, 6.5f}, HIGH = {118, 6.6f, 3.1f, 1.6f};

    /** JJK_ACTS names the parts of her ultimate to film (all of them if it isn't set): a quick look at one change. */
    protected static boolean wanted(String act) {
        String only = System.getenv("JJK_ACTS");
        return only == null || only.isBlank() || java.util.List.of(only.split(",")).contains(act);
    }

    protected void miwaUltimate() {
        stage("miwa");
        // Impact frames and her cinematics on the film's own clock, and in the picture.
        ctx.runOnClient(mc -> dev.rick.jjk.client.fx.FxClock.pin(() -> mc.level == null ? 0
                : (long) ((mc.level.getGameTime() + (double) Math.max(0, ShowcaseCamera.pinnedPartial)) * 50_000_000L)));
        ShowcaseCamera.cinematics = true;
        if (wanted("route")) {
            // Her bread and butter: Evening Moon, Three-Beat, Crosscut Pursuit, each as soon as she is free.
            field(3.2);
            act((p, d) -> d.setAutoHeal(false));
            ctx.waitTicks(20);
            freeze();
            caption("ROUTE", "", "", MIWA);
            cam(new float[] {80, 4.6f, 1.6f, 1.4f});
            for (AbilitySlot k : new AbilitySlot[] {AbilitySlot.SKILL_2, AbilitySlot.SKILL_1, AbilitySlot.SKILL_4}) {
                tap(k);
                int[] left = {40};
                boolean[] busy = {true};
                film(3);
                while (left[0]-- > 0 && busy[0]) {
                    film(1);
                    act((p, d) -> busy[0] = dev.rick.jjk.core.ability.Casters.get(p).cast() != null);
                }
            }
            film(14);
            unfreeze();
            ctx.waitTicks(20);
        }
        if (wanted("rip")) {
            // The true Perfect Draw on someone it leaves nearly dead.
            field(6);
            ctx.waitTicks(20);
            tap(AbilitySlot.SKILL_5);
            ctx.waitTicks(20);
            bringDummy(2.6);
            act((p, d) -> {
                d.setAutoHeal(false);
                d.setHealth(dev.rick.jjk.config.JJKConfig.get().miwa.truePerfectDamage + 3);
            });
            ctx.waitTicks(2);
            freeze();
            caption("RIP", "", "", MIWA);
            cam(new float[] {66, 4.6f, 1.3f, 1.3f});
            tap(AbilitySlot.SKILL_1);
            film(54);
            unfreeze();
            ctx.waitTicks(20);
        }
        if (wanted("never")) {
            // The vow, everything that comes at her while she waits, and the one swing.
            field(5);
            ctx.waitTicks(30);
            for (int i = 0; i < 2; i++) cmd("execute as @a at @s rotated ~ 0 run summon jjk:training_dummy " + (i == 0 ? "^0.7 ^ ^7.5" : "^-0.6 ^ ^10"));
            cmd("execute as @a at @s rotated ~ 0 run summon minecraft:cow ^0.2 ^ ^3.6 {NoAI:1b}");
            cmd("execute as @a at @s rotated ~ 0 run summon minecraft:pig ^-0.3 ^ ^12.5 {NoAI:1b}");
            ctx.waitTicks(5);
            fullMeter();
            hud(true);
            ctx.runOnClient(mc -> dev.rick.jjk.config.JJKConfig.get().client.showHud = false);
            freeze();
            caption("NEVER_VOW", "ULTIMATE", "NEVER AGAIN", MIWA);
            cam(new float[] {148, 3.4f, 1.5f, 0.6f});
            film(3);
            tap(AbilitySlot.ULTIMATE);
            film(34);
            caption("NEVER_WAIT", "THE LONGER SHE WAITS", "THE FARTHER IT CUTS", MIWA);
            act((p, d) -> strike(d, p, "showcase_blow", 6, dev.rick.jjk.core.combat.AttackTag.MELEE));
            film(40);
            expect("waiting", m -> m.absolute && !m.spending);
            act((p, d) -> dev.rick.jjk.miwa.MiwaState.of(p).absSince -= 60);
            film(6);
            caption("NEVER_SWING", "", "", MIWA);
            tap(AbilitySlot.ULTIMATE);
            film(64);
            expect("over", m -> !m.absolute);
            hud(false);
            ctx.runOnClient(mc -> dev.rick.jjk.config.JJKConfig.get().client.showHud = true);
            cmd("kill @e[type=cow]");
            cmd("kill @e[type=pig]");
            // The price: the sheath alone.
            bringDummy(2.4);
            caption("NEVER_PRICE", "THE PRICE", "THE SWORD STAYS SHEATHED", MIWA);
            cam(NEAR);
            for (int i = 0; i < 2; i++) {
                m1();
                film(12);
            }
            act((p, d) -> dev.rick.jjk.miwa.MiwaState.of(p).sealedUntil = p.level().getGameTime() + 2);
            film(18);
        }
        if (wanted("domain")) {
            // Her domain in place of the swing: it opens, someone moves, and the moon comes apart.
            field(5);
            ctx.waitTicks(30);
            var cfg = dev.rick.jjk.config.JJKConfig.get();
            int stands = cfg.miwa.stillDuration;
            cfg.miwa.stillDuration = 150;
            cmd("execute as @a at @s rotated ~ 0 run summon jjk:training_dummy ^2.2 ^ ^6");
            ctx.waitTicks(5);
            fullMeter();
            freeze();
            caption("MOON_OPEN", "DOMAIN EXPANSION", "MOON ON STILL WATER", MIWA);
            cam(new float[] {160, 3.6f, 1.2f, 0.8f});
            tap(AbilitySlot.ULTIMATE);
            film(34);
            tap(AbilitySlot.SKILL_5);
            film(26);
            cam(new float[] {165, 8f, 2.2f, 0.8f});
            film(38);
            caption("MOON_SEALED", "", "", MIWA);
            cam(new float[] {172, 7.5f, 0.4f, 1.6f});
            film(40);
            caption("MOON_MOVE", "MOVE", "AND YOU ARE CUT", MIWA);
            cam(new float[] {130, 6f, 1.4f, 1.0f});
            for (int i = 0; i < 40; i++) {
                double by = i / 10 % 2 == 0 ? 0.14 : -0.14;
                act((p, d) -> d.setPos(d.getX() + by, d.getY(), d.getZ()));
                film(1);
            }
            caption("MOON_SHUT", "", "", MIWA);
            cam(new float[] {172, 6.5f, 0.6f, 1.6f});
            film(100);
            cfg.miwa.stillDuration = stands;
        }
        if (wanted("domainfp")) {
            // What whoever she has caught in it sees.
            field(8);
            ctx.waitTicks(20);
            hud(true);
            ctx.runOnClient(mc -> mc.options.setCameraType(CameraType.FIRST_PERSON));
            ShowcaseCamera.enabled = false;
            freeze();
            caption("MOON_FP", "", "", MIWA);
            cmd("execute as @a at @s run jjk dummy domain moon");
            for (int i = 0; i < 200 && dev.rick.jjk.client.ClientState.DOMAINS.values().stream().noneMatch(x -> x.phase == 1); i++) film(1);
            film(50);
            cmd("execute as @a run jjk domain cancel all");
            ctx.runOnClient(mc -> mc.options.setCameraType(CameraType.THIRD_PERSON_BACK));
            ShowcaseCamera.enabled = true;
            hud(false);
        }
        if (wanted("neverfp")) {
            // The same from her own eyes.
            field(5);
            ctx.waitTicks(30);
            fullMeter();
            hud(true);
            ctx.runOnClient(mc -> {
                dev.rick.jjk.config.JJKConfig.get().client.showHud = false;
                mc.options.setCameraType(CameraType.FIRST_PERSON);
            });
            freeze();
            caption("NEVER_FP", "", "", MIWA);
            ShowcaseCamera.enabled = false;
            tap(AbilitySlot.ULTIMATE);
            film(40);
            act((p, d) -> dev.rick.jjk.miwa.MiwaState.of(p).absSince -= 60);
            film(5);
            tap(AbilitySlot.ULTIMATE);
            film(8);
            ctx.runOnClient(mc -> mc.options.setCameraType(CameraType.THIRD_PERSON_BACK));
            ShowcaseCamera.enabled = true;
            hud(false);
        }
        if (wanted("return")) {
            // Someone else's ultimate, sent back.
            field(13);
            ctx.waitTicks(30);
            fullMeter();
            tap(AbilitySlot.ULTIMATE);
            ctx.waitTicks(14);
            freeze();
            caption("MIWA_RETURN", "ANY OTHER ULTIMATE", "SENT BACK AFTER ITS OWNER", MIWA);
            cam(LONG);
            film(8);
            act((p, d) -> strike(d, p, "showcase_ultimate", 24, dev.rick.jjk.core.combat.AttackTag.ULTIMATE, dev.rick.jjk.core.combat.AttackTag.TECHNIQUE,
                    dev.rick.jjk.core.combat.AttackTag.UNBLOCKABLE));
            film(40);
        }
        if (wanted("beam")) {
            // Every Last Drop, turned on the blade: straight back, then swept to her right onto a bystander.
            field(15);
            ctx.waitTicks(30);
            cmd("execute as @a at @s rotated ~ 0 run summon jjk:training_dummy ^-9 ^ ^1");
            ctx.waitTicks(5);
            fullMeter();
            act((p, d) -> {
                dev.rick.jjk.entity.TrainingDummy r = farthest(p);
                dev.rick.jjk.core.character.CharacterService.assign(r, dev.rick.jjk.core.character.Characters.get("ryu"));
                r.setNoAi(true);
                Casters.get(r).setNoCost(true);
                ClashAim.at(r, p);
            });
            ctx.waitTicks(4);
            freeze();
            caption("MIWA_DEFLECT", "A BEAM ON THE BLADE", "TWICE AS STRONG", MIWA);
            cam(new float[] {34, 11f, 5.5f, 5f});
            int fires = dev.rick.jjk.config.JJKConfig.get().ryu.eldCharge;
            act((p, d) -> {
                LivingEntity r = farthest(p);
                boolean ok = Casters.get(r).input(AbilitySlot.ULTIMATE, true, 0, 0, p);
                if (!ok) refused.append("MIWA_DEFLECT beam ").append(Casters.get(r).lastRefusal).append('\n');
            });
            ctx.waitTicks(1);
            cmd("tick step " + Math.max(1, fires - 26));
            ctx.waitTicks(Math.max(10, fires));
            film(8);
            tap(AbilitySlot.ULTIMATE);
            film(24);
            expect("the beam on her blade", m -> m.spending);
            caption("MIWA_STEER", "A / D  ·  W / S", "TILT THE BLADE, AIM THE BEAM", MIWA);
            act((p, d) -> dev.rick.jjk.miwa.MiwaState.of(p).steer = new float[] {1, 0});
            film(24);
            act((p, d) -> dev.rick.jjk.miwa.MiwaState.of(p).steer = null);
            film(24);
        }
        if (wanted("purple")) {
            // Hollow Purple: held, aimed, thrown.
            field(16);
            ctx.waitTicks(30);
            fullMeter();
            tap(AbilitySlot.ULTIMATE);
            ctx.waitTicks(14);
            freeze();
            caption("MIWA_PURPLE", "HOLLOW PURPLE", "HELD, THEN THROWN BACK", MIWA);
            cam(new float[] {60, 9f, 2.6f, 5f});
            film(3);
            act((p, d) -> dev.rick.jjk.entity.HollowPurpleEntity.fire((net.minecraft.server.level.ServerLevel) p.level(), d,
                    d.getEyePosition().add(p.getEyePosition().subtract(d.getEyePosition()).normalize().scale(3)),
                    p.getBoundingBox().getCenter().subtract(d.getEyePosition()), 1.0));
            film(32);
            expect("Purple held", m -> m.spending);
            tap(AbilitySlot.ULTIMATE);
            film(36);
        }
        unfreeze();
        cmd("execute as @a run jjk domain cancel all");
        ctx.waitTicks(30);
        cmd("execute as @a run jjk restore now");
        ShowcaseCamera.cinematics = false;
        ctx.runOnClient(mc -> dev.rick.jjk.client.fx.FxClock.pin(null));
        resetPlayer();
    }

    protected static dev.rick.jjk.entity.TrainingDummy farthest(ServerPlayer p) {
        dev.rick.jjk.entity.TrainingDummy best = null;
        for (Entity e : p.level().getEntities(p, p.getBoundingBox().inflate(40), e -> e instanceof dev.rick.jjk.entity.TrainingDummy)) {
            if (best == null || e.distanceTo(p) > best.distanceTo(p)) best = (dev.rick.jjk.entity.TrainingDummy) e;
        }
        return best;
    }

    /** Turns someone to look at someone else. */
    static final class ClashAim {
        static void at(LivingEntity a, LivingEntity b) {
            Vec3 d = b.getBoundingBox().getCenter().subtract(a.getEyePosition());
            float yaw = (float) (Mth.atan2(d.z, d.x) * Mth.RAD_TO_DEG) - 90f;
            a.setYRot(yaw);
            a.setYHeadRot(yaw);
            a.setYBodyRot(yaw);
            a.setXRot((float) -(Mth.atan2(d.y, d.horizontalDistance()) * Mth.RAD_TO_DEG));
        }
    }

    protected void domains() {
        showcase("gojo", "INFINITE VOID", GOJO, 0);
        showcase("hakari", "IDLE DEATH GAMBLE", HAKARI, 2);
        showcase("yuji", "MALEVOLENT SHRINE", YUJI, 1);
        showcase("yuta", "AUTHENTIC MUTUAL LOVE", YUTA, 3);
        unfreeze();
        cmd("execute as @a run jjk domain cancel all");
        ctx.waitTicks(40);
        cmd("execute as @a run jjk restore now");
    }

    /**
     * The Short, filmed upright: every shot built for a tall frame. The action runs along the lens's axis (fired away
     * from it or pulled toward it) or stands tall in it (a light column, Rika, the shrine), never across a narrow frame.
     */
    protected void vertical() {
        // Six Eyes: the column of light, from low in front, pushing in.
        stage("gojo");
        calm();
        target(6);
        unfreeze();
        clearDummies();
        ctx.waitTicks(24);
        freeze();
        caption("SH_SIXEYES", "SATORU GOJO", "SIX EYES", GOJO);
        cam(new float[] {168, 3.6f, 0.1f, 0.4f});
        film(4);
        tap(AbilitySlot.ULTIMATE);
        move(new float[] {168, 3.6f, 0.1f, 0.4f}, new float[] {180, 2.5f, 0.5f, 0.2f}, 40);
        // Lapse Blue: from behind and above, the target dragged down the frame to him.
        target(8);
        calm();
        freeze();
        caption("SH_BLUE", "LAPSE BLUE", "", GOJO);
        cam(new float[] {10, 4.2f, 1.9f, 3.5f});
        film(4);
        tap(AbilitySlot.SKILL_1);
        filmCast(90, 8);
        // Hollow Purple: fired straight up the frame, away from the lens, across the open grass.
        field(14);
        awaken();
        freeze();
        caption("SH_PURPLE", "HOLLOW PURPLE", "", "200,120,255");
        // Behind him and back far enough that he stays at the bottom of the frame, the blast running up it.
        cam(new float[] {8, 5.6f, 1.9f, 1.6f});
        film(4);
        tap(AbilitySlot.SKILL_3);
        move(new float[] {8, 5.6f, 1.9f, 1.6f}, new float[] {14, 7.5f, 3.2f, 2.6f}, 50);
        filmCast(120, 14);
        // Black Flash: the two overlapped in depth from a front diagonal, slowed on the flash.
        stage("yuji");
        calm();
        target(2.6);
        freeze();
        caption("SH_DIVERGENT", "YUJI ITADORI", "DIVERGENT FIST", YUJI);
        cam(new float[] {142, 3.4f, 0.6f, 1.3f});
        film(4);
        tap(AbilitySlot.SKILL_3);
        film(6);
        tap(AbilitySlot.SKILL_3);
        film(2);
        int was = sub;
        sub = 12;
        section("SH_BLACKFLASH;BLACK FLASH;;255,60,60;0.25");
        film(8);
        sub = was;
        caption("SH_BLACKFLASH2", "", "", YUJI);
        filmCast(40, 10);
        // True Love: Rika rising behind Yuta, filling the frame.
        stage("yuta");
        calm();
        target(6);
        unfreeze();
        clearDummies();
        ctx.waitTicks(24);
        freeze();
        caption("SH_TRUELOVE", "YUTA OKKOTSU", "TRUE LOVE", YUTA);
        cam(new float[] {172, 4.4f, 0.3f, 0.5f});
        film(4);
        tap(AbilitySlot.ULTIMATE);
        move(new float[] {172, 4.4f, 0.3f, 0.5f}, new float[] {150, 6f, 0.9f, 0.2f}, 60);
        filmCast(80, 4);
        // Every Last Drop: the beam down the frame from behind him.
        stage("ryu");
        calm();
        field(14);
        freeze();
        caption("SH_ELD", "RYU ISHIGORI", "EVERY LAST DROP", RYU);
        cam(new float[] {8, 5.6f, 1.9f, 1.6f});
        film(4);
        tap(AbilitySlot.ULTIMATE);
        move(new float[] {8, 5.6f, 1.9f, 1.6f}, new float[] {14, 7.5f, 3.2f, 2.6f}, 50);
        filmCast(200, 14);
        // Malevolent Shrine: the domain opening round him, the camera drawing back and up to take in the shrine.
        stage("yuji");
        shot++;
        rival(null, 5, false, 0);
        rival(null, 8, false, 0);
        awaken();
        ctx.waitTicks(40);
        freeze();
        caption("SH_SHRINE", "DOMAIN EXPANSION", "MALEVOLENT SHRINE", YUJI);
        cam(new float[] {172, 3.8f, 0.5f, 0.3f});
        film(6);
        characterOf = "";
        openDomain(true);
        int step = 0;
        while (domainState() != 2 && step < 300) {
            float k = Mth.clamp(step / 90f, 0, 1);
            float e = k * k * (3 - 2 * k);
            ShowcaseCamera.set(Mth.lerp(e, 172, 165), Mth.lerp(e, 3.8f, 11f), Mth.lerp(e, 0.5f, 1.2f), Mth.lerp(e, 0.3f, -2f));
            film(1);
            step++;
        }
        for (int i = 0; i < 80; i++) {
            ShowcaseCamera.set(165 - i * 0.8f, 11f, 1.2f + i * 0.02f, -2f);
            film(1);
        }
        unfreeze();
        cmd("execute as @a run jjk domain cancel all");
        ctx.waitTicks(40);
        cmd("execute as @a run jjk restore now");
    }

    /** The feel of the fight: a flinch from every side, a heavy blow, a knockdown and getting up, a zombie's Black Flash. */
    /**
     * The Black Flash alone, slowed right down on the flash (docs/RIKA_BRIGHT_AND_BLACK_FLASH_PROMPT.md): from the side,
     * to see the arm, the fist and the push along the blow, then over the shoulder.
     */
    protected void blackFlash() {
        float[][] views = {{88, 4.0f, 0.9f, 1.3f}, {24, 3.6f, 1.5f, 2.6f}};
        String[] names = {"BF_SIDE", "BF_OTS"};
        for (int v = 0; v < views.length; v++) {
            stage("yuji");
            calm();
            target(2.6);
            freeze();
            cam(views[v]);
            film(3);
            tap(AbilitySlot.SKILL_3);
            film(6);
            tap(AbilitySlot.SKILL_3);
            film(2);
            int was = sub;
            sub = 10;
            section(names[v] + ";;;;0.1");
            film(10);
            sub = was;
            section(names[v] + "_AFTER;;;;1");
            film(16);
        }
    }

    /** The two cuts drawn along the moving blade: Piercing Advance and the parry. */
    protected void live() {
        stage("miwa");
        calm();
        miwaMove("LIVE_ADVANCE", "PIERCING ADVANCE", 5, AbilitySlot.SKILL_3, WIDE_SIDE);
        target(2.2);
        ctx.waitTicks(30);
        stanceUp();
        freeze();
        caption("LIVE_PARRY", "PARRY", "", MIWA);
        cam(new float[] {68, 4.6f, 0.9f, 1.3f});
        film(3);
        tap(AbilitySlot.SKILL_2);
        film(2);
        dummyStrikes();
        film(16);
        unfreeze();
        resetPlayer();
    }

    /** What her cuts leave in the air, close to: the M1 chain, Three-Beat Form and a Batto Circle draw. */
    protected void cuts() {
        stage("miwa");
        calm();
        target(2.4);
        ctx.waitTicks(30);
        freeze();
        cam(new float[] {68, 4.6f, 0.9f, 1.3f});
        film(2);
        for (int i = 0; i < 4; i++) {
            m1();
            film(i == 3 ? 16 : 8);
        }
        miwaMove("CUTS_BEAT", "THREE-BEAT FORM", 2.6, AbilitySlot.SKILL_1, new float[] {68, 4.6f, 0.9f, 1.3f});
        miwaStance("CUTS_RISING", "RISING MOON", 2.4, AbilitySlot.SKILL_3, new float[] {68, 4.6f, 0.9f, 1.3f});
        unfreeze();
        resetPlayer();
    }

    /** Yuta's katana close up: the chain, Severing Path, Resolute Slash, Outburst. */
    protected void swords() {
        float[] close = {68, 4.6f, 0.9f, 1.3f};
        stage("yuta");
        calm();
        target(2.4);
        freeze();
        cam(close);
        film(2);
        for (int i = 0; i < 4; i++) {
            m1();
            film(i == 3 ? 16 : 8);
        }
        for (AbilitySlot slot : new AbilitySlot[] {AbilitySlot.SKILL_1, AbilitySlot.SKILL_2, AbilitySlot.SKILL_3}) {
            target(3);
            ctx.waitTicks(20);
            freeze();
            caption("SWORDS_" + slot, "", "", YUTA);
            cam(close);
            film(2);
            tap(slot);
            filmCast(50, 8);
        }
        unfreeze();
        resetPlayer();
    }

    /** A dash and Miwa's sidestep, off grass and close to the feet. */
    protected void dodges() {
        stage("miwa");
        calm();
        for (AbilitySlot slot : new AbilitySlot[] {AbilitySlot.DASH, AbilitySlot.SKILL_2}) {
            field(9);
            ctx.waitTicks(20);
            freeze();
            caption("DODGE_" + slot, "", "", MIWA);
            cam(new float[] {60, 6f, 0.9f, 1.2f});
            film(2);
            tap(slot);
            film(14);
        }
        unfreeze();
        resetPlayer();
    }

    /** What she sees with a circle up: someone walking, then still; the ultimate the same, her eyes closing; then its one blow. */
    protected void dark() {
        stage("miwa");
        ctx.runOnClient(mc -> dev.rick.jjk.client.fx.FxClock.pin(() -> mc.level == null ? 0
                : (long) ((mc.level.getGameTime() + (double) Math.max(0, ShowcaseCamera.pinnedPartial)) * 50_000_000L)));
        for (boolean ultimate : wanted("land") && !wanted("sight") ? new boolean[0] : new boolean[] {false, true}) {
            // (In the ultimate they stand still inside it: seen all the same.)
            field(ultimate ? 4.5 : 9);
            ctx.waitTicks(30);
            if (ultimate) fullMeter();
            freeze();
            caption(ultimate ? "DARK_ULTIMATE" : "DARK_CIRCLE", "", "", MIWA);
            cam(new float[] {158, 5.5f, 2.2f, 5f});
            hud(true);
            film(2);
            tap(ultimate ? AbilitySlot.ULTIMATE : AbilitySlot.SKILL_5);
            film(14);
            if (!ultimate) walk(12);
            film(ultimate ? 40 : 14);
            if (!ultimate) {
                ctx.runOnClient(mc -> mc.options.setCameraType(CameraType.FIRST_PERSON));
                walk(8);
                ctx.runOnClient(mc -> mc.options.setCameraType(CameraType.THIRD_PERSON_BACK));
            }
            hud(false);
        }
        unfreeze();
        ctx.runOnClient(mc -> dev.rick.jjk.client.fx.FxClock.pin(null));
        resetPlayer();
    }

    /** Rough Energy from the air: from a jump, then from high up. */
    protected void stomp() {
        for (double up : new double[] {1.6, 11}) {
            stage("hakari");
            calm();
            field(2);
            ctx.waitTicks(20);
            freeze();
            caption(up > 2 ? "STOMP_HIGH" : "STOMP", "", "", "92,255,168");
            cam(up > 2 ? new float[] {70, 6.5f, 3f, 0.8f} : new float[] {70, 4.8f, 2.2f, 0.8f});
            act((p, d) -> {
                p.teleportTo(p.getX(), p.getY() + up, p.getZ());
                p.setDeltaMovement(0, 0.1, 0);
                p.setOnGround(false);
            });
            tap(AbilitySlot.SKILL_3);
            film(up > 2 ? 34 : 24);
            unfreeze();
            resetPlayer();
        }
    }

    /** The King's Open, for the blocks its blast throws. */
    protected void openBlast() {
        stage("yuji");
        field(14);
        awaken();
        ctx.waitTicks(30);
        freeze();
        caption("OPEN", "", "", "255,120,40");
        cam(new float[] {24, 9f, 4.5f, 1.6f});
        tap(AbilitySlot.SKILL_2);
        film(78);
        unfreeze();
        resetPlayer();
    }

    /** Second Helping: someone standing, then someone up in the air. */
    protected void helping() {
        stage("ryu");
        calm();
        for (boolean up : new boolean[] {false, true}) {
            field(8);
            ctx.waitTicks(20);
            freeze();
            caption(up ? "HELPING_AIR" : "HELPING", "", "", "138,200,255");
            // (Square to the kick and close: whether the heel is on them has to be seen.)
            cam(new float[] {90, 4.2f, 1.6f, 0.6f});
            if (up) act((p, d) -> {
                d.teleportTo(d.getX(), d.getY() + 5, d.getZ());
                d.setNoGravity(true);
                d.setDeltaMovement(0, 0, 0);
            });
            film(up ? 6 : 1);
            tap(AbilitySlot.SKILL_3);
            film(13);
            act((p, d) -> d.setNoGravity(false));
            film(25);
        }
        // And someone who runs, and dashes as he closes in: he has to end up on them all the same.
        field(8);
        ctx.waitTicks(20);
        freeze();
        caption("HELPING_RUN", "", "", "138,200,255");
        cam(new float[] {90, 6f, 2.2f, 0.6f});
        float[] hp = new float[2];
        act((p, d) -> hp[0] = d.getHealth());
        tap(AbilitySlot.SKILL_3);
        StringBuilder gaps = new StringBuilder();
        for (int i = 0; i < 30; i++) {
            int n = i;
            act((p, d) -> {
                gaps.append(String.format(" %.1f", d.position().distanceTo(p.position())));
                if (d.getHealth() < hp[0]) hp[1] = 1;
                if (hp[1] == 0) dev.rick.jjk.util.Motion.set(d, new Vec3(n >= 3 && n < 9 ? 1.0 : 0.28, d.getDeltaMovement().y, 0));
            });
            film(1);
        }
        System.out.println("HELPING_RUN hit " + (hp[1] == 1) + "; gap by tick" + gaps);
        if (hp[1] == 0) throw new AssertionError("Second Helping lost a runner; gap by tick" + gaps);
        unfreeze();
        resetPlayer();
    }

    /** The dummy walking across for {@code ticks}. */
    protected void walk(int ticks) {
        for (int i = 0; i < ticks; i++) {
            act((p, d) -> {
                Vec3 to = d.position().add(p.getLookAngle().cross(new Vec3(0, 1, 0)).multiply(1, 0, 1).normalize().scale(0.2));
                d.teleportTo(to.x, to.y, to.z);
            });
            film(1);
        }
    }

    /** Every Last Drop from in front of him, looking elsewhere while it pours out: his head and his arm stay on its line. */
    protected void point() {
        stage("ryu");
        calm();
        shot++;
        unfreeze();
        sweep();
        clearDummies();
        resetPlayer();
        cmd("execute as @a at @s run tp @s ~90 ~ ~ -60 0");
        ctx.waitTicks(10);
        rival(null, 22, false, 0);
        freeze();
        cam(new float[] {-138, 3.0f, 0.2f, 0.4f});
        film(2);
        tap(AbilitySlot.ULTIMATE);
        film(46);
        cam(new float[] {62, 3.6f, 0.5f, 1.0f});
        film(16);
        ctx.runOnClient(mc -> {
            mc.player.setYRot(mc.player.getYRot() + 70);
            mc.player.setXRot(-35);
        });
        // (The camera hangs off his view: turned back by as much, it stays where it was.)
        cam(new float[] {-8, 3.6f, 0.5f, 0});
        film(24);
        unfreeze();
        cmd("execute as @a run jjk restore now");
        resetPlayer();
    }

    /** Rika's and Ryu's great beams from the side, across the open grass: how they leave whoever fires them. */
    protected void swell() {
        for (String who : new String[] {"yuta", "ryu"}) {
            stage(who);
            calm();
            shot++;
            unfreeze();
            sweep();
            clearDummies();
            resetPlayer();
            cmd("execute as @a at @s run tp @s ~90 ~ ~ -60 0");
            ctx.waitTicks(10);
            rival(null, 22, false, 0);
            boolean rika = who.equals("yuta");
            if (rika) {
                awaken();
                ctx.waitTicks(40);
                tap(AbilitySlot.SKILL_5);
                ctx.waitTicks(30);
            }
            freeze();
            cam(new float[] {62, 13f, 4f, 7f});
            film(2);
            tap(rika ? AbilitySlot.SKILL_3 : AbilitySlot.ULTIMATE);
            film(rika ? 130 : 100);
            unfreeze();
            cmd("execute as @a run jjk restore now");
            resetPlayer();
        }
    }

    protected void feel() {
        stage("yuji");
        calm();
        target(3);
        freeze();
        caption("FEEL_FLINCH", "EVERY HIT LANDS", "AND EVERY BODY TAKES IT", "255,255,255");
        cam(new float[] {104, 3.6f, 1.0f, 3f});
        film(6);
        int was = sub;
        for (float side : new float[] {0, 180, 90, -90}) {
            strike(side, 10);
            sub = 6;
            slow("FEEL_FLINCH_" + (int) side, 0.5f);
            film(8);
            sub = was;
            caption("FEEL_FLINCH_R" + (int) side, "EVERY HIT LANDS", "AND EVERY BODY TAKES IT", "255,255,255");
            film(14);
        }
        caption("FEEL_HEAVY", "HEAVY BLOWS", "", "255,255,255");
        strike(0, 24);
        film(30);
        // A knockdown and the wake-up: Sukuna's Rush (knee, leap, slam).
        target(5);
        awaken();
        unfreeze();
        ctx.waitTicks(40);
        freeze();
        caption("FEEL_KNOCKDOWN", "KNOCKDOWNS", "AND GETTING BACK UP", "255,255,255");
        cam(SIDE);
        film(4);
        tap(AbilitySlot.SKILL_3);
        filmCast(120, 50);
        // Any two-legged mob: a zombie takes a Black Flash.
        shot++;
        unfreeze();
        sweep();
        clearDummies();
        cmd("execute as @a at @s run kill @e[type=minecraft:husk,distance=..60]");
        stage("yuji");
        calm();
        // A husk: a zombie that doesn't burn at noon. Its AI stays on (a mob without AI ignores knockback), slowed so
        // much it can't walk.
        cmd("execute as @a at @s rotated ~ 0 run summon minecraft:husk ^ ^ ^2.6 {PersistenceRequired:1b}");
        cmd("execute as @a at @s run effect give @e[type=minecraft:husk,distance=..10] minecraft:slowness infinite 20 true");
        ctx.waitTicks(6);
        server.runOnServer(s -> {
            ServerPlayer p = hero(s);
            for (Entity e : p.level().getEntities(p, p.getBoundingBox().inflate(6), e -> e instanceof net.minecraft.world.entity.monster.zombie.Zombie)) {
                e.setYRot(p.getYRot() + 180);
                if (e instanceof LivingEntity le) le.setYBodyRot(p.getYRot() + 180);
            }
        });
        ctx.waitTicks(4);
        freeze();
        caption("FEEL_ZOMBIE", "ANY TWO-LEGGED MOB", "", "255,255,255");
        cam(new float[] {120, 4.2f, 0.8f, 1.6f});
        film(4);
        tap(AbilitySlot.SKILL_3);
        film(6);
        tap(AbilitySlot.SKILL_3);
        filmCast(60, 20);
        unfreeze();
        cmd("execute as @a at @s run kill @e[type=minecraft:husk,distance=..60]");
    }

    /** A blow on the nearest dummy from {@code side} degrees round it, {@code stun} ticks of hitstun. */
    protected void strike(float side, int stun) {
        server.runOnServer(s -> {
            ServerPlayer p = hero(s);
            LivingEntity d = (LivingEntity) nearestDummy(p);
            if (d == null) return;
            float body = d.yBodyRot * Mth.DEG_TO_RAD;
            Vec3 fwd = new Vec3(-Mth.sin(body), 0, Mth.cos(body)), left = new Vec3(Mth.cos(body), 0, Mth.sin(body));
            Vec3 out = side == 0 ? fwd : side == 180 ? fwd.scale(-1) : side == 90 ? left : left.scale(-1);
            HitResolver.resolve(Hit.builder(p, "showcase").damage(0.01f).knockback(Knockback.NONE).hitstun(stun)
                    .origin(d.getBoundingBox().getCenter().add(out.scale(2))).build(), d);
        });
    }
}
