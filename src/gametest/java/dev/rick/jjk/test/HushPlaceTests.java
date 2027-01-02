package dev.rick.jjk.test;

import dev.rick.jjk.firstdeath.Keepsakes;
import dev.rick.jjk.hush.Hush;
import dev.rick.jjk.hush.HushBuilds;
import dev.rick.jjk.hush.HushGates;
import dev.rick.jjk.hush.HushPlaces;
import dev.rick.jjk.sanctum.EveningLine;
import dev.rick.jjk.sanctum.Sanctum;
import dev.rick.jjk.sanctum.Sanctums;
import dev.rick.jjk.sanctum.Stage;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

/** The fighters' places that stand in the Hush (hush/HushPlaces), and what happens in them. */
public class HushPlaceTests {
    private static ServerLevel hush(GameTestHelper h) {
        return h.getLevel().getServer().getLevel(Hush.KEY);
    }

    /** Where a scene plays: nobody is led there, so nobody has looked it up yet. */
    private static HushPlaces.Place scene(GameTestHelper h, Sanctum s) {
        var call = HushPlaces.call(hush(h), s);
        h.getLevel().getServer().managedBlock(call::isDone);
        return call.join();
    }

    private static HushPlaces.Place place(GameTestHelper h) {
        // (Where the finger is remembered; where it lies is {@link RestTests}'.)
        var call = HushPlaces.call(hush(h), Sanctum.OLD_COLLECTION);
        h.getLevel().getServer().managedBlock(call::isDone);
        return call.join();
    }

    /** It stands in the Hush; at the same spot in the world there is nothing of it. */
    @GameTest(maxTicks = 100)
    public void theyStandOnlyInTheHush(GameTestHelper h) {
        HushPlaces.Place p = place(h);
        ServerLevel hush = hush(h), world = h.getLevel();
        HushBuilds.now(hush, ChunkPos.containing(p.heart()));
        world.getChunk(p.heart());
        int there = 0, here = 0;
        for (BlockPos q : BlockPos.betweenClosed(p.heart().offset(-7, -1, -5), p.heart().offset(7, 4, 6))) {
            BlockState s = hush.getBlockState(q);
            if (s.isAir()) continue;
            there++;
            if (world.getBlockState(q).equals(s)) here++;
        }
        h.assertTrue(hush.getBlockState(p.heart().above(3)).is(Blocks.COPPER_BULB.waxed().unaffected()), "The lamp hangs over the table");
        h.assertTrue(there > 240, "The room is there: " + there);
        h.assertTrue(here == 0, "None of it stands in the world: " + here);
        h.succeed();
    }

    /** What players built where it stands isn't copied into it. */
    @GameTest(maxTicks = 100)
    public void noRuinIsCopiedIntoOne(GameTestHelper h) {
        HushPlaces.Place p = place(h);
        ServerLevel world = h.getLevel();
        // (The west end of the yard, where no other test looks.)
        BlockPos yard = p.heart().offset(-24, 0, -40);
        world.getChunk(yard);
        for (BlockPos q : BlockPos.betweenClosed(yard, yard.offset(6, 4, 6))) world.setBlock(q, Blocks.DIAMOND_BLOCK.defaultBlockState(), 2);
        HushBuilds.now(hush(h), ChunkPos.containing(yard));
        for (BlockPos q : BlockPos.betweenClosed(yard.offset(-2, -1, -2), yard.offset(8, 5, 8)))
            h.assertTrue(!hush(h).getBlockState(q).is(Blocks.DIAMOND_BLOCK), "Copied into the place at " + q);
        h.assertTrue(hush(h).getBlockState(yard.below()).is(Blocks.GRASS_BLOCK), "And the yard is whole");
        h.succeed();
    }

    /** One of each in a world, within reach of the spawn, on dry land, and clear of the gates. */
    @GameTest
    public void thereIsOneOfEachWithinReach(GameTestHelper h) {
        ServerLevel hush = hush(h);
        BlockPos spawn = HushPlaces.from(h.getLevel().getServer());
        var all = HushPlaces.all(hush).join();
        h.assertTrue(all.stream().map(HushPlaces.Place::id).distinct().count() == all.size(), "No kind twice");
        for (HushPlaces.Place p : all) {
            double d = Math.sqrt(p.heart().atY(0).distSqr(spawn.atY(0)));
            boolean found = !p.set() && !p.sanctum().teaches;
            h.assertTrue(found ? d > HushPlaces.NEAR - 40 && d < HushPlaces.FAR + 40 : d > HushPlaces.FAR, p.title() + " is " + (int) d + " blocks from the spawn");
            for (int gx = -1; gx < 2; gx++) for (int gz = -1; gz < 2; gz++) {
                HushGates.Gate g = HushGates.find(hush, p.heart().getX() + gx * HushGates.CELL, p.heart().getZ() + gz * HushGates.CELL).join();
                double off = Math.max(Math.abs(g.at().getX() - p.heart().getX()), Math.abs(g.at().getZ() - p.heart().getZ()));
                h.assertTrue(off > 60, "A gate " + off + " blocks from a place");
            }
        }
        h.succeed();
    }

    /** The curses' places stand there; each curse is in its room for a fighter who comes, and wakes; its stake holds until then. */
    @GameTest(maxTicks = 1400)
    public void theCursesAreAtHome(GameTestHelper h) {
        ServerLevel hush = hush(h);
        var all = dev.rick.jjk.hush.HushLairs.all(hush).join();
        ServerPlayer p = h.makeMockServerPlayerInLevel();
        p.connection.handleAcceptPlayerLoad(new net.minecraft.network.protocol.game.ServerboundPlayerLoadedPacket());
        p.setGameMode(net.minecraft.world.level.GameType.SURVIVAL);
        dev.rick.jjk.core.character.CharacterService.assign(p, dev.rick.jjk.core.character.Characters.get("yuji"));
        p.addEffect(new net.minecraft.world.effect.MobEffectInstance(net.minecraft.world.effect.MobEffects.RESISTANCE, 2000, 4));
        var dens = dev.rick.jjk.curse.Lair.Den.values();
        for (var at : all) for (int x = -2; x < 3; x++) for (int z = -2; z < 3; z++) {
            ChunkPos c = ChunkPos.containing(at.heart().offset(x * 16, 0, z * 16));
            HushBuilds.now(hush, c);
            hush.setChunkForced(c.x(), c.z(), true);
        }
        BlockPos stake = all.get(1).heart().offset(0, -16, 0);
        h.assertTrue(hush.getBlockState(stake).is(dev.rick.jjk.curse.CurtainStakeBlock.BLOCK), "The stake stands: " + hush.getBlockState(stake));
        double[][] stand = {{-3.5, 6, 2.5}, {-1.5, 12, 7.5}, {8.5, -16, 0.5}};
        int[] i = {0, 0};
        // (The last three only once their fighter has awakened.)
        for (int n = 0; n < 3; n++) dev.rick.jjk.curse.Lairs.remember(p, dens[n].kind);
        h.assertTrue(dev.rick.jjk.curse.Lairs.next(p) == null, "Nobody is led to " + dev.rick.jjk.curse.Lairs.next(p) + " yet");
        for (Sanctum s : Sanctum.values()) if (s.teaches && s.gives.id.equals("yuji")) p.setAttached(dev.rick.jjk.registry.ModAttachments.LESSONS, java.util.List.of(s.id));
        h.assertTrue(dev.rick.jjk.curse.Lairs.next(p) == dev.rick.jjk.curse.Lair.Den.JOGO, "And now they are: " + dev.rick.jjk.curse.Lairs.next(p));
        for (int n = 0; n < 3; n++) dev.rick.jjk.hush.HushPlaces.so(hush.getServer(), "done/" + p.getStringUUID() + "/yuji/" + dens[n].kind, false);
        float life = p.getMaxHealth();
        h.onEachTick(() -> {
            if (i[0] >= dens.length) return;
            var d = dens[i[0]];
            Vec3 to = all.get(d.lair.ordinal()).at(i[0] < stand.length ? stand[i[0]] : new double[] {0.5, 1, 0.5});
            if (i[1]++ == 0) p.teleportTo(hush, to.x, to.y, to.z, java.util.Set.of(), 0, 0, true);
            var it = dev.rick.jjk.curse.Lairs.in(d);
            if (i[1] > 400) h.fail(d + " isn't at home: " + it + " awake " + dev.rick.jjk.curse.Lairs.awake(d) + " at " + p.position().subtract(Vec3.atLowerCornerOf(all.get(d.lair.ordinal()).heart())) + " ticking " + hush.isPositionEntityTicking(BlockPos.containing(all.get(d.lair.ordinal()).at(d.at))) + " there " + hush.players().contains(p) + " nobody " + dev.rick.jjk.firstdeath.FirstDeath.isNobody(p) + " beaten " + dev.rick.jjk.curse.Lairs.beaten(p, d.kind));
            if (it == null || !dev.rick.jjk.curse.Lairs.awake(d)) return;
            it.hurtServer(hush, hush.damageSources().genericKill(), 10000);
            i[0]++;
            i[1] = 0;
            if (i[0] < dens.length) return;
            // (Less what the Hush takes of them.)
            h.assertTrue(dev.rick.jjk.disaster.Spoils.of(p).size() == 3 && p.getMaxHealth() > life + 4.9f, "A heart for each of the three: " + life + ", now " + p.getMaxHealth());
            for (var at : all) for (int x = -2; x < 3; x++) for (int z = -2; z < 3; z++) hush.setChunkForced((at.heart().getX() >> 4) + x, (at.heart().getZ() >> 4) + z, false);
            p.discard();
            h.succeed();
        });
    }

    private static ServerPlayer visitor(GameTestHelper h, Stage s) {
        ServerPlayer p = h.makeMockServerPlayerInLevel();
        p.setGameMode(net.minecraft.world.level.GameType.SURVIVAL);
        p.connection.handleAcceptPlayerLoad(new net.minecraft.network.protocol.game.ServerboundPlayerLoadedPacket());
        p.teleportTo(hush(h), s.heart().x, s.heart().y, s.heart().z - 4, java.util.Set.of(), 0, 0, true);
        return p;
    }

    /**
     * Skipped, it still gives the finger, and that is the only one there is: whoever comes next gets none, until it is lost and so
     * back in its place. Then the scene in full: a minute in which nothing reaches the hero. (One test: there is one place.)
     */
    @GameTest(maxTicks = 1500)
    public void itGivesTheOneFingerThereIs(GameTestHelper h) {
        HushPlaces.Place at = place(h);
        var server = h.getLevel().getServer();
        HushPlaces.giveBack(server, at.sanctum());
        HushBuilds.now(hush(h), ChunkPos.containing(at.heart()));
        ServerPlayer first = visitor(h, at.stage()), next = visitor(h, at.stage());
        Sanctums.play(first, at.stage());
        h.runAfterDelay(10, () -> {
            h.assertTrue(!Sanctums.playing(next), "One at a time");
            Sanctums.skip(first);
            Sanctums.skip(first);
            h.assertTrue(!Sanctums.playing(first) && count(first) == 1, "Over, with one finger: " + count(first));
            h.assertTrue(HushPlaces.given(server, at.sanctum()), "It has been given");
        });
        h.runAfterDelay(30, () -> {
            h.assertTrue(!Sanctums.playing(next) && count(next) == 0, "There is none left for the next");
            Sanctums.play(next, at.stage());
            Sanctums.skip(next);
            h.assertTrue(count(next) == 0, "Not even with the scene");
            // Dropped, and burned.
            for (int i = 0; i < first.getInventory().getContainerSize(); i++) {
                var s = first.getInventory().getItem(i);
                if (!Keepsakes.kept(s, at.sanctum().gives)) continue;
                var lying = new net.minecraft.world.entity.item.ItemEntity(first.level(), first.getX(), first.getY(), first.getZ(), s.copyAndClear());
                first.level().addFreshEntity(lying);
                lying.kill(first.level());
            }
        });
        h.runAfterDelay(34, () -> {
            h.assertTrue(count(first) == 0 && !HushPlaces.given(server, at.sanctum()), "Lost, it is back in its place");
            first.discard();
            Sanctums.play(next, at.stage());
        });
        h.runAfterDelay(634, () -> {
            h.assertTrue(Sanctums.playing(next), "Still going, half a minute in");
            h.assertTrue(count(next) == 0, "Nothing given yet");
            h.assertTrue(!next.hurtServer(next.level(), next.damageSources().generic(), 4), "Nothing reaches them");
        });
        h.runAfterDelay(34 + Sanctum.OLD_COLLECTION.length + 40, () -> {
            h.assertTrue(!Sanctums.playing(next) && count(next) == 1, "Over, with one finger: " + count(next));
            next.discard();
            h.succeed();
        });
    }

    /** Hakari's station: it stands, its scene ends with the ticket in hand. */
    @GameTest(maxTicks = 1500)
    public void theStationGivesTheTicket(GameTestHelper h) {
        HushPlaces.Place at = scene(h, Sanctum.EVENING_LINE);
        var server = h.getLevel().getServer();
        HushPlaces.giveBack(server, at.sanctum());
        for (int x = -2; x <= 2; x++) for (int z = -1; z <= 1; z++) HushBuilds.now(hush(h), ChunkPos.containing(at.heart().offset(x * 14, 0, z * 14)));
        h.assertTrue(hush(h).getBlockState(at.heart().offset(3, 4, 0)).is(Blocks.COPPER_BULB.waxed().unaffected()), "The lamps hang over the platform");
        h.assertTrue(hush(h).getBlockState(at.heart().offset(0, -1, 4)).is(Blocks.RAIL), "The line runs by it");
        ServerPlayer p = visitor(h, at.stage());
        Sanctums.play(p, at.stage());
        h.runAfterDelay(Sanctum.EVENING_LINE.given - 40, () -> h.assertTrue(Sanctums.playing(p) && count(p, Sanctum.EVENING_LINE) == 0, "Not found yet"));
        h.runAfterDelay(Sanctum.EVENING_LINE.length + 40, () -> {
            h.assertTrue(!Sanctums.playing(p) && count(p, Sanctum.EVENING_LINE) == 1, "Over, with one ticket: " + count(p, Sanctum.EVENING_LINE));
            h.assertTrue(at.stage().sanctum().script.inside(at.stage().local(p.position())), "Left on the platform, at " + at.stage().local(p.position()));
            var held = p.getMainHandItem();
            h.assertTrue(Keepsakes.kept(held, Sanctum.EVENING_LINE.gives), "In their hand: " + held);
            held.use(p.level(), p, net.minecraft.world.InteractionHand.MAIN_HAND);
            h.assertTrue(dev.rick.jjk.firstdeath.FirstDeath.isNobody(p) && Keepsakes.kept(p.getMainHandItem(), at.sanctum().gives), "Using it does nothing: it takes a death");
            p.discard();
            h.succeed();
        });
    }

    /** Yuta's crash site: it stands, its scene ends with the ring in hand. */
    @GameTest(maxTicks = 1500)
    public void theCrashSiteGivesTheRing(GameTestHelper h) {
        HushPlaces.Place at = scene(h, Sanctum.BROKEN_MILE);
        var server = h.getLevel().getServer();
        HushPlaces.giveBack(server, at.sanctum());
        for (int x = -2; x <= 2; x++) for (int z = -1; z <= 1; z++) HushBuilds.now(hush(h), ChunkPos.containing(at.heart().offset(x * 14, 0, z * 14)));
        h.assertTrue(hush(h).getBlockState(at.heart().offset(3, -1, 4)).is(Blocks.CONCRETE.gray()) || hush(h).getBlockState(at.heart().offset(4, -1, 4)).is(Blocks.CONCRETE.gray()), "The road runs by it");
        ServerPlayer p = visitor(h, at.stage());
        Sanctums.play(p, at.stage());
        h.runAfterDelay(Sanctum.BROKEN_MILE.given - 40, () -> h.assertTrue(Sanctums.playing(p) && count(p, Sanctum.BROKEN_MILE) == 0, "Not found yet"));
        h.runAfterDelay(Sanctum.BROKEN_MILE.length + 40, () -> {
            h.assertTrue(!Sanctums.playing(p) && count(p, Sanctum.BROKEN_MILE) == 1, "Over, with one ring: " + count(p, Sanctum.BROKEN_MILE));
            h.assertTrue(at.stage().sanctum().script.inside(at.stage().local(p.position())), "Left by the road, at " + at.stage().local(p.position()));
            var held = p.getMainHandItem();
            h.assertTrue(Keepsakes.kept(held, Sanctum.BROKEN_MILE.gives), "In their hand: " + held);
            held.use(p.level(), p, net.minecraft.world.InteractionHand.MAIN_HAND);
            h.assertTrue(dev.rick.jjk.firstdeath.FirstDeath.isNobody(p) && Keepsakes.kept(p.getMainHandItem(), at.sanctum().gives), "Using it does nothing: it takes a death");
            p.discard();
            h.succeed();
        });
    }

    /** The resort, where it stands: over, and the blindfold is in their hand. */
    @GameTest(maxTicks = 1500)
    public void sevenPalmsEndsWithTheBlindfold(GameTestHelper h) {
        HushPlaces.Place at = scene(h, Sanctum.SEVEN_PALMS);
        var server = h.getLevel().getServer();
        HushPlaces.giveBack(server, at.sanctum());
        for (int x = -2; x <= 2; x++) for (int z = -1; z <= 1; z++) HushBuilds.now(hush(h), ChunkPos.containing(at.heart().offset(x * 14, 0, z * 14)));
        h.assertTrue(hush(h).getBlockState(BlockPos.containing(at.stage().at(0, -0.5, 2))).is(Blocks.SMOOTH_SANDSTONE), "The walk by the sea is there");
        ServerPlayer p = visitor(h, at.stage());
        Sanctums.play(p, at.stage());
        h.runAfterDelay(Sanctum.SEVEN_PALMS.given - 40, () -> h.assertTrue(Sanctums.playing(p) && count(p, Sanctum.SEVEN_PALMS) == 0, "Not found yet"));
        h.runAfterDelay(Sanctum.SEVEN_PALMS.length + 40, () -> {
            h.assertTrue(!Sanctums.playing(p) && count(p, Sanctum.SEVEN_PALMS) == 1, "Over, with one blindfold: " + count(p, Sanctum.SEVEN_PALMS));
            h.assertTrue(at.stage().sanctum().script.inside(at.stage().local(p.position())), "Left at the resort, at " + at.stage().local(p.position()));
            var held = p.getMainHandItem();
            h.assertTrue(Keepsakes.kept(held, Sanctum.SEVEN_PALMS.gives), "In their hand: " + held);
            held.use(p.level(), p, net.minecraft.world.InteractionHand.MAIN_HAND);
            h.assertTrue(dev.rick.jjk.firstdeath.FirstDeath.isNobody(p) && Keepsakes.kept(p.getMainHandItem(), at.sanctum().gives), "Using it does nothing: it takes a death");
            p.discard();
            h.succeed();
        });
    }

    /** The dojo, where it stands: over, and the worn sword is in their hand. */
    @GameTest(maxTicks = 1500)
    public void theStillYardEndsWithTheSword(GameTestHelper h) {
        HushPlaces.Place at = scene(h, Sanctum.STILL_YARD);
        var server = h.getLevel().getServer();
        HushPlaces.giveBack(server, at.sanctum());
        for (int x = -2; x <= 2; x++) for (int z = -1; z <= 1; z++) HushBuilds.now(hush(h), ChunkPos.containing(at.heart().offset(x * 14, 0, z * 14)));
        h.assertTrue(hush(h).getBlockState(BlockPos.containing(at.stage().at(8, -0.5, 0))).is(Blocks.STONE_BRICKS), "The yard is there");
        ServerPlayer p = visitor(h, at.stage());
        Sanctums.play(p, at.stage());
        h.runAfterDelay(Sanctum.STILL_YARD.given - 40, () -> h.assertTrue(Sanctums.playing(p) && count(p, Sanctum.STILL_YARD) == 0, "Not found yet"));
        h.runAfterDelay(Sanctum.STILL_YARD.length + 40, () -> {
            h.assertTrue(!Sanctums.playing(p) && count(p, Sanctum.STILL_YARD) == 1, "Over, with one sword: " + count(p, Sanctum.STILL_YARD));
            h.assertTrue(at.stage().sanctum().script.inside(at.stage().local(p.position())), "Left in the yard, at " + at.stage().local(p.position()));
            var held = p.getMainHandItem();
            h.assertTrue(Keepsakes.kept(held, Sanctum.STILL_YARD.gives), "In their hand: " + held);
            held.use(p.level(), p, net.minecraft.world.InteractionHand.MAIN_HAND);
            h.assertTrue(dev.rick.jjk.firstdeath.FirstDeath.isNobody(p) && Keepsakes.kept(p.getMainHandItem(), at.sanctum().gives), "Using it does nothing: it takes a death");
            p.discard();
            h.succeed();
        });
    }

    /** The diner, where it stands: over, and the comb is in their hand. */
    @GameTest(maxTicks = 1500)
    public void theLastCourseEndsWithTheComb(GameTestHelper h) {
        HushPlaces.Place at = scene(h, Sanctum.LAST_COURSE);
        var server = h.getLevel().getServer();
        HushPlaces.giveBack(server, at.sanctum());
        for (int x = -2; x <= 2; x++) for (int z = -1; z <= 1; z++) HushBuilds.now(hush(h), ChunkPos.containing(at.heart().offset(x * 14, 0, z * 14)));
        h.assertTrue(hush(h).getBlockState(BlockPos.containing(at.stage().at(-4, 0.5, -4))).is(Blocks.JUKEBOX), "The diner is there");
        ServerPlayer p = visitor(h, at.stage());
        Sanctums.play(p, at.stage());
        h.runAfterDelay(Sanctum.LAST_COURSE.given - 40, () -> h.assertTrue(Sanctums.playing(p) && count(p, Sanctum.LAST_COURSE) == 0, "Not found yet"));
        h.runAfterDelay(Sanctum.LAST_COURSE.length + 40, () -> {
            h.assertTrue(!Sanctums.playing(p) && count(p, Sanctum.LAST_COURSE) == 1, "Over, with one comb: " + count(p, Sanctum.LAST_COURSE));
            h.assertTrue(at.stage().sanctum().script.inside(at.stage().local(p.position())), "Left on the terrace, at " + at.stage().local(p.position()));
            var held = p.getMainHandItem();
            h.assertTrue(Keepsakes.kept(held, Sanctum.LAST_COURSE.gives), "In their hand: " + held);
            held.use(p.level(), p, net.minecraft.world.InteractionHand.MAIN_HAND);
            h.assertTrue(dev.rick.jjk.firstdeath.FirstDeath.isNobody(p) && Keepsakes.kept(p.getMainHandItem(), at.sanctum().gives), "Using it does nothing: it takes a death");
            h.assertTrue(p.getAttachedOrElse(dev.rick.jjk.registry.ModAttachments.POMPADOUR, false), "And the hair, which they have to keep");
            dev.rick.jjk.core.character.CharacterService.assign(p, dev.rick.jjk.core.character.Characters.get("ryu"));
            Vec3 way = new Vec3(0, 0, 1), from = dev.rick.jjk.ryu.RyuCombat.fingertip(p, way).subtract(p.getEyePosition());
            h.assertTrue(from.y > 0.2 && from.z > 0.7 && Math.abs(from.x) < 0.01, "Everything they fire leaves from the end of the hair, not a hand: " + from);
            p.discard();
            h.succeed();
        });
    }

    /** Its train never moves with a door open, and nobody walks through a wall of it. */
    @GameTest
    public void theTrainKeepsItsDoors(GameTestHelper h) {
        for (int t = 1; t < EveningLine.END; t++) {
            double a = EveningLine.train(t - 1), b = EveningLine.train(t);
            boolean moving = !Double.isNaN(a) && !Double.isNaN(b) && Math.abs(a - b) > 0.02 || EveningLine.speed(t) > 0;
            h.assertTrue(!moving || EveningLine.doors(t) == 0, "It moves with its doors open at " + t);
            if (Double.isNaN(a) || Double.isNaN(b)) continue;
            through(h, t, "you", EveningLine.hero(t - 1), EveningLine.hero(t));
            through(h, t, "her", EveningLine.her(t - 1), EveningLine.her(t));
            for (int i = 0; i < EveningLine.crowd(); i++) through(h, t, "passer " + i, EveningLine.passer(i, t - 1), EveningLine.passer(i, t));
        }
        h.succeed();
    }

    private static void through(GameTestHelper h, int t, String who, Vec3 a, Vec3 b) {
        double wall = 2.7;
        // (A step longer than this is a cut.)
        if (a.distanceTo(b) > 1.2 || (a.z < wall) == (b.z < wall)) return;
        double x = b.x - EveningLine.train(t), off = Math.min(Math.abs(x - EveningLine.DOOR), Math.abs(x - EveningLine.DOOR2));
        h.assertTrue(off < 0.72 && EveningLine.doors(t) > 0.7, who + " goes through the wall at " + t + ", " + off + " from a door open " + EveningLine.doors(t));
    }

    private static int count(ServerPlayer p) {
        return count(p, Sanctum.OLD_COLLECTION);
    }

    private static int count(ServerPlayer p, Sanctum of) {
        int n = 0;
        for (int i = 0; i < p.getInventory().getContainerSize(); i++) if (p.getInventory().getItem(i).is(Keepsakes.of(of.gives).asItem())) n += p.getInventory().getItem(i).getCount();
        return n;
    }

    /** The scene Gojo's Awakening is learned in: it stands nowhere by itself, gives nothing, and until it is over the way is shut. */
    @GameTest(maxTicks = 1500)
    public void theLastLessonTeachesTheAwakening(GameTestHelper h) {
        h.assertTrue(!HushPlaces.natural(Sanctum.LAST_LESSON), "What teaches isn't to be come across");
        Stage s = new Stage(Sanctum.LAST_LESSON, new Vec3(40.5, 200, 40.5), 0);
        ServerPlayer p = visitor(h, s);
        dev.rick.jjk.core.character.CharacterService.assign(p, dev.rick.jjk.core.character.Characters.get("gojo"));
        var c = dev.rick.jjk.core.ability.Casters.get(p);
        c.setNoCost(false);
        h.assertTrue(!c.awakeningUnlocked(), "Not before the lesson");
        Sanctums.play(p, s);
        h.runAfterDelay(Sanctum.LAST_LESSON.length + 40, () -> {
            h.assertTrue(!Sanctums.playing(p) && c.awakeningUnlocked(), "After it, they can");
            h.assertTrue(count(p, Sanctum.LAST_LESSON) == 0, "It keeps nothing to give");
            p.discard();
            h.succeed();
        });
    }

    /** The scene Miwa's vow is learned in: it stands nowhere by itself, gives nothing, and until it is over the way is shut. */
    @GameTest(maxTicks = 1500)
    public void theFinalDrawTeachesTheVow(GameTestHelper h) {
        h.assertTrue(!HushPlaces.natural(Sanctum.LAST_CROSSING), "What teaches isn't to be come across");
        Stage s = new Stage(Sanctum.LAST_CROSSING, new Vec3(40.5, 220, 40.5), 0);
        ServerPlayer p = visitor(h, s);
        dev.rick.jjk.core.character.CharacterService.assign(p, dev.rick.jjk.core.character.Characters.get("miwa"));
        var c = dev.rick.jjk.core.ability.Casters.get(p);
        c.setNoCost(false);
        h.assertTrue(!c.awakeningUnlocked(), "Not before the lesson");
        Sanctums.play(p, s);
        h.runAfterDelay(Sanctum.LAST_CROSSING.length + 40, () -> {
            h.assertTrue(!Sanctums.playing(p) && c.awakeningUnlocked(), "After it, they can");
            h.assertTrue(count(p, Sanctum.LAST_CROSSING) == 0, "It keeps nothing to give");
            p.discard();
            h.succeed();
        });
    }

    /** The scene Yuta's True Love is learned in: it stands nowhere by itself, gives nothing, and until it is over the way is shut. */
    @GameTest(maxTicks = 1500)
    public void pureLoveTeachesTrueLove(GameTestHelper h) {
        h.assertTrue(!HushPlaces.natural(Sanctum.PURE_LOVE), "What teaches isn't to be come across");
        Stage s = new Stage(Sanctum.PURE_LOVE, new Vec3(40.5, 240, 40.5), 0);
        ServerPlayer p = visitor(h, s);
        dev.rick.jjk.core.character.CharacterService.assign(p, dev.rick.jjk.core.character.Characters.get("yuta"));
        var c = dev.rick.jjk.core.ability.Casters.get(p);
        c.setNoCost(false);
        h.assertTrue(!c.awakeningUnlocked(), "Not before the lesson");
        Sanctums.play(p, s);
        h.runAfterDelay(Sanctum.PURE_LOVE.length + 40, () -> {
            h.assertTrue(!Sanctums.playing(p) && c.awakeningUnlocked(), "After it, they can");
            h.assertTrue(count(p, Sanctum.PURE_LOVE) == 0, "It keeps nothing to give");
            p.discard();
            h.succeed();
        });
    }

    /** The scene Yuji's King of Curses is learned in: it stands nowhere by itself, gives nothing, and until it is over the way is shut. */
    @GameTest(maxTicks = 1500)
    public void theKingTakesOverTeachesIt(GameTestHelper h) {
        h.assertTrue(!HushPlaces.natural(Sanctum.KING_TAKES_OVER), "What teaches isn't to be come across");
        Stage s = new Stage(Sanctum.KING_TAKES_OVER, new Vec3(40.5, 260, 40.5), 0);
        ServerPlayer p = visitor(h, s);
        dev.rick.jjk.core.character.CharacterService.assign(p, dev.rick.jjk.core.character.Characters.get("yuji"));
        var c = dev.rick.jjk.core.ability.Casters.get(p);
        c.setNoCost(false);
        h.assertTrue(!c.awakeningUnlocked(), "Not before the lesson");
        Sanctums.play(p, s);
        h.runAfterDelay(Sanctum.KING_TAKES_OVER.length + 40, () -> {
            h.assertTrue(!Sanctums.playing(p) && c.awakeningUnlocked(), "After it, they can");
            h.assertTrue(count(p, Sanctum.KING_TAKES_OVER) == 0, "It keeps nothing to give");
            p.discard();
            h.succeed();
        });
    }

    /** The scene Hakari's Jackpot is learned in: it stands nowhere by itself, gives nothing, and until it is over the way is shut. */
    @GameTest(maxTicks = 1500)
    public void theFeverTeachesIt(GameTestHelper h) {
        h.assertTrue(!HushPlaces.natural(Sanctum.THE_FEVER), "What teaches isn't to be come across");
        Stage s = new Stage(Sanctum.THE_FEVER, new Vec3(40.5, 280, 40.5), 0);
        ServerPlayer p = visitor(h, s);
        dev.rick.jjk.core.character.CharacterService.assign(p, dev.rick.jjk.core.character.Characters.get("hakari"));
        var c = dev.rick.jjk.core.ability.Casters.get(p);
        c.setNoCost(false);
        h.assertTrue(!c.awakeningUnlocked(), "Not before the lesson");
        Sanctums.play(p, s);
        h.runAfterDelay(Sanctum.THE_FEVER.length + 40, () -> {
            h.assertTrue(!Sanctums.playing(p) && c.awakeningUnlocked(), "After it, they can");
            h.assertTrue(count(p, Sanctum.THE_FEVER) == 0, "It keeps nothing to give");
            p.discard();
            h.succeed();
        });
    }

    /** The scene Ryu's Every Last Drop is learned in: it stands nowhere by itself, gives nothing, and until it is over the way is shut. */
    @GameTest(maxTicks = 1500)
    public void theSweetestSatisfactionTeachesIt(GameTestHelper h) {
        h.assertTrue(!HushPlaces.natural(Sanctum.SWEETEST_SATISFACTION), "What teaches isn't to be come across");
        Stage s = new Stage(Sanctum.SWEETEST_SATISFACTION, new Vec3(40.5, 300, 40.5), 0);
        ServerPlayer p = visitor(h, s);
        dev.rick.jjk.core.character.CharacterService.assign(p, dev.rick.jjk.core.character.Characters.get("ryu"));
        var c = dev.rick.jjk.core.ability.Casters.get(p);
        c.setNoCost(false);
        h.assertTrue(!c.awakeningUnlocked(), "Not before the lesson");
        Sanctums.play(p, s);
        h.runAfterDelay(Sanctum.SWEETEST_SATISFACTION.length + 40, () -> {
            h.assertTrue(!Sanctums.playing(p) && c.awakeningUnlocked(), "After it, they can");
            h.assertTrue(count(p, Sanctum.SWEETEST_SATISFACTION) == 0, "It keeps nothing to give");
            p.discard();
            h.succeed();
        });
    }
}
