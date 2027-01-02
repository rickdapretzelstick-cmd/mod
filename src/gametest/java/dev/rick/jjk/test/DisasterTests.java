package dev.rick.jjk.test;

import dev.rick.jjk.JJK;
import dev.rick.jjk.config.JJKConfig;
import dev.rick.jjk.core.domain.DomainInstance;
import dev.rick.jjk.core.domain.DomainManager;
import dev.rick.jjk.disaster.Act;
import dev.rick.jjk.disaster.Disaster;
import dev.rick.jjk.entity.TrainingDummy;
import dev.rick.jjk.registry.ModEntities;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

/** Jogo, Hanami and Dagon (docs/DISASTERS.md): each of them does what it is at, tells you first, is open afterwards, and goes down. */
public class DisasterTests {
    private record Bout(Disaster it, TrainingDummy them, ServerPlayer p, Vec3 at) {}

    /** Each fight has the sky to itself: a boss takes anybody within its sight for a guest, the next test's too. */
    private static int arenas;

    /** It, somebody before it, and somebody behind them for it to look at. {@code minds} off: it only does what it is told to. */
    private static Bout bout(GameTestHelper h, EntityType<? extends Disaster> type) {
        JJKConfig.get().general.autoAssignGojo = false;
        int off = 160 * ++arenas;
        Vec3 o = new Vec3(0, 120, -off);
        TestArea.keepTicking(h, -20, -24 - off, 28, 28 - off);
        // (Deep enough for the craters they make.)
        var from = h.absolutePos(new net.minecraft.core.BlockPos(-16, 114, -22 - off));
        for (var at : net.minecraft.core.BlockPos.betweenClosed(from, from.offset(40, 6, 46))) h.getLevel().setBlock(at, Blocks.STONE.defaultBlockState(), 2 | 16);
        Disaster it = h.spawn(type, o.add(3.5, 1, 11.5));
        it.setMinds(false);
        TrainingDummy d = h.spawn(ModEntities.TRAINING_DUMMY, o.add(3.5, 1, 4.5));
        d.setMode(TrainingDummy.Mode.STAND);
        ServerPlayer p = h.makeMockServerPlayerInLevel();
        p.connection.handleAcceptPlayerLoad(new net.minecraft.network.protocol.game.ServerboundPlayerLoadedPacket());
        p.setGameMode(GameType.SURVIVAL);
        p.addEffect(new net.minecraft.world.effect.MobEffectInstance(net.minecraft.world.effect.MobEffects.RESISTANCE, 4000, 4));
        Vec3 at = h.absoluteVec(o.add(3.5, 1, 4.2));
        p.snapTo(at.x, at.y, at.z, 0, 0);
        return new Bout(it, d, p, h.absoluteVec(o));
    }

    /** What reaches somebody seven blocks off, one thing after another. None of it before it was to. */
    private static void reaches(GameTestHelper h, EntityType<? extends Disaster> type, Act... acts) {
        Bout b = bout(h, type);
        int[] i = {-1, 0, 0};
        float[] had = {0};
        boolean[] got = {false};
        h.onEachTick(() -> {
            if (i[0] >= 0 && (i[2] > 0 || got[0])) {
                // (Done.)
            } else if (i[0] >= 0 && i[1]++ < acts[i[0]].ticks + 70) {
                float lost = had[0] - b.them.getHealth();
                if (i[1] < Math.min(6, acts[i[0]].lands) && lost > 0) h.fail(acts[i[0]] + " gave no warning");
                if (lost <= 0) return;
                got[0] = true;
            } else if (i[0] >= 0) h.fail(type + "'s " + acts[i[0]] + " got nobody, at " + b.it.distanceTo(b.them) + "; now " + b.it.act() + ", " + b.it.hazards() + " under way");
            if (i[0] >= 0 && (b.it.hazards() > 0 || b.it.act() == acts[i[0]])) return;
            // (Whoever it got is thrown a long way, and is to have come to rest.)
            if (i[0] >= 0 && i[2]++ < 50) return;
            i[2] = 0;
            if (++i[0] >= acts.length) {
                b.p.discard();
                b.it.discard();
                h.succeed();
                return;
            }
            i[1] = 0;
            got[0] = false;
            Vec3 at = b.at.add(3.5, 1, 11.5), to = b.at.add(3.5, 1, 4.5), me = b.at.add(3.5, 1, 4.2);
            b.it.snapTo(at.x, at.y + b.it.hover(), at.z, 180, 0);
            b.them.snapTo(to.x, to.y, to.z, 0, 0);
            b.p.snapTo(me.x, me.y, me.z, 0, 0);
            b.them.setHealth(b.them.getMaxHealth());
            b.them.clearFire();
            b.them.resetFallDistance();
            b.them.setDeltaMovement(Vec3.ZERO);
            for (var s : dev.rick.jjk.core.combat.CombatStatus.all()) dev.rick.jjk.core.combat.Statuses.remove(b.them, s);
            b.them.setInvulnerableTime(0);
            had[0] = b.them.getHealth();
            b.it.does(acts[i[0]], "");
        });
    }

    @GameTest(maxTicks = 1400)
    public void jogoReachesYou(GameTestHelper h) {
        reaches(h, ModEntities.JOGO, Act.VOLLEY, Act.SWEEP, Act.PUSH, Act.JETS, Act.RAISE);
    }

    @GameTest(maxTicks = 1400)
    public void jogoReachesYouHimself(GameTestHelper h) {
        reaches(h, ModEntities.JOGO, Act.SWARM, Act.TOUCH, Act.FLAME, Act.STOMP);
    }

    @GameTest(maxTicks = 1400)
    public void hanamiReachesYou(GameTestHelper h) {
        reaches(h, ModEntities.HANAMI, Act.VOLLEY, Act.SWEEP, Act.PUSH, Act.RIDE, Act.CANNON);
    }

    @GameTest(maxTicks = 1400)
    public void dagonReachesYou(GameTestHelper h) {
        reaches(h, ModEntities.DAGON, Act.VOLLEY, Act.SWEEP, Act.PUSH, Act.SPEW, Act.DIVE);
    }

    @GameTest(maxTicks = 1400)
    public void dagonReachesYouFromTheSea(GameTestHelper h) {
        reaches(h, ModEntities.DAGON, Act.SWARM, Act.SERPENT, Act.SWIM, Act.PILLAR);
    }

    /** What they are called disasters for. */
    @GameTest(maxTicks = 1700)
    public void jogosDisastersReachYou(GameTestHelper h) {
        reaches(h, ModEntities.JOGO, Act.PYRE, Act.ERUPT);
    }

    @GameTest(maxTicks = 1700)
    public void hanamisDisastersReachYou(GameTestHelper h) {
        reaches(h, ModEntities.HANAMI, Act.FOREST, Act.CRUSH, Act.RIDE);
    }

    @GameTest(maxTicks = 1700)
    public void dagonsDisastersReachYou(GameTestHelper h) {
        reaches(h, ModEntities.DAGON, Act.TIDE, Act.SHOAL, Act.DEEP);
    }

    /** His fire can be answered with a beam; and it costs whoever it goes against. */
    private static void answered(GameTestHelper h, EntityType<? extends Disaster> type, Act act, String kind, boolean wins) {
        Bout b = bout(h, type);
        b.them.discard();
        Vec3 o = b.at.add(3.5, 1, -1);
        TrainingDummy ryu = h.spawn(ModEntities.TRAINING_DUMMY, h.relativeVec(o));
        ryu.setMode(TrainingDummy.Mode.STAND);
        ryu.setAutoHeal(false);
        b.p.snapTo(o.x, o.y, o.z - 3, 0, 0);
        dev.rick.jjk.core.character.CharacterService.assign(ryu, dev.rick.jjk.core.character.Characters.get(dev.rick.jjk.ryu.RyuCharacter.ID));
        var caster = dev.rick.jjk.core.ability.Casters.get(ryu);
        caster.setNoCost(true);
        caster.setAwakening(caster.maxAwakening());
        dev.rick.jjk.core.clash.BeamClashSession[] seen = {null};
        String[] kinds = {""};
        float[] had = {0};
        int[] t = {0};
        boolean[] held = {false}, gave = {false}, went = {false};
        h.onEachTick(() -> {
            held[0] |= b.it.act() == Act.PRESS;
            // (And it goes on over where they were.)
            went[0] |= gave[0] && b.it.beam() > 0 && dev.rick.jjk.core.clash.BeamClashManager.sessionOf(b.it) == null;
            if (t[0]++ == 5) {
                b.it.does(act, "");
                had[0] = b.it.getHealth();
            }
            if (t[0] == 5 + act.lands - 16) {
                RifleTests.face(ryu, b.it.getBoundingBox().getCenter());
                // (Whether the checks get to run hangs on how busy the machine is; who is the better at them doesn't.)
                dev.rick.jjk.core.domain.clash.ClashManager.setBotSkill(b.it, wins ? 1 : 0);
                dev.rick.jjk.core.domain.clash.ClashManager.setBotSkill(ryu, wins ? 0 : 1);
                h.assertTrue(dev.rick.jjk.core.clash.BeamClashManager.windowOpen(ryu), "It can be answered (" + dev.rick.jjk.core.clash.BeamClashManager.lastMiss + ")");
                h.assertTrue(caster.input(dev.rick.jjk.core.ability.AbilitySlot.ULTIMATE, true, 0, 0, null), "Every Last Drop (" + caster.lastRefusal + ")");
            }
            var s = dev.rick.jjk.core.clash.BeamClashManager.sessionOf(b.it);
            // (Theirs has still to come out, to begin with.)
            if (s != null && seen[0] == null && s.beam(0) != null && s.beam(1) != null) {
                seen[0] = s;
                if (!wins) s.ahead(ryu, 10_000);
                // (The checks go by the clock on the wall, and this world runs faster than that: nobody is ever ahead here. So they give out.)
                if (wins) h.runAfterDelay(40, () -> {
                    gave[0] = true;
                    ryu.discard();
                });
                kinds[0] = s.beam(0).beamKind() + "/" + s.beam(1).beamKind();
            }
        });
        h.succeedWhen(() -> {
            h.assertTrue(seen[0] != null, "A clash (" + dev.rick.jjk.core.clash.BeamClashManager.lastMiss + "); " + b.it.act());
            h.assertTrue(kinds[0].contains(kind) && kinds[0].contains("eld"), "Of those two: " + kinds[0]);
            h.assertTrue(seen[0].phase() == dev.rick.jjk.core.clash.BeamClashSession.Phase.ENDED && b.it.act() != Act.PRESS, "Over: " + seen[0].phase() + ", " + b.it.act());
            h.assertTrue(held[0], "It held on");
            if (wins) h.assertTrue(went[0] && b.it.beam() == 0 && b.it.getHealth() >= had[0] - 1, "It is none the worse: " + b.it.getHealth() + " of " + had[0]);
            else h.assertTrue(b.it.act() == Act.SPENT && b.it.getHealth() < had[0], "It had it all back: " + b.it.act() + ", " + b.it.getHealth());
            b.p.discard();
            ryu.discard();
            b.it.discard();
        });
    }

    @GameTest(maxTicks = 900)
    public void jogosFireIsAnsweredAndHeWins(GameTestHelper h) {
        answered(h, ModEntities.JOGO, Act.PYRE, "jogo", true);
    }

    @GameTest(maxTicks = 900)
    public void jogosFireIsAnsweredAndHeLoses(GameTestHelper h) {
        answered(h, ModEntities.JOGO, Act.PYRE, "jogo", false);
    }

    @GameTest(maxTicks = 900)
    public void hanamisFlowerIsAnsweredAndItLoses(GameTestHelper h) {
        answered(h, ModEntities.HANAMI, Act.CANNON, "hanami", false);
    }


    /** Left to itself it has something on its way most of the time, whether they stand close or well off. */
    private static void keepsAtIt(GameTestHelper h, EntityType<? extends Disaster> type, double off) {
        Bout b = bout(h, type);
        b.them.discard();
        // (Players here count as creative, and those it leaves alone until they start it.)
        hit(h, b.it, b.p);
        b.it.setMinds(true);
        Vec3 at = b.at.add(3.5, 1, 11.5), to = at.add(0, 0, -off);
        java.util.EnumMap<Act, Integer> did = new java.util.EnumMap<>(Act.class);
        StringBuilder told = new StringBuilder();
        int[] n = {0, 0, 0, -1};
        h.onEachTick(() -> {
            b.p.snapTo(to.x, to.y, to.z, 0, 0);
            b.p.setHealth(b.p.getMaxHealth());
            Act a = b.it.act();
            if (b.it.turn() != n[3]) {
                n[3] = b.it.turn();
                did.merge(a, 1, Integer::sum);
                told.append(' ').append(h.getTick()).append(a);
            }
            n[1] = a.lands > 0 || b.it.hazards() > 0 || a == Act.ENTER || a == Act.ARRIVE || a == Act.SPENT ? 0 : n[1] + 1;
            n[2] = Math.max(n[2], n[1]);
            if (++n[0] < 880) return;
            long ways = did.keySet().stream().filter(x -> x.lands > 0).count();
            h.assertTrue(ways >= 3 && n[2] < 120, type + " at " + off + ": " + ways + " ways, " + n[2] + " ticks of nothing, now watching " + b.it.watched() + " of " + b.p.isAlive() + b.p.position().subtract(b.at) + ", is at " + b.it.position().subtract(b.at) + ":" + told);
            b.p.discard();
            b.it.discard();
            h.succeed();
        });
    }

    @GameTest(maxTicks = 940)
    public void jogoKeepsAtIt(GameTestHelper h) {
        keepsAtIt(h, ModEntities.JOGO, 6);
    }

    @GameTest(maxTicks = 940)
    public void jogoKeepsAtItFromAfar(GameTestHelper h) {
        keepsAtIt(h, ModEntities.JOGO, 26);
    }

    @GameTest(maxTicks = 940)
    public void hanamiKeepsAtIt(GameTestHelper h) {
        keepsAtIt(h, ModEntities.HANAMI, 6);
    }

    @GameTest(maxTicks = 940)
    public void hanamiKeepsAtItFromAfar(GameTestHelper h) {
        keepsAtIt(h, ModEntities.HANAMI, 26);
    }

    @GameTest(maxTicks = 940)
    public void dagonKeepsAtIt(GameTestHelper h) {
        keepsAtIt(h, ModEntities.DAGON, 6);
    }

    @GameTest(maxTicks = 940)
    public void dagonKeepsAtItFromAfar(GameTestHelper h) {
        keepsAtIt(h, ModEntities.DAGON, 26);
    }

    /** Hurt enough he says who he is, and is somebody else from then on. */
    @GameTest(maxTicks = 440)
    public void dagonIsGivenAName(GameTestHelper h) {
        Bout b = bout(h, ModEntities.DAGON);
        h.assertTrue(b.it.form() == 0, "Not yet");
        float small = b.it.getBbHeight();
        b.it.setHealth(b.it.getMaxHealth() * 0.6f);
        b.it.setMinds(true);
        b.it.set(Act.WATCH, 2, "");
        h.onEachTick(() -> {
            // (Until it has been struck it leaves these players alone.)
            if (b.it.form() == 0 && b.it.act() == Act.WATCH) hit(h, b.it, b.p);
            if (b.it.form() == 0) return;
            h.assertTrue(b.it.getBbHeight() > small + 0.5f, "As large as he was: " + b.it.getBbHeight());
            b.p.discard();
            b.it.discard();
            h.succeed();
        });
    }

    /** Shut up in its roots hardly anything gets to it; but that can be broken, and then it is open. */
    @GameTest(maxTicks = 120)
    public void hanamisShellBreaks(GameTestHelper h) {
        Bout b = bout(h, ModEntities.HANAMI);
        b.it.set(Act.WARD);
        int[] n = {0};
        h.runAfterDelay(14, () -> {
            float lost = hit(h, b.it, b.p);
            h.assertTrue(b.it.act() == Act.WARD && lost < 3, "It holds: " + lost);
            while (b.it.act() == Act.WARD && n[0]++ < 12) hit(h, b.it, b.p);
            h.assertTrue(b.it.act() == Act.SPENT, "Broken, after " + n[0] + ": " + b.it.act());
            b.p.discard();
            b.it.discard();
            h.succeed();
        });
    }

    /** His hand has been on you: that goes off. Unless you get to him first. */
    private static void touched(GameTestHelper h, boolean hits) {
        Bout b = bout(h, ModEntities.JOGO);
        b.it.does(Act.TOUCH, "");
        float[] had = {0};
        h.runAfterDelay(Act.TOUCH.beats[1] + 6, () -> {
            had[0] = b.them.getHealth();
            h.assertTrue(b.it.distanceTo(b.them) < 3.4, "Past them: " + b.it.distanceTo(b.them));
            if (hits) hit(h, b.it, b.p);
        });
        h.runAfterDelay(Act.TOUCH.beats[1] + dev.rick.jjk.disaster.Jogo.BRAND + 12, () -> {
            h.assertTrue(hits == b.them.getHealth() >= had[0], "Had " + had[0] + ", has " + b.them.getHealth());
            b.p.discard();
            b.it.discard();
            h.succeed();
        });
    }

    @GameTest(maxTicks = 120)
    public void whatJogosHandLeavesGoesOff(GameTestHelper h) {
        touched(h, false);
    }

    @GameTest(maxTicks = 120)
    public void hitHimAndItDoesNot(GameTestHelper h) {
        touched(h, true);
    }

    /** At the last it bares that arm, and then it uses it; and then it has nothing left. */
    @GameTest(maxTicks = 420)
    public void hanamiBaresItsArm(GameTestHelper h) {
        Bout b = bout(h, ModEntities.HANAMI);
        b.it.does(Act.UNVEIL, "");
        h.runAfterDelay(Act.UNVEIL.ticks + 4, () -> {
            h.assertTrue(b.it.form() == 1, "Bare");
            b.it.does(Act.CANNON, "");
        });
        h.runAfterDelay(Act.UNVEIL.ticks + Act.CANNON.ticks + 12, () -> {
            h.assertTrue(b.it.act() == Act.SPENT && b.them.getHealth() < b.them.getMaxHealth(), "Spent: " + b.it.act() + ", and they had it: " + b.them.getHealth());
            b.p.discard();
            b.it.discard();
            h.succeed();
        });
    }

    /** That is its second phase: hurt to two thirds, the cloth comes off; and the flower is what it does next. */
    @GameTest(maxTicks = 600)
    public void hanamiTakesThemSeriously(GameTestHelper h) {
        Bout b = bout(h, ModEntities.HANAMI);
        b.it.setMinds(true);
        boolean[] seen = new boolean[2];
        // (Somebody in creative it only minds once they have hit it.)
        h.runAfterDelay(5, () -> hit(h, b.it, b.p));
        h.onEachTick(() -> {
            if (b.it.isRemoved()) return;
            b.p.setHealth(b.p.getMaxHealth());
            if (b.it.form() == 0 && b.it.stage() == 1 && b.it.tickCount > 20) b.it.setHealth(b.it.getMaxHealth() * 0.6f);
            if (b.it.act() == Act.UNVEIL) seen[0] = true;
            if (b.it.act() == Act.CANNON) seen[1] = true;
        });
        h.succeedWhen(() -> {
            h.assertTrue(seen[0] && b.it.form() == 1, "Bare by now: " + b.it.act() + ", phase " + b.it.stage());
            h.assertTrue(seen[1], "And it uses it: " + b.it.act());
            b.p.discard();
            b.it.discard();
        });
    }

    /** It is what grows round it that fills that: nothing on bare rock, all of it in a meadow. And the meadow is still there. */
    @GameTest(maxTicks = 200)
    public void hanamiLivesOnWhatGrows(GameTestHelper h) {
        Bout b = bout(h, ModEntities.HANAMI);
        b.it.does(Act.UNVEIL, "");
        var at = b.it.blockPosition().below();
        h.runAfterDelay(Act.UNVEIL.ticks + 4, () -> b.it.does(Act.CANNON, ""));
        h.runAfterDelay(Act.UNVEIL.ticks + 12, () -> {
            h.assertTrue(((dev.rick.jjk.disaster.Hanami) b.it).drawn() == 0, "Out of bare rock: " + ((dev.rick.jjk.disaster.Hanami) b.it).drawn());
            for (var p : net.minecraft.core.BlockPos.betweenClosed(at.offset(-8, 0, -8), at.offset(8, 0, 8))) h.getLevel().setBlock(p, Blocks.GRASS_BLOCK.defaultBlockState(), 2 | 16);
            b.it.does(Act.CANNON, "");
        });
        h.runAfterDelay(Act.UNVEIL.ticks + 24, () -> {
            h.assertTrue(((dev.rick.jjk.disaster.Hanami) b.it).drawn() == 1, "Out of a meadow: " + ((dev.rick.jjk.disaster.Hanami) b.it).drawn());
            h.assertTrue(h.getLevel().getBlockState(at.offset(5, 0, 5)).is(Blocks.GRASS_BLOCK), "Nothing of the world is gone for it");
            b.p.discard();
            b.it.discard();
            h.succeed();
        });
    }

    /** It is hurt the more while it has nothing left. */
    @GameTest(maxTicks = 60)
    public void isOpenOnceItIsSpent(GameTestHelper h) {
        Bout b = bout(h, ModEntities.JOGO);
        b.it.set(Act.SPENT);
        float[] lost = new float[2];
        h.runAfterDelay(3, () -> lost[0] = hit(h, b.it, b.p));
        h.runAfterDelay(20, () -> {
            b.it.set(Act.RAGE);
            lost[1] = hit(h, b.it, b.p);
            h.assertTrue(lost[0] > 10 && lost[1] > 0 && lost[1] < lost[0] * 0.5f, "Spent " + lost[0] + ", raging " + lost[1]);
            b.p.discard();
            h.succeed();
        });
    }

    private static float hit(GameTestHelper h, Disaster it, ServerPlayer p) {
        float was = it.getHealth();
        it.setInvulnerableTime(0);
        it.hurtServer(h.getLevel(), h.getLevel().damageSources().playerAttack(p), 10);
        return was - it.getHealth();
    }

    /** It opens its domain, and loses it when it is hurt enough in there. */
    @GameTest(maxTicks = 400)
    public void losesItsDomainWhenHurt(GameTestHelper h) {
        Bout b = bout(h, ModEntities.DAGON);
        b.it.set(Act.SIGN);
        boolean[] was = {false};
        h.onEachTick(() -> {
            DomainInstance d = DomainManager.ownedBy(b.it);
            if (d != null && d.phase() == DomainInstance.Phase.ACTIVE) {
                was[0] = true;
                b.it.setInvulnerableTime(0);
                b.it.hurtServer(h.getLevel(), h.getLevel().damageSources().playerAttack(b.p), b.it.getMaxHealth() * 0.06f);
                return;
            }
            if (!was[0]) return;
            h.assertTrue(b.it.act() == Act.SPENT, "And it has nothing left: " + b.it.act());
            if (d != null) return;
            b.p.discard();
            b.it.discard();
            h.succeed();
        });
    }

    /** Beaten, it kneels first, and can't be hurt any more; then it is gone. */
    @GameTest(maxTicks = 140)
    public void goesDownBeforeItGoes(GameTestHelper h) {
        Bout b = bout(h, ModEntities.HANAMI);
        h.runAfterDelay(2, () -> {
            b.it.hurtServer(h.getLevel(), h.getLevel().damageSources().playerAttack(b.p), 100000);
            h.assertTrue(b.it.isAlive() && b.it.down(), "On its knees: " + b.it.act());
            h.assertTrue(hit(h, b.it, b.p) == 0, "Not while it is down");
        });
        h.runAfterDelay(Act.DOWN.ticks + 30, () -> {
            h.assertTrue(b.it.isRemoved(), "Gone");
            b.p.discard();
            h.succeed();
        });
    }

    /** Its back to everybody, and nobody gets anywhere with it, until somebody comes who never saw one; makes its entrance; and never again for them. */
    @GameTest(maxTicks = 520)
    public void arrivesOnceForEverybody(GameTestHelper h) {
        Bout b = bout(h, ModEntities.HANAMI);
        // (Players made for a test pass for creative ones: it only has eyes for those once they have struck it.)
        hit(h, b.it, b.p);
        b.it.setHealth(b.it.getMaxHealth());
        float whole = b.it.getHealth();
        h.assertTrue(!Disaster.seen(b.p, b.it.element()), "They haven't met");
        b.it.bide();
        hit(h, b.it, b.p);
        h.assertTrue(b.it.bides() && b.it.getHealth() == whole, "It doesn't so much as notice: " + b.it.getHealth());
        b.it.set(Act.ENTER);
        b.it.setMinds(true);
        int[] n = {0, 0};
        h.onEachTick(() -> {
            b.p.setHealth(b.p.getMaxHealth());
            if (b.it.act() == Act.ARRIVE) {
                n[0]++;
                h.assertTrue(n[1] == 0, "Once");
                h.assertTrue(!b.it.bides() && Disaster.seen(b.p, b.it.element()), "They have seen it now");
                hit(h, b.it, b.p);
                h.assertTrue(b.it.getHealth() == whole && b.p.getHealth() == b.p.getMaxHealth(), "And nobody is hurt meanwhile");
            } else if (n[0] > 0) {
                if (n[1]++ == 0) {
                    h.assertTrue(Math.abs(n[0] - Act.ARRIVE.ticks) <= 2, "All of it: " + n[0]);
                    b.it.set(Act.ENTER);
                } else if (n[1] > 40) {
                    b.p.discard();
                    b.it.discard();
                    h.succeed();
                }
            }
        });
    }
}
