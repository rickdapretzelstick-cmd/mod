package dev.rick.jjk.test;

import dev.rick.jjk.config.JJKConfig;
import dev.rick.jjk.core.combat.CombatStatus;
import dev.rick.jjk.core.combat.Statuses;
import dev.rick.jjk.curse.FlyHead;
import dev.rick.jjk.curse.FlyHead.Mood;
import dev.rick.jjk.entity.TrainingDummy;
import dev.rick.jjk.registry.ModEntities;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;

/** Fly Heads: where they go, how one comes for you, and each way of not being bitten. (With room round them: what goes on next door knocks them out of the air.) */
public class FlyHeadTests {
    private static TrainingDummy someone(GameTestHelper h) {
        JJKConfig.get().general.autoAssignGojo = false;
        TestArea.keepTicking(h, -3, -3, 10, 12);
        for (int x = -3; x < 10; x++) for (int z = -3; z < 12; z++) h.setBlock(x, 0, z, Blocks.STONE);
        TrainingDummy d = h.spawn(ModEntities.TRAINING_DUMMY, new Vec3(3.5, 1, 2));
        d.setMode(TrainingDummy.Mode.STAND);
        return d;
    }

    private static FlyHead one(GameTestHelper h, TrainingDummy d, double x, double y, double z) {
        FlyHead f = h.spawn(ModEntities.FLY_HEAD, new Vec3(x, y, z));
        f.setOnly(d);
        return f;
    }

    /** It stays near them, in the air, and it does not stay where it is. */
    @GameTest(padding = 48, maxTicks = 100)
    public void isNeverThereForLong(GameTestHelper h) {
        TrainingDummy d = someone(h);
        FlyHead f = one(h, d, 3.5, 2.2, 6);
        f.set(Mood.HOVER, 0);
        int[] hops = {0};
        double[] most = {0};
        Vec3[] was = {f.position()};
        for (int i = 1; i <= 60; i++) h.runAfterDelay(i, () -> {
            double step = f.position().distanceTo(was[0]);
            was[0] = f.position();
            if (f.mood() == Mood.HOVER && step > 0.5) hops[0]++;
            if (f.mood() == Mood.HOVER) most[0] = Math.max(most[0], step);
            if (f.mood() == Mood.HOVER && f.onGround()) h.fail("it is on the floor");
            if (f.distanceTo(d) > 9) h.fail("it is off somewhere");
        });
        h.runAfterDelay(61, () -> {
            if (hops[0] < 2) h.fail("it only stood there: " + hops[0] + ", " + most[0]);
            h.succeed();
        });
    }

    /** It comes, it has them, they are slower for it and it gnaws; and a dash has it off, on its back. */
    @GameTest(padding = 48, maxTicks = 140)
    public void hangsOnUntilTheyDash(GameTestHelper h) {
        TrainingDummy d = someone(h);
        FlyHead f = one(h, d, 3.5, 2.0, 6);
        float[] hp = {d.getHealth()};
        f.set(Mood.AIM, FlyHead.AIMS);
        h.runAfterDelay(FlyHead.AIMS - 2, () -> {
            if (f.mood() != Mood.AIM) h.fail("it was to scream first, and is at " + f.mood());
        });
        h.runAfterDelay(FlyHead.AIMS + 14, () -> {
            if (f.mood() != Mood.CLING) h.fail("it was to have them, and is at " + f.mood() + ", " + f.distanceTo(d));
            if (!d.hasEffect(MobEffects.SLOWNESS)) h.fail("they are to be slower");
            if (FlyHead.on(h.getLevel(), d).size() != 1) h.fail("one hangs on them");
        });
        h.runAfterDelay(FlyHead.AIMS + 45, () -> {
            if (f.mood() != Mood.CLING) h.fail("it let go of them: " + f.mood());
            Statuses.apply(d, CombatStatus.EVADING, 4);
        });
        h.runAfterDelay(FlyHead.AIMS + 49, () -> {
            if (f.mood() != Mood.DAZED) h.fail("that was to have it off: " + f.mood());
        });
        h.runAfterDelay(FlyHead.AIMS + 62, () -> {
            if (d.hasEffect(MobEffects.SLOWNESS)) h.fail("they are still slow");
            h.succeed();
        });
    }

    /** Out of its way, it goes into the wall behind them, and lies there. */
    @GameTest(padding = 48, maxTicks = 100)
    public void goesIntoTheWall(GameTestHelper h) {
        TrainingDummy d = someone(h);
        for (int x = 1; x < 7; x++) for (int y = 1; y < 6; y++) h.setBlock(x, y, -1, Blocks.STONE);
        FlyHead f = one(h, d, 3.5, 2.0, 6);
        f.set(Mood.AIM, FlyHead.AIMS);
        h.runAfterDelay(FlyHead.AIMS - 1, () -> d.teleportTo(d.getX() + 3, d.getY(), d.getZ()));
        boolean[] lay = {false};
        for (int i = 4; i < 20; i++) h.runAfterDelay(FlyHead.AIMS + i, () -> lay[0] |= f.mood() == Mood.DAZED);
        h.runAfterDelay(FlyHead.AIMS + 22, () -> {
            if (!lay[0]) h.fail("it was to go into the wall, and is at " + f.mood() + " " + h.relativeVec(f.position()));
            if (!f.onGround()) h.fail("and to lie there");
            if (d.getHealth() < d.getMaxHealth()) h.fail("it never touched them");
            h.succeed();
        });
    }

    /** A swarm is of every kind, if there are enough of them for that, and a small one of more than two. */
    @GameTest(padding = 48)
    public void comeInEveryKind(GameTestHelper h) {
        Vec3 at = h.absoluteVec(new Vec3(3.5, 3, 3.5));
        for (int n : new int[] {8, 4}) {
            List<FlyHead> all = FlyHead.swarm(h.getLevel(), at, n, true);
            long kinds = all.stream().map(FlyHead::kind).distinct().count();
            all.forEach(FlyHead::discard);
            if (all.size() != n) h.fail("only " + all.size() + " came");
            if (kinds < (n == 8 ? 5 : 3)) h.fail(n + " of them, and only " + kinds + " kinds");
        }
        h.succeed();
    }

    /** They take turns: of seven, never more than a few at once; and never more on somebody than there is room for. */
    @GameTest(padding = 48, maxTicks = 260)
    public void takeTurns(GameTestHelper h) {
        TrainingDummy d = someone(h);
        List<FlyHead> all = new ArrayList<>();
        for (int i = 0; i < 7; i++) all.add(one(h, d, 0.5 + i, 2.4, 6));
        int[] came = {0};
        for (int i = 1; i <= 240; i++) h.runAfterDelay(i, () -> {
            long busy = all.stream().filter(f -> f.mood() == Mood.AIM || f.mood() == Mood.DIVE || f.mood() == Mood.CLING).count();
            if (busy > 3) h.fail(busy + " of them at once");
            if (FlyHead.on(h.getLevel(), d).size() > FlyHead.HANGS) h.fail("too many on them");
            if (busy > 0) came[0]++;
        });
        h.runAfterDelay(241, () -> {
            if (came[0] == 0) h.fail("none of them ever came");
            h.succeed();
        });
    }

    /** One dies in a blow, and is gone at once; and the others are off. */
    @GameTest(padding = 48, maxTicks = 60)
    public void theOthersScatter(GameTestHelper h) {
        TrainingDummy d = someone(h);
        FlyHead a = one(h, d, 3.5, 2.2, 5), b = one(h, d, 5, 2.2, 5), c = one(h, d, 2, 2.2, 5);
        h.runAfterDelay(4, () -> {
            a.hurtServer(h.getLevel(), h.getLevel().damageSources().mobAttack(d), 6);
            if (!a.isRemoved()) h.fail("there was to be nothing left of it");
            if (b.mood() != Mood.SCATTER || c.mood() != Mood.SCATTER) h.fail("the others were to be off: " + b.mood() + ", " + c.mood());
        });
        h.runAfterDelay(20, () -> {
            if (b.distanceTo(d) < 4.5 && c.distanceTo(d) < 4.5) h.fail("they are still here: " + b.distanceTo(d) + ", " + c.distanceTo(d));
            h.succeed();
        });
    }

    /** Hit, but not hard enough, it is out of the air. */
    @GameTest(padding = 48, maxTicks = 60)
    public void isKnockedDown(GameTestHelper h) {
        TrainingDummy d = someone(h);
        FlyHead f = one(h, d, 3.5, 2.2, 5);
        h.runAfterDelay(4, () -> {
            f.hurtServer(h.getLevel(), h.getLevel().damageSources().mobAttack(d), 1);
            if (f.mood() != Mood.DAZED) h.fail("it was to fall: " + f.mood());
        });
        h.runAfterDelay(24, () -> {
            if (!f.onGround()) h.fail("it is still up there");
            h.succeed();
        });
    }
}
