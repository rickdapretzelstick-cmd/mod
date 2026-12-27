package dev.rick.jjk.test;

import dev.rick.jjk.client.ClientState;
import dev.rick.jjk.client.CombatMode;
import dev.rick.jjk.client.hud.HudShow;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;

/**
 * The combat HUD of every character, at rest and at moments of its entrance and exit; and that the switch itself plays them.
 * Opt-in: screenshots in build/run/clientGameTest/screenshots as hud_*.png.
 */
public class CombatHudClientTest implements FabricClientGameTest {
    private static final float[] IN = {0.12f, 0.25f, 0.4f, 0.55f, 0.7f, 0.85f}, OUT = {0.08f, 0.22f, 0.36f, 0.5f, 0.65f, 0.85f};

    @Override
    public void runTest(ClientGameTestContext ctx) {
        try (TestSingleplayerContext sp = ctx.worldBuilder().create()) {
            TestServerContext server = sp.getServer();
            server.runCommand("time set noon");
            server.runCommand("gamerule advance_time false");
            server.runCommand("gamemode survival @a");
            ctx.waitTicks(20);
            for (String who : dev.rick.jjk.core.character.Characters.ids()) {
                server.runCommand("jjk character " + who + " @a");
                ctx.waitFor(mc -> who.equals(ClientState.character));
                ctx.runOnClient(mc -> ClientState.awakening = ClientState.awakeningMax * 0.6f);
                hold(ctx, who, "in", IN);
                ctx.runOnClient(mc -> HudShow.hold = -1);
                ctx.waitFor(mc -> !HudShow.moving());
                ctx.takeScreenshot("hud_" + who + "_rest");

                // The switch: off, it is still there on its way out, and then it is gone.
                ctx.runOnClient(mc -> CombatMode.set(false));
                ctx.waitFor(mc -> HudShow.leaving());
                hold(ctx, who, "out", OUT);
                ctx.runOnClient(mc -> HudShow.hold = -1);
                ctx.waitFor(mc -> !HudShow.moving());
                ctx.takeScreenshot("hud_" + who + "_off");
                ctx.runOnClient(mc -> CombatMode.set(true));
                ctx.waitFor(mc -> HudShow.moving() && !HudShow.leaving());
                ctx.waitFor(mc -> !HudShow.moving());
            }
        } finally {
            ctx.runOnClient(mc -> {
                HudShow.hold = -1;
                CombatMode.set(true);
            });
        }
    }

    private static void hold(ClientGameTestContext ctx, String who, String way, float[] at) {
        for (int i = 0; i < at.length; i++) {
            float p = at[i];
            ctx.runOnClient(mc -> HudShow.hold = p);
            ctx.waitTick();
            ctx.takeScreenshot("hud_" + who + "_" + way + i);
        }
    }
}
