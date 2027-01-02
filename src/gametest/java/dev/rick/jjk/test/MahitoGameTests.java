package dev.rick.jjk.test;

import dev.rick.jjk.config.JJKConfig;
import dev.rick.jjk.core.ability.AbilityCaster;
import dev.rick.jjk.core.ability.AbilitySlot;
import dev.rick.jjk.core.ability.Casters;
import dev.rick.jjk.core.character.CharacterService;
import dev.rick.jjk.core.character.Characters;
import dev.rick.jjk.core.combat.AttackTag;
import dev.rick.jjk.core.combat.Hit;
import dev.rick.jjk.core.combat.HitResolver;
import dev.rick.jjk.entity.TrainingDummy;
import dev.rick.jjk.mahito.MahitoCharacter;
import dev.rick.jjk.mahito.Shaped;
import dev.rick.jjk.mahito.Shapes;
import dev.rick.jjk.mahito.SoulBeast;
import dev.rick.jjk.mahito.SoulMarks;
import dev.rick.jjk.mahito.SoulWheel;
import dev.rick.jjk.mahito.Worn;
import dev.rick.jjk.registry.ModAttachments;
import dev.rick.jjk.registry.ModDamageTypes;
import dev.rick.jjk.registry.ModEntities;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

import java.util.List;

/** Mahito: marks from bare hits, the touch that only remakes whom it kills, the wheel and what is kept on it, and his servants. */
public class MahitoGameTests {
    private static void floor(GameTestHelper h) {
        JJKConfig.get().general.autoAssignGojo = false;
        TestArea.keepTicking(h, -2, -2, 9, 9);
        for (int x = -2; x < 9; x++) for (int z = -2; z < 9; z++) h.setBlock(x, 0, z, Blocks.STONE);
    }

    private static TrainingDummy mahito(GameTestHelper h, LivingEntity face) {
        TrainingDummy d = h.spawn(ModEntities.TRAINING_DUMMY, new Vec3(3, 1, 2));
        d.setMode(TrainingDummy.Mode.STAND);
        d.setAutoHeal(false);
        d.setOnGround(true);
        CharacterService.assign(d, Characters.get(MahitoCharacter.ID));
        AbilityCaster c = Casters.get(d);
        c.setNoCost(false);
        c.setEnergy(c.maxEnergy());
        Vec3 to = face.getBoundingBox().getCenter().subtract(d.getEyePosition());
        float yaw = (float) (Mth.atan2(to.z, to.x) * Mth.RAD_TO_DEG) - 90f;
        d.setYRot(yaw);
        d.setYHeadRot(yaw);
        d.setYBodyRot(yaw);
        return d;
    }

    private static Mob still(GameTestHelper h, net.minecraft.world.entity.EntityType<? extends Mob> type, double z) {
        Mob m = h.spawn(type, new Vec3(3, 1, z));
        m.setNoAi(true);
        m.setYRot(0);
        m.setYBodyRot(0);
        return m;
    }

    private static void touch(LivingEntity user, Entity at) {
        AbilityCaster c = Casters.get(user);
        c.input(AbilitySlot.SKILL_2, true, 0, 0, at);
        c.input(AbilitySlot.SKILL_2, false, 0, 0, at);
    }

    private static void punch(LivingEntity user, LivingEntity at) {
        HitResolver.resolve(Hit.builder(user, "light_1").type(ModDamageTypes.MELEE).tag(AttackTag.MELEE).damage(1).origin(user.getEyePosition()).build(), at);
    }

    private static List<Mob> made(GameTestHelper h, LivingEntity by) {
        return h.getLevel().getEntitiesOfClass(Mob.class, by.getBoundingBox().inflate(14), m -> {
            Shaped s = m.getAttached(ModAttachments.SHAPED);
            return s != null && s.by().equals(by.getUUID());
        });
    }

    /** Bare hits mark, up to three; the touch on somebody with plenty left only hurts, and spends them. */
    @GameTest(maxTicks = 60)
    public void aTouchThatDoesNotKillOnlyHurts(GameTestHelper h) {
        floor(h);
        Mob golem = still(h, EntityTypes.IRON_GOLEM, 4.4);
        golem.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.MAX_HEALTH).setBaseValue(400);
        golem.setHealth(400);
        TrainingDummy m = mahito(h, golem);
        for (int i = 0; i < 4; i++) punch(m, golem);
        if (SoulMarks.on(golem, m) != 3) h.fail("four bare hits should leave three marks, not " + SoulMarks.on(golem, m));
        float before = golem.getHealth();
        touch(m, golem);
        h.runAfterDelay(20, () -> {
            if (!golem.isAlive() || golem.isRemoved()) h.fail("it had far too much left to be remade");
            if (golem.getHealth() >= before) h.fail("the touch did nothing");
            if (SoulMarks.on(golem, m) != 0) h.fail("the marks are spent");
            if (!made(h, m).isEmpty()) h.fail("nobody died, nobody is remade");
            h.succeed();
        });
    }

    /** The killing touch: the zombie is gone and a cow stands there, held still until it is done changing. */
    @GameTest(maxTicks = 120)
    public void theKillingTouchMakesACow(GameTestHelper h) {
        floor(h);
        Mob z = still(h, EntityTypes.ZOMBIE, 4.4);
        z.setHealth(4);
        TrainingDummy m = mahito(h, z);
        Shapes.setWheel(m, SoulWheel.NEW.pick(1));
        touch(m, z);
        h.runAfterDelay(14, () -> {
            if (!z.isRemoved()) h.fail("the old body is still there");
            List<Mob> all = made(h, m);
            if (all.size() != 1 || all.getFirst().getType() != EntityTypes.COW) h.fail("expected one cow, got " + all);
            Mob cow = all.getFirst();
            if (!cow.isNoAi()) h.fail("it moves before it is done changing");
            cow.hurtServer(h.getLevel(), h.getLevel().damageSources().generic(), 5);
            if (cow.getHealth() < cow.getMaxHealth()) h.fail("it can't be hurt while it changes");
            if (Shapes.servants(m) != 0) h.fail("a cow serves nobody");
            h.runAfterDelay(JJKConfig.get().mahito.changeTicks, () -> {
                if (cow.isNoAi()) h.fail("it never came to life");
                cow.hurtServer(h.getLevel(), h.getLevel().damageSources().generic(), 1);
                if (cow.getHealth() >= cow.getMaxHealth()) h.fail("a cow like any other can be hurt");
                h.succeed();
            });
        });
    }

    /** With three marks the touch finishes an ordinary creature at full health; without them it doesn't. */
    @GameTest(maxTicks = 60)
    public void threeMarksFinish(GameTestHelper h) {
        floor(h);
        Mob z = still(h, EntityTypes.RAVAGER, 5);
        TrainingDummy m = mahito(h, z);
        for (int i = 0; i < 3; i++) punch(m, z);
        touch(m, z);
        h.runAfterDelay(14, () -> {
            if (!z.isRemoved()) h.fail("three marks should have finished it: " + z.getHealth());
            if (made(h, m).size() != 1 || !(made(h, m).getFirst() instanceof SoulBeast b)) h.fail("a beast, unless he picks something else");
            else if (b.getScale() < 1.2) h.fail("a big body makes a big beast: " + b.getScale());
            h.succeed();
        });
    }

    /** Another move's kill leaves an ordinary death. */
    @GameTest(maxTicks = 40)
    public void onlyTheTouchRemakes(GameTestHelper h) {
        floor(h);
        Mob z = still(h, EntityTypes.ZOMBIE, 4.4);
        z.setHealth(0.2f);
        TrainingDummy m = mahito(h, z);
        punch(m, z);
        h.runAfterDelay(5, () -> {
            if (z.isAlive()) h.fail("it had one health left");
            if (!made(h, m).isEmpty()) h.fail("a punch remakes nobody");
            h.succeed();
        });
    }

    /** His beast leaves him and his alone, takes nothing from him, and kills what is hostile near him. */
    @GameTest(maxTicks = 400)
    public void theBeastFightsForHim(GameTestHelper h) {
        floor(h);
        Mob pig = still(h, EntityTypes.PIG, 4.4);
        pig.setHealth(1);
        TrainingDummy m = mahito(h, pig);
        touch(m, pig);
        h.runAfterDelay(14 + JJKConfig.get().mahito.changeTicks, () -> {
            if (Shapes.servants(m) != 1) h.fail("no beast");
            Mob beast = made(h, m).getFirst();
            punch(m, beast);
            if (beast.getHealth() < beast.getMaxHealth()) h.fail("his own blows pass it by");
            float mine = m.getHealth();
            beast.doHurtTarget(h.getLevel(), m);
            if (m.getHealth() < mine) h.fail("it can't hurt him");
            Mob husk = still(h, EntityTypes.HUSK, 7);
            h.succeedWhen(() -> {
                if (husk.isAlive()) throw h.assertionException("the husk is still up");
            });
        });
    }

    /** The last creature can be kept at any free place, never over another one. */
    @GameTest(maxTicks = 80)
    public void theWheelKeepsWhatHeHasMet(GameTestHelper h) {
        floor(h);
        Mob spider = still(h, EntityTypes.SPIDER, 4.4);
        spider.setHealth(1);
        TrainingDummy m = mahito(h, spider);
        touch(m, spider);
        h.runAfterDelay(26, () -> {
            AbilityCaster c = Casters.get(m);
            SoulWheel w = Shapes.wheel(m);
            if (!w.last().equals("minecraft:spider") || !w.canKeep()) h.fail("the spider should be waiting to be kept: " + w);
            if (c.character().ability(AbilitySlot.SKILL_5) != null) h.fail("R is only the wheel's");
            Shapes.keep(m, 1);
            if (!Shapes.wheel(m).canKeep()) h.fail("not where the cow is");
            Shapes.keep(m, 6);
            w = Shapes.wheel(m);
            if (!w.form().equals("minecraft:spider") || w.canKeep()) h.fail("kept, and picked: " + w);
            if (w.chosen() != 6) h.fail("where he put it: " + w);
            for (int i = 0; i < 3; i++) w = w.met("a:" + i).keep(w.free());
            if (!w.saved().equals(List.of("a:0", "a:1", "minecraft:spider", "a:2")) || !w.form().equals("a:2")) h.fail("each in a free place: " + w);
            if (w.free() != -1 || !w.met("a:9").keep(5).equals(w.met("a:9"))) h.fail("a full wheel takes no more: " + w);
            w = w.forget(7);
            if (!w.at(7).isEmpty() || w.chosen() != 0) h.fail("forgotten, and back to the beast: " + w);
            if (w.pick(7).chosen() != 0) h.fail("an empty place can't be picked");
            h.succeed();
        });
    }

    /** No more than so many at once: the oldest falls apart. */
    @GameTest(maxTicks = 60)
    public void theOldestFallsApart(GameTestHelper h) {
        floor(h);
        Mob first = still(h, EntityTypes.PIG, 5);
        TrainingDummy m = mahito(h, first);
        int most = JJKConfig.get().mahito.maxServants;
        for (int i = 0; i <= most; i++) {
            Mob p = i == 0 ? first : still(h, EntityTypes.PIG, 5);
            h.runAfterDelay(1 + i * 2, () -> {
                p.setHealth(0);
                Shapes.transfigure(m, p);
            });
        }
        h.runAfterDelay(6 + most * 2, () -> {
            if (Shapes.servants(m) != most) h.fail("expected " + most + ", got " + Shapes.servants(m));
            h.succeed();
        });
    }

    // ---------------------------------------------------------------- players, and every creature there is

    private static ServerPlayer player(GameTestHelper h, Vec3 at, String kit) {
        ServerPlayer p = h.makeMockServerPlayerInLevel();
        p.setGameMode(net.minecraft.world.level.GameType.SURVIVAL);
        Vec3 w = h.absoluteVec(at);
        p.setPos(w);
        p.connection.handleAcceptPlayerLoad(new net.minecraft.network.protocol.game.ServerboundPlayerLoadedPacket());
        CharacterService.assign(p, Characters.get(kit));
        return p;
    }

    /** The touch that would kill a player leaves them alive as what he picked, without their kit; it wears off and they have it again. */
    @GameTest(maxTicks = 60)
    public void aPlayerLivesOnAsTheCreature(GameTestHelper h) {
        floor(h);
        ServerPlayer p = player(h, new Vec3(3.5, 1, 4.4), "gojo");
        TrainingDummy m = mahito(h, p);
        Shapes.setWheel(m, SoulWheel.NEW.pick(2));
        p.setHealth(1);
        touch(m, p);
        h.runAfterDelay(14, () -> {
            try {
                if (!p.isAlive() || !"minecraft:chicken".equals(Worn.of(p) == null ? "" : Worn.of(p).form())) h.fail("alive, and a chicken: " + p.getHealth() + " " + Worn.of(p));
                if (Math.abs(p.getBbHeight() - EntityTypes.CHICKEN.getDimensions().height()) > 0.01) h.fail("as tall as a chicken: " + p.getBbHeight());
                if (Casters.armed(p) != null) h.fail("nothing of their own answers");
                if (CharacterService.switchBlocked(p) == null) h.fail("nor can they pick somebody else");
                p.hurtServer(h.getLevel(), h.getLevel().damageSources().generic(), 3);
                if (p.getHealth() < p.getMaxHealth()) h.fail("not while they are changing");
                if (!made(h, m).isEmpty()) h.fail("nobody is left lying there");
                Worn.back(p);
                if (Worn.of(p) != null || Math.abs(p.getBbHeight() - 1.8) > 0.01) h.fail("themselves again: " + p.getBbHeight());
                if (Casters.active(p) == null || !Casters.active(p).character().id.equals("gojo")) h.fail("with their kit");
                if (Math.abs(p.getHealth() - p.getMaxHealth() * JJKConfig.get().mahito.playerBackHealth) > 0.1) h.fail("and some health: " + p.getHealth());
            } finally {
                h.getLevel().getServer().getPlayerList().remove(p);
            }
            h.succeed();
        });
    }

    /** Unless he chooses to kill. */
    @GameTest(maxTicks = 60)
    public void orDiesIfHeSaysSo(GameTestHelper h) {
        floor(h);
        ServerPlayer p = player(h, new Vec3(3.5, 1, 4.4), "gojo");
        TrainingDummy m = mahito(h, p);
        Shapes.setWheel(m, SoulWheel.NEW.pick(1).turn());
        p.setHealth(1);
        touch(m, p);
        h.runAfterDelay(14, () -> {
            boolean dead = p.isDeadOrDying();
            int left = made(h, m).size();
            h.getLevel().getServer().getPlayerList().remove(p);
            if (!dead) h.fail("he chose to kill");
            if (left != 1) h.fail("and what is left of them is a cow");
            h.succeed();
        });
    }

    private static List<EntityType<?>> everyCreature(GameTestHelper h) {
        List<EntityType<?>> all = new java.util.ArrayList<>();
        for (EntityType<?> t : net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE) {
            if (t.create(h.getLevel(), net.minecraft.world.entity.EntitySpawnReason.LOAD) instanceof Mob m && (Shapes.keepable(m) || t == ModEntities.SOUL_BEAST)) all.add(t);
        }
        return all;
    }

    private static String id(EntityType<?> t) {
        return net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.getKey(t).toString();
    }

    /** Everything can be kept but the bosses and the warden. */
    @GameTest(maxTicks = 20)
    public void everyCreatureButTheBosses(GameTestHelper h) {
        List<EntityType<?>> all = everyCreature(h);
        for (EntityType<?> t : List.of(EntityTypes.ENDER_DRAGON, EntityTypes.WITHER, EntityTypes.WARDEN)) if (all.contains(t)) h.fail(id(t) + " is not his to make");
        dev.rick.jjk.JJK.LOGGER.info("[mahito] every creature ({}): {}", all.size(), all.stream().map(MahitoGameTests::id).toList());
        if (all.size() < 75) h.fail("only " + all.size() + " creatures");
        h.succeed();
    }

    /** Every creature: a body can be made into it, it holds still while it changes, then lives. */
    @GameTest(maxTicks = 1200, environment = "jjk-test:mahito_made")
    public void everyCreatureCanBeMade(GameTestHelper h) {
        floor(h);
        Mob first = still(h, EntityTypes.PIG, 4.4);
        TrainingDummy m = mahito(h, first);
        first.discard();
        List<EntityType<?>> all = everyCreature(h);
        List<String> wrong = new java.util.ArrayList<>();
        for (int i = 0; i < all.size(); i++) {
            EntityType<?> t = all.get(i);
            h.runAfterDelay(1 + i * 4, () -> {
                Mob pig = still(h, EntityTypes.PIG, 5);
                pig.setHealth(0);
                Shapes.setWheel(m, new SoulWheel(4, List.of(id(t)), "", false));
                Mob made = Shapes.transfigure(m, pig);
                if (made == null || made.getType() != t || !made.isAlive()) {
                    wrong.add(id(t) + ": not made");
                    return;
                }
                Vec3 at = made.position();
                h.runAfterDelay(2, () -> {
                    if (!made.isAlive() || !made.isNoAi() || made.position().distanceTo(at) > 1.5) wrong.add(id(t) + ": didn't hold still " + made.position().distanceTo(at));
                    Shapes.settle(made);
                });
                h.runAfterDelay(3, () -> {
                    // (A silverfish that has gone into the floor is alive enough.)
                    boolean dug = t == EntityTypes.SILVERFISH && made.isRemoved() && net.minecraft.core.BlockPos.betweenClosedStream(net.minecraft.world.phys.AABB.ofSize(at, 4, 4, 4)).anyMatch(b -> h.getLevel().getBlockState(b).getBlock() instanceof net.minecraft.world.level.block.InfestedBlock);
                    if (!dug && (made.isRemoved() || !made.isAlive() || made.isNoAi())) wrong.add(id(t) + ": didn't come to life");
                    made.discard();
                });
            });
        }
        h.runAfterDelay(all.size() * 4 + 10, () -> {
            if (!wrong.isEmpty()) h.fail(wrong.toString());
            h.succeed();
        });
    }

    /** Every creature, as a player's body: its size, eyes, health, speed, blow and cry are the player's; R does something and breaks nothing; and they come back whole. */
    @GameTest(maxTicks = 1200, environment = "jjk-test:mahito_every")
    public void everyCreatureCanBeWorn(GameTestHelper h) {
        floor(h);
        ServerPlayer p = player(h, new Vec3(3.5, 1, 3.5), "gojo");
        TrainingDummy m = mahito(h, p);
        List<EntityType<?>> all = everyCreature(h);
        List<String> wrong = new java.util.ArrayList<>();
        for (int i = 0; i < all.size(); i++) {
            EntityType<?> t = all.get(i);
            h.runAfterDelay(1 + i * 4, () -> {
                Vec3 home = h.absoluteVec(new Vec3(3.5, 1, 3.5));
                p.setPos(home);
                Worn.wear(p, id(t), m);
                if (Math.abs(p.getBbWidth() - t.getDimensions().width()) > 0.01 || Math.abs(p.getBbHeight() - t.getDimensions().height()) > 0.01) wrong.add(id(t) + ": size " + p.getBbWidth() + "x" + p.getBbHeight());
                if (Math.abs(p.getEyeHeight() - t.getDimensions().eyeHeight()) > 0.01) wrong.add(id(t) + ": eyes " + p.getEyeHeight());
                if (p.getMaxHealth() < 1 || p.getHealth() < p.getMaxHealth()) wrong.add(id(t) + ": health " + p.getHealth());
                if (Math.abs(p.getMaxHealth() - Worn.body(p).getMaxHealth()) > 0.01) wrong.add(id(t) + ": health " + p.getMaxHealth());
                if (p.getAttributeValue(net.minecraft.world.entity.ai.attributes.Attributes.MOVEMENT_SPEED) < 0.025) wrong.add(id(t) + ": can't walk");
                if (p.getAttributeValue(net.minecraft.world.entity.ai.attributes.Attributes.ATTACK_DAMAGE) < 0.99) wrong.add(id(t) + ": can't hurt");
                Worn w = Worn.of(p);
                p.setAttached(ModAttachments.WORN, new Worn(w.form(), w.by(), w.until(), w.from() - 1000));
                Worn.release(p);
                h.runAfterDelay(1, () -> {
                    if (!dev.rick.jjk.mahito.Powers.use(p)) wrong.add(id(t) + ": R does nothing");
                    dev.rick.jjk.JJK.LOGGER.info("[mahito] {} R: {}", id(t), dev.rick.jjk.mahito.Powers.of(t).shown);
                });
                h.runAfterDelay(2, () -> {
                    if (!p.isAlive()) wrong.add(id(t) + ": died of it");
                    if (dev.rick.jjk.mahito.Powers.of(t) == dev.rick.jjk.mahito.Powers.Power.EXPLODE ? Worn.of(p) != null : Worn.of(p) == null) wrong.add(id(t) + ": lost the body");
                    Worn.back(p);
                    if (Math.abs(p.getBbHeight() - 1.8) > 0.01 || p.getMaxHealth() < 19.9 || p.getAbilities().mayfly || Casters.active(p) == null) wrong.add(id(t) + ": not whole again " + p.getMaxHealth());
                    h.getLevel().getEntities((Entity) null, h.getBounds().inflate(20), e -> e instanceof net.minecraft.world.entity.projectile.Projectile).forEach(Entity::discard);
                });
            });
        }
        h.runAfterDelay(all.size() * 4 + 10, () -> {
            h.getLevel().getServer().getPlayerList().remove(p);
            if (!wrong.isEmpty()) h.fail(wrong.toString());
            h.succeed();
        });
    }
}
