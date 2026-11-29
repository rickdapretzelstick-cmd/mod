package dev.rick.jjk.test;

import dev.rick.jjk.core.ability.AbilitySlot;
import dev.rick.jjk.core.utility.Utilities;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.client.CameraType;
import net.minecraft.server.level.ServerPlayer;

/**
 * Films Gojo's cinematic item grab in first person (docs/GOJO_ITEM_GRAB_PROMPT.md), frame by frame with the game frozen,
 * to check the arm reaching, the items flying in and hanging, the sweep closing on them and the pocket. Opt-in: a
 * recorder, not in the default client test list.
 */
public class GojoGrabFilmClientTest extends DomainCinematicClientTest {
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
            cmd("jjk character gojo @a");
            ctx.waitTicks(30);
            cmd("execute as @a at @s run fill ~-4 ~-1 ~-4 ~10 ~-1 ~4 smooth_stone");
            cmd("execute as @a at @s run fill ~-4 ~ ~-4 ~10 ~5 ~4 air");
            cmd("execute as @a at @s run tp @s ~ ~ ~ -90 12");
            ctx.waitTicks(10);
            // Three things on the floor ahead of him.
            cmd("execute as @a at @s run summon item ^-0.6 ^ ^5 {Item:{id:\"minecraft:diamond\",count:1},PickupDelay:40}");
            cmd("execute as @a at @s run summon item ^0.7 ^ ^6 {Item:{id:\"minecraft:golden_apple\",count:1},PickupDelay:40}");
            cmd("execute as @a at @s run summon item ^0 ^ ^7.5 {Item:{id:\"minecraft:ender_pearl\",count:1},PickupDelay:40}");
            ctx.runOnClient(mc -> {
                mc.options.setCameraType(CameraType.FIRST_PERSON);
                dev.rick.jjk.client.CombatMode.set(false);
            });
            // (The HUD stays on: hiding it hides the first-person hand too.)
            ctx.waitTicks(20);
            sub = 3;
            freeze();
            section("STILL;;;;1");
            film(8);
            section("PULL;;;;1");
            server.runOnServer(s -> {
                ServerPlayer p = s.getPlayerList().getPlayers().getFirst();
                Utilities.input(p, AbilitySlot.ULTIMATE.ordinal(), true);
            });
            // Released before the auto-snatch (15 ticks after the last item arrives), so the swipe is filmed below.
            film(22);
            String where = server.computeOnServer(s -> {
                ServerPlayer p = s.getPlayerList().getPlayers().getFirst();
                StringBuilder b = new StringBuilder("eye " + p.getEyePosition() + " look " + p.getLookAngle());
                for (var e : dev.rick.jjk.gojo.GojoUtilities.held(p)) b.append(" | ").append(e.getItem().getItem()).append(" at ").append(e.position().subtract(p.getEyePosition()));
                return b.toString();
            });
            System.out.println("[grab-film] " + where);
            // The swipe at twice the frames, to see its arc.
            sub = 6;
            section("SNATCH;;;;0.5");
            server.runOnServer(s -> {
                ServerPlayer p = s.getPlayerList().getPlayers().getFirst();
                Utilities.input(p, AbilitySlot.ULTIMATE.ordinal(), false);
            });
            film(26);
            save();
            cmd("tick unfreeze");
            int got = server.computeOnServer(s -> {
                ServerPlayer p = s.getPlayerList().getPlayers().getFirst();
                return p.getInventory().countItem(net.minecraft.world.item.Items.DIAMOND) + p.getInventory().countItem(net.minecraft.world.item.Items.GOLDEN_APPLE)
                        + p.getInventory().countItem(net.minecraft.world.item.Items.ENDER_PEARL);
            });
            if (got != 3) throw new AssertionError("pocketed " + got + " of 3 items");
        }
    }
}
