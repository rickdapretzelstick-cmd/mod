package dev.rick.jjk.test;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;

import java.util.List;

/**
 * The shaggy curse of Roppongi, to be looked at, by itself and beside Ko-Guy. Opt-in: pictures in
 * build/run/clientGameTest/screenshots as shaggy_*.png.
 */
public class ShaggyClientTest implements FabricClientGameTest {
    @Override
    public void runTest(ClientGameTestContext ctx) {
        try (TestSingleplayerContext sp = ctx.worldBuilder().create()) {
            TestServerContext server = sp.getServer();
            ctx.getInput().resizeWindow(1600, 1000);
            for (String c : List.of("time set midnight", "gamerule advance_time false", "gamerule spawn_mobs false", "gamemode spectator @a",
                    "fill -9 99 -14 9 107 14 minecraft:mud_bricks hollow", "fill -8 99 -13 8 99 13 minecraft:smooth_sandstone", "fill -8 100 -13 8 100 13 minecraft:air",
                    "fill -1 99 -13 -1 99 13 minecraft:orange_terracotta", "fill -8 107 -13 8 107 13 minecraft:light_gray_concrete",
                    "fill -4 106 -12 -4 106 12 minecraft:sea_lantern", "fill 4 106 -12 4 106 12 minecraft:sea_lantern", "fill -8 100 -13 8 100 -13 minecraft:polished_deepslate",
                    "fill -7 104 -12 7 104 12 minecraft:light[level=14]",
                    "summon jjk:shaggy 0 100 0 {NoAI:1b,Rotation:[0f,0f]}")) server.runCommand(c);
            ctx.runOnClient(mc -> {
                mc.options.fov().set(50);
                if (!mc.gui.hud.isHidden()) mc.gui.hud.toggle();
            });
            ctx.waitTicks(60);
            // (It looks from its eyes at what is 1.62 above the place it is told.)
            shot(ctx, server, "front", "0 99.45 3.9", "0 99.4 0");
            shot(ctx, server, "quarter", "2.9 99.5 3.6", "0 99.4 0");
            shot(ctx, server, "side", "4.6 99.5 0", "0 99.4 0");
            shot(ctx, server, "back", "-2.4 100.2 -3.9", "0 99.4 0");
            shot(ctx, server, "above", "-0.5 101.6 2.5", "0 99.4 0.3");
            shot(ctx, server, "face", "0.3 100.1 2.5", "0 100.0 0.4");
            server.runCommand("tp @e[type=jjk:shaggy] 1.0 100 0 0 0");
            server.runCommand("summon jjk:ko_guy -1.5 100 0 {NoAI:1b,Rotation:[0f,0f]}");
            ctx.waitTicks(20);
            shot(ctx, server, "both", "0 99.7 5.6", "0 99.75 0");
            server.runCommand("kill @e[type=jjk:ko_guy]");
            for (int i = 0; i < 8; i++) {
                ctx.waitTicks(23);
                shot(ctx, server, "alive" + i, "2.9 99.6 3.3", "1.0 99.45 0");
            }
        }
    }

    private static void shot(ClientGameTestContext ctx, TestServerContext server, String name, String from, String to) {
        server.runCommand("tp @a " + from + " facing " + to);
        ctx.waitTicks(6);
        ctx.takeScreenshot("shaggy_" + name);
    }
}
