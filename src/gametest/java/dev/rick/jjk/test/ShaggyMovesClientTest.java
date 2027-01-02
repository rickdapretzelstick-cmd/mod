package dev.rick.jjk.test;

import dev.rick.jjk.curse.Shaggy;
import dev.rick.jjk.curse.Shaggy.Mood;
import dev.rick.jjk.curse.ShaggyArm;
import dev.rick.jjk.registry.ModEntities;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

import java.util.List;
import java.util.Set;

/**
 * The Roppongi Curse at it, tick by tick (build/run/clientGameTest/screenshots as sh_MOVE_NN.png), for somebody to look at how it moves. Opt-in.
 * {@code JJK_KO_MOVES}: only those, by name, with commas; {@code film}: one thing after another, a picture a tick.
 */
public class ShaggyMovesClientTest implements FabricClientGameTest {
    private Shaggy it;
    private LivingEntity who;

    @Override
    public void runTest(ClientGameTestContext ctx) {
        try (TestSingleplayerContext sp = ctx.worldBuilder().create()) {
            TestServerContext server = sp.getServer();
            String only = System.getenv("JJK_KO_MOVES");
            boolean film = "film".equals(only);
            ctx.getInput().resizeWindow(film ? 960 : 640, film ? 600 : 480);
            for (String c : List.of("time set noon", "gamerule advance_time false", "gamerule spawn_mobs false", "gamemode spectator @a", "fill -14 90 -14 14 110 14 minecraft:bedrock", "fill -12 99 -12 12 108 12 minecraft:smooth_sandstone hollow",
                    "fill -12 92 -12 12 98 12 minecraft:smooth_sandstone", "fill -12 100 -12 -12 107 12 minecraft:mud_bricks", "fill -11 108 -11 11 108 11 minecraft:light_gray_concrete",
                    "fill -11 107 -11 11 107 11 minecraft:light[level=15]", "fill -11 103 -11 11 103 11 minecraft:light[level=15]")) server.runCommand(c);
            ctx.runOnClient(mc -> {
                mc.options.fov().set(60);
                if (!mc.gui.hud.isHidden()) mc.gui.hud.toggle();
            });
            if (film) {
                film(ctx, server);
                return;
            }
            for (Mood m : Mood.values()) {
                String name = m.name().toLowerCase(java.util.Locale.ROOT);
                double far = m == Mood.ROLL ? 7 : m == Mood.HOP || m == Mood.FLEE || m == Mood.PLEAD || m == Mood.DIZZY || m == Mood.WATCH ? 5 : 2.5;
                if (only == null || List.of(only.split(",")).contains(name)) move(ctx, server, name, far, Math.min(m.ticks + 16, m == Mood.GRAB ? 86 : 74), m == Mood.RAKE || m == Mood.CHOMP ? 1 : 2, m);
            }
            if (only == null || only.contains("sever")) move(ctx, server, "sever", 2.5, 110, 3, Mood.GRAB);
        }
    }

    private void both(ServerLevel level, double far) {
        who = ModEntities.TRAINING_DUMMY.create(level, EntitySpawnReason.COMMAND);
        who.snapTo(0, 100, far - 3, 180, 0);
        level.addFreshEntity(who);
        it = ModEntities.SHAGGY.create(level, EntitySpawnReason.COMMAND);
        it.snapTo(0, 100, -3, 0, 0);
        it.setMinds(false);
        it.setOnly(who);
        level.addFreshEntity(it);
    }

    private void looks(ServerLevel level, Vec3 eye, Vec3 at) {
        Vec3 d = at.subtract(eye);
        level.getServer().getPlayerList().getPlayers().getFirst().teleportTo(level, eye.x, eye.y - 1.62, eye.z, Set.of(), (float) Math.toDegrees(Math.atan2(-d.x, d.z)), (float) -Math.toDegrees(Math.atan2(d.y, d.horizontalDistance())), false);
    }

    private void move(ClientGameTestContext ctx, TestServerContext server, String name, double far, int ticks, int every, Mood mood) {
        server.runOnServer(s -> {
            both(s.overworld(), far);
            looks(s.overworld(), it.position().add(3.6, 1.6, 2.4), it.position().add(0, 1.0, 0.6));
        });
        ctx.waitTicks(16);
        server.runOnServer(s -> {
            if (mood == Mood.DOWN) it.hurtServer(s.overworld(), s.overworld().damageSources().mobAttack(who), 500);
            else it.set(mood);
        });
        for (int i = 0; i < ticks; i += every) {
            for (int j = 0; j < every; j++) {
                int now = i + j;
                server.runOnServer(s -> {
                    ServerLevel level = s.overworld();
                    if (name.equals("sever") && now == 9) it.hurtServer(level, level.damageSources().mobAttack(who), 14);
                    if (name.equals("sever") && now == 78) level.getEntitiesOfClass(ShaggyArm.class, it.getBoundingBox().inflate(30)).forEach(a -> a.hurtServer(level, level.damageSources().mobAttack(who), 3));
                    looks(level, it.position().add(3.6, 1.6, 2.4), it.position().add(0, 1.0, 0.6));
                });
                ctx.waitTicks(1);
            }
            ctx.takeScreenshot(String.format("sh_%s_%02d", name, i));
        }
        server.runOnServer(s -> {
            s.overworld().getEntitiesOfClass(ShaggyArm.class, it.getBoundingBox().inflate(40)).forEach(net.minecraft.world.entity.Entity::discard);
            it.discard();
            who.discard();
        });
        ctx.waitTicks(3);
    }

    private void film(ClientGameTestContext ctx, TestServerContext server) {
        server.runOnServer(s -> both(s.overworld(), 7));
        ctx.waitTicks(12);
        Vec3[] cam = {null, null};
        int[] act = {0, 0, 0, 0, 0};
        for (int i = 0; i < 520; i++) {
            server.runOnServer(s -> {
                ServerLevel level = s.overworld();
                Mood m = it.mood();
                var hit = level.damageSources().mobAttack(who);
                Vec3 f = Vec3.directionFromRotation(0, it.getYRot());
                if (act[1] > 0) act[1]--;
                if (m == Mood.WATCH && act[1] == 0) {
                    act[1] = 8;
                    // (Back to the middle, for room.)
                    if (act[0] > 1 && it.armed()) {
                        it.snapTo(act[0] % 2 == 0 ? -5 : 5, 100, act[0] > 4 ? 6 : act[0] > 2 ? -6 : 0, act[0] % 2 == 0 ? -90 : 90, 0);
                        f = Vec3.directionFromRotation(0, it.getYRot());
                        cam[0] = cam[1] = null;
                    }
                    switch (act[0]++) {
                        case 0, 1 -> it.set(Mood.HOP);
                        case 2 -> {
                            who.setPos(it.position().add(f.scale(2.5)));
                            it.set(Mood.RAKE);
                        }
                        case 3 -> {
                            who.setPos(it.position().add(f.scale(6)));
                            it.set(Mood.ROLL);
                        }
                        case 4 -> {
                            who.setPos(it.position().add(f.scale(2.1)));
                            it.set(Mood.CHOMP);
                        }
                        case 5 -> {
                            who.setPos(it.position().add(f.scale(2.5)));
                            it.set(Mood.GRAB);
                        }
                        case 6 -> it.set(Mood.PLEAD);
                        default -> {
                            who.setPos(it.position().add(f.scale(3)));
                            it.set(Mood.GRAB);
                            act[2] = 1;
                        }
                    }
                }
                if (m == Mood.ROLL && it.tickCount - it.began > 0 && act[2] == 0 && it.distanceTo(who) < 2.6) who.setPos(who.position().add(0, 0, who.getZ() > 0 ? -4 : 4));
                if (m == Mood.PLEAD && it.tickCount % 50 == 0) it.hurtServer(level, hit, 4);
                if (act[2] == 1 && m == Mood.GRAB && ++act[3] == 13) {
                    it.hurtServer(level, hit, 15);
                }
                if (!it.armed() && ++act[2] == 88) level.getEntitiesOfClass(ShaggyArm.class, it.getBoundingBox().inflate(40)).forEach(a -> {
                    it.setHealth(15);
                    a.hurtServer(level, hit, 3);
                });
                Vec3 mid = it.position().add(0, 0.9, 0).lerp(who.position().add(0, 0.9, 0), it.armed() ? 0.3 : 0), to = it.armed() ? who.position().subtract(it.position()).multiply(1, 0, 1) : it.getDeltaMovement().multiply(1, 0, 1);
                Vec3 side = to.lengthSqr() < 0.1 ? new Vec3(1, 0, 0) : new Vec3(-to.z, 0, to.x).normalize();
                if (cam[0] != null && side.dot(cam[0].subtract(mid)) < 0) side = side.scale(-1);
                Vec3 eye = mid.add(side.scale(4.9)).add(to.lengthSqr() < 0.1 ? Vec3.ZERO : to.normalize().scale(1.5)).add(0, 0.9, 0);
                eye = new Vec3(Math.clamp(eye.x, -10.5, 10.5), Math.clamp(eye.y, 100.6, 106.6), Math.clamp(eye.z, -10.5, 10.5));
                cam[0] = cam[0] == null ? eye : cam[0].lerp(eye, 0.16);
                cam[1] = cam[1] == null ? mid : cam[1].lerp(mid, 0.5);
                looks(level, cam[0], cam[1]);
            });
            ctx.waitTicks(1);
            if (i > 5) ctx.takeScreenshot(String.format("sh_film_%03d", i));
            if (it.isRemoved() && ++act[4] > 30) break;
        }
    }
}
