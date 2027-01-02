package dev.rick.jjk.test;

import dev.rick.jjk.hush.Hush;
import dev.rick.jjk.hush.HushBuilds;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

/**
 * The Hush in a real, normally generated world: the ground is at the same height in both worlds at 50 random places, and
 * nothing vanilla lives in it. Opt-in. With {@code JJK_LIVE=<file>} it then stays open and does the lines added to that file:
 * {@code shot <name>}, {@code wait <ticks>}, {@code reload}, {@code hud}, {@code view <0-2>}, {@code render <chunks>}, {@code use <on|off>}, {@code curtain <blocks>},
 * {@code quit}, or any command (run as the player), which is how the side-by-side photos are taken.
 */
public class HushClientTest implements FabricClientGameTest {
    private static final String SEED = System.getenv().getOrDefault("JJK_SEED", "4815162342");

    @Override
    public void runTest(ClientGameTestContext ctx) {
        try (TestSingleplayerContext sp = ctx.worldBuilder().setUseConsistentSettings(false).adjustSettings(s -> {
            s.setSeed(SEED);
            s.setAllowCommands(true);
        }).create()) {
            TestServerContext server = sp.getServer();
            if (System.getenv("JJK_SKIP_GROUND") == null) server.runOnServer(srv -> sameGround(srv.getLevel(Level.OVERWORLD), srv.getLevel(Hush.KEY)));
            String live = System.getenv("JJK_LIVE");
            if (live != null) live(ctx, server, Path.of(live));
        } catch (java.io.IOException e) {
            throw new RuntimeException(e);
        }
    }

    private static void sameGround(ServerLevel over, ServerLevel hush) {
        RandomSource rnd = RandomSource.create(20);
        int done = 0, built = 0;
        // (All asked for at once, so they are made side by side.)
        RandomSource ahead = RandomSource.create(20);
        for (int i = 0; i < 52; i++) {
            int x = ahead.nextInt(3000) - 1500, z = ahead.nextInt(3000) - 1500;
            for (ServerLevel l : List.of(over, hush)) l.getChunkSource().getChunkFuture(x >> 4, z >> 4, net.minecraft.world.level.chunk.status.ChunkStatus.FULL, true);
        }
        StringBuilder wrong = new StringBuilder();
        while (done < 50) {
            int x = rnd.nextInt(3000) - 1500, z = rnd.nextInt(3000) - 1500;
            int[] a = ground(over, x, z);
            // (Where the world has a building, its floor is not the ground.)
            if (!over.structureManager().getAllStructuresAt(new BlockPos(x, a[0], z)).isEmpty() && built++ < 200) continue;
            int[] b = ground(hush, x, z);
            if (a[0] != b[0] || a[1] != b[1]) wrong.append(String.format("%n%d %d: %d/%d in the world, %d/%d in the Hush", x, z, a[0], a[1], b[0], b[1]));
            done++;
        }
        int mobs = 0;
        for (var e : hush.getAllEntities()) if (e instanceof Mob m) {
            mobs++;
            System.out.println("[hush] lives there: " + m);
        }
        System.out.println("[hush] 50 places compared (" + built + " with a structure passed over), wrong: " + (wrong.isEmpty() ? "none" : wrong) + "; mobs there: " + mobs);
        if (!wrong.isEmpty()) throw new AssertionError("The ground differs:" + wrong);
        if (mobs > 0) throw new AssertionError(mobs + " mobs in the Hush");
    }

    private static void wild(ServerLevel over, ServerLevel hush, String args) {
        String[] w = args.split(" ");
        RandomSource rnd = RandomSource.create(77);
        HushBuilds.counted = new java.util.TreeMap<>();
        long before = HushBuilds.put;
        for (int i = 0; i < Integer.parseInt(w[2]); i++) {
            int x = Integer.parseInt(w[0]) + (i == 0 ? 0 : rnd.nextInt(3000) - 1500), z = Integer.parseInt(w[1]) + (i == 0 ? 0 : rnd.nextInt(3000) - 1500);
            net.minecraft.world.level.ChunkPos c = new net.minecraft.world.level.ChunkPos(x >> 4, z >> 4);
            for (int a = -1; a <= 1; a++) for (int b = -1; b <= 1; b++) over.getChunk(c.x() + a, c.z() + b);
            long was = HushBuilds.put;
            HushBuilds.now(hush, c);
            if (HushBuilds.put > was + 60) HushBuilds.counted.entrySet().stream().sorted((a, b) -> b.getValue() - a.getValue()).limit(14).forEach(e -> System.out.println("[hush]   " + e.getValue() + " " + e.getKey()));
            HushBuilds.counted.clear();
            if (HushBuilds.put > was) System.out.println("[hush] " + (HushBuilds.put - was) + " copied round " + c.getMiddleBlockX() + " " + c.getMiddleBlockZ());
        }
        System.out.println("[hush] wild: " + (HushBuilds.put - before) + " blocks copied");
        HushBuilds.counted.entrySet().stream().sorted((a, b) -> b.getValue() - a.getValue()).limit(40).forEach(e -> System.out.println("[hush]   " + e.getValue() + " " + e.getKey()));
        HushBuilds.counted = null;
    }

    /** The highest block that is ground, and the top of any water over it. */
    private static int[] ground(ServerLevel l, int x, int z) {
        l.getChunk(x >> 4, z >> 4);
        BlockPos.MutableBlockPos at = new BlockPos.MutableBlockPos(x, l.getHeight(Heightmap.Types.WORLD_SURFACE, x, z), z);
        int water = 0;
        for (; at.getY() > l.getMinY(); at.move(0, -1, 0)) {
            BlockState s = l.getBlockState(at);
            if (water == 0 && !s.getFluidState().isEmpty()) water = at.getY();
            if (Heightmap.Types.OCEAN_FLOOR.isOpaque().test(s) && s.getFluidState().isEmpty() && !s.is(BlockTags.LOGS) && !s.is(BlockTags.LEAVES)) break;
        }
        return new int[] {at.getY(), water};
    }

    private static int rival;
    private static net.minecraft.world.entity.Mob attacker;
    private static double[] mark;
    private static float letGo;
    private static final boolean FILMING = System.getenv("JJK_FILM") != null;

    private static long begun(TestServerContext server) {
        return server.computeOnServer(srv -> dev.rick.jjk.sanctum.Sanctums.begun(srv.getPlayerList().getPlayers().getFirst()));
    }

    /** One line in the middle of a film: nothing that takes a tick of its own. */
    private static void play(net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext ctx, String clip) {
        ctx.runOnClient(mc -> {
            for (var e : mc.level.entitiesForRendering()) {
                if (e instanceof dev.rick.jjk.yuta.RikaEntity) dev.rick.jjk.client.anim.ClientAnimations.play(e.getId(), clip, 1f, mc.level.getGameTime());
            }
        });
    }

    /** The nearest Finger Bearer is up to this for so many ticks ("LOOM 60"), or is struck from where the player stands ("HIT 10"). */
    private static dev.rick.jjk.bearer.Bout bout;

    private static void bearer(net.minecraft.server.MinecraftServer srv, String what) {
        String[] a = what.split(" ");
        var p = srv.getPlayerList().getPlayers().getFirst();
        // (Into the place of a scene, as if they had walked in: "INTO the_fever".)
        if (a[0].equals("INTO")) {
            var hush = srv.getLevel(dev.rick.jjk.hush.Hush.KEY);
            for (var o : dev.rick.jjk.hush.HushPlaces.all(hush).join()) {
                if (o.sanctum().id.equals(a[1])) p.teleportTo(hush, o.heart().getX() + 0.5, o.heart().getY(), o.heart().getZ() + 0.5, java.util.Set.of(), 0, 0, true);
            }
            return;
        }
        // (Its own hall, round where they stand.)
        if (a[0].equals("BOUT")) {
            if (bout == null) net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents.END_SERVER_TICK.register(s -> {
                if (bout != null) bout.step();
            });
            bout = dev.rick.jjk.bearer.Bout.open(p, p.level(), dev.rick.jjk.bearer.Bout.under(p.level(), p.blockPosition()), a.length > 1);
            p.teleportTo(p.level(), bout.start().x, bout.start().y, bout.start().z, java.util.Set.of(), 0, 0, true);
            return;
        }
        for (var e : p.level().getEntitiesOfClass(dev.rick.jjk.bearer.FingerBearer.class, p.getBoundingBox().inflate(40))) {
            if (a[0].equals("HIT")) e.hurtServer(p.level(), dev.rick.jjk.registry.ModDamageTypes.source(p.level(), dev.rick.jjk.registry.ModDamageTypes.MELEE, p, p), Float.parseFloat(a[1]));
            else if (a[0].equals("MINDS")) e.setMinds(Boolean.parseBoolean(a[1]));
            else if (a[0].equals("COLD")) e.setCold(Boolean.parseBoolean(a[1]));
            else if (a[0].equals("RUSH")) e.rush(dev.rick.jjk.bearer.FingerBearer.Mood.valueOf(a[1]));
            else if (a[0].equals("HEALTH")) e.setHealth(Float.parseFloat(a[1]));
            else if (a[0].equals("MEND")) dev.rick.jjk.core.world.WorldRestoration.restoreAllNow(p.level());
            else if (a[0].equals("PHASE")) e.phase(Integer.parseInt(a[1]));
            else e.set(dev.rick.jjk.bearer.FingerBearer.Mood.valueOf(a[0]), Integer.parseInt(a[1]));
        }
    }

    /** What one of the disasters is up to ("disaster VOLLEY mouths"; "disaster MINDS true"; "disaster HEALTH 90"). */
    private static void disaster(net.minecraft.server.MinecraftServer srv, String what) {
        String[] a = what.split(" ");
        var p = srv.getPlayerList().getPlayers().getFirst();
        for (var e : p.level().getEntitiesOfClass(dev.rick.jjk.disaster.Disaster.class, p.getBoundingBox().inflate(60))) switch (a[0]) {
            case "MINDS" -> e.setMinds(Boolean.parseBoolean(a[1]));
            case "HEALTH" -> e.setHealth(Float.parseFloat(a[1]));
            case "HIT" -> e.hurtServer(p.level(), dev.rick.jjk.registry.ModDamageTypes.source(p.level(), dev.rick.jjk.registry.ModDamageTypes.MELEE, p, p), Float.parseFloat(a[1]));
            default -> e.does(dev.rick.jjk.disaster.Act.valueOf(a[0]), a.length > 1 ? a[1] : "");
        }
    }

    private static void during(ClientGameTestContext ctx, TestServerContext server, String line) {
        String[] w = line.split("\\s+", 2);
        switch (w[0]) {
            case "key", "hold", "drop" -> {
                java.util.function.Function<net.minecraft.client.Options, net.minecraft.client.KeyMapping> k =
                        o -> java.util.Arrays.stream(o.keyMappings).filter(m -> m.getName().equals("key.jjk." + w[1]) || m.getName().equals("key." + w[1])).findFirst().orElseThrow();
                if (w[0].equals("drop")) ctx.getInput().releaseKey(k);
                else ctx.getInput().holdKey(k);
            }
            case "cam" -> {
                String[] a = w[1].split(" ");
                if (a[0].equals("off")) ShowcaseCamera.off();
                else if (a[0].equals("hold")) ShowcaseCamera.frozen = true;
                else ShowcaseCamera.cut(a);
            }
            case "key2" -> ctx.getInput().pressKey(o -> java.util.Arrays.stream(o.keyMappings).filter(m -> m.getName().equals("key.jjk." + w[1])).findFirst().orElseThrow());
            case "use" -> {
                if (w[1].equals("on")) ctx.getInput().holdKey(o -> o.keyUse);
                else ctx.getInput().releaseKey(o -> o.keyUse);
            }
            case "leaf" -> ctx.runOnClient(mc -> mc.gui.screen().mouseScrolled(0, 0, 0, -Integer.parseInt(w[1])));
            case "chapter" -> ctx.runOnClient(mc -> ((dev.rick.jjk.client.guide.GuideScreen) mc.gui.screen()).chapter(w[1]));
            // On the screen that asks who one wants to become ("pick gojo": points at them; "pick" clicks).
            case "pick" -> {
                if (w.length < 2) {
                    ctx.getInput().pressMouse(0);
                    return;
                }
                double[] to = ctx.computeOnClient(mc -> {
                    int[] c = ((dev.rick.jjk.client.hud.SeekScreen) mc.gui.screen()).cardCenter(w[1]);
                    double k = mc.getWindow().getGuiScale();
                    return new double[] {c[0] * k, c[1] * k};
                });
                ctx.getInput().setCursorPos(to[0], to[1]);
            }
            // Turns some of the way to where the Hush leads them.
            case "face" -> {
                float to = server.computeOnServer(srv -> {
                    var p = srv.getPlayerList().getPlayers().getFirst();
                    var d = dev.rick.jjk.hush.Seek.goal(p.level(), p).at().subtract(p.position());
                    return (float) Math.toDegrees(Math.atan2(-d.x, d.z));
                });
                ctx.runOnClient(mc -> {
                    mc.player.setYRot(net.minecraft.util.Mth.rotLerp(Float.parseFloat(w[1]), mc.player.getYRot(), to));
                    mc.player.setXRot(net.minecraft.util.Mth.lerp(Float.parseFloat(w[1]), mc.player.getXRot(), -4));
                });
            }
            case "play" -> play(ctx, w[1]);
            // Lets go of what is on a pedestal once there is only so much of them left ("letgo 0.15").
            case "letgo" -> letGo = Float.parseFloat(w[1]);
            case "bearer" -> server.runOnServer(srv -> bearer(srv, w[1]));
            case "disaster" -> server.runOnServer(srv -> disaster(srv, w[1]));
            case "awaken" -> server.runOnServer(srv -> dev.rick.jjk.core.ability.Casters.get(srv.getPlayerList().getPlayers().getFirst()).enterAwakening());
            // A first death: somebody who is nobody yet, with what was that fighter's on them and a zombie in front ("nobody yuta");
            // struck down by it ("struck"); and who they think of ("answer yuta").
            case "nobody" -> server.runOnServer(srv -> {
                var p = srv.getPlayerList().getPlayers().getFirst();
                dev.rick.jjk.core.character.CharacterService.assign(p, null);
                p.setGameMode(net.minecraft.world.level.GameType.SURVIVAL);
                p.getInventory().clearContent();
                p.getInventory().add(new net.minecraft.world.item.ItemStack(dev.rick.jjk.firstdeath.Keepsakes.of(dev.rick.jjk.firstdeath.Thought.valueOf(w[1].toUpperCase(java.util.Locale.ROOT)))));
                var m = (net.minecraft.world.entity.Mob) net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.getValue(net.minecraft.resources.Identifier.withDefaultNamespace("zombie")).create(p.level(), net.minecraft.world.entity.EntitySpawnReason.EVENT);
                var at = p.position().add(net.minecraft.world.phys.Vec3.directionFromRotation(0, p.getYRot()).scale(1.7));
                m.setPos(at);
                m.setYRot(p.getYRot() + 180);
                m.setYHeadRot(p.getYRot() + 180);
                m.setYBodyRot(p.getYRot() + 180);
                m.setNoAi(true);
                m.setItemSlot(net.minecraft.world.entity.EquipmentSlot.HEAD, new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.CARVED_PUMPKIN));
                p.level().addFreshEntity(m);
                attacker = m;
            });
            case "struck" -> server.runOnServer(srv -> {
                var p = srv.getPlayerList().getPlayers().getFirst();
                var foe = attacker;
                System.out.println("[hush] struck: " + p.position() + " by " + foe.position() + " gone " + foe.getRemovalReason());
                dev.rick.jjk.config.JJKConfig.get().firstDeath.enabled = true;
                p.hurtServer(p.level(), p.damageSources().mobAttack(foe), 1000);
                dev.rick.jjk.config.JJKConfig.get().firstDeath.enabled = false;
                foe.setNoAi(false);
            });
            case "answer" -> server.runOnServer(srv -> dev.rick.jjk.firstdeath.FirstDeath.answer(srv.getPlayerList().getPlayers().getFirst(),
                    dev.rick.jjk.firstdeath.Thought.valueOf(w[1].toUpperCase(java.util.Locale.ROOT)).ordinal()));
            default -> server.runCommand("execute as @p at @s run " + line);
        }
    }

    private static void live(ClientGameTestContext ctx, TestServerContext server, Path file) throws java.io.IOException {
        String[] window = System.getenv().getOrDefault("JJK_SIZE", "1280x720").split("x");
        ctx.getInput().resizeWindow(Integer.parseInt(window[0]), Integer.parseInt(window[1]));
        ctx.runOnClient(mc -> {
            mc.options.fov().set(75);
            if (!mc.gui.hud.isHidden()) mc.gui.hud.toggle();
        });
        int at = 0;
        System.out.println("[hush] live");
        while (true) {
            List<String> lines = Files.exists(file) ? Files.readAllLines(file) : List.of();
            if (at >= lines.size()) {
                ctx.waitTicks(4);
                continue;
            }
            String line = lines.get(at++).trim();
            String[] w = line.split("\\s+", 2);
            switch (w[0]) {
                case "" -> {}
                case "quit" -> {
                    return;
                }
                case "wait" -> {
                    // (Filming, a wait is drawn once in a while, for the land to be built, and its last moments; tools/film.py.)
                    int n = Integer.parseInt(w[1]);
                    try {
                        for (; FILMING && n > 8; n--) {
                            Recorder.idle = n % 5 != 0;
                            ctx.waitTick();
                        }
                    } finally {
                        Recorder.idle = false;
                    }
                    ctx.waitTicks(n);
                }
                // Time that goes by undrawn, but for its last moments ("skip ticks").
                case "skip" -> {
                    int n = Integer.parseInt(w[1]), last = Math.min(n, 12);
                    Recorder.idle = true;
                    server.runCommand("tick rate 100");
                    try {
                        ctx.waitTicks(n - last);
                    } finally {
                        Recorder.idle = false;
                        server.runCommand("tick rate 20");
                    }
                    ctx.waitTicks(last);
                }
                case "shot" -> ctx.takeScreenshot(w[1]);
                // One of the mod's keys, pressed, held down or let go of ("key skill_5", "hold guard", "drop guard"); a burst of
                // pictures so many ticks apart ("burst name count every").
                case "key", "hold", "drop" -> {
                    java.util.function.Function<net.minecraft.client.Options, net.minecraft.client.KeyMapping> k =
                            o -> java.util.Arrays.stream(o.keyMappings).filter(m -> m.getName().equals("key.jjk." + w[1])).findFirst().orElseThrow();
                    if (w[0].equals("key")) ctx.getInput().pressKey(k);
                    else if (w[0].equals("hold")) ctx.getInput().holdKey(k);
                    else ctx.getInput().releaseKey(k);
                }
                // Why the last key did nothing.
                case "why" -> server.runOnServer(srv -> System.out.println("[hush] refused: "
                        + dev.rick.jjk.core.ability.Casters.get(srv.getPlayerList().getPlayers().getFirst()).lastRefusal));
                case "burst" -> {
                    String[] b = w[1].split(" ");
                    for (int i = 0; i < Integer.parseInt(b[1]); i++) {
                        ctx.takeScreenshot(b[0] + String.format("%02d", i));
                        ctx.waitTicks(Integer.parseInt(b[2]));
                    }
                }
                // Holds the use key down, or lets go of it.
                case "use" -> {
                    if (w[1].equals("on")) ctx.getInput().holdKey(o -> o.keyUse);
                    else ctx.getInput().releaseKey(o -> o.keyUse);
                }
                // A film of the next ticks ("film name ticks [speed]"), straight into a video (tools/film.py). Lines after it that begin
                // with "+n" are done n ticks into it.
                case "film" -> {
                    String[] f = w[1].split(" ");
                    java.util.Map<Integer, List<String>> then = new java.util.HashMap<>();
                    for (; at < lines.size() && lines.get(at).startsWith("+"); at++) {
                        String[] l = lines.get(at).substring(1).split("\\s+", 2);
                        then.computeIfAbsent(Integer.parseInt(l[0]), k -> new java.util.ArrayList<>()).add(l[1]);
                    }
                    int[] n = {0};
                    Recorder.film(ctx, f[0], Integer.parseInt(f[1]), f.length > 2 ? Double.parseDouble(f[2]) : 1, () -> {
                        for (String l : then.getOrDefault(n[0], List.of())) during(ctx, server, l);
                        if (letGo > 0 && server.computeOnServer(srv -> {
                            var q = dev.rick.jjk.rest.Pulls.of(srv.getPlayerList().getPlayers().getFirst());
                            return q != null && q.life() <= letGo;
                        })) {
                            letGo = 0;
                            ctx.getInput().releaseKey(o -> o.keyUse);
                        }
                        n[0]++;
                    });
                }
                // How the fighters look ("skins gojo yuji": the player's, the dummies'; "-" for their own).
                case "skins" -> {
                    String[] f = w[1].split(" ");
                    FilmSkins.hero = f[0].equals("-") ? null : f[0];
                    FilmSkins.dummy = f.length < 2 || f[1].equals("-") ? null : f[1];
                }
                // An empty sky behind the shot: no clouds, no particles but what a move is made of.
                case "clean" -> ctx.runOnClient(mc -> {
                    mc.options.cloudStatus().set(net.minecraft.client.CloudStatus.OFF);
                    mc.options.particles().set(net.minecraft.server.level.ParticleStatus.MINIMAL);
                });
                // Keeps where the player stands and looks ("mark"), and goes back to that spot, in whichever world they are now ("back").
                case "mark" -> mark = server.computeOnServer(srv -> {
                    var p = srv.getPlayerList().getPlayers().getFirst();
                    return new double[] {p.getX(), p.getY(), p.getZ(), p.getYRot(), p.getXRot()};
                });
                case "back" -> server.runOnServer(srv -> {
                    var p = srv.getPlayerList().getPlayers().getFirst();
                    p.teleportTo(p.level(), mark[0], mark[1], mark[2], java.util.Set.of(), (float) mark[3], (float) mark[4], true);
                });
                // Onto the nearest plains.
                case "plains" -> server.runOnServer(srv -> {
                    var p = srv.getPlayerList().getPlayers().getFirst();
                    var l = srv.getLevel(Level.OVERWORLD);
                    var there = l.findClosestBiome3d(b -> b.is(net.minecraft.world.level.biome.Biomes.PLAINS) || b.is(net.minecraft.world.level.biome.Biomes.MEADOW), p.blockPosition(), 6400, 32, 64).getFirst();
                    l.getChunk(there.getX() >> 4, there.getZ() >> 4);
                    p.teleportTo(l, there.getX() + 0.5, l.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, there.getX(), there.getZ()), there.getZ() + 0.5, java.util.Set.of(), 0, 0, true);
                });
                // The film city (FilmCity), its crossing at the player's feet.
                case "city" -> server.runOnServer(srv -> {
                    var p = srv.getPlayerList().getPlayers().getFirst();
                    FilmCity.build(p.level(), p.blockPosition().below());
                });
                case "pair" -> ShowcaseCamera.pair = Float.parseFloat(w[1]);
                // The guide book, open at a chapter; "leaf" turns so many leaves of it.
                case "guide" -> {
                    ctx.runOnClient(mc -> {
                        var g = new dev.rick.jjk.client.guide.GuideScreen();
                        mc.gui.setScreen(g);
                        g.chapter(w[1]);
                        System.out.println("[guide] " + g.pages() + " pages");
                    });
                    ctx.waitTicks(10);
                }
                case "leaf" -> {
                    ctx.runOnClient(mc -> mc.gui.screen().mouseScrolled(0, 0, 0, -Integer.parseInt(w[1])));
                    ctx.waitTicks(10);
                }
                case "close" -> ctx.runOnClient(mc -> mc.gui.setScreen(null));
                // A curtain so many blocks ahead of the player.
                case "curtain" -> server.runOnServer(srv -> {
                    var p = srv.getPlayerList().getPlayers().getFirst();
                    var way = p.getLookAngle().multiply(1, 0, 1).normalize().scale(Double.parseDouble(w[1]));
                    BlockPos b = BlockPos.containing(p.position().add(way));
                    dev.rick.jjk.hush.Curtain.fall(p.level(), net.minecraft.world.phys.Vec3.atBottomCenterOf(new BlockPos(b.getX(), p.level().getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, b.getX(), b.getZ()), b.getZ())), 0);
                });
                // What is copied of the chunks round so many places (nobody has built there: it should be nothing), "x z places".
                case "wild" -> server.runOnServer(srv -> wild(srv.getLevel(Level.OVERWORLD), srv.getLevel(Hush.KEY), w[1]));
                // A house, or a base a hundred blocks across, at the player's feet.
                case "house" -> server.runOnServer(srv -> Builds.house(srv.getLevel(Level.OVERWORLD), srv.getPlayerList().getPlayers().getFirst().blockPosition().offset(4, -1, 4)));
                case "base" -> server.runOnServer(srv -> Builds.base(srv.getLevel(Level.OVERWORLD), srv.getPlayerList().getPlayers().getFirst().blockPosition().offset(6, -1, 6), 100));
                case "took" -> {
                    System.out.println(String.format("[hush] longest tick %.2f ms, %d put down", HushBuilds.longest / 1e6, HushBuilds.put));
                    HushBuilds.longest = HushBuilds.put = 0;
                }
                // To a spot of the fighter's place that stands near, in its own terms: "x y z yaw pitch".
                case "at" -> server.runOnServer(srv -> {
                    var p = srv.getPlayerList().getPlayers().getFirst();
                    String[] a = w[1].split(" ");
                    var place = dev.rick.jjk.hush.HushPlaces.nearest(srv.getLevel(Hush.KEY), p.position(), false);
                    var to = place.stage().at(Double.parseDouble(a[0]), Double.parseDouble(a[1]) - 1.62, Double.parseDouble(a[2]));
                    p.teleportTo(srv.getLevel(Hush.KEY), to.x, to.y, to.z, java.util.Set.of(), Float.parseFloat(a[3]), Float.parseFloat(a[4]), true);
                });
                // They have had their awakening, and beaten the curses before it ("learned 3": and so many of them).
                case "learned" -> server.runOnServer(srv -> {
                    var p = srv.getPlayerList().getPlayers().getFirst();
                    String who = p.getAttachedOrElse(dev.rick.jjk.registry.ModAttachments.CHARACTER, "");
                    for (var x : dev.rick.jjk.sanctum.Sanctum.values()) if (x.teaches && x.gives.id.equals(who)) p.setAttached(dev.rick.jjk.registry.ModAttachments.LESSONS, java.util.List.of(x.id));
                    var dens = dev.rick.jjk.curse.Lair.Den.values();
                    for (int i = 0; i < Integer.parseInt(w[1]); i++) dev.rick.jjk.curse.Lairs.remember(p, dens[i].kind);
                });
                // Plays the scene of the place one is at up to a tick of it, and holds the world there: "until 262". "until go" lets it go.
                case "until" -> {
                    if (w[1].equals("go")) server.runCommand("tick unfreeze");
                    else {
                        long to = begun(server) + Long.parseLong(w[1]);
                        server.runCommand("tick unfreeze");
                        while (server.computeOnServer(srv -> {
                            boolean there = srv.overworld().getGameTime() >= to;
                            if (there) srv.tickRateManager().setFrozen(true);
                            return !there;
                        })) ctx.waitTick();
                        ctx.waitTicks(3);
                    }
                }
                case "reload" -> {
                    ctx.runOnClient(mc -> mc.reloadResourcePacks());
                    ctx.waitTicks(20);
                    ctx.waitFor(mc -> mc.gui.overlay() == null, 1200);
                }
                // The player's kit awakens, meter or no meter (Yuji's: Sukuna has him).
                case "awaken" -> server.runOnServer(srv -> dev.rick.jjk.core.ability.Casters.get(srv.getPlayerList().getPlayers().getFirst()).enterAwakening());
                // Unlimited Purple, so far ahead.
                // His song from so many seconds in, a picture for each twentieth of a second ("song name count from").
                case "song" -> {
                    String[] b = w[1].split(" ");
                    for (int i = 0; i < Integer.parseInt(b[1]); i++) {
                        float to = Float.parseFloat(b[2]) + i / 20f;
                        ctx.runOnClient(mc -> dev.rick.jjk.client.fx.VoxelJackpot.at(to));
                        ctx.takeScreenshot(b[0] + String.format("%03d", i));
                        ctx.waitTick();
                    }
                }
                // A mark on the player, or on the nearest dummy: "wound me|it KIND HUE x y z from angle size".
                case "wound" -> server.runOnServer(srv -> {
                    String[] a = w[1].split(" ");
                    var p = srv.getPlayerList().getPlayers().getFirst();
                    net.minecraft.world.entity.LivingEntity e = a[0].equals("me") ? p
                            : p.level().getEntitiesOfClass(dev.rick.jjk.entity.TrainingDummy.class, p.getBoundingBox().inflate(24)).getFirst();
                    if (a.length < 9) {
                        e.removeAttached(dev.rick.jjk.registry.ModAttachments.WOUNDS);
                        return;
                    }
                    float size = Float.parseFloat(a[8]);
                    var all = new java.util.ArrayList<>(dev.rick.jjk.core.wounds.Wounds.of(e).wounds());
                    all.add(new dev.rick.jjk.core.wounds.Wound(dev.rick.jjk.core.wounds.Wound.Kind.valueOf(a[1]), dev.rick.jjk.core.wounds.Wound.Hue.valueOf(a[2]), Float.parseFloat(a[3]),
                            Float.parseFloat(a[4]), Float.parseFloat(a[5]), Integer.parseInt(a[6]), Integer.parseInt(a[7]), size, size, all.size() * 17 + 5, p.level().getGameTime()));
                    e.setAttached(dev.rick.jjk.registry.ModAttachments.WOUNDS, new dev.rick.jjk.core.wounds.Wound.Body(java.util.List.copyOf(all), false));
                });
                // Hakari's gamble pays out.
                case "jackpot" -> server.runOnServer(srv -> {
                    try {
                        var m = dev.rick.jjk.hakari.HakariCharacter.class.getDeclaredMethod("jackpot", net.minecraft.world.entity.LivingEntity.class, int.class, boolean.class);
                        m.setAccessible(true);
                        m.invoke(null, srv.getPlayerList().getPlayers().getFirst(), 777, false);
                    } catch (ReflectiveOperationException x) {
                        throw new AssertionError(x);
                    }
                });
                // Ryu, so many blocks ahead, his ultimate ready; and his answer to the player's beam the moment he may ("answer 0.6": how well he plays it).
                case "rival" -> server.runOnServer(srv -> {
                    var p = srv.getPlayerList().getPlayers().getFirst();
                    var look = p.getLookAngle().multiply(1, 0, 1).normalize().scale(Double.parseDouble(w[1]));
                    var r = new dev.rick.jjk.entity.TrainingDummy(dev.rick.jjk.registry.ModEntities.TRAINING_DUMMY, p.level());
                    r.setPos(p.position().add(look));
                    r.setYRot(p.getYRot() + 180);
                    r.setYHeadRot(p.getYRot() + 180);
                    r.setYBodyRot(p.getYRot() + 180);
                    p.level().addFreshEntity(r);
                    dev.rick.jjk.core.character.CharacterService.assign(r, dev.rick.jjk.core.character.Characters.get(dev.rick.jjk.ryu.RyuCharacter.ID));
                    var rc = dev.rick.jjk.core.ability.Casters.get(r);
                    rc.setNoCost(true);
                    rc.setAwakening(rc.maxAwakening());
                    rival = r.getId();
                });
                case "answer" -> {
                    for (int i = 0; i < 120; i++) {
                        if (server.computeOnServer(srv -> {
                            if (!(srv.overworld().getEntity(rival) instanceof dev.rick.jjk.entity.TrainingDummy r)) return false;
                            dev.rick.jjk.core.domain.clash.ClashManager.setBotSkill(r, Float.parseFloat(w[1]));
                            return dev.rick.jjk.core.clash.BeamClashManager.windowOpen(r)
                                    && dev.rick.jjk.core.ability.Casters.get(r).input(dev.rick.jjk.core.ability.AbilitySlot.ULTIMATE, true, 0, 0, null);
                        })) break;
                        ctx.waitTick();
                    }
                }
                // A burst through a clash, the player's dial pressed in its best part ("duel name count").
                case "duel" -> {
                    String[] b = w[1].split(" ");
                    for (int i = 0; i < Integer.parseInt(b[1]); i++) {
                        ctx.takeScreenshot(b[0] + String.format("%03d", i));
                        ctx.runOnClient(mc -> {
                            var k = dev.rick.jjk.client.clash.BeamClashClient.check();
                            if (k != null && k.predicted < 0 && k.angle(System.currentTimeMillis()) >= k.zoneStart) dev.rick.jjk.client.clash.BeamClashClient.press();
                        });
                        ctx.waitTick();
                    }
                }
                // What the Finger Bearer is up to, for so many ticks ("bearer LOOM 60").
                case "bearer" -> server.runOnServer(srv -> bearer(srv, w[1]));
                case "disaster" -> server.runOnServer(srv -> disaster(srv, w[1]));
                case "cam" -> {
                    String[] a = w[1].split(" ");
                    ctx.runOnClient(mc -> {
                        if (a[0].equals("off")) ShowcaseCamera.off();
                        else if (a[0].equals("hold")) ShowcaseCamera.frozen = true;
                        else ShowcaseCamera.cut(a);
                    });
                }
                case "nuke" -> server.runOnServer(srv -> {
                    var p = srv.getPlayerList().getPlayers().getFirst();
                    var there = p.position().add(p.getLookAngle().multiply(1, 0, 1).normalize().scale(Double.parseDouble(w[1]))).add(0, 4, 0);
                    dev.rick.jjk.gojo.UnlimitedPurple.start(p.level(), p, dev.rick.jjk.entity.BlueEntity.spawn(p.level(), p, there, dev.rick.jjk.entity.BlueEntity.Params.max()));
                });
                // Gojo's Blue, Red and Purple in cubes, or as they are.
                // The game's own camera moves, on or off.
                case "work" -> ctx.runOnClient(mc -> dev.rick.jjk.config.JJKConfig.get().client.cameraWork = Integer.parseInt(w[1]));
                // One of her clips on Rika, here and now ("play rika_idle_peer").
                case "play" -> play(ctx, w[1]);
                case "rika" -> ctx.runOnClient(mc -> dev.rick.jjk.client.render.RikaRenderer.voxel = w[1].equals("draft"));
                case "voxel" -> ctx.runOnClient(mc -> dev.rick.jjk.config.JJKConfig.get().client.voxels = w[1].equals("on"));
                case "fov" -> ctx.runOnClient(mc -> mc.options.fov().set(Integer.parseInt(w[1])));
                case "hud" -> ctx.runOnClient(mc -> mc.gui.hud.toggle());
                case "view" -> ctx.runOnClient(mc -> mc.options.setCameraType(net.minecraft.client.CameraType.values()[Integer.parseInt(w[1])]));
                case "render" -> ctx.runOnClient(mc -> mc.options.renderDistance().set(Integer.parseInt(w[1])));
                case "chunks" -> ctx.waitFor(mc -> mc.levelRenderer.hasRenderedAllSections(), 2400);
                case "color" -> ctx.runOnClient(mc -> dev.rick.jjk.client.hush.HushLook.color(Float.parseFloat(w[1])));
                default -> server.runCommand("execute as @p at @s run " + line);
            }
            System.out.println("[hush] did " + line);
        }
    }
}
