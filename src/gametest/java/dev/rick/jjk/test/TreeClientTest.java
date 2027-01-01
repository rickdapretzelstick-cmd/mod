package dev.rick.jjk.test;

import dev.rick.jjk.client.ClientState;
import dev.rick.jjk.client.tree.TreeScreen;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;

import java.util.List;

/**
 * Every fighter's tree, at a few GUI scales, and one being learned on by hand in Survival and in Creative. Opt-in: pictures in
 * build/run/clientGameTest/screenshots as tree_*.png.
 */
public class TreeClientTest implements FabricClientGameTest {
    @Override
    public void runTest(ClientGameTestContext ctx) {
        try (TestSingleplayerContext sp = ctx.worldBuilder().create()) {
            TestServerContext server = sp.getServer();
            for (String c : List.of("time set noon", "gamerule advance_time false", "gamerule spawn_mobs false", "gamemode survival @a")) server.runCommand(c);
            ctx.waitTicks(20);
            size(ctx, 1280, 720, 2);
            for (String who : dev.rick.jjk.core.character.Characters.ids()) {
                be(ctx, server, who, 11);
                open(ctx);
                ctx.waitTicks(20);
                ctx.takeScreenshot("tree_" + who);
                close(ctx);
            }
            // By hand: a click is nothing, holding it down learns it, and the HUD has it.
            be(ctx, server, "yuji", 11);
            ctx.takeScreenshot("tree_hud_before");
            open(ctx);
            ctx.waitTicks(20);
            point(ctx, "divergent_fist");
            ctx.getInput().holdMouse(0);
            ctx.waitTicks(2);
            ctx.getInput().releaseMouse(0);
            ctx.waitTicks(10);
            check(ctx, "", "a click learned it");
            ctx.getInput().holdMouse(0);
            // (It goes by the clock on the wall, not by ticks.)
            long from = System.currentTimeMillis();
            while (System.currentTimeMillis() - from < 380) ctx.waitTick();
            ctx.takeScreenshot("tree_hold");
            ctx.waitFor(mc -> ClientState.abilityIn(dev.rick.jjk.core.ability.AbilitySlot.SKILL_3).equals("divergent_fist"), 100);
            ctx.getInput().releaseMouse(0);
            ctx.takeScreenshot("tree_learned");
            point(ctx, "yuji.awakening");
            ctx.waitTicks(20);
            ctx.takeScreenshot("tree_after");
            close(ctx);
            ctx.takeScreenshot("tree_hud_after");
            // In Creative the awakening, and all before it, for nothing.
            be(ctx, server, "gojo", 0);
            server.runCommand("gamemode creative @a");
            ctx.waitFor(mc -> mc.player.isCreative());
            open(ctx);
            ctx.waitTicks(20);
            point(ctx, "gojo.awakening");
            ctx.waitTicks(2);
            ctx.takeScreenshot("tree_creative");
            ctx.getInput().holdMouse(0);
            ctx.waitFor(mc -> ClientState.abilityIn(dev.rick.jjk.core.ability.AbilitySlot.ULTIMATE).equals("awaken"), 100);
            ctx.getInput().releaseMouse(0);
            ctx.waitTicks(20);
            ctx.takeScreenshot("tree_creative_after");
            // Start over.
            int w = ctx.computeOnClient(mc -> mc.getWindow().getGuiScaledWidth());
            cursor(ctx, w - 39, 28);
            ctx.getInput().holdMouse(0);
            ctx.waitTicks(1);
            ctx.getInput().releaseMouse(0);
            ctx.waitFor(mc -> ClientState.abilityIn(dev.rick.jjk.core.ability.AbilitySlot.ULTIMATE).isEmpty(), 100);
            // Another fighter's, by its tab, without becoming them: begun again, and one move taken.
            cursor(ctx, w / 2 + 52, 9);
            click(ctx);
            ctx.waitTicks(20);
            ctx.takeScreenshot("tree_other_all");
            cursor(ctx, w - 39, 28);
            click(ctx);
            ctx.waitFor(mc -> dev.rick.jjk.progression.tree.Trees.progress(mc.player, "ryu") != null, 100);
            point(ctx, "restyle");
            ctx.getInput().holdMouse(0);
            ctx.waitFor(mc -> dev.rick.jjk.progression.tree.Trees.progress(mc.player, "ryu").learned().contains("restyle"), 100);
            ctx.getInput().releaseMouse(0);
            ctx.waitTicks(20);
            ctx.takeScreenshot("tree_other");
            close(ctx);
            // Small and large.
            server.runCommand("gamemode survival @a");
            for (int[] s : new int[][] {{854, 480, 2}, {1280, 720, 3}, {1920, 1080, 4}, {1280, 720, 1}}) {
                size(ctx, s[0], s[1], s[2]);
                open(ctx);
                point(ctx, "red");
                ctx.waitTicks(20);
                ctx.takeScreenshot("tree_" + s[0] + "_" + s[2]);
                close(ctx);
            }
        }
    }

    private static void click(ClientGameTestContext ctx) {
        ctx.getInput().holdMouse(0);
        ctx.waitTicks(1);
        ctx.getInput().releaseMouse(0);
        ctx.waitTicks(1);
    }

    private static void check(ClientGameTestContext ctx, String is, String else_) {
        String got = ctx.computeOnClient(mc -> ClientState.abilityIn(dev.rick.jjk.core.ability.AbilitySlot.SKILL_3));
        if (!got.equals(is)) throw new AssertionError(else_ + ": " + got);
    }

    private static void be(ClientGameTestContext ctx, TestServerContext server, String who, int insight) {
        server.runCommand("jjk character " + who + " @a");
        ctx.waitFor(mc -> who.equals(ClientState.character));
        server.runCommand("execute as @a run jjk tree start " + insight);
        ctx.waitTicks(5);
        ctx.waitFor(mc -> !dev.rick.jjk.client.hud.HudShow.moving());
        ctx.runOnClient(mc -> mc.gui.hud.getChat().clearMessages(true));
    }

    private static void size(ClientGameTestContext ctx, int w, int h, int scale) {
        ctx.getInput().resizeWindow(w, h);
        ctx.runOnClient(mc -> {
            mc.options.guiScale().set(scale);
            mc.resizeGui();
        });
        ctx.waitTicks(3);
    }

    private static void open(ClientGameTestContext ctx) {
        ctx.runOnClient(mc -> mc.gui.setScreen(new TreeScreen()));
    }

    private static void close(ClientGameTestContext ctx) {
        ctx.runOnClient(mc -> mc.gui.setScreen(null));
        ctx.waitTicks(3);
    }

    private static void point(ClientGameTestContext ctx, String id) {
        int[] at = ctx.computeOnClient(mc -> ((TreeScreen) mc.gui.screen()).at(id));
        cursor(ctx, at[0], at[1]);
    }

    private static void cursor(ClientGameTestContext ctx, int x, int y) {
        double s = ctx.computeOnClient(mc -> (double) mc.getWindow().getGuiScale());
        ctx.getInput().setCursorPos(x * s, y * s);
        ctx.waitTicks(2);
    }
}
