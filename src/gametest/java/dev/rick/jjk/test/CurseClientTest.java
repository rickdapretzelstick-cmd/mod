package dev.rick.jjk.test;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;

import java.util.List;

/**
 * The curses, to be looked at: Ko-Guy in a passage of a station, by himself and beside the Finger Bearer. Opt-in: pictures in
 * build/run/clientGameTest/screenshots as curse_*.png.
 */
public class CurseClientTest implements FabricClientGameTest {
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
                    "summon jjk:ko_guy 0 100 0 {NoAI:1b,Rotation:[0f,0f]}")) server.runCommand(c);
            ctx.runOnClient(mc -> {
                mc.options.fov().set(50);
                if (!mc.gui.hud.isHidden()) mc.gui.hud.toggle();
            });
            ctx.waitTicks(60);
            // (It looks from its eyes at what is 1.62 above the place it is told.)
            shot(ctx, server, "front", "0 99.9 5.6", "0 99.75 0");
            shot(ctx, server, "quarter", "3.3 99.3 4.3", "0 99.7 0");
            shot(ctx, server, "side", "5.8 99.7 -0.8", "0 99.65 -0.8");
            shot(ctx, server, "back", "-3.0 100.6 -4.8", "0 99.7 0");
            shot(ctx, server, "face", "0.5 100.5 2.9", "0 100.45 0.9");
            shot(ctx, server, "face_side", "2.0 100.5 2.1", "0 100.45 0.8");
            server.runCommand("tp @e[type=jjk:ko_guy] 1.0 100 0 0 0");
            server.runCommand("summon jjk:finger_bearer -1.5 100 0 {NoAI:1b,Rotation:[0f,0f]}");
            ctx.waitTicks(20);
            shot(ctx, server, "both", "0 99.7 5.6", "0 99.75 0");
            server.runCommand("kill @e[type=jjk:finger_bearer]");
            for (int i = 0; i < 6; i++) {
                ctx.waitTicks(23);
                shot(ctx, server, "alive" + i, "3.4 99.5 4.6", "1.0 99.75 0");
            }
        }
    }

    private static void shot(ClientGameTestContext ctx, TestServerContext server, String name, String from, String to) {
        server.runCommand("tp @a " + from + " facing " + to);
        ctx.waitTicks(6);
        ctx.takeScreenshot("curse_" + name);
    }
}
