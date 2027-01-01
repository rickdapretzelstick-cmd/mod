package dev.rick.jjk.test;

import dev.rick.jjk.bearer.FingerBearer;
import dev.rick.jjk.config.JJKConfig;
import dev.rick.jjk.entity.TrainingDummy;
import dev.rick.jjk.registry.ModEntities;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

/** The Finger Bearer, while it is still only playing: it finds you, it is suddenly right over you, it walks off, and it does no harm. */
public class FingerBearerTests {
    private static TrainingDummy someone(GameTestHelper h, FingerBearer[] it) {
        JJKConfig.get().general.autoAssignGojo = false;
        TestArea.keepTicking(h, -2, -2, 9, 18);
        for (int x = -2; x < 9; x++) for (int z = -2; z < 18; z++) h.setBlock(x, 0, z, Blocks.STONE);
        TrainingDummy d = h.spawn(ModEntities.TRAINING_DUMMY, new Vec3(3, 1, 0.5));
        d.setMode(TrainingDummy.Mode.STAND);
        it[0] = h.spawn(ModEntities.FINGER_BEARER, new Vec3(3, 1, 6.9));
        it[0].setOnly(d);
        return d;
    }

    @GameTest(maxTicks = 100)
    public void standsAndWatches(GameTestHelper h) {
        FingerBearer[] it = {null};
        TrainingDummy d = someone(h, it);
        it[0].set(FingerBearer.Mood.WATCH, 100);
        Vec3 from = it[0].position();
        h.runAfterDelay(30, () -> {
            if (it[0].watched() != d) h.fail("it has its eyes on " + it[0].watched());
            if (it[0].position().distanceTo(from) > 0.2) h.fail("it was to stand there");
            h.succeed();
        });
    }

    @GameTest(maxTicks = 100)
    public void isSuddenlyRightOverYouAndStops(GameTestHelper h) {
        FingerBearer[] it = {null};
        TrainingDummy d = someone(h, it);
        float health = d.getHealth();
        it[0].set(FingerBearer.Mood.LOOM, 90);
        h.runAfterDelay(40, () -> {
            double far = it[0].distanceTo(d);
            if (far > FingerBearer.NEAR + 0.6 || far < FingerBearer.NEAR - 1) h.fail("two seconds on it is " + far + " away");
            if (it[0].getDeltaMovement().horizontalDistance() > 0.05) h.fail("and it was to have stopped dead");
            if (d.getHealth() < health) h.fail("it does no harm yet");
            h.succeed();
        });
    }

    @GameTest(maxTicks = 100)
    public void walksOffAgain(GameTestHelper h) {
        FingerBearer[] it = {null};
        TrainingDummy d = someone(h, it);
        it[0].setPos(d.position().add(0, 0, FingerBearer.NEAR));
        it[0].set(FingerBearer.Mood.LEAVE, 90);
        h.runAfterDelay(40, () -> {
            if (it[0].distanceTo(d) < FingerBearer.NEAR + 1.5) h.fail("it is still only " + it[0].distanceTo(d) + " away");
            h.succeed();
        });
    }
}
