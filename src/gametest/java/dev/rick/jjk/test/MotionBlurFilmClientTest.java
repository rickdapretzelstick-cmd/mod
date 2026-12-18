package dev.rick.jjk.test;

import dev.rick.jjk.client.ClientState;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.TestInput;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.client.CameraType;
import net.minecraft.client.KeyMapping;

import java.util.Arrays;

/**
 * Films the motion blur (client/render/MotionBlur) for judging the look: for every character the held M1 chain and a
 * forward dash from the side, then Gojo's Rapid Punches and Limitless, and a first-person dash for the screen streak.
 * Opt-in (not in the default client test list). Frames land in build/run/clientGameTest/screenshots as
 * mb_&lt;who&gt;_&lt;move&gt;_NN.
 */
public class MotionBlurFilmClientTest implements FabricClientGameTest {
    private static final double[] HOME = new double[3];
    private static final String[] WHO = {"gojo", "hakari", "yuji", "yuta", "ryu", "miwa"};

    @Override
    public void runTest(ClientGameTestContext ctx) {
        try (TestSingleplayerContext sp = ctx.worldBuilder().create()) {
            TestServerContext server = sp.getServer();
            server.runCommand("time set noon");
            server.runCommand("gamerule advance_time false");
            server.runCommand("weather clear");
            ctx.waitTicks(40);
            server.runCommand("execute as @a at @s run jjk arena");
            server.runCommand("execute as @a run jjk nocooldown true");
            server.runCommand("effect give @a minecraft:resistance infinite 4 true");
            server.runCommand("execute as @a at @s run tp @s ~ ~ ~ 0 8");
            ctx.waitTicks(30);
            double[] home = ctx.computeOnClient(mc -> new double[] {mc.player.getX(), mc.player.getY(), mc.player.getZ()});
            System.arraycopy(home, 0, HOME, 0, 3);
            TestInput in = ctx.getInput();
            KeyMapping dash = key(ctx, "key.jjk.dash"), s3 = key(ctx, "key.jjk.skill_3"), s5 = key(ctx, "key.jjk.skill_5");
            String only = System.getenv().getOrDefault("JJK_MB_ONLY", "");

            for (String who : WHO) {
                if (!only.isEmpty() && !only.equals(who)) continue;
                character(ctx, server, who);
                camera(ctx, true);
                // The M1 chain, held.
                dummy(ctx, server, 2.6);
                in.holdKey(o -> o.keyAttack);
                film(ctx, "mb_" + who + "_m1", 30);
                in.releaseKey(o -> o.keyAttack);
                ctx.waitTicks(30);
                // A dash forward, filmed from square to the side with the camera held still, so the body crosses the
                // frame and what it leaves behind is in clear view.
                dummy(ctx, server, 12);
                ctx.runOnClient(mc -> ShowcaseCamera.set(90, 7.0f, 1.4f, 1.5f));
                ctx.waitTicks(6);
                ctx.runOnClient(mc -> ShowcaseCamera.frozen = true);
                in.holdKey(o -> o.keyUp);
                in.pressKey(dash);
                film(ctx, "mb_" + who + "_dash", 12);
                in.releaseKey(o -> o.keyUp);
                ctx.runOnClient(mc -> ShowcaseCamera.frozen = false);
                camera(ctx, true);
                ctx.waitTicks(30);
                if (who.equals("gojo")) {
                    dummy(ctx, server, 2.6);
                    in.pressKey(s3);
                    film(ctx, "mb_gojo_rapid", 30);
                    ctx.waitTicks(40);
                    dummy(ctx, server, 8);
                    ctx.runOnClient(mc -> ShowcaseCamera.set(90, 8.0f, 1.6f, 3f));
                    ctx.waitTicks(6);
                    ctx.runOnClient(mc -> ShowcaseCamera.frozen = true);
                    in.pressKey(s5);
                    film(ctx, "mb_gojo_limitless", 16);
                    ctx.runOnClient(mc -> ShowcaseCamera.frozen = false);
                    camera(ctx, true);
                    ctx.waitTicks(30);
                    // First person: the screen streak on your own dash.
                    camera(ctx, false);
                    dummy(ctx, server, 9);
                    in.holdKey(o -> o.keyUp);
                    in.pressKey(dash);
                    film(ctx, "mb_gojo_fpdash", 8);
                    in.releaseKey(o -> o.keyUp);
                    ctx.waitTicks(30);
                }
            }
        }
    }

    private static void film(ClientGameTestContext ctx, String name, int frames) {
        for (int i = 0; i < frames; i++) {
            ctx.waitTick();
            ctx.takeScreenshot(String.format("%s_%02d", name, i));
        }
    }

    private static void character(ClientGameTestContext ctx, TestServerContext server, String who) {
        server.runCommand("execute as @a run jjk character " + who);
        ctx.waitTicks(10);
        if (!ctx.computeOnClient(mc -> who.equals(ClientState.character))) throw new AssertionError("became " + who);
    }

    private static void camera(ClientGameTestContext ctx, boolean side) {
        ctx.runOnClient(mc -> {
            mc.options.setCameraType(side ? CameraType.THIRD_PERSON_BACK : CameraType.FIRST_PERSON);
            if (side) ShowcaseCamera.set(70, 5.0f, 1.6f, 1.6f);
            else ShowcaseCamera.enabled = false;
        });
    }

    private static void dummy(ClientGameTestContext ctx, TestServerContext server, double distance) {
        server.runCommand(String.format(java.util.Locale.ROOT, "tp @a %.2f %.2f %.2f 0 8", HOME[0], HOME[1], HOME[2]));
        server.runCommand("execute as @a run jjk restore now");
        server.runCommand("execute as @a at @s run kill @e[type=jjk:training_dummy,distance=..60]");
        server.runCommand("execute as @a at @s rotated ~ 0 run summon jjk:training_dummy ^ ^ ^" + distance);
        ctx.waitTicks(16);
    }

    private static KeyMapping key(ClientGameTestContext ctx, String name) {
        return ctx.computeOnClient(mc -> Arrays.stream(mc.options.keyMappings).filter(k -> k.getName().equals(name)).findFirst()
                .orElseThrow(() -> new AssertionError("missing key " + name)));
    }
}
