package dev.rick.jjk.test;

import dev.rick.jjk.config.JJKConfig;
import dev.rick.jjk.curse.Mannequin;
import dev.rick.jjk.curse.Mannequin.Mood;
import dev.rick.jjk.entity.TrainingDummy;
import dev.rick.jjk.registry.ModEntities;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

import java.util.List;

/** The Mannequin: dead still while it is looked at, and only then; and what it does once it doesn't mind any more. */
public class MannequinTests {
    private static TrainingDummy someone(GameTestHelper h, float yaw) {
        JJKConfig.get().general.autoAssignGojo = false;
        TestArea.keepTicking(h, -4, -4, 12, 16);
        for (int x = -4; x < 12; x++) for (int z = -4; z < 16; z++) h.setBlock(x, 0, z, Blocks.STONE);
        TrainingDummy d = h.spawn(ModEntities.TRAINING_DUMMY, new Vec3(3.5, 1, 1.5));
        d.setMode(TrainingDummy.Mode.STAND);
        looks(d, yaw);
        return d;
    }

    private static void looks(TrainingDummy d, float yaw) {
        d.setYRot(yaw);
        d.setYHeadRot(yaw);
        d.setYBodyRot(yaw);
        d.setXRot(0);
    }

    private static Mannequin one(GameTestHelper h, TrainingDummy d, double z) {
        Mannequin m = h.spawn(ModEntities.MANNEQUIN, new Vec3(3.5, 1, z));
        m.setOnly(d);
        return m;
    }

    /** (Yaw 0 looks along +z: at it. 180: away.) */
    private static void keeps(GameTestHelper h, TrainingDummy d, float yaw, int ticks) {
        for (int i = 0; i < ticks; i++) h.runAfterDelay(i, () -> looks(d, yaw));
    }

    @GameTest(maxTicks = 100)
    public void standsStillWhileLookedAt(GameTestHelper h) {
        TrainingDummy d = someone(h, 0);
        Mannequin m = one(h, d, 6.5);
        Vec3[] at = {null};
        keeps(h, d, 0, 70);
        h.runAfterDelay(3, () -> at[0] = m.position());
        h.runAfterDelay(65, () -> {
            if (!Mannequin.sees(d, m)) h.fail("they were to have it in view");
            if (m.position().distanceTo(at[0]) > 0.05 || m.mood() != Mood.STILL || m.pose() != Mannequin.PLAIN) h.fail("it moved: " + m.position().distanceTo(at[0]) + " " + m.mood());
            h.succeed();
        });
    }

    /** Nobody looks: it is nearer, and then it has its arm up; and they turn round, and it stands there like that. */
    @GameTest(maxTicks = 160)
    public void comesWhileNobodyLooks(GameTestHelper h) {
        TrainingDummy d = someone(h, 180);
        Mannequin m = one(h, d, 7);
        float[] yaw = {180};
        boolean[] raised = {false};
        int[] since = {0};
        for (int i = 0; i < 150; i++) h.runAfterDelay(i, () -> {
            looks(d, yaw[0]);
            if (m.mood() == Mood.STRIKE) h.fail("they turned round in time");
            if (!raised[0] && m.mood() == Mood.RAISE) {
                raised[0] = true;
                if (m.distanceTo(d) > 2.6) h.fail("from that far: " + m.distanceTo(d));
                yaw[0] = 0;
            }
            if (raised[0] && ++since[0] == 25) {
                if (m.mood() != Mood.STILL || m.pose() != Mannequin.ARMS_UP) h.fail("it was to stop dead with its arm up: " + m.mood() + " " + m.pose());
                if (d.getHealth() < d.getMaxHealth()) h.fail("it got them all the same");
                h.succeed();
            }
        });
    }

    /** And if they never turn round, it has them. */
    @GameTest(maxTicks = 160)
    public void strikesFromBehind(GameTestHelper h) {
        TrainingDummy d = someone(h, 180);
        one(h, d, 5);
        keeps(h, d, 180, 150);
        h.succeedWhen(() -> h.assertTrue(d.getHealth() < d.getMaxHealth(), "it never struck"));
    }

    /** Hurt enough, its shell comes off, and it comes for them whether they look or not. */
    @GameTest(maxTicks = 300)
    public void opensItsEyes(GameTestHelper h) {
        TrainingDummy d = someone(h, 0);
        Mannequin m = one(h, d, 6);
        keeps(h, d, 0, 280);
        h.runAfterDelay(2, () -> {
            m.hurtServer(h.getLevel(), h.getLevel().damageSources().mobAttack(d), 500);
            if (!m.isAlive() || m.eyes() || m.mood() != Mood.CRACK) h.fail("one blow was to crack it, and no more: " + m.mood());
        });
        h.runAfterDelay(50, () -> {
            if (!m.eyes()) h.fail("where are its eyes?");
        });
        boolean[] told = {false};
        for (int i = 50; i < 280; i++) h.runAfterDelay(i, () -> {
            told[0] |= m.mood() == Mood.DRAW || m.mood() == Mood.WIND;
            if (d.getHealth() < d.getMaxHealth()) {
                if (!told[0]) h.fail("there was no telling that it would");
                h.succeed();
            }
        });
    }

    /** It goes in a straight line: not there, and its arm is off. */
    @GameTest(maxTicks = 60)
    public void losesItsArm(GameTestHelper h) {
        TrainingDummy d = someone(h, 0);
        Mannequin m = one(h, d, 6);
        m.hurtServer(h.getLevel(), h.getLevel().damageSources().mobAttack(d), 500);
        m.set(Mood.DRAW);
        h.runAfterDelay(Mood.DRAW.ticks - 1, () -> d.teleportTo(d.getX() + 3.2, d.getY(), d.getZ()));
        h.runAfterDelay(Mood.DRAW.ticks + Mood.LUNGE.ticks + 4, () -> {
            if (m.mood() != Mood.OPEN) h.fail("it was to have gone past them: " + m.mood());
            if (d.getHealth() < d.getMaxHealth()) h.fail("they were out of its way");
            h.succeed();
        });
    }

    /** The others are only dummies: they do nothing, they are worth nothing, they fall apart; and all of them do when it dies. */
    @GameTest(maxTicks = 80)
    public void theOthersAreNothing(GameTestHelper h) {
        TrainingDummy d = someone(h, 0);
        List<Mannequin> all = Mannequin.room(h.getLevel(), h.absoluteVec(new Vec3(3.5, 1, 6)), 4, true);
        if (all.size() != 5) h.fail(all.size() + " of five");
        all.forEach(m -> m.setOnly(d));
        keeps(h, d, 0, 55);
        h.runAfterDelay(3, () -> {
            if (all.getFirst().lifeless() || all.stream().skip(1).anyMatch(m -> !m.lifeless())) h.fail("the first is the one");
            all.get(1).hurtServer(h.getLevel(), h.getLevel().damageSources().mobAttack(d), 1);
            if (!all.get(1).isRemoved()) h.fail("it was to fall apart");
            all.getFirst().hurtServer(h.getLevel(), h.getLevel().damageSources().mobAttack(d), 500);
        });
        h.runAfterDelay(50, () -> {
            all.getFirst().hurtServer(h.getLevel(), h.getLevel().damageSources().mobAttack(d), 500);
            if (all.stream().anyMatch(m -> !m.isRemoved())) h.fail("all of them were to go: " + all.stream().filter(m -> !m.isRemoved()).count());
            h.succeed();
        });
    }
}
