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
    private record Bout(Disaster it, TrainingDummy them, ServerPlayer p) {}

    /** It, somebody before it, and somebody behind them for it to look at. {@code minds} off: it only does what it is told to. */
    private static Bout bout(GameTestHelper h, EntityType<? extends Disaster> type) {
        JJKConfig.get().general.autoAssignGojo = false;
        TestArea.keepTicking(h, -4, -4, 12, 20);
        for (int x = -4; x < 12; x++) for (int z = -4; z < 20; z++) {
            h.setBlock(x, 0, z, Blocks.STONE);
            // (A test's own bounds are walled with barriers.)
            for (int y = 1; y < 10; y++) h.setBlock(x, y, z, Blocks.AIR);
        }
        Disaster it = h.spawn(type, new Vec3(3.5, 1, 11.5));
        it.setMinds(false);
        TrainingDummy d = h.spawn(ModEntities.TRAINING_DUMMY, new Vec3(3.5, 1, 4.5));
        d.setMode(TrainingDummy.Mode.STAND);
        ServerPlayer p = h.makeMockServerPlayerInLevel();
        p.connection.handleAcceptPlayerLoad(new net.minecraft.network.protocol.game.ServerboundPlayerLoadedPacket());
        p.setGameMode(GameType.SURVIVAL);
        p.addEffect(new net.minecraft.world.effect.MobEffectInstance(net.minecraft.world.effect.MobEffects.RESISTANCE, 4000, 4));
        Vec3 at = h.absoluteVec(new Vec3(3.5, 1, 4.2));
        p.snapTo(at.x, at.y, at.z, 0, 0);
        return new Bout(it, d, p);
    }

    /** What reaches somebody seven blocks off, one thing after another. None of it before it was to. */
    private static void reaches(GameTestHelper h, EntityType<? extends Disaster> type, Act... acts) {
        Bout b = bout(h, type);
        int[] i = {-1, 0, 0};
        float[] had = {0};
        h.onEachTick(() -> {
            if (i[0] >= 0 && i[2] > 0) {
                // (Done.)
            } else if (i[0] >= 0 && i[1]++ < acts[i[0]].ticks + 70) {
                float lost = had[0] - b.them.getHealth();
                if (i[1] < Math.min(6, acts[i[0]].lands) && lost > 0) h.fail(acts[i[0]] + " gave no warning");
                if (lost <= 0) return;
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
            Vec3 at = h.absoluteVec(new Vec3(3.5, 1, 11.5)), to = h.absoluteVec(new Vec3(3.5, 1, 4.5)), me = h.absoluteVec(new Vec3(3.5, 1, 4.2));
            b.it.snapTo(at.x, at.y + b.it.hover(), at.z, 180, 0);
            b.them.snapTo(to.x, to.y, to.z, 0, 0);
            b.p.snapTo(me.x, me.y, me.z, 0, 0);
            b.them.setHealth(b.them.getMaxHealth());
            b.them.setDeltaMovement(Vec3.ZERO);
            for (var s : dev.rick.jjk.core.combat.CombatStatus.all()) dev.rick.jjk.core.combat.Statuses.remove(b.them, s);
            b.them.setInvulnerableTime(0);
            had[0] = b.them.getHealth();
            b.it.does(acts[i[0]], "");
        });
    }

    @GameTest(maxTicks = 1400)
    public void jogoReachesYou(GameTestHelper h) {
        reaches(h, ModEntities.JOGO, Act.VOLLEY, Act.SWEEP, Act.PUSH, Act.BEAM, Act.RAISE);
    }

    @GameTest(maxTicks = 1400)
    public void hanamiReachesYou(GameTestHelper h) {
        reaches(h, ModEntities.HANAMI, Act.VOLLEY, Act.SWEEP, Act.PUSH, Act.BEAM);
    }

    @GameTest(maxTicks = 1400)
    public void dagonReachesYou(GameTestHelper h) {
        reaches(h, ModEntities.DAGON, Act.VOLLEY, Act.SWEEP, Act.PUSH, Act.BEAM);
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
}
