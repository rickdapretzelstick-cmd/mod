package dev.rick.jjk.test;

import dev.rick.jjk.JJK;
import dev.rick.jjk.config.JJKConfig;
import dev.rick.jjk.core.ability.AbilityCaster;
import dev.rick.jjk.core.ability.AbilitySlot;
import dev.rick.jjk.core.ability.Casters;
import dev.rick.jjk.core.character.CharacterService;
import dev.rick.jjk.core.character.Characters;
import dev.rick.jjk.core.combat.AttackTag;
import dev.rick.jjk.core.combat.Combat;
import dev.rick.jjk.core.combat.CombatStatus;
import dev.rick.jjk.core.combat.Duel;
import dev.rick.jjk.core.combat.Hit;
import dev.rick.jjk.core.combat.HitResolver;
import dev.rick.jjk.entity.TrainingDummy;
import dev.rick.jjk.registry.ModEntities;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Player against player ({@link Duel}): the moves' numbers are on a 100-health scale there, so nobody with a technique dies
 * to three hits; mobs and players without one take the plain numbers. The kit tests cast every base move of every fighter at
 * a real player and add up what each one took.
 */
public class DuelTests {
    private static void floor(GameTestHelper h) {
        JJKConfig.get().general.autoAssignGojo = false;
        TestArea.keepTicking(h, -2, -2, 20, 20);
        for (int x = 0; x < 20; x++) for (int z = 0; z < 20; z++) h.setBlock(x, 0, z, Blocks.STONE);
    }

    private static ServerPlayer player(GameTestHelper h, double x, double z, String character) {
        ServerPlayer p = h.makeMockServerPlayerInLevel();
        p.setGameMode(GameType.SURVIVAL);
        p.connection.handleAcceptPlayerLoad(new net.minecraft.network.protocol.game.ServerboundPlayerLoadedPacket());
        p.setPos(h.absoluteVec(new Vec3(x, 1, z)));
        p.setOnGround(true);
        CharacterService.assign(p, character == null ? null : Characters.get(character));
        p.setHealth(p.getMaxHealth());
        return p;
    }

    private static void gone(GameTestHelper h, ServerPlayer... ps) {
        for (ServerPlayer p : ps) h.getLevel().getServer().getPlayerList().remove(p);
    }

    private static float lost(LivingEntity e, Runnable r) {
        float before = e.getHealth();
        r.run();
        return before - e.getHealth();
    }

    private static Hit blow(LivingEntity by, float damage) {
        return Hit.builder(by, "test").damage(damage).tag(AttackTag.MELEE, AttackTag.UNBLOCKABLE).noComboScaling().build();
    }

    private static void near(GameTestHelper h, float got, float want, String what) {
        h.assertTrue(Math.abs(got - want) < 0.06f, what + ": " + got + ", not " + want);
    }

    @GameTest(maxTicks = 20, structure = "jjk-test:arena20", environment = "jjk-test:kit_d")
    public void onlyAnotherPlayerWithATechniqueTakesAFifth(GameTestHelper h) {
        floor(h);
        ServerPlayer a = player(h, 4, 4, "yuji"), fighter = player(h, 6, 4, "hakari"), nobody = player(h, 8, 4, null);
        TrainingDummy mob = h.spawn(ModEntities.TRAINING_DUMMY, new Vec3(10, 1, 4));
        mob.setAutoHeal(false);
        CharacterService.assign(mob, Characters.get("hakari"));
        near(h, lost(fighter, () -> HitResolver.resolve(blow(a, 10), fighter)), 2, "a fighter's player");
        near(h, lost(nobody, () -> HitResolver.resolve(blow(a, 10), nobody)), 10, "a player without a technique");
        near(h, lost(mob, () -> HitResolver.resolve(blow(a, 10), mob)), 10, "a mob, technique or not");
        near(h, lost(fighter, () -> HitResolver.resolve(blow(mob, 10), fighter)), 10, "a mob's blow on a player");
        gone(h, a, fighter, nobody);
        h.succeed();
    }

    @GameTest(maxTicks = 20, structure = "jjk-test:arena20", environment = "jjk-test:kit_d")
    public void noOneBlowTakesAWholeBarAndAFinisherStillKills(GameTestHelper h) {
        floor(h);
        ServerPlayer a = player(h, 4, 4, "gojo"), b = player(h, 6, 4, "hakari");
        near(h, lost(b, () -> HitResolver.resolve(blow(a, 400), b)), 12, "the biggest blow there is");
        h.assertFalse(Duel.kills(a, b, 30), "8 health is 40 on the moves' scale");
        h.assertTrue(Duel.kills(a, b, 41), "and 41 finishes it");
        h.assertFalse(dev.rick.jjk.gojo.GojoCombat.finishable(b), "40% is not low enough for a finisher");
        b.setHealth(1.9f);
        h.assertTrue(dev.rick.jjk.gojo.GojoCombat.finishable(b), "a tenth is");
        dev.rick.jjk.gojo.GojoCombat.execute(a, b, "test", "red_hit");
        h.assertTrue(b.isDeadOrDying(), "a finisher kills whatever the scale");
        gone(h, a, b);
        h.succeed();
    }

    @GameTest(maxTicks = 20, structure = "jjk-test:arena20", environment = "jjk-test:kit_d")
    public void armourHelpsButDoesNotMakeAnyoneImmune(GameTestHelper h) {
        floor(h);
        ServerPlayer a = player(h, 4, 4, "yuji"), b = player(h, 6, 4, "hakari");
        b.setItemSlot(EquipmentSlot.HEAD, new ItemStack(Items.NETHERITE_HELMET));
        b.setItemSlot(EquipmentSlot.CHEST, new ItemStack(Items.NETHERITE_CHESTPLATE));
        b.setItemSlot(EquipmentSlot.LEGS, new ItemStack(Items.NETHERITE_LEGGINGS));
        b.setItemSlot(EquipmentSlot.FEET, new ItemStack(Items.NETHERITE_BOOTS));
        b.doTick();
        // Out of combat mode, a sword is on the same scale between two fighters.
        float sword = lost(b, () -> b.hurtServer(h.getLevel(), h.getLevel().damageSources().playerAttack(a), 8));
        h.assertTrue(sword > 1f && sword < 1.7f, "a netherite sword's 8 on a fighter: " + sword);
        float took = lost(b, () -> HitResolver.resolve(blow(a, 10), b));
        h.assertTrue(took > 1.35f && took < 2f, "a full set takes a third off at most: " + took + " of 2");
        gone(h, a, b);
        h.succeed();
    }

    /** Full netherite, Protection IV on all of it, and every curse still hits for what it hits for; a zombie doesn't. */
    @GameTest(maxTicks = 20, structure = "jjk-test:arena20", environment = "jjk-test:kit_d")
    public void armourIsNextToNothingToACurse(GameTestHelper h) {
        floor(h);
        var iv = h.getLevel().registryAccess().lookupOrThrow(net.minecraft.core.registries.Registries.ENCHANTMENT).getOrThrow(net.minecraft.world.item.enchantment.Enchantments.PROTECTION);
        for (String kit : new String[] {"yuji", null}) {
            ServerPlayer b = player(h, 6, 4, kit);
            var set = java.util.Map.of(EquipmentSlot.HEAD, Items.NETHERITE_HELMET, EquipmentSlot.CHEST, Items.NETHERITE_CHESTPLATE, EquipmentSlot.LEGS, Items.NETHERITE_LEGGINGS, EquipmentSlot.FEET, Items.NETHERITE_BOOTS);
            set.forEach((slot, item) -> {
                ItemStack s = new ItemStack(item);
                s.enchant(iv, 4);
                b.setItemSlot(slot, s);
            });
            b.doTick();
            h.assertTrue(b.getArmorValue() == 20, "All of it on: " + b.getArmorValue());
            for (var type : List.of(ModEntities.FINGER_BEARER, ModEntities.KO_GUY, ModEntities.SHAGGY, ModEntities.MANNEQUIN, ModEntities.FLY_HEAD, ModEntities.JOGO, ModEntities.HANAMI, ModEntities.DAGON)) {
                LivingEntity curse = h.spawn(type, new Vec3(12, 1, 12));
                b.setHealth(b.getMaxHealth());
                float took = lost(b, () -> HitResolver.resolve(blow(curse, 10), b));
                h.assertTrue(took > 9 && took <= 10.01f, "10 from " + curse.getType() + " on " + kit + ": " + took);
                curse.discard();
            }
            b.setHealth(b.getMaxHealth());
            LivingEntity zombie = h.spawn(net.minecraft.world.entity.EntityTypes.ZOMBIE, new Vec3(12, 1, 12));
            float took = lost(b, () -> HitResolver.resolve(blow(zombie, 10), b));
            h.assertTrue(took < 3, "Anything else it stops as ever: " + took);
            zombie.discard();
            gone(h, b);
        }
        h.succeed();
    }

    @GameTest(maxTicks = 40, structure = "jjk-test:arena20", environment = "jjk-test:kit_d")
    public void aFullStomachDoesNotHealThroughAFight(GameTestHelper h) {
        floor(h);
        ServerPlayer a = player(h, 4, 4, "yuji"), b = player(h, 6, 4, "hakari"), c = player(h, 12, 4, "hakari");
        HitResolver.resolve(blow(a, 30), b);
        c.setHealth(10);
        float hurt = b.getHealth();
        for (int i = 0; i < 100; i++) {
            b.getFoodData().tick(b);
            c.getFoodData().tick(c);
        }
        near(h, b.getHealth(), hurt, "fighting");
        h.assertTrue(c.getHealth() > 10.5f, "left alone, food heals as ever: " + c.getHealth());
        gone(h, a, b, c);
        h.succeed();
    }

    /** Casts each base move at a fresh player point blank; none may take a third of the bar, nor any three of them all of it. */
    private static void kit(GameTestHelper h, String character, boolean awakened) {
        floor(h);
        ServerPlayer a = player(h, 6, 10, character), b = player(h, 8.2, 10, "hakari");
        AbilityCaster caster = Casters.get(a);
        List<AbilitySlot> slots = new ArrayList<>(List.of(AbilitySlot.SKILL_1, AbilitySlot.SKILL_2, AbilitySlot.SKILL_3, AbilitySlot.SKILL_4));
        List<Float> took = new ArrayList<>();
        StringBuilder said = new StringBuilder(character + (awakened ? " awakened" : ""));
        int every = awakened ? 220 : 130;
        int[] age = {0};
        h.onEachTick(() -> {
            int t = age[0]++;
            int n = t / every, at = t % every;
            if (n > slots.size()) return;
            if (at == 0) {
                if (n > 0) {
                    float share = 1 - Math.max(0, b.getHealth()) / b.getMaxHealth();
                    took.add(share);
                    said.append(String.format("  %s %.0f%%", caster.ability(slots.get(n - 1)).id, share * 100));
                }
                if (n == slots.size()) {
                    JJK.LOGGER.info("[duel] {}", said);
                    gone(h, a, b);
                    for (float s : took) h.assertTrue(s < (awakened ? 0.75f : 0.45f), "one move took too much: " + said);
                    List<Float> top = new ArrayList<>(took);
                    top.sort(Collections.reverseOrder());
                    h.assertTrue(awakened || top.get(0) + top.get(1) + top.get(2) < 0.85f, "three moves nearly kill: " + said);
                    h.assertTrue(top.get(0) > 0.04f, "nothing landed: " + said);
                    h.succeed();
                    return;
                }
                for (ServerPlayer p : new ServerPlayer[] {a, b}) {
                    Combat.state(p).clearAll();
                    p.setDeltaMovement(Vec3.ZERO);
                    p.setHealth(p.getMaxHealth());
                }
                a.setPos(h.absoluteVec(new Vec3(6, 1, 10)));
                b.setPos(h.absoluteVec(new Vec3(8.2, 1, 10)));
                a.setOnGround(true);
                b.setOnGround(true);
                caster.resetCooldowns();
                caster.setEnergy(caster.maxEnergy());
                if (awakened) {
                    caster.setAwakening(caster.maxAwakening());
                    if (!caster.isAwakened()) caster.enterAwakening();
                    caster.setAwakening(caster.maxAwakening());
                }
            }
            Vec3 d = b.getBoundingBox().getCenter().subtract(a.getEyePosition());
            if (at < 40) {
                a.setYRot((float) (Mth.atan2(d.z, d.x) * Mth.RAD_TO_DEG) - 90f);
                a.setYHeadRot(a.getYRot());
                a.setXRot((float) -(Mth.atan2(d.y, Math.sqrt(d.x * d.x + d.z * d.z)) * Mth.RAD_TO_DEG));
            }
            // (A domain is a whole phase of a fight, not a move, and one can clash with a neighbouring test's.)
            if (caster.ability(slots.get(n)) instanceof dev.rick.jjk.core.domain.DomainAbility) return;
            if (at == 3) caster.input(slots.get(n), true, 0, 0, null);
            if (at == 5) caster.input(slots.get(n), false, 0, 0, null);
            a.doTick();
            b.doTick();
        });
    }

    @GameTest(maxTicks = 700, structure = "jjk-test:arena20", environment = "jjk-test:kit_d")
    public void gojoNeedsMoreThanThreeMoves(GameTestHelper h) {
        kit(h, "gojo", false);
    }

    @GameTest(maxTicks = 700, structure = "jjk-test:arena20", environment = "jjk-test:kit_d")
    public void hakariNeedsMoreThanThreeMoves(GameTestHelper h) {
        kit(h, "hakari", false);
    }

    @GameTest(maxTicks = 700, structure = "jjk-test:arena20", environment = "jjk-test:kit_d")
    public void yujiNeedsMoreThanThreeMoves(GameTestHelper h) {
        kit(h, "yuji", false);
    }

    @GameTest(maxTicks = 700, structure = "jjk-test:arena20", environment = "jjk-test:kit_d")
    public void yutaNeedsMoreThanThreeMoves(GameTestHelper h) {
        kit(h, "yuta", false);
    }

    @GameTest(maxTicks = 700, structure = "jjk-test:arena20", environment = "jjk-test:kit_d")
    public void ryuNeedsMoreThanThreeMoves(GameTestHelper h) {
        kit(h, "ryu", false);
    }

    @GameTest(maxTicks = 700, structure = "jjk-test:arena20", environment = "jjk-test:kit_d")
    public void miwaNeedsMoreThanThreeMoves(GameTestHelper h) {
        kit(h, "miwa", false);
    }

    @GameTest(maxTicks = 1200, structure = "jjk-test:arena20", environment = "jjk-test:kit_d")
    public void noAwakenedGojoMoveKillsFromFullHealth(GameTestHelper h) {
        kit(h, "gojo", true);
    }

    @GameTest(maxTicks = 1200, structure = "jjk-test:arena20", environment = "jjk-test:kit_d")
    public void noAwakenedHakariMoveKillsFromFullHealth(GameTestHelper h) {
        kit(h, "hakari", true);
    }

    @GameTest(maxTicks = 1200, structure = "jjk-test:arena20", environment = "jjk-test:kit_d")
    public void noAwakenedYujiMoveKillsFromFullHealth(GameTestHelper h) {
        kit(h, "yuji", true);
    }

    @GameTest(maxTicks = 1200, structure = "jjk-test:arena20", environment = "jjk-test:kit_d")
    public void noAwakenedYutaMoveKillsFromFullHealth(GameTestHelper h) {
        kit(h, "yuta", true);
    }

    @GameTest(maxTicks = 1200, structure = "jjk-test:arena20", environment = "jjk-test:kit_d")
    public void noAwakenedRyuMoveKillsFromFullHealth(GameTestHelper h) {
        kit(h, "ryu", true);
    }

    /** Malevolent Shrine's slashes between players: a fiftieth of the bar each, a quarter of that on a guard, which they can't finish. */
    @GameTest(maxTicks = 40, structure = "jjk-test:arena20", environment = "jjk-test:kit_d")
    public void theShrineCannotFinishAPlayerWhoGuards(GameTestHelper h) {
        floor(h);
        ServerPlayer a = player(h, 4, 4, "yuji"), b = player(h, 6, 4, "hakari");
        float slash = JJKConfig.get().yuji.shrineSlashDamage;
        near(h, lost(b, () -> HitResolver.resolve(Hit.builder(a, "malevolent_shrine").damage(slash).tag(AttackTag.SURE_HIT, AttackTag.UNBLOCKABLE)
                .noComboScaling().build(), b)), slash * 0.2f, "one slash");
        b.setHealth(1.05f);
        h.assertTrue(Duel.deals(a, b, Duel.spare(a, b)) < b.getHealth(), "what a guard lets through leaves them standing");
        gone(h, a, b);
        h.succeed();
    }
}
