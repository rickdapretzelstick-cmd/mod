package dev.rick.jjk.test;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.client.KeyMapping;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;

import java.util.Arrays;

/**
 * The utility kit through the real keys: in Vanilla Minecraft mode, Gojo's Special key (R) travels with Limitless to the
 * block he looks at. In Combat Mode the same key is the combat move, so the travel must not happen.
 */
public class UtilityClientTest implements FabricClientGameTest {
    @Override
    public void runTest(ClientGameTestContext ctx) {
        try (TestSingleplayerContext sp = ctx.worldBuilder().create()) {
            TestServerContext server = sp.getServer();
            server.runCommand("time set noon");
            server.runCommand("gamemode survival @a");
            server.runCommand("jjk character gojo @a");
            ctx.waitTicks(20);
            // Flat stone ahead, 8 blocks out, looked at from where he stands.
            server.runCommand("execute as @a at @s run fill ~-2 ~-1 ~-2 ~12 ~-1 ~2 stone");
            server.runCommand("execute as @a at @s run fill ~-2 ~ ~-2 ~12 ~4 ~2 air");
            server.runCommand("execute as @a at @s run tp @s ~ ~ ~ -90 30");
            ctx.waitTicks(10);
            KeyMapping r = ctx.computeOnClient(mc -> Arrays.stream(mc.options.keyMappings).filter(k -> k.getName().equals("key.jjk.skill_5")).findFirst().orElseThrow());

            // Combat Mode (the default): R is Limitless, which with nobody in front does nothing like a travel.
            Vec3 start = server.computeOnServer(s -> s.getPlayerList().getPlayers().getFirst().position());
            ctx.getInput().pressKey(r);
            ctx.waitTicks(10);
            Vec3 after = server.computeOnServer(s -> s.getPlayerList().getPlayers().getFirst().position());
            if (after.distanceTo(start) > 1.5) throw new AssertionError("Combat Mode: R travelled (" + start + " -> " + after + ")");

            // Vanilla mode: the same key travels.
            ctx.runOnClient(mc -> dev.rick.jjk.client.CombatMode.set(false));
            ctx.waitTicks(10);
            server.runCommand("execute as @a run jjk reset");
            ctx.waitTicks(30);
            Vec3 before = server.computeOnServer(s -> s.getPlayerList().getPlayers().getFirst().position());
            ctx.getInput().pressKey(r);
            ctx.waitTicks(10);
            Vec3 moved = server.computeOnServer(s -> {
                ServerPlayer p = s.getPlayerList().getPlayers().getFirst();
                return p.position();
            });
            if (moved.distanceTo(before) < 2) throw new AssertionError("Vanilla mode: R didn't travel (" + before + " -> " + moved + ")");
            ctx.runOnClient(mc -> dev.rick.jjk.client.CombatMode.set(true));
        }
    }
}
