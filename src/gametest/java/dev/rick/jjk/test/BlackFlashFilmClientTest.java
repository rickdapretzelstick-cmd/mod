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
 * Films both Black Flashes frame by frame, for judging the look: Yuta's Resolute Black Flash (2, then 2 again as he
 * reappears) and Yuji's Divergent Fist Black Flash (3, then 3 in the window), each from the side and in first person.
 * Opt-in (not in the default client test list). Frames land in build/run/clientGameTest/screenshots as
 * bf_&lt;who&gt;_&lt;view&gt;_NN.
 */
public class BlackFlashFilmClientTest implements FabricClientGameTest {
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
            KeyMapping s2 = key(ctx, "key.jjk.skill_2"), s3 = key(ctx, "key.jjk.skill_3");
            String only = System.getProperty("jjk.bf.only", "");

            for (boolean side : new boolean[] {true, false}) {
                String view = side ? "side" : "fp";
                if (!only.equals("yuji")) {
                    character(ctx, server, "yuta");
                    camera(ctx, side);
                    dummy(ctx, server, 6);
                    in.pressKey(s2);
                    ctx.waitTicks(10);
                    in.pressKey(s2);
                    film(ctx, "bf_yuta_" + view, 26);
                    ctx.waitTicks(40);
                }
                if (!only.equals("yuta")) {
                    character(ctx, server, "yuji");
                    camera(ctx, side);
                    dummy(ctx, server, 2.6);
                    in.pressKey(s3);
                    ctx.waitTicks(6);
                    in.pressKey(s3);
                    film(ctx, "bf_yuji_" + view, 22);
                    ctx.waitTicks(40);
                }
            }
        }
    }

    /** One screenshot a tick: the Black Flash plays out across them. */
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
            if (side) ShowcaseCamera.set(60, 6.5f, 2.2f, 2.5f);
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
