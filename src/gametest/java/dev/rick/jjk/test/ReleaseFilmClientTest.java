package dev.rick.jjk.test;

import dev.rick.jjk.client.clash.BeamClashClient;
import dev.rick.jjk.client.clash.ClashClient;
import dev.rick.jjk.client.fx.FxClock;
import dev.rick.jjk.core.ability.AbilitySlot;
import dev.rick.jjk.core.ability.Casters;
import dev.rick.jjk.core.character.CharacterService;
import dev.rick.jjk.core.character.Characters;
import dev.rick.jjk.core.clash.BeamClashManager;
import dev.rick.jjk.core.combat.melee.MeleeSystem;
import dev.rick.jjk.miwa.MiwaState;
import dev.rick.jjk.core.net.MeleeInputPayload;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

/**
 * The release video's own shots (docs/RELEASE_VIDEO_PROMPT.md), cut by tools/make_release_video.py. Every fighter wears
 * their look ({@link FilmSkins}) and fights another one. Scenes: r_combo, r_gojo, r_purple, r_yuji, r_open, r_hakari,
 * r_yuta, r_beam, r_ryu, r_drop, r_miwa, r_deflect, r_beams, r_clash, r_domains, r_poster. Opt-in, like the class it extends.
 */
public class ReleaseFilmClientTest extends ShowcaseFilmClientTest {
    private static final int DAY = 6000, DUSK = 12150, NIGHT = 15500;

    private boolean built;

    /** Raises the city out past the arena and makes its crossing the place everything is staged. */
    private void city() {
        if (built) return;
        built = true;
        ctx.runOnClient(mc -> {
            mc.options.renderDistance().set(8);
            mc.options.gamma().set(1.0);
            // (A longer lens than play: bodies fill the frame and the buildings stand up straight.)
            mc.options.fov().set(58);
        });
        double x = Math.floor(center[0]) + 200.5, z = Math.floor(center[2]) + 0.5;
        cmd(String.format(java.util.Locale.ROOT, "tp @a %.1f %.1f %.1f 0 0", x, center[1] + 1, z));
        ctx.waitTicks(60);
        server.runOnServer(s -> {
            var p = hero(s);
            FilmCity.build(p.level(), BlockPos.containing(x, center[1] - 0.5, z));
        });
        center = new double[] {x, center[1], z - 12};
        ctx.waitTicks(200);
    }

    /** On the crossing, facing down the street. */
    @Override
    protected void resetPlayer() {
        if (built) cmd(String.format(java.util.Locale.ROOT, "tp @a %.2f %.2f %.2f 0 0", center[0], center[1], center[2]));
        super.resetPlayer();
        if (built) cmd(String.format(java.util.Locale.ROOT, "tp @a %.2f %.2f %.2f 0 0", center[0], center[1], center[2]));
        ctx.waitTicks(2);
    }

    /** The whole city is the open ground here. */
    @Override
    protected void field(double ahead) {
        both(0);
        target(ahead);
    }

    @Override
    protected void more(String scene) {
        city();
        ctx.runOnClient(mc -> FxClock.pin(() -> mc.level == null ? 0
                : (long) ((mc.level.getGameTime() + (double) Math.max(0, ShowcaseCamera.pinnedPartial)) * 50_000_000L)));
        switch (scene) {
            case "r_combo" -> combo();
            case "r_pickups" -> pickups();
            case "r_flash" -> flashShot();
            case "r_fever" -> feverShot();
            case "r_gojo" -> gojoBasics();
            case "r_purple" -> purple();
            case "r_yuji" -> flash();
            case "r_open" -> open();
            case "r_hakari" -> gamble();
            case "r_yuta" -> rika();
            case "r_beam" -> trueLove();
            case "r_ryu" -> wheel();
            case "r_drop" -> lastDrop();
            case "r_dark" -> unseen();
            case "r_miwa" -> dark();
            case "r_deflect" -> deflect();
            case "r_beams" -> beams();
            case "r_clash" -> clashShort();
            case "r_domains" -> domainShorts();
            case "r_poster" -> poster();
            default -> super.more(scene);
        }
        FilmSkins.hero = FilmSkins.dummy = null;
        FilmSkins.BY_ID.clear();
        cmd("time set " + DAY);
        ctx.runOnClient(mc -> FxClock.pin(null));
    }

    // --- Tools ---

    /** {@code hero} against {@code other}, at {@code time} of day. */
    private void cast(String hero, String other, int time) {
        FilmSkins.hero = hero;
        FilmSkins.dummy = other;
        cmd("time set " + time);
        ShowcaseCamera.pair = 0;
        stage(hero);
        calm();
    }

    /** Keeps both fighters in the picture, wherever the other is thrown. */
    private void both(float weight) {
        ShowcaseCamera.pair = weight;
    }

    private void mark(String name) {
        section(name + ";;;;1");
    }

    /** Films {@code ticks} a tick at a time at {@code slower} times the frames: slow motion with no blended frames. */
    private void slowly(String name, int ticks, int slower) {
        int was = sub;
        sub = was * slower;
        slow(name, 1f / slower);
        film(ticks);
        sub = was;
        mark(name + "_AFTER");
    }

    private void light(int flags) {
        server.runOnServer(s -> {
            var p = hero(s);
            Entity d = nearestDummy(p);
            MeleeSystem.light(p, Casters.get(p), flags, d == null ? -1 : d.getId());
        });
    }

    /** Puts the other fighter back squarely in front of the hero (an awakening moves people about). */
    private void square(double ahead) {
        act((p, d) -> {
            if (d == null) return;
            var look = p.getLookAngle().multiply(1, 0, 1).normalize();
            var at = p.position().add(look.scale(ahead));
            d.teleportTo(at.x, p.getY(), at.z);
            ClashAim.at(d, p);
        });
        ctx.waitTicks(3);
    }

    /** How far above the hero the nearest dummy is. */
    private double heightAbove() {
        return server.computeOnServer(s -> {
            var p = hero(s);
            Entity d = nearestDummy(p);
            return d == null ? 0.0 : d.getY() - p.getY();
        });
    }

    private void heal() {
        act((p, d) -> {
            p.setHealth(p.getMaxHealth());
            if (d != null) d.setHealth(d.getMaxHealth());
        });
    }

    // --- The controls ---

    private void combo() {
        cast("yuji", "hakari", DAY);
        field(2.4);
        freeze();
        mark("R_COMBO");
        both(0.5f);
        cam(new float[] {68, 4.4f, 0.4f, 1.2f});
        film(4);
        for (int i = 0; i < 3; i++) {
            light(0);
            film(7);
        }
        light(MeleeInputPayload.FLAG_JUMP);
        mark("R_LAUNCH");
        cam(new float[] {104, 5.6f, 0.6f, 1.4f});
        // Up after them once they start to come down: the first air hit turns the jump into the air lock.
        film(12);
        // (The player's own client keeps falling in real time between two filmed ticks, which would drop them out of the air lock.)
        act((p, d) -> p.setNoGravity(true));
        for (int i = 0; i < 40 && (heightAbove() > 3.6 || !falling()); i++) film(1);
        mark("R_AIR");
        cam(new float[] {76, 4.8f, 0.2f, 1.2f});
        ctx.runOnClient(mc -> mc.player.setXRot(-55));
        // (The top of a jump: a key press doesn't lift the player while the game is stepped a tick at a time.)
        act((p, d) -> {
            if (d == null) return;
            // (Right under them and aimed at them: out of the air lock's reach the swing only meets air.)
            Vec3 way = d.position().subtract(p.position()).multiply(1, 0, 1).normalize();
            Vec3 at = d.position().subtract(way.scale(1.7));
            Vec3 to = d.getBoundingBox().getCenter().subtract(at.x, p.getY() + 1.25 + p.getEyeHeight(), at.z);
            float pitch = (float) -Math.toDegrees(Math.atan2(to.y, to.horizontalDistance()));
            p.teleportTo(p.level(), at.x, p.getY() + 1.25, at.z, java.util.Set.of(), p.getYRot(), pitch, false);
            p.setOnGround(false);
            // (In the same step, or the client's own idea of where it stands can put them back on the ground first.)
            MeleeSystem.light(p, Casters.get(p), MeleeInputPayload.FLAG_AIRBORNE, d.getId());
            if (!dev.rick.jjk.core.combat.melee.MeleeAirLock.locked(Casters.get(p))) refused.append("R_AIR: no air lock, " + d.getBoundingBox().getCenter().distanceTo(p.getEyePosition()) + " away, ground " + d.onGround() + "\n");
        });
        for (int i = 0; i < 4; i++) {
            if (i == 3) act((p, d) -> {
                if (!dev.rick.jjk.core.combat.melee.MeleeAirLock.locked(Casters.get(p))) refused.append("R_AIR: let go before the slam\n");
            });
            if (i > 0) light(MeleeInputPayload.FLAG_AIRBORNE);
            if (i == 3) act((p, d) -> p.setNoGravity(false));
            film(i == 3 ? 26 : 7);
        }
        ctx.runOnClient(mc -> mc.player.setXRot(0));
        both(0);
    }

    private boolean falling() {
        return server.computeOnServer(s -> {
            Entity d = nearestDummy(hero(s));
            return d == null || d.getDeltaMovement().y < 0;
        });
    }

    /** Pick-ups the narration asked for: the whole ground chain, a plain punch, and Miwa's sword work. */
    private void pickups() {
        cast("yuji", "hakari", DAY);
        field(2.4);
        freeze();
        mark("R_CHAIN");
        both(0.5f);
        cam(new float[] {292, 4.6f, 0.2f, 1.2f});
        film(3);
        for (int i = 0; i < 4; i++) {
            light(0);
            film(i == 3 ? 24 : 7);
        }
        unfreeze();
        clearDummies();
        FilmSkins.dummy = "gojo";
        cmd("time set " + NIGHT);
        field(3);
        ctx.waitTicks(30);
        freeze();
        mark("R_PUNCH");
        both(0.5f);
        cam(new float[] {70, 4.4f, 0.3f, 1.3f});
        film(3);
        tap(AbilitySlot.SKILL_3);
        film(38);
        unfreeze();
        clearDummies();
        cast("miwa", "sukuna", DUSK);
        field(2.4);
        ctx.waitTicks(10);
        freeze();
        mark("R_BLADE");
        both(0.5f);
        cam(new float[] {62, 4.2f, 0.1f, 1.1f});
        film(3);
        for (int i = 0; i < 4; i++) {
            light(0);
            film(i == 3 ? 22 : 7);
        }
        both(0);
    }

    // --- Gojo ---

    private void gojoBasics() {
        cast("gojo", "sukuna", DAY);
        field(9);
        freeze();
        mark("R_BLUE");
        both(0.5f);
        cam(new float[] {58, 6.2f, 0.8f, 3f});
        film(3);
        tap(AbilitySlot.SKILL_1);
        filmCast(60, 6);
        field(6);
        freeze();
        mark("R_RED");
        both(0.45f);
        cam(new float[] {104, 6.2f, 0.4f, 2.6f});
        film(3);
        tap(AbilitySlot.SKILL_2);
        filmCast(50, 14);
        cmd("time set " + DUSK);
        field(6);
        unfreeze();
        clearDummies();
        ctx.waitTicks(24);
        freeze();
        mark("R_SIXEYES");
        float[] low = {166, 4.0f, 0.2f, 0.3f};
        cam(low);
        film(3);
        tap(AbilitySlot.ULTIMATE);
        move(low, new float[] {178, 2.1f, 0.55f, 0.15f}, 44);
    }

    private void purple() {
        cast("gojo", "sukuna", DUSK);
        // From in front of him first (the opening of the video), then from behind him.
        for (boolean front : new boolean[] {true, false}) {
            field(15);
            awaken();
            ctx.waitTicks(30);
            square(15);
            freeze();
            mark(front ? "R_PURPLE_FRONT" : "R_PURPLE");
            float[] a = front ? new float[] {150, 5.6f, 0.4f, 1.2f} : new float[] {26, 6.4f, 1.0f, 3.2f};
            float[] b = front ? new float[] {138, 3.7f, 0.2f, 0.7f} : new float[] {48, 8.2f, 1.7f, 5f};
            cam(a);
            film(2);
            tap(AbilitySlot.SKILL_3);
            move(a, b, front ? 34 : 40);
            filmCast(60, front ? 22 : 44);
        }
        mark("R_RESTORE");
        cam(new float[] {40, 11f, 4.2f, 9f});
        film(10);
        cmd("execute as @a run jjk restore now");
        film(28);
    }

    // --- Yuji, and who lives in him ---

    /** The opponent squarely ahead once the player's turn has settled, then their health to check the hit with. */
    private void line(double ahead) {
        ctx.waitTicks(10);
        square(ahead);
        act((p, d) -> before = d.getHealth());
        freeze();
    }

    private void mustHit(String shot) {
        act((p, d) -> {
            if (d != null && d.getHealth() >= before) refused.append(shot).append(": missed\n");
        });
    }

    private float before;

    private void flash() {
        flashShot();
        awakenings();
    }

    private void flashShot() {
        cast("yuji", "gojo", NIGHT);
        target(2.6);
        line(2.6);
        mark("R_DIVERGENT");
        both(0.5f);
        cam(new float[] {104, 4.4f, 0.3f, 1.4f});
        film(6);
        tap(AbilitySlot.SKILL_3);
        film(6);
        tap(AbilitySlot.SKILL_3);
        film(2);
        slowly("R_FLASH", 9, 5);
        film(24);
        mustHit("R_FLASH");
    }

    private void awakenings() {
        cmd("time set " + DUSK);
        field(6);
        unfreeze();
        clearDummies();
        ctx.waitTicks(24);
        freeze();
        mark("R_SUKUNA");
        float[] low = {164, 3.8f, 0.2f, 0.3f};
        cam(low);
        film(3);
        tap(AbilitySlot.ULTIMATE);
        move(low, new float[] {178, 2.0f, 0.6f, 0.15f}, 56);
        FilmSkins.hero = "sukuna";
        for (AbilitySlot slot : new AbilitySlot[] {AbilitySlot.SKILL_1, AbilitySlot.SKILL_5}) {
            target(slot == AbilitySlot.SKILL_1 ? 6 : 3);
            awaken();
            ctx.waitTicks(40);
            freeze();
            mark(slot == AbilitySlot.SKILL_1 ? "R_DISMANTLE" : "R_CLEAVE");
            both(0.5f);
            cam(slot == AbilitySlot.SKILL_1 ? new float[] {64, 5.4f, 0.6f, 2.6f} : new float[] {112, 5f, 0.5f, 1.4f});
            film(3);
            tap(slot);
            filmCast(50, 10);
        }
    }

    private void open() {
        cast("yuji", "gojo", DUSK);
        FilmSkins.hero = "sukuna";
        field(14);
        awaken();
        ctx.waitTicks(40);
        square(14);
        freeze();
        mark("R_OPEN");
        float[] a = {152, 4.2f, 0.3f, 0.6f}, b = {58, 9f, 2.6f, 5f};
        cam(a);
        film(2);
        tap(AbilitySlot.SKILL_2);
        film(24);
        mark("R_OPEN_FIRE");
        both(0.4f);
        cam(b);
        film(70);
        both(0);
    }

    // --- Hakari ---

    private void gamble() {
        FilmSkins.hero = "hakari";
        FilmSkins.dummy = "ryu";
        showcase("hakari", "IDLE DEATH GAMBLE", HAKARI, 2);
        unfreeze();
        cmd("execute as @a run jjk domain cancel all");
        ctx.waitTicks(40);
        feverShot();
    }

    private void feverShot() {
        cast("hakari", "ryu", DUSK);
        target(3.2);
        line(3.2);
        act((p, d) -> dev.rick.jjk.core.anim.Anim.play(p, "jackpot"));
        mark("R_FEVER");
        both(0.5f);
        cam(new float[] {108, 5f, 0.5f, 1.4f});
        film(3);
        tap(AbilitySlot.SKILL_4);
        filmCast(80, 12);
        mustHit("R_FEVER");
    }

    // --- Yuta and Rika ---

    private void rika() {
        cast("yuta", "hakari", DUSK);
        field(5.5);
        freeze();
        mark("R_RIKA");
        cam(new float[] {150, 6.4f, 0.5f, 0.6f});
        film(3);
        tap(AbilitySlot.SKILL_5);
        film(34);
        tap(AbilitySlot.SKILL_5);
        film(6);
        mark("R_SMASH");
        both(0.4f);
        cam(new float[] {74, 8f, 1.2f, 3f});
        tap(AbilitySlot.SKILL_1);
        film(40);
        act((p, d) -> d.teleportTo(p.getX() + p.getLookAngle().x * 4, p.getY(), p.getZ() + p.getLookAngle().z * 4));
        mark("R_HAYMAKER");
        both(0.4f);
        cam(new float[] {112, 8f, 0.9f, 2f});
        tap(AbilitySlot.SKILL_3);
        film(44);
    }

    private void trueLove() {
        cast("yuta", "sukuna", DUSK);
        field(20);
        awaken();
        ctx.waitTicks(40);
        tap(AbilitySlot.SKILL_5);
        ctx.waitTicks(30);
        freeze();
        mark("R_LOVE");
        cam(new float[] {146, 8.5f, 0.6f, 1.2f});
        film(2);
        tap(AbilitySlot.SKILL_3);
        film(48);
        mark("R_LOVE_FIRE");
        cam(new float[] {60, 12.5f, 3.2f, 7f});
        film(46);
    }

    // --- Ryu ---

    private void wheel() {
        cast("ryu", "yuji", DAY);
        field(8);
        freeze();
        mark("R_WHEEL");
        both(0.5f);
        cam(new float[] {80, 6f, 0.7f, 1.6f});
        film(3);
        tap(AbilitySlot.SKILL_3);
        film(36);
    }

    private void lastDrop() {
        cast("ryu", "gojo", DUSK);
        field(20);
        freeze();
        mark("R_DROP");
        float[] a = {-144, 4.2f, 0.1f, 0.5f}, b = {-150, 3.0f, 0.2f, 0.4f};
        cam(a);
        film(2);
        tap(AbilitySlot.ULTIMATE);
        move(a, b, 34);
        mark("R_DROP_FIRE");
        cam(new float[] {34, 9.5f, 2.6f, 6f});
        film(56);
    }

    // --- Miwa ---

    @Override
    protected void dark() {
        unseen();
        lastWalk();
    }

    private void unseen() {
        cast("miwa", "sukuna", DUSK);
        field(7);
        ctx.waitTicks(30);
        line(7);
        mark("R_DARK");
        cam(new float[] {24, 5.2f, 1.7f, 3.4f});
        gauges(false);
        film(2);
        tap(AbilitySlot.SKILL_5);
        film(26);
        for (int i = 0; i < 3; i++) {
            walk(14);
            film(12);
        }
        gauges(true);
    }

    private void lastWalk() {
        cast("miwa", "sukuna", DUSK);
        // The ultimate: the wait, and the one swing.
        field(9);
        ctx.waitTicks(30);
        fullMeter();
        tap(AbilitySlot.ULTIMATE);
        ctx.waitTicks(34);
        act((p, d) -> MiwaState.of(p).absSince -= 70);
        ShowcaseCamera.cinematics = true;
        freeze();
        mark("R_WALK");
        cam(new float[] {60, 7f, 1.6f, 4f});
        gauges(false);
        film(2);
        film(24);
        tap(AbilitySlot.ULTIMATE);
        film(90);
        gauges(true);
        ShowcaseCamera.cinematics = false;
    }

    /** Her darkness is part of the picture, so the overlays are drawn; the bars and icons aren't. */
    private void gauges(boolean off) {
        hud(!off);
        ctx.runOnClient(mc -> dev.rick.jjk.config.JJKConfig.get().client.showHud = off);
        FilmSkins.hideBars = !off;
    }

    private void deflect() {
        cast("miwa", "ryu", DUSK);
        field(15);
        ctx.waitTicks(30);
        fullMeter();
        act((p, d) -> {
            CharacterService.assign(d, Characters.get("ryu"));
            d.setNoAi(true);
            Casters.get(d).setNoCost(true);
            ClashAim.at(d, p);
        });
        ctx.waitTicks(4);
        freeze();
        mark("R_DEFLECT");
        cam(new float[] {40, 8.5f, 2.2f, 4.6f});
        act((p, d) -> Casters.get(d).input(AbilitySlot.ULTIMATE, true, 0, 0, p));
        ctx.waitTicks(1);
        int fires = dev.rick.jjk.config.JJKConfig.get().ryu.eldCharge;
        cmd("tick step " + Math.max(1, fires - 26));
        ctx.waitTicks(Math.max(10, fires));
        film(8);
        tap(AbilitySlot.ULTIMATE);
        film(84);
    }

    // --- Clashes ---

    private void beams() {
        cast("yuta", "ryu", DUSK);
        field(16);
        awaken();
        ctx.waitTicks(40);
        act((p, d) -> {
            CharacterService.assign(d, Characters.get("ryu"));
            Casters.get(d).setNoCost(true);
            Casters.get(d).setAwakening(Casters.get(d).maxAwakening());
        });
        ctx.waitTicks(10);
        square(16);
        freeze();
        mark("R_BEAMS_START");
        cam(new float[] {30, 8f, 2.2f, 6f});
        act((p, d) -> {
            if (!Casters.get(d).input(AbilitySlot.ULTIMATE, true, 0, 0, null)) refused.append("R_BEAMS ryu ").append(Casters.get(d).lastRefusal).append('\n');
            if (!BeamClashManager.tryCounter(Casters.get(p))) refused.append("R_BEAMS counter ").append(BeamClashManager.lastMiss).append('\n');
        });
        int held = 0;
        for (int t = 0; t < 130 && held < 1; t++) {
            film(1);
            if (ctx.computeOnClient(mc -> BeamClashClient.mine() != null && BeamClashClient.mine().phase == BeamClashClient.INTRO)) held++;
        }
        mark("R_BEAMS");
        for (int t = 0; t < 110; t++) {
            // (Round them slowly: the struggle seen from both sides of the line.)
            ShowcaseCamera.set(64 + t * 0.35f, 15f - t * 0.02f, 3.2f, 8f);
            film(1);
        }
    }

    private void clashShort() {
        FilmSkins.hero = "gojo";
        FilmSkins.dummy = "sukuna";
        cmd("time set " + DUSK);
        stage("gojo");
        rival("yuji", 12, true, 0.8f);
        characterOf = "yuji";
        ctx.waitTicks(8);
        freeze();
        mark("R_CLASH_FACE");
        cam(new float[] {80, 8f, 0.6f, 6f});
        film(14);
        mark("R_CLASH_OPEN");
        openDomain(false);
        cam(new float[] {12, 8f, 1.6f, 8f});
        film(12);
        in.pressKey(key("key.jjk.ultimate"));
        film(3);
        server.runOnServer(s -> {
            var p = hero(s);
            if (dev.rick.jjk.core.domain.DomainManager.ownedBy(p) == null) dev.rick.jjk.core.domain.DomainCounter.tryCounter(Casters.get(p));
        });
        cam(new float[] {200, 4.5f, 1f, 0f});
        film(21);
        cam(new float[] {90, 12f, 3.5f, 6f});
        film(50);
        mark("R_CLASH_FIGHT");
        for (int i = 0; i < 170 && ctx.computeOnClient(mc -> ClashClient.view() != null); i++) film(1);
        unfreeze();
        cmd("execute as @a run jjk domain cancel all");
        ctx.waitTicks(60);
    }

    private void domainShorts() {
        String[][] all = {{"yuji", "gojo", "1"}};    // (The others are in the older showcase's "domains" scene.)
        for (String[] d : all) {
            FilmSkins.hero = d[0].equals("yuji") ? "sukuna" : d[0];
            FilmSkins.dummy = d[1];
            cmd("time set " + DUSK);
            showcase(d[0], "", GOJO, Integer.parseInt(d[2]));
        }
        unfreeze();
        cmd("execute as @a run jjk domain cancel all");
        ctx.waitTicks(40);
    }

    /** The thumbnail's plates: each of them alone, close, lit by their own technique. */
    private void poster() {
        for (String who : new String[] {"gojo", "yuji"}) {
            cast(who, "none", DUSK);
            if (who.equals("yuji")) FilmSkins.hero = "sukuna";
            field(14);
            unfreeze();
            clearDummies();
            awaken();
            ctx.waitTicks(40);
            freeze();
            mark("R_POSTER_" + who.toUpperCase(java.util.Locale.ROOT));
            cam(new float[] {who.equals("gojo") ? 142 : -142, 2.7f, -0.1f, 0.35f});
            film(2);
            tap(who.equals("gojo") ? AbilitySlot.SKILL_3 : AbilitySlot.SKILL_2);
            film(44);
        }
    }
}
