package dev.rick.jjk.test;

import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.client.CameraType;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;

/**
 * Films every style of the standalone impact kit (docs/RIKA_ANIMS_AND_IMPACT_KIT_PROMPT.md) on a training dummy from the
 * side, frame by frame with the game frozen: each style in the plain and cursed palettes, and the heavy hit and ground
 * slam in crimson and blue too. Opt-in: a recorder, not in the default client test list. {@code JJK_KIT} (space
 * separated "style:palette" shots) films only those.
 */
public class ImpactKitFilmClientTest extends DomainCinematicClientTest {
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
            ctx.waitTicks(30);
            cmd("execute as @a at @s run fill ~-8 ~-1 ~-8 ~12 ~-1 ~8 smooth_stone");
            cmd("execute as @a at @s run fill ~-8 ~ ~-8 ~12 ~8 ~8 air");
            cmd("execute as @a at @s run tp @s ~ ~ ~ -90 5");
            ctx.waitTicks(10);
            cmd("execute as @a at @s run summon jjk:training_dummy ~3 ~ ~ {NoAI:1b,Rotation:[90f,0f]}");
            ctx.runOnClient(mc -> mc.options.setCameraType(CameraType.THIRD_PERSON_BACK));
            ShowcaseCamera.set(78, 4.6f, 1.4f, 3.0f);
            hud(false);
            ctx.waitTicks(20);
            String env = System.getenv().getOrDefault("JJK_KIT", "");
            String[] shots = env.isBlank() ? new String[] {
                    "hit_light:white", "hit_light:cursed", "hit_heavy:white", "hit_heavy:cursed", "hit_heavy:crimson", "hit_heavy:blue",
                    "slam_ground:white", "slam_ground:cursed", "slam_ground:crimson", "uppercut:white", "uppercut:cursed", "crush:white",
                    "crush:cursed", "rapid:white", "rapid:cursed", "slam_ground:blue"} : env.trim().split("\\s+");
            sub = 2;
            freeze();
            for (String shot : shots) {
                String style = shot.split(":")[0];
                // JJK_KIT_CAM "angle,distance,height,ahead" moves the camera (default: from the side).
                String[] cam = System.getenv().getOrDefault("JJK_KIT_CAM", "78,4.6,1.4,3.0").split(",");
                ShowcaseCamera.set(Float.parseFloat(cam[0]), Float.parseFloat(cam[1]), Float.parseFloat(cam[2]), Float.parseFloat(cam[3]));
                section(shot.toUpperCase().replace(':', '_') + ";;;;0.5");
                film(1);
                server.runOnServer(s -> {
                    ServerPlayer p = s.getPlayerList().getPlayers().getFirst();
                    Vec3 dummy = p.position().add(3, 0, 0);
                    // A ground slam lands at the dummy's feet; the rest on its chest, the blow running east, away from him.
                    // (The shockwave is played at the fist: a little short of the dummy, the arm reaching back toward him.)
                    Vec3 at = style.equals("slam_ground") ? dummy : style.equals("shockwave") ? dummy.add(-1.3, 1.3, 0) : dummy.add(-0.3, 1.2, 0);
                    Vec3 dir = style.equals("slam_ground") ? new Vec3(1, -1, 0) : style.equals("uppercut") ? new Vec3(0.3, 1, 0) : new Vec3(1, 0, 0);
                    dev.rick.jjk.core.fx.Fx.play(s.overworld(), "kit:" + shot, at, dir, 1f, p.getId());
                });
                film(style.equals("rapid") ? 16 : 13);
            }
            save();
            cmd("tick unfreeze");
        }
    }
}
