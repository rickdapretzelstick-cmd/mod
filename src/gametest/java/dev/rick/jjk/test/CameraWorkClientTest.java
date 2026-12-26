package dev.rick.jjk.test;

import dev.rick.jjk.client.camera.CameraDirector;
import dev.rick.jjk.client.camera.CameraLimits;
import dev.rick.jjk.client.fx.FxClock;
import dev.rick.jjk.config.JJKConfig;
import dev.rick.jjk.core.ability.Ability;
import dev.rick.jjk.core.ability.AbilityCaster;
import dev.rick.jjk.core.ability.AbilitySlot;
import dev.rick.jjk.core.ability.Casters;
import dev.rick.jjk.core.character.CharacterService;
import dev.rick.jjk.core.character.Characters;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.client.CameraType;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.AABB;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Plays every move of every character at a dummy and measures the view of every frame against docs/CAMERA_PLAN.md: outside
 * a shot the aim only ever shakes, within the limits, and tilt and zoom stay inside theirs; a shot is short, never turns
 * faster than it may (or cuts), and gives the player's own view back. Photographs the shots. Opt-in; JJK_AUDIT_CHARS picks
 * characters.
 */
public class CameraWorkClientTest implements FabricClientGameTest {
    /** Frames of the move being measured. */
    private static float maxShake, maxTilt, maxZoom, maxTurn;
    private static double shotFrom = -1, shotLength;
    private static float lastYaw, lastPitch;
    private static double lastAt = -1;
    private static String shot;
    /** Every frame of the shot: its time in ms, how far it turned, how far the camera itself went. Written beside the table. */
    private static final StringBuilder trace = new StringBuilder();
    private static net.minecraft.world.phys.Vec3 lastPos;
    private static double clock;

    /** The last frame's turn, not judged until the next one is known; whether the camera changed place in it, or swung over 25 degrees. */
    private static float pending, before;
    private static boolean jumped, sharp;

    /**
     * Judges the last frame's turn, {@code next} being the one after it. A cut is one frame: the view changes place, or by more
     * than 25 degrees, with the frames either side of it calm. Anything else over the limit is a turn, however short.
     */
    private static void settle(float next) {
        double limit = CameraLimits.TURN * 1.05;
        boolean cut = sharp || jumped && before <= limit && next <= limit;
        if (!cut) maxTurn = Math.max(maxTurn, pending);
        before = cut ? 0 : pending;
        pending = 0;
        jumped = sharp = false;
    }

    private static synchronized void frame(String owner, float vy, float vp, float yaw, float pitch, float tilt, net.minecraft.world.phys.Vec3 here) {
        double at = FxClock.nanos() / 1e6;
        maxTilt = Math.max(maxTilt, Math.abs(tilt));
        if (owner == null) {
            maxShake = Math.max(maxShake, (float) Math.hypot(Mth.wrapDegrees(yaw - vy), pitch - vp));
            maxZoom = Math.max(maxZoom, Math.abs(CameraDirector.lastZoom - 1));
            settle(0);
            shotFrom = lastAt = -1;
            lastPos = null;
            return;
        }
        shot = owner;
        if (shotFrom < 0) shotFrom = at;
        shotLength = Math.max(shotLength, at - shotFrom);
        if (lastAt >= 0 && at - lastAt > 5) {
            float turned = (float) Math.hypot(Mth.wrapDegrees(yaw - lastYaw) * Math.cos(Math.toRadians(pitch)), pitch - lastPitch);
            trace.append(String.format(Locale.ROOT, "%s %.0f turned %.2f in %.0f ms, went %.2f%n", owner, at - shotFrom, turned, at - lastAt, lastPos == null ? 0 : here.distanceTo(lastPos)));
            float speed = (float) (turned / (at - lastAt) * 1000);
            settle(speed);
            pending = speed;
            jumped = turned >= 25 || lastPos != null && here.distanceTo(lastPos) > 1;
            sharp = turned >= 25;
        }
        if (lastAt < 0 || at - lastAt > 5) {
            lastAt = at;
            lastYaw = yaw;
            lastPos = here;
            lastPitch = pitch;
        }
    }

    @Override
    public void runTest(ClientGameTestContext ctx) {
        StringBuilder out = new StringBuilder(String.format(Locale.ROOT, "%-7s %-26s %6s %6s %6s  %-12s %7s %7s%n", "char", "move", "shake", "tilt", "zoom%", "shot", "ms", "deg/s"));
        List<String> wrong = new ArrayList<>();
        try (TestSingleplayerContext sp = ctx.worldBuilder().create()) {
            TestServerContext server = sp.getServer();
            for (String c : List.of("time set noon", "gamerule advance_time false", "weather clear", "gamemode creative @a", "difficulty normal", "gamerule spawn_mobs false", "execute as @a at @s run jjk arena",
                    "execute as @a run jjk nocooldown true", "effect give @a minecraft:resistance infinite 4 true")) server.runCommand(c);
            ctx.waitTicks(30);
            String home = server.computeOnServer(srv -> {
                ServerPlayer p = srv.getPlayerList().getPlayers().getFirst();
                return String.format(Locale.ROOT, "%.2f %.2f %.2f", p.getX(), p.getY(), p.getZ());
            });
            // The shots run on the game's own ticks here, however fast this machine gets through them.
            clock = 0;
            FxClock.pin(() -> (long) (clock * 5e7));
            CameraDirector.probe = CameraWorkClientTest::frame;
            String only = System.getenv("JJK_AUDIT_CHARS");
            for (String charId : only == null || only.isBlank() ? List.of("gojo", "hakari", "yuji", "yuta", "ryu", "miwa") : List.of(only.split(","))) {
                server.runOnServer(srv -> CharacterService.assign(srv.getPlayerList().getPlayers().getFirst(), Characters.get(charId)));
                ctx.waitTicks(10);
                java.util.Set<Ability> done = new java.util.HashSet<>();
                String moves = System.getenv("JJK_AUDIT_MOVES");
                for (int m = 0; m < dev.rick.jjk.core.character.JJKCharacter.MODES; m++) {
                    int mode = m;
                    for (AbilitySlot slot : AbilitySlot.values()) {
                        Ability a = server.computeOnServer(srv -> Characters.get(charId).ability(slot, mode));
                        if (a == null || a.kind() == Ability.Kind.TOGGLE || !done.add(a)) continue;
                        if (moves != null && !List.of(moves.split(",")).contains(a.id)) continue;
                        measure(ctx, server, home, charId, slot, a, mode, out, wrong);
                    }
                }
            }
            if (only == null || only.contains("ryu")) switches(ctx, server, home, wrong);
        } finally {
            CameraDirector.probe = null;
            FxClock.pin(null);
        }
        try {
            Files.createDirectories(Path.of("screenshots"));
            Files.writeString(Path.of("screenshots", "trace.txt"), trace);
            Files.writeString(Path.of("screenshots", "camera.txt"), out + "\nWRONG " + wrong.size() + "\n" + String.join("\n", wrong) + "\n");
        } catch (java.io.IOException e) {
            throw new RuntimeException(e);
        }
        if (!wrong.isEmpty()) throw new AssertionError("camera: " + String.join("; ", wrong));
    }

    private static void ready(ClientGameTestContext ctx, TestServerContext server, String home, boolean awakened) {
        server.runOnServer(srv -> Casters.get(srv.getPlayerList().getPlayers().getFirst()).interrupt("removed"));
        for (String c : List.of("jjk domain cancel all", "jjk restore now", "execute as @a at @s run kill @e[type=!player,distance=..80]", "execute as @a run jjk reset",
                "execute as @a run tp @s " + home + " 0 0")) server.runCommand(c);
        ticks(ctx, 12);
        server.runCommand("execute as @a at @s rotated 0 0 run summon jjk:training_dummy ^ ^ ^3");
        if (!awakened) server.runOnServer(srv -> {
            AbilityCaster c = Casters.get(srv.getPlayerList().getPlayers().getFirst());
            if (c.isAwakened()) c.endAwakening("test");
        });
        if (awakened) {
            server.runOnServer(srv -> {
                AbilityCaster c = Casters.get(srv.getPlayerList().getPlayers().getFirst());
                c.setAwakening(c.maxAwakening());
                if (!c.isAwakened()) c.enterAwakening();
            });
            ticks(ctx, 36);
        }
        ticks(ctx, 8);
        ctx.runOnClient(mc -> CameraDirector.reset());
        synchronized (CameraWorkClientTest.class) {
            maxShake = maxTilt = maxZoom = maxTurn = pending = before = 0;
            jumped = sharp = false;
            shotFrom = lastAt = -1;
            shotLength = 0;
            shot = null;
        }
    }

    private static void ticks(ClientGameTestContext ctx, int n) {
        for (int i = 0; i < n; i++) {
            ctx.waitTicks(1);
            clock++;
        }
    }

    private static void press(TestServerContext server, AbilitySlot slot, boolean down) {
        server.runOnServer(srv -> {
            ServerPlayer p = srv.getPlayerList().getPlayers().getFirst();
            Entity dummy = p.level().getEntities(p, new AABB(p.blockPosition()).inflate(8), e -> e.getType() == dev.rick.jjk.registry.ModEntities.TRAINING_DUMMY)
                    .stream().findFirst().orElse(null);
            Casters.get(p).input(slot, down, 0, 0, dummy);
        });
    }

    private static boolean casting(TestServerContext server) {
        return server.computeOnServer(srv -> Casters.get(srv.getPlayerList().getPlayers().getFirst()).isCasting());
    }

    private static void measure(ClientGameTestContext ctx, TestServerContext server, String home, String charId, AbilitySlot slot, Ability a, int mode,
                                StringBuilder out, List<String> wrong) {
        boolean awakened = mode == 1 || charId.equals("yuta") && mode == 3;
        // Third person for one kit, first person for the other: both get their own view back.
        CameraType own = awakened ? CameraType.FIRST_PERSON : CameraType.THIRD_PERSON_BACK;
        ctx.runOnClient(mc -> mc.options.setCameraType(own));
        ready(ctx, server, home, awakened);
        // Rika out, or the circle up: the moveset the move is in.
        if (mode > 1) {
            // (The first press may only call Rika; the next takes her over.)
            AbilitySlot into = charId.equals("yuta") || charId.equals("miwa") ? AbilitySlot.SKILL_5 : AbilitySlot.SKILL_2;
            int in = -1;
            for (int i = 0; i < 3 && in != mode; i++) {
                press(server, into, true);
                ticks(ctx, 14);
                press(server, into, false);
                ticks(ctx, 6);
                in = server.computeOnServer(srv -> Casters.get(srv.getPlayerList().getPlayers().getFirst()).mode());
            }
            if (in != mode) wrong.add(charId + "/" + a.id + ": in moveset " + in + ", not " + mode);
        }
        press(server, slot, true);
        int idle = 0, inShot = 0;
        for (int t = 0; t < 200 && idle < 14; t++) {
            if (t == 24) press(server, slot, false);
            ticks(ctx, 1);
            boolean shooting = lastAt >= 0;
            if (shooting && inShot++ % 5 == 2) ctx.takeScreenshot(String.format(Locale.ROOT, "%s_%s_%03d", charId, a.id, t));
            if (t > 24) idle = casting(server) ? 0 : idle + 1;
        }
        settle(0);
        String name = charId + "/" + a.id;
        out.append(String.format(Locale.ROOT, "%-7s %-26s %6.2f %6.2f %6.1f  %-12s %7.0f %7.0f%n", charId, a.id, maxShake, maxTilt, maxZoom * 100, shot, shotLength, maxTurn));
        if (maxShake > CameraLimits.SHAKE_ULTIMATE + 0.01f) wrong.add(name + " shakes the aim " + maxShake);
        if (maxTilt > CameraLimits.TILT_SKILL + 0.01f) wrong.add(name + " tilts " + maxTilt);
        if (maxZoom > CameraLimits.ZOOM_SKILL + 0.001f) wrong.add(name + " zooms " + maxZoom);
        if ("move".equals(shot) && shotLength > CameraLimits.SHOT_MS) wrong.add(name + " holds the view " + shotLength);
        if (shot != null && maxTurn > CameraLimits.TURN * 1.05f) wrong.add(name + " turns " + maxTurn);
        CameraType after = ctx.computeOnClient(mc -> mc.options.getCameraType());
        if (after != own && shot != null) wrong.add(name + " leaves the camera " + after);
    }

    /** Ryu's locked flurry: a shot alone; none in a fight of three, none on Subtle, none again within eight seconds. */
    private static void switches(ClientGameTestContext ctx, TestServerContext server, String home, List<String> wrong) {
        server.runOnServer(srv -> CharacterService.assign(srv.getPlayerList().getPlayers().getFirst(), Characters.get("ryu")));
        ticks(ctx, 10);
        for (String how : List.of("alone", "again", "crowd", "subtle")) {
            boolean again = how.equals("again");
            ready(ctx, server, home, true);
            if (again) ctx.runOnClient(mc -> CameraDirector.takeShot());
            if (how.equals("subtle")) ctx.runOnClient(mc -> JJKConfig.get().client.cameraWork = 1);
            if (how.equals("crowd")) {
                // Somebody else's attack: an aggressive mob off to the side.
                server.runCommand("execute as @a at @s run summon minecraft:zombie ~6 ~ ~-4 {NoAI:1b,PersistenceRequired:1b}");
                ticks(ctx, 3);
                int there = server.computeOnServer(srv -> {
                    ServerPlayer p = srv.getPlayerList().getPlayers().getFirst();
                    return p.level().getEntitiesOfClass(net.minecraft.world.entity.monster.zombie.Zombie.class, p.getBoundingBox().inflate(16)).size();
                });
                if (there == 0) wrong.add("the third fighter never arrived (difficulty?)");
                server.runOnServer(srv -> {
                    ServerPlayer p = srv.getPlayerList().getPlayers().getFirst();
                    for (var z : p.level().getEntitiesOfClass(net.minecraft.world.entity.monster.zombie.Zombie.class, p.getBoundingBox().inflate(16))) z.setAggressive(true);
                });
                ticks(ctx, 3);
            }
            AbilitySlot slot = server.computeOnServer(srv -> {
                for (AbilitySlot s : AbilitySlot.values()) {
                    Ability a = Characters.get("ryu").ability(s, true);
                    if (a != null && a.id.equals("dessert")) return s;
                }
                return null;
            });
            press(server, slot, true);
            boolean seen = false;
            for (int t = 0; t < 60; t++) {
                ticks(ctx, 1);
                seen |= "move".equals(shot);
            }
            ctx.runOnClient(mc -> JJKConfig.get().client.cameraWork = 2);
            if (seen != how.equals("alone")) wrong.add("dessert " + how + ": shot " + seen);
        }
        // By their clips alone: the lunge's trade (both locked in it), and the shot on Hakari's win.
        ready(ctx, server, home, true);
        server.runOnServer(srv -> dev.rick.jjk.core.anim.Anim.play(srv.getPlayerList().getPlayers().getFirst(), "ryu_after_trade"));
        photograph(ctx, "ryu_trade", 30, wrong);
        // A lethal Black Flash's shot, a second's build-up.
        ready(ctx, server, home, false);
        server.runOnServer(srv -> {
            ServerPlayer p = srv.getPlayerList().getPlayers().getFirst();
            Entity d = p.level().getEntities(p, new AABB(p.blockPosition()).inflate(8), e -> e.getType() == dev.rick.jjk.registry.ModEntities.TRAINING_DUMMY).getFirst();
            dev.rick.jjk.core.fx.Fx.play((net.minecraft.server.level.ServerLevel) p.level(), "bf_cam", d.position().add(0, 1.1, 0), new net.minecraft.world.phys.Vec3(d.getId(), 1000, p.getId()), 1f, p.getId());
        });
        photograph(ctx, "black_flash", 50, wrong);
        ready(ctx, server, home, false);
        server.runOnServer(srv -> dev.rick.jjk.core.anim.Anim.play(srv.getPlayerList().getPlayers().getFirst(), "jackpot"));
        photograph(ctx, "hakari_jackpot", 24, wrong);
    }

    private static void photograph(ClientGameTestContext ctx, String name, int ticks, List<String> wrong) {
        int n = 0;
        for (int t = 0; t < ticks; t++) {
            ticks(ctx, 1);
            if (lastAt >= 0 && n++ % 5 == 2) ctx.takeScreenshot(name + "_" + t);
        }
        settle(0);
        if (n == 0) wrong.add(name + ": no shot");
        if (shotLength > CameraLimits.SHOT_MS) wrong.add(name + " holds the view " + shotLength);
        if (maxTurn > CameraLimits.TURN * 1.05f) wrong.add(name + " turns " + maxTurn);
    }
}
