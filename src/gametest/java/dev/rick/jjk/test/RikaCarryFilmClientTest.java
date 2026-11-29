package dev.rick.jjk.test;

import dev.rick.jjk.core.ability.AbilitySlot;
import dev.rick.jjk.core.utility.Utilities;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.client.CameraType;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

/**
 * Films Rika carrying a block (docs/RIKA_CARRY_PROMPT.md), frame by frame with the game frozen: she lifts a chest from
 * the floor ahead of Yuta, it flies into her arms, she holds it at his side, and puts it down where he looks. Opt-in: a
 * recorder, not in the default client test list.
 */
public class RikaCarryFilmClientTest extends DomainCinematicClientTest {
    @Override
    public void runTest(ClientGameTestContext context) {
        ctx = context;
        try (TestSingleplayerContext sp = ctx.worldBuilder().create()) {
            server = sp.getServer();
            in = ctx.getInput();
            in.resizeWindow(1280, 720);
            ctx.runOnClient(mc -> {
                mc.options.fov().set(70);
                mc.options.fovEffectScale().set(0.0);
            });
            cmd("time set noon");
            cmd("gamerule advance_time false");
            cmd("gamerule send_command_feedback false");
            cmd("weather clear");
            cmd("gamemode survival @a");
            cmd("jjk character yuta @a");
            ctx.waitTicks(30);
            cmd("execute as @a at @s run fill ~-8 ~-1 ~-8 ~12 ~-1 ~8 smooth_stone");
            cmd("execute as @a at @s run fill ~-8 ~ ~-8 ~12 ~8 ~8 air");
            cmd("execute as @a at @s run tp @s ~ ~ ~ -90 20");
            ctx.waitTicks(10);
            // A chest with something in it, five blocks ahead.
            cmd("execute as @a at @s run setblock ~5 ~ ~ chest[facing=west]{Items:[{Slot:4b,id:\"minecraft:diamond\",count:9}]}");
            ctx.runOnClient(mc -> {
                mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
                dev.rick.jjk.client.CombatMode.set(false);
            });
            server.runOnServer(s -> dev.rick.jjk.progression.tool.kit.CursedKits.setCombatMode(s.getPlayerList().getPlayers().getFirst(), false));
            ShowcaseCamera.set(70, 7.5f, 2.4f, 2.6f);
            hud(false);
            ctx.waitTicks(20);
            sub = 3;
            freeze();
            section("STILL;;;;1");
            film(6);
            section("LIFT;;;;1");
            press(5.0, 0.5, 0.0);
            film(30);
            section("CARRY;;;;1");
            film(8);
            // Close, from the front at his right: Rika holding it.
            ShowcaseCamera.set(118, 6.5f, 2.2f, 0.8f);
            section("CLOSE;;;;1");
            film(16);
            ShowcaseCamera.set(70, 7.5f, 2.4f, 2.6f);
            section("DOWN;;;;1");
            // Put down on the floor ahead and to the left.
            press(4.5, -0.001, -2.5);
            film(30);
            save();
            cmd("tick unfreeze");
        }
    }

    /** Yuta looks at the point (forward, up, right of his feet) and presses R. */
    private void press(double ahead, double up, double right) {
        server.runOnServer(s -> {
            ServerPlayer p = s.getPlayerList().getPlayers().getFirst();
            float yaw = p.getYRot() * Mth.DEG_TO_RAD;
            Vec3 fwd = new Vec3(-Mth.sin(yaw), 0, Mth.cos(yaw)), rt = new Vec3(-fwd.z, 0, fwd.x);
            Vec3 at = p.position().add(fwd.scale(ahead)).add(rt.scale(right)).add(0, up, 0);
            Vec3 d = at.subtract(p.getEyePosition());
            p.setXRot((float) -(Mth.atan2(d.y, Math.sqrt(d.x * d.x + d.z * d.z)) * Mth.RAD_TO_DEG));
            p.setYRot((float) (Mth.atan2(d.z, d.x) * Mth.RAD_TO_DEG) - 90f);
            Utilities.reset(p);
            Utilities.input(p, AbilitySlot.SKILL_5.ordinal(), true);
            System.out.println("[carry-film] carried " + dev.rick.jjk.yuta.RikaCarry.carried(p));
        });
    }
}
