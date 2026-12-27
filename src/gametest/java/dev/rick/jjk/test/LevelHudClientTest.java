package dev.rick.jjk.test;

import dev.rick.jjk.progression.level.Levels;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;

/** What a levelled fighter sees: shut keys, the bar, a move opening. Opt-in: screenshots lv*.png. */
public class LevelHudClientTest implements FabricClientGameTest {
    @Override
    public void runTest(ClientGameTestContext ctx) {
        try (TestSingleplayerContext sp = ctx.worldBuilder().create()) {
            var server = sp.getServer();
            server.runCommand("time set noon");
            server.runCommand("gamemode survival @a");
            server.runCommand("jjk character gojo @a");
            ctx.waitTicks(20);
            server.runOnServer(s -> Levels.begin(s.getPlayerList().getPlayers().getFirst(), "gojo"));
            server.runOnServer(s -> Levels.gain(s.getPlayerList().getPlayers().getFirst(), 180));
            ctx.waitTicks(10);
            ctx.takeScreenshot("lv1_first_move");
            server.runOnServer(s -> Levels.gain(s.getPlayerList().getPlayers().getFirst(), 200));
            ctx.waitTicks(15);
            ctx.takeScreenshot("lv2_opened");
            server.runOnServer(s -> Levels.gain(s.getPlayerList().getPlayers().getFirst(), 100000));
            ctx.waitTicks(15);
            ctx.takeScreenshot("lv3_waiting_for_the_fight");
            server.runCommand("jjk level 6 @a");
            ctx.waitTicks(15);
            ctx.takeScreenshot("lv4_everything");
        }
    }
}
