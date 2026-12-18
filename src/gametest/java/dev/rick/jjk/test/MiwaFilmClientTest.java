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
 * Films Miwa's overhauled moveset (docs/MIWA_MOVESET.md) from the side with real key presses, a frame every other tick:
 * Three-Beat Form, Piercing Advance, Crosscut Pursuit, then Batto Circle and, in it, Perfect Draw (on a dummy that steps
 * in, for the true draw), Rising Moon and Batto Rush. Opt-in (not in the default client test list). Frames land in
 * build/run/clientGameTest/screenshots as miwa_&lt;move&gt;_NN.
 */
public class MiwaFilmClientTest implements FabricClientGameTest {
    private static final double[] HOME = new double[3];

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
            KeyMapping k1 = key(ctx, "key.jjk.skill_1"), k2 = key(ctx, "key.jjk.skill_2"), k3 = key(ctx, "key.jjk.skill_3"),
                    k4 = key(ctx, "key.jjk.skill_4");
            String only = System.getProperty("jjk.miwa.only", "");
            character(ctx, server);
            side(ctx);

            if (only.isEmpty() || only.equals("beat")) {
                reset(ctx, server, 2.6);
                in.pressKey(k1);
                film(ctx, "miwa_beat", 22);
            }
            if (only.isEmpty() || only.equals("advance")) {
                reset(ctx, server, 4.5);
                in.pressKey(k3);
                film(ctx, "miwa_advance", 20);
            }
            if (only.isEmpty() || only.equals("crosscut")) {
                reset(ctx, server, 4.0);
                in.pressKey(k4);
                film(ctx, "miwa_crosscut", 24);
            }
            if (only.isEmpty() || only.equals("stance")) {
                reset(ctx, server, 7.0);
                in.pressKey(k2);
                film(ctx, "miwa_stance", 6);
                // The dummy steps into the circle; the draw is pressed as it does.
                server.runCommand("execute as @a at @s rotated ~ 0 run tp @e[type=jjk:training_dummy,limit=1,sort=nearest] ^ ^ ^2.6");
                ctx.waitTicks(2);
                in.pressKey(k1);
                film(ctx, "miwa_perfect", 20);
                ctx.waitTicks(10);
                server.runCommand("execute as @a at @s rotated ~ 0 run tp @e[type=jjk:training_dummy,limit=1,sort=nearest] ^ ^ ^2.4");
                ctx.waitTicks(4);
                in.pressKey(k3);
                film(ctx, "miwa_rising", 16);
                ctx.waitTicks(30);
                server.runCommand(String.format(java.util.Locale.ROOT, "tp @a %.2f %.2f %.2f 0 8", HOME[0], HOME[1], HOME[2]));
                server.runCommand("execute as @a at @s rotated ~ 0 run tp @e[type=jjk:training_dummy,limit=1,sort=nearest] ^ ^ ^4");
                ctx.waitTicks(6);
                in.pressKey(k4);
                film(ctx, "miwa_rush", 22);
            }
        }
    }

    /** A frame every other tick. */
    private static void film(ClientGameTestContext ctx, String name, int frames) {
        for (int i = 0; i < frames; i++) {
            ctx.waitTicks(2);
            ctx.takeScreenshot(String.format("%s_%02d", name, i));
        }
    }

    private static void character(ClientGameTestContext ctx, TestServerContext server) {
        server.runCommand("execute as @a run jjk character miwa");
        ctx.waitTicks(10);
        if (!ctx.computeOnClient(mc -> "miwa".equals(ClientState.character))) throw new AssertionError("became Miwa");
    }

    private static void side(ClientGameTestContext ctx) {
        ctx.runOnClient(mc -> {
            mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
            ShowcaseCamera.set(70, 7.5f, 2.0f, 2.0f);
        });
    }

    private static void reset(ClientGameTestContext ctx, TestServerContext server, double distance) {
        server.runCommand(String.format(java.util.Locale.ROOT, "tp @a %.2f %.2f %.2f 0 8", HOME[0], HOME[1], HOME[2]));
        server.runCommand("execute as @a run jjk restore now");
        server.runCommand("execute as @a at @s run kill @e[type=jjk:training_dummy,distance=..60]");
        server.runCommand("execute as @a at @s rotated ~ 0 run summon jjk:training_dummy ^ ^ ^" + distance);
        ctx.waitTicks(30);
    }

    private static KeyMapping key(ClientGameTestContext ctx, String name) {
        return ctx.computeOnClient(mc -> Arrays.stream(mc.options.keyMappings).filter(k -> k.getName().equals(name)).findFirst()
                .orElseThrow(() -> new AssertionError("missing key " + name)));
    }
}
