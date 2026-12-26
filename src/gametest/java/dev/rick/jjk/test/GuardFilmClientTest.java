package dev.rick.jjk.test;

import dev.rick.jjk.client.anim.ClientAnimations;
import dev.rick.jjk.client.anim.Recoil;
import dev.rick.jjk.core.ability.AbilitySlot;
import dev.rick.jjk.core.ability.Casters;
import dev.rick.jjk.core.combat.AttackTag;
import dev.rick.jjk.core.combat.Combat;
import dev.rick.jjk.core.combat.Hit;
import dev.rick.jjk.core.combat.HitResolver;
import dev.rick.jjk.core.combat.Knockback;
import dev.rick.jjk.registry.ModEntities;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.client.CameraType;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;

/**
 * Every fighter's guard, in photo bursts: blows from the left, the right and straight on, light and heavy, a perfect
 * block, a worn guard, a broken one, and hits that get through; and checks that each moved the body the way it should.
 * {@code JJK_GUARDS} picks the fighters (and "hits"). Opt-in: a recorder, not in the default client test list.
 */
public class GuardFilmClientTest extends DomainCinematicClientTest {
    private final List<String> wrong = new ArrayList<>();

    @Override
    public void runTest(ClientGameTestContext context) {
        ctx = context;
        try (TestSingleplayerContext sp = ctx.worldBuilder().create()) {
            server = sp.getServer();
            in = ctx.getInput();
            in.resizeWindow(960, 720);
            ctx.runOnClient(mc -> {
                mc.options.fov().set(60);
                mc.options.fovEffectScale().set(0.0);
            });
            cmd("time set noon");
            cmd("gamerule advance_time false");
            cmd("gamerule send_command_feedback false");
            cmd("weather clear");
            ctx.waitTicks(20);
            cmd("execute as @a at @s run fill ~-8 ~-1 ~-8 ~12 ~-1 ~8 smooth_stone");
            cmd("execute as @a at @s run fill ~-8 ~ ~-8 ~12 ~8 ~8 air");
            cmd("execute as @a at @s run tp @s ~ ~ ~ -90 0");
            cmd("execute as @a at @s run summon jjk:training_dummy ~9 ~ ~ {NoAI:1b,Rotation:[90f,0f]}");
            ctx.runOnClient(mc -> mc.options.setCameraType(CameraType.THIRD_PERSON_BACK));
            hud(false);
            sub = 1;
            for (String who : System.getenv().getOrDefault("JJK_GUARDS", "yuji sukuna hakari ryu yuta katana gojo miwa hits").trim().split("\\s+")) {
                if (who.equals("hits")) hits();
                else guard(who);
            }
            save();
            cmd("tick unfreeze");
            if (!wrong.isEmpty()) throw new AssertionError("guards: " + wrong);
        }
    }

    private void guard(String who) {
        cmd("jjk character " + (who.equals("katana") ? "yuta" : who.equals("nobody") || who.equals("sukuna") ? "yuji" : who) + " @a");
        ctx.waitTicks(10);
        ShowcaseCamera.set(150, 2.6f, 0.25f, 0f);
        String clip = who.equals("katana") ? "yuta_guard_katana" : who.equals("miwa") ? "miwa_guard" : "guard_" + who;
        up(who);
        freeze();
        shot(who, "UP", 3);
        cmd("tick unfreeze");
        ctx.waitTicks(20);
        expect(clip, who + " up");
        float[] left = blow(who, "LEFT", 80, 20, 1, 5), right = blow(who, "RIGHT", -80, 20, 1, 5), front = blow(who, "FRONT", 0, 6, 1, 3), heavy = blow(who, "HEAVY", 0, 26, 2, 5);
        if (left[1] <= 0 || left[0] >= 0) wrong.add(who + ": a blow from the left drove them " + java.util.Arrays.toString(left));
        if (right[1] >= 0 || right[0] <= 0) wrong.add(who + ": a blow from the right drove them " + java.util.Arrays.toString(right));
        if (front[2] >= 0 || heavy[2] >= front[2]) wrong.add(who + ": front " + front[2] + ", heavy " + heavy[2]);
        ctx.waitTicks(10);
        shot(who, "WORN", 1);
        // Walking with it up (sideways to where they face).
        in.holdKey(o -> o.keyLeft);
        ctx.waitTicks(6);
        for (int i = 0; i < 4; i++) {
            shot(who, "WALK", 1);
            ctx.waitTicks(1);
        }
        in.releaseKey(o -> o.keyLeft);
        release();
        ctx.waitTicks(14);
        for (int side : new int[] {60, -60}) {
            up(who);
            ctx.waitTicks(2);
            hit(side, 12, 1, false);
            ctx.waitTicks(1);
            freeze();
            expect(clip + (side > 0 ? "_parry_l" : "_parry_r"), who + " parry");
            shot(who, side > 0 ? "PARRY_L" : "PARRY_R", 3);
            cmd("tick unfreeze");
            release();
            ctx.waitTicks(25);
        }
        up(who);
        ctx.waitTicks(12);
        hit(0, 20, 1, true);
        ctx.waitTicks(1);
        freeze();
        shot(who, "BROKEN", 6);
        cmd("tick unfreeze");
        release();
        ctx.waitTicks(50);
    }

    /** Hits with nothing to stop them, one after another, from round about. */
    private void hits() {
        cmd("jjk character yuji @a");
        ctx.waitTicks(10);
        ShowcaseCamera.set(150, 2.7f, 0.25f, 0f);
        int[][] blows = {{0, 12}, {0, 12}, {0, 12}, {45, 12}, {-45, 12}, {90, 12}, {135, 12}, {0, 24}};
        for (int[] b : blows) {
            hit(b[0], b[1], 1, false);
            ctx.waitTicks(1);
            freeze();
            shot("hits", b[0] + "x" + b[1], 5);
            cmd("tick unfreeze");
            ctx.waitTicks(45);
        }
    }

    private float[] blow(String who, String name, float side, int stun, int wear, int frames) {
        hit(side, stun, wear, false);
        ctx.waitTicks(1);
        freeze();
        float[] far = new float[4];
        for (int i = 0; i < frames; i++) {
            shot(who, name, 1);
            float[] s = ctx.computeOnClient(mc -> Recoil.state(mc.player.getId()));
            for (int k = 0; k < 3; k++) if (Math.abs(s[k]) > Math.abs(far[k])) far[k] = s[k];
        }
        cmd("tick unfreeze");
        ctx.waitTicks(16);
        return far;
    }

    private void shot(String who, String name, int ticks) {
        section((who + "_" + name).toUpperCase() + ";;;;0.5");
        film(ticks);
    }

    private void expect(String clip, String when) {
        String got = ctx.computeOnClient(mc -> ClientAnimations.current(mc.player.getId()));
        if (!clip.equals(got)) wrong.add(when + ": " + got + " (want " + clip + ")");
    }

    private void up(String who) {
        server.runOnServer(s -> {
            ServerPlayer p = s.getPlayerList().getPlayers().getFirst();
            p.setHealth(p.getMaxHealth());
            if (who.equals("katana")) dev.rick.jjk.core.combat.Statuses.apply(p, dev.rick.jjk.core.combat.CombatStatus.KATANA, 400);
            if (who.equals("sukuna")) dev.rick.jjk.core.combat.Statuses.apply(p, dev.rick.jjk.core.combat.CombatStatus.SUKUNA, 400);
            if (!Casters.get(p).input(AbilitySlot.GUARD, true, 0, 0, null)) wrong.add(who + ": no guard (" + Casters.get(p).lastRefusal + ")");
        });
    }

    private void release() {
        server.runOnServer(s -> Casters.get(s.getPlayerList().getPlayers().getFirst()).input(AbilitySlot.GUARD, false, 0, 0, null));
    }

    /** A blow from {@code side} degrees round them (0 in front, positive on their left). */
    private void hit(float side, int stun, int wear, boolean breaks) {
        server.runOnServer(s -> {
            ServerPlayer p = s.getPlayerList().getPlayers().getFirst();
            LivingEntity d = (LivingEntity) p.level().getEntities(p, new AABB(p.blockPosition()).inflate(14), e -> e.getType() == ModEntities.TRAINING_DUMMY).getFirst();
            // (They face east: their left is north.)
            double a = Math.toRadians(side);
            Vec3 at = p.getBoundingBox().getCenter().add(new Vec3(Math.cos(a), 0, -Math.sin(a)).scale(1.5));
            Hit.Builder b = Hit.builder(d, "guard_film").damage(0.01f).knockback(Knockback.NONE).hitstun(stun).guardDamage(wear).tag(AttackTag.MELEE).origin(at);
            if (breaks) b.tag(AttackTag.GUARD_BREAK);
            HitResolver.resolve(b.build(), p);
        });
    }
}
