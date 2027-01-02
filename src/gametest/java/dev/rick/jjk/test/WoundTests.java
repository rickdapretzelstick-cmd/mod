package dev.rick.jjk.test;

import dev.rick.jjk.config.JJKConfig;
import dev.rick.jjk.core.combat.CombatStatus;
import dev.rick.jjk.core.combat.Hit;
import dev.rick.jjk.core.combat.HitResolver;
import dev.rick.jjk.core.combat.Statuses;
import dev.rick.jjk.core.wounds.Wound;
import dev.rick.jjk.core.wounds.Wounds;
import dev.rick.jjk.entity.TrainingDummy;
import dev.rick.jjk.registry.ModDamageTypes;
import dev.rick.jjk.registry.ModEntities;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

import java.util.List;

/** What a blow leaves on a body: what it was, where it landed, how it answers to health, and how a Jackpot closes it. */
public class WoundTests {
    private static TrainingDummy dummy(GameTestHelper h, double x, double z, float yaw) {
        JJKConfig.get().general.autoAssignGojo = false;
        for (int i = 0; i < 7; i++) for (int k = 0; k < 7; k++) h.setBlock(i, 0, k, Blocks.STONE);
        TrainingDummy d = h.spawn(ModEntities.TRAINING_DUMMY, new Vec3(x, 1, z));
        d.setMode(TrainingDummy.Mode.STAND);
        d.setAutoHeal(false);
        d.setNoAi(true);
        d.setYRot(yaw);
        d.setYHeadRot(yaw);
        d.setYBodyRot(yaw);
        d.setXRot(0);
        return d;
    }

    private static void hit(LivingEntity by, LivingEntity on, String move, String fx, float damage) {
        HitResolver.resolve(Hit.builder(by, move).type(ModDamageTypes.MELEE).damage(damage).fx(fx, 1).noComboScaling().build(), on);
    }

    private static Wound only(GameTestHelper h, LivingEntity e, String what) {
        List<Wound> w = Wounds.of(e).wounds();
        h.assertTrue(w.size() == 1, what + ": one mark (" + w + ")");
        return w.getFirst();
    }

    @GameTest(maxTicks = 10)
    public void aBlowMarksThePlaceItLanded(GameTestHelper h) {
        // He looks along +z; they face him, or have their back or a side to him.
        TrainingDummy by = dummy(h, 3.5, 1.5, 0);
        float[] yaw = {180, 0, 90, -90};
        String[] side = {"front", "back", "right", "left"};
        // (Someone facing west has their left to the south; he is north of them.)
        int[] from = {0, 1, 2, 3};
        for (int i = 0; i < 4; i++) {
            float high = 0;
            for (int n = 0; n < 12; n++) {
                TrainingDummy on = dummy(h, 3.5, 3.5, yaw[i]);
                hit(by, on, "test_punch", "hit_heavy", 20);
                Wound w = only(h, on, side[i]);
                h.assertValueEqual(w.from(), from[i], "the side it came in by, struck on the " + side[i]);
                h.assertValueEqual(w.kind(), Wound.Kind.BRUISE, "a fist bruises");
                // (They scatter: one may land low on a leg, but not most of them.)
                h.assertTrue(w.y() >= -8 && w.y() <= 22, "on them: " + w.y());
                high += w.y() / 12;
                if (i == 0) h.assertTrue(w.z() < 0, "on the front of them");
                on.discard();
            }
            h.assertTrue(high < 14, "about the head and body, most of them: " + high);
        }
        // From behind his own back, looking the other way: still the side he is on.
        TrainingDummy away = dummy(h, 3.5, 1.5, 180), on = dummy(h, 3.5, 3.5, 180);
        hit(away, on, "test_punch", "hit_heavy", 20);
        h.assertValueEqual(only(h, on, "not looking").from(), 0, "struck on the front by someone looking away");
        h.succeed();
    }

    @GameTest(maxTicks = 10)
    public void aMoveLeavesItsOwnKindOfMark(GameTestHelper h) {
        TrainingDummy by = dummy(h, 3.5, 1.5, 0);
        Object[][] all = {{"dismantle", "dismantle_hit", Wound.Kind.CUT, Wound.Hue.FIRE}, {"never_again", "miwa_never_hit", Wound.Kind.CUT, Wound.Hue.FIRE},
                {"open", "open_hit", Wound.Kind.BURN, Wound.Hue.FIRE}, {"true_love_beam", "beam_hit", Wound.Kind.BURN, Wound.Hue.PINK},
                {"every_last_drop", "eld_hit", Wound.Kind.BURN, Wound.Hue.BLUE}, {"hollow_purple", "purple_hit", Wound.Kind.BURN, Wound.Hue.PURPLE},
                {"rifle_shot", "hit_heavy", Wound.Kind.HOLE, Wound.Hue.FIRE}, {"cursed_strikes", "cursed_strikes_punch", Wound.Kind.BRUISE, Wound.Hue.FIRE},
                {"rough_energy", "rough_hit", Wound.Kind.SCRAPE, Wound.Hue.FIRE}, {"reserve_balls", "ball_hit", Wound.Kind.BRUISE, Wound.Hue.FIRE}};
        for (Object[] a : all) {
            TrainingDummy on = dummy(h, 3.5, 3.5, 180);
            hit(by, on, (String) a[0], (String) a[1], 30);
            List<Wound> w = Wounds.of(on).wounds();
            h.assertTrue(!w.isEmpty(), a[0] + " leaves a mark");
            for (Wound one : w) h.assertTrue(one.kind() == a[2] && one.hue() == a[3], a[0] + " leaves a " + a[2] + " " + a[3] + ": " + one);
            on.discard();
        }
        TrainingDummy on = dummy(h, 3.5, 3.5, 180);
        on.hurtServer(h.getLevel(), h.getLevel().damageSources().drown(), 20);
        h.assertTrue(Wounds.of(on).wounds().isEmpty(), "drowning leaves none");
        for (int i = 0; i < 40; i++) {
            hit(by, on, "test_punch", "hit_light", 2);
        }
        h.assertTrue(Wounds.of(on).wounds().size() <= Wounds.MOST, "never more than a body can carry");
        h.succeed();
    }

    @GameTest(maxTicks = 80)
    public void marksOutlastAMealAndFollowHealth(GameTestHelper h) {
        TrainingDummy by = dummy(h, 3.5, 1.5, 0), hurt = dummy(h, 3.5, 3.5, 180), fed = dummy(h, 1.5, 3.5, 180);
        for (TrainingDummy on : List.of(hurt, fed)) hit(by, on, "test_punch", "hit_heavy", 60);
        float was = only(h, fed, "struck").amount();
        fed.setHealth(fed.getMaxHealth());
        h.runAfterDelay(65, () -> {
            float now = only(h, fed, "fed, three seconds on").amount();
            h.assertTrue(now < was - 0.01f && now > was * 0.5f, "healed all at once, it is only starting to close: " + was + " -> " + now);
            h.assertTrue(only(h, hurt, "still hurt").amount() == was, "health not back: it does not close");
            h.succeed();
        });
    }

    @GameTest(maxTicks = 60)
    public void aJackpotClosesThemAsTheyOpen(GameTestHelper h) {
        TrainingDummy by = dummy(h, 3.5, 1.5, 0), on = dummy(h, 3.5, 3.5, 180);
        Statuses.apply(on, CombatStatus.JACKPOT, 100);
        hit(by, on, "test_punch", "hit_heavy", 60);
        on.setHealth(on.getMaxHealth());
        h.assertTrue(Wounds.of(on).closing(), "being closed from the start");
        h.runAfterDelay(4, () -> h.assertTrue(only(h, on, "just struck").left() > 0.9f, "there to be seen"));
        h.runAfterDelay(34, () -> {
            h.assertTrue(Wounds.of(on).wounds().isEmpty(), "gone in under two seconds");
            h.succeed();
        });
    }

    @GameTest(maxTicks = 5)
    public void marksAreSavedAsTheyWere(GameTestHelper h) {
        Wound w = new Wound(Wound.Kind.BURN, Wound.Hue.BLUE, -6.5f, 21.2f, 1.9f, 3, 29, 0.31f, 0.17f, 99, 123456789L);
        var ops = com.mojang.serialization.JsonOps.INSTANCE;
        Wound r = Wound.Body.CODEC.parse(ops, Wound.Body.CODEC.encodeStart(ops, new Wound.Body(List.of(w), false)).getOrThrow()).getOrThrow().wounds().getFirst();
        h.assertTrue(r.kind() == w.kind() && r.hue() == w.hue() && r.from() == 3 && r.angle() == 29 && r.seed() == 99 && r.born() == w.born(), "what it is: " + r);
        h.assertTrue(Math.abs(r.x() - w.x()) < 0.1f && Math.abs(r.y() - w.y()) < 0.1f && Math.abs(r.z() - w.z()) < 0.1f && Math.abs(r.size() - w.size()) < 0.002f && Math.abs(r.amount() - w.amount()) < 0.002f,
                "where, and how much: " + r);
        h.succeed();
    }
}
