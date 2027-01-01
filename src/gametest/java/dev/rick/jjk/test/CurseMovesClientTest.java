package dev.rick.jjk.test;

import dev.rick.jjk.curse.KoGuy;
import dev.rick.jjk.registry.ModEntities;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.LivingEntity;

import java.util.List;
import java.util.function.BiConsumer;

/**
 * Ko-Guy at it, tick by tick: every move of his as a strip of pictures (build/run/clientGameTest/screenshots as ko_MOVE_NN.png), for
 * somebody to look at how he moves. Opt-in. {@code JJK_KO_MOVES}: only those, by name, with commas.
 */
public class CurseMovesClientTest implements FabricClientGameTest {
    private KoGuy it;
    private LivingEntity who;

    @Override
    public void runTest(ClientGameTestContext ctx) {
        try (TestSingleplayerContext sp = ctx.worldBuilder().create()) {
            TestServerContext server = sp.getServer();
            ctx.getInput().resizeWindow(640, 480);
            for (String c : List.of("time set noon", "gamerule advance_time false", "gamerule spawn_mobs false", "gamemode spectator @a",
                    "fill -12 99 -12 12 108 12 minecraft:smooth_sandstone hollow", "fill -12 92 -12 12 98 12 minecraft:smooth_sandstone", "fill -12 100 -12 -12 107 12 minecraft:mud_bricks", "fill -11 108 -11 11 108 11 minecraft:light_gray_concrete",
                    "fill -11 107 -11 11 107 11 minecraft:light[level=15]", "fill -11 103 -11 11 103 11 minecraft:light[level=15]")) server.runCommand(c);
            ctx.runOnClient(mc -> {
                mc.options.fov().set(60);
                if (!mc.gui.hud.isHidden()) mc.gui.hud.toggle();
            });
            String only = System.getenv("JJK_KO_MOVES");
            move(ctx, server, only, "stalk", 6, 30, 1, KoGuy.Mood.STALK);
            move(ctx, server, only, "flurry", 2.4, 44, 2, KoGuy.Mood.FLURRY);
            move(ctx, server, only, "flurry_cold", 2.4, 34, 1, (k, w) -> {
                k.setHealth(20);
                k.set(KoGuy.Mood.FLURRY);
            });
            move(ctx, server, only, "pounce", 7, 44, 1, (k, w) -> k.springs((ServerLevel) k.level(), w, 0));
            move(ctx, server, only, "stuck", 7, 70, 3, (k, w) -> {
                k.springs((ServerLevel) k.level(), w, 0);
            });
            move(ctx, server, only, "stuck_wall", 10.4, 64, 4, (k, w) -> {
                k.springs((ServerLevel) k.level(), w, 0);
            });
            move(ctx, server, only, "severed", 9, 70, 3, (k, w) -> {
                k.set(KoGuy.Mood.TAIL);
                for (int i = 0; i < 3; i++) k.hurtServer((ServerLevel) k.level(), k.damageSources().generic(), 5 + 4 * i);
            });
            move(ctx, server, only, "leap", 6, 50, 1, (k, w) -> k.springs((ServerLevel) k.level(), w, 2));
            move(ctx, server, only, "flutter", 6, 60, 2, KoGuy.Mood.FLUTTER);
            move(ctx, server, only, "sly", 4.3, 64, 2, KoGuy.Mood.SLY);
            move(ctx, server, only, "sly_miss", 9, 90, 3, KoGuy.Mood.SLY);
            move(ctx, server, only, "spit", 7, 40, 2, KoGuy.Mood.SPIT);
            move(ctx, server, only, "brag", 5, 56, 4, KoGuy.Mood.BRAG);
            move(ctx, server, only, "shh", 5, 34, 3, KoGuy.Mood.SHH);
            move(ctx, server, only, "turn", 5, 58, 3, KoGuy.Mood.TURN);
            move(ctx, server, only, "maimed", 5, 44, 3, KoGuy.Mood.MAIMED);
            move(ctx, server, only, "down", 5, 72, 4, KoGuy.Mood.DOWN);
            move(ctx, server, only, "fall", 5, 60, 2, (k, w) -> {
                k.setPos(k.getX(), k.getY() + 3, k.getZ());
                k.set(KoGuy.Mood.FALL);
                k.setDeltaMovement(0, 0.1, -0.4);
            });
            move(ctx, server, only, "hurt", 3, 24, 1, (k, w) -> k.hurtServer((ServerLevel) k.level(), k.damageSources().mobAttack(w), 7));
        }
    }

    private void move(ClientGameTestContext ctx, TestServerContext server, String only, String name, double far, int ticks, int every, KoGuy.Mood mood) {
        move(ctx, server, only, name, far, ticks, every, (k, w) -> k.set(mood));
    }

    private void move(ClientGameTestContext ctx, TestServerContext server, String only, String name, double far, int ticks, int every, BiConsumer<KoGuy, LivingEntity> begins) {
        if (only != null && !List.of(only.split(",")).contains(name)) return;
        // (Along with him, when he goes anywhere.)
        boolean follows = List.of("stalk", "leap", "flutter", "pounce", "fall", "sly_miss", "stuck_wall", "stuck", "flurry_cold", "flurry").contains(name);
        server.runCommand("tp @a 4.0 100.0 2.9 facing 0.2 99.7 0.7");
        server.runOnServer(s -> {
            ServerLevel level = s.overworld();
            who = ModEntities.TRAINING_DUMMY.create(level, EntitySpawnReason.COMMAND);
            who.snapTo(0, 100, far, 180, 0);
            level.addFreshEntity(who);
            it = ModEntities.KO_GUY.create(level, EntitySpawnReason.COMMAND);
            it.snapTo(0, 100, 0, 0, 0);
            it.setMinds(false);
            it.setOnly(who);
            level.addFreshEntity(it);
        });
        ctx.waitTicks(16);
        server.runOnServer(s -> begins.accept(it, who));
        for (int i = 0; i < ticks; i += every) {
            for (int j = 0; j < every; j++) {
                // (He is on his way; and you aren't there any more.)
                if (name.startsWith("stuck")) server.runOnServer(s -> {
                    if (it.mood() == KoGuy.Mood.POUNCE) who.snapTo(-9, 100, 5, 0, 0);
                });
                if (follows) server.runOnServer(s -> {
                    var p = s.getPlayerList().getPlayers().getFirst();
                    var at = it.position().add(name.equals("stalk") ? 2.6 : 4.4, 0.2, name.equals("stalk") ? 3.4 : 1.2);
                    p.teleportTo(s.overworld(), at.x, at.y, at.z, java.util.Set.of(), name.equals("stalk") ? 143 : 104, 7, false);
                });
                ctx.waitTicks(1);
            }
            ctx.takeScreenshot(String.format("ko_%s_%02d", name, i));
        }
        server.runOnServer(s -> {
            it.discard();
            who.discard();
        });
        ctx.waitTicks(3);
    }
}
