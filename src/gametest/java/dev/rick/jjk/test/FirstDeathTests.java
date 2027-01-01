package dev.rick.jjk.test;

import dev.rick.jjk.config.JJKConfig;
import dev.rick.jjk.core.character.CharacterService;
import dev.rick.jjk.core.character.Characters;
import dev.rick.jjk.firstdeath.FirstDeath;
import dev.rick.jjk.firstdeath.FirstDeathAnswerPayload;
import dev.rick.jjk.firstdeath.Keepsakes;
import dev.rick.jjk.firstdeath.Staging;
import dev.rick.jjk.firstdeath.Thought;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * A first death (docs/AWAKENING_SCENES.md): only a living thing's lethal blow on somebody who is nobody yet starts one;
 * nothing touches the pair while it lasts; every scene ends with its attacker dead by the hero's hand (a player only hurt)
 * and the hero that fighter; and whatever goes wrong in the middle, nobody is left hanging.
 */
public class FirstDeathTests {
    private static final String ENV = "jjk-test:first_death";

    private static ServerPlayer nobody(GameTestHelper h) {
        JJKConfig cfg = JJKConfig.get();
        cfg.general.autoAssignGojo = false;
        cfg.firstDeath.apart = 8;
        TestArea.keepTicking(h, -4, -4, 18, 14);
        for (int x = -3; x < 18; x++) for (int z = -3; z < 13; z++) {
            h.setBlock(x, -1, z, Blocks.STONE);
            h.setBlock(x, 0, z, Blocks.STONE);
            // (The framework's own box of barriers would be the nearest wall.)
            for (int y = 1; y < 9; y++) h.setBlock(x, y, z, Blocks.AIR);
        }
        return player(h, 2.5, 4.5);
    }

    private static ServerPlayer player(GameTestHelper h, double x, double z) {
        ServerPlayer p = h.makeMockServerPlayerInLevel();
        p.setGameMode(GameType.SURVIVAL);
        p.connection.handleAcceptPlayerLoad(new net.minecraft.network.protocol.game.ServerboundPlayerLoadedPacket());
        p.setPos(h.absoluteVec(new Vec3(x, 1, z)));
        if (!FirstDeath.isNobody(p)) CharacterService.assign(p, null);
        for (Thought t : Thought.values()) p.getInventory().add(new ItemStack(Keepsakes.of(t)));
        return p;
    }

    private static <T extends Mob> T mob(GameTestHelper h, EntityType<T> type, double x, double z) {
        T m = type.create(h.getLevel(), EntitySpawnReason.EVENT);
        Vec3 at = h.absoluteVec(new Vec3(x, 1, z));
        m.setPos(at);
        m.setNoAi(true);
        h.getLevel().addFreshEntity(m);
        return m;
    }

    /** One blow that should kill, with the setting on for just that blow (it is everyone's). */
    private static void strike(ServerPlayer p, net.minecraft.world.damagesource.DamageSource by, boolean on) {
        JJKConfig.get().firstDeath.enabled = on;
        try {
            p.hurtServer(p.level(), by, 1000);
        } finally {
            JJKConfig.get().firstDeath.enabled = false;
        }
    }

    private static void strike(ServerPlayer p, LivingEntity foe) {
        strike(p, foe instanceof ServerPlayer o ? p.damageSources().playerAttack(o) : p.damageSources().mobAttack(foe), true);
    }

    @GameTest(maxTicks = 40, environment = ENV)
    public void onlyALivingThingsBlowOnNobodyStartsOne(GameTestHelper h) {
        ServerPlayer a = nobody(h), b = player(h, 5.5, 8.5), c = player(h, 8.5, 1.5), d = player(h, 11.5, 8.5);
        Mob z = mob(h, EntityTypes.ZOMBIE, 14.5, 4.5);
        strike(a, a.damageSources().lava(), true);
        h.assertTrue(!a.isAlive() && FirstDeath.phaseOf(a) == 0, "lava is just a death");
        CharacterService.assign(b, Characters.get("yuji"));
        strike(b, z);
        h.assertTrue(!b.isAlive() && FirstDeath.phaseOf(b) == 0, "somebody already dies as ever");
        c.setItemInHand(net.minecraft.world.InteractionHand.OFF_HAND, new ItemStack(Items.TOTEM_OF_UNDYING));
        strike(c, z);
        h.assertTrue(c.isAlive() && FirstDeath.phaseOf(c) == 0 && c.getOffhandItem().isEmpty(), "a totem does its own work");
        strike(d, d.damageSources().mobAttack(z), false);
        h.assertTrue(!d.isAlive() && FirstDeath.phaseOf(d) == 0, "off, it never happens");
        h.succeed();
    }

    private static int count(ServerPlayer p, Thought t) {
        return p.getInventory().countItem(Keepsakes.of(t));
    }

    @GameTest(maxTicks = 40, environment = ENV)
    public void withNothingOfAnyonesItIsJustADeath(GameTestHelper h) {
        ServerPlayer p = nobody(h);
        p.getInventory().clearContent();
        strike(p, mob(h, EntityTypes.ZOMBIE, 4, 4.5));
        h.assertTrue(!p.isAlive() && FirstDeath.phaseOf(p) == 0 && FirstDeath.isNobody(p), "no item, no scene");
        h.succeed();
    }

    /** One item: nobody asks. It is used up; and given back to whoever leaves before the end. */
    @GameTest(maxTicks = 160, environment = ENV)
    public void theItemSaysWho(GameTestHelper h) {
        ServerPlayer p = nobody(h);
        p.getInventory().clearContent();
        Keepsakes.hand(p, Thought.RYU);
        Mob z = mob(h, EntityTypes.ZOMBIE, 4, 4.5);
        strike(p, z);
        h.runAfterDelay(6, () -> {
            FirstDeath.answer(p, Thought.GOJO.ordinal());
            h.assertTrue(FirstDeath.phaseOf(p) == 2, "someone whose thing they don't have isn't to be had");
        });
        h.runAfterDelay(JJKConfig.get().firstDeath.aloneTicks + 8, () -> {
            h.assertTrue(FirstDeath.phaseOf(p) == 3 && "ryu".equals(id(p)) && count(p, Thought.RYU) == 0, "the comb: Ryu, and it is used");
            h.assertTrue(z.isAlive(), "still over his hair");
            FirstDeath.left(p);
            h.assertTrue(FirstDeath.isNobody(p) && count(p, Thought.RYU) == 1, "left in the middle: nobody, and has it again");
            h.assertTrue(p.getInventory().contains(x -> Keepsakes.kept(x, Thought.RYU)), "and it is still the only one there is");
            h.succeed();
        });
    }

    @GameTest(maxTicks = 20, environment = ENV)
    public void inSurvivalTheMenuPicksNobody(GameTestHelper h) {
        ServerPlayer p = nobody(h);
        JJKConfig cfg = JJKConfig.get();
        cfg.firstDeath.enabled = true;
        try {
            h.assertTrue(CharacterService.menuLocked(p), "survival: not from a menu");
            p.setGameMode(GameType.CREATIVE);
            h.assertTrue(!CharacterService.menuLocked(p), "creative: as you like");
            p.setGameMode(GameType.SURVIVAL);
            cfg.firstDeath.enabled = false;
            h.assertTrue(!CharacterService.menuLocked(p), "off: everyone picks, as ever");
        } finally {
            cfg.firstDeath.enabled = false;
        }
        h.succeed();
    }

    @GameTest(maxTicks = 60, environment = ENV)
    public void nothingReachesThePair(GameTestHelper h) {
        ServerPlayer p = nobody(h), other = player(h, 12.5, 10.5);
        Mob z = mob(h, EntityTypes.ZOMBIE, 4, 4.5);
        strike(p, z);
        h.assertTrue(p.isAlive() && FirstDeath.phaseOf(p) == 1 && FirstDeath.foeOf(p) == z, "struck down, and held");
        h.runAfterDelay(8, () -> {
            h.assertTrue(FirstDeath.phaseOf(p) == 2 && FirstDeath.stopped(z), "choosing, its attacker out of time");
            float hp = z.getHealth();
            p.hurtServer(h.getLevel(), p.damageSources().playerAttack(other), 50);
            z.hurtServer(h.getLevel(), p.damageSources().playerAttack(other), 50);
            p.hurtServer(h.getLevel(), p.damageSources().lava(), 50);
            h.assertTrue(p.isAlive() && z.isAlive() && z.getHealth() == hp, "nobody else can touch either");
            h.assertTrue(!FirstDeath.stopped(other) && FirstDeath.phaseOf(other) == 0, "everyone else goes on");
            FirstDeath.left(p);
            h.assertTrue(p.isAlive() && p.getHealth() == 1f && FirstDeath.isNobody(p) && FirstDeath.phaseOf(p) == 0, "left in the middle: one heart, still nobody");
            h.assertTrue(!FirstDeath.stopped(z) && z.isAlive(), "and it is let go");
            h.succeed();
        });
    }

    @GameTest(maxTicks = 40, environment = "jjk-test:first_death_alone")
    public void aloneTheWholePlaceHangsStill(GameTestHelper h) {
        ServerPlayer p = nobody(h);
        Mob z = mob(h, EntityTypes.ZOMBIE, 4, 4.5), cow = mob(h, EntityTypes.COW, 9, 9);
        for (ServerPlayer o : h.getLevel().players()) if (o != p) o.setPos(o.getX() + 3000, o.getY(), o.getZ());
        strike(p, z);
        h.runAfterDelay(5, () -> {
            h.assertTrue(FirstDeath.phaseOf(p) == 2 && FirstDeath.stopped(cow), "nobody near: everything about them hangs");
            int age = cow.tickCount;
            h.runAfterDelay(10, () -> {
                h.assertTrue(cow.tickCount == age, "it doesn't age a tick");
                ServerPlayer late = player(h, 12.5, 10.5);
                h.runAfterDelay(3, () -> {
                    h.assertTrue(late.isAlive() && !FirstDeath.stopped(cow) && FirstDeath.stopped(z), "someone comes: only the pair stay held");
                    FirstDeath.left(p);
                    h.succeed();
                });
            });
        });
    }

    @GameTest(maxTicks = 400, environment = ENV)
    public void unansweredTheClockPicksYuji(GameTestHelper h) {
        ServerPlayer p = nobody(h);
        player(h, 12.5, 10.5);
        Mob z = mob(h, EntityTypes.ZOMBIE, 4, 4.5);
        strike(p, z);
        h.runAfterDelay(JJKConfig.get().firstDeath.choiceTicksNear + 10, () -> {
            h.assertTrue(FirstDeath.phaseOf(p) == 3 && FirstDeath.stagingOf(p).thought() == Thought.YUJI, "time's up: hit it back");
            FirstDeath.answer(p, FirstDeathAnswerPayload.SKIP);
            h.assertTrue(FirstDeath.phaseOf(p) == 0 && !z.isAlive() && p.getHealth() >= p.getMaxHealth() / 2, "skipped: straight to how it ends");
            h.assertTrue("yuji".equals(id(p)), "and Yuji all the same");
            h.succeed();
        });
    }

    @GameTest(maxTicks = 60, environment = ENV)
    public void aCreepersDoubleStandsIn(GameTestHelper h) {
        ServerPlayer p = nobody(h);
        var c = mob(h, EntityTypes.CREEPER, 4, 4.5);
        c.discard();
        strike(p, p.damageSources().explosion(c, c), true);
        h.runAfterDelay(5, () -> {
            LivingEntity foe = FirstDeath.foeOf(p);
            h.assertTrue(foe != null && foe != c && foe.getType() == EntityTypes.CREEPER && foe.isAlive(), "a creeper again: " + foe);
            FirstDeath.left(p);
            foe.discard();
            h.succeed();
        });
    }

    @GameTest(maxTicks = 80, environment = "jjk-test:first_death_queue")
    public void twoNearEachOtherTakeTurns(GameTestHelper h) {
        ServerPlayer p = nobody(h), q = player(h, 2.5, 9.5);
        Mob a = mob(h, EntityTypes.ZOMBIE, 4, 4.5), b = mob(h, EntityTypes.ZOMBIE, 4, 9.5);
        strike(p, a);
        strike(q, b);
        h.runAfterDelay(6, () -> {
            h.assertTrue(FirstDeath.phaseOf(p) == 2 && FirstDeath.phaseOf(q) == 1, "the second waits, safe");
            FirstDeath.left(p);
            h.runAfterDelay(4, () -> {
                h.assertTrue(FirstDeath.phaseOf(q) == 2, "then it is theirs");
                FirstDeath.left(q);
                h.succeed();
            });
        });
    }

    // --- Every scene, all the way through ---

    private static String id(ServerPlayer p) {
        return p.getAttached(dev.rick.jjk.registry.ModAttachments.CHARACTER);
    }

    private static void scene(GameTestHelper h, Thought t, EntityType<? extends Mob> type, int surface) {
        ServerPlayer p = nobody(h);
        if (surface == Staging.WALL) for (int x = 10; x < 14; x++) for (int y = 1; y < 6; y++) for (int z = 0; z < 10; z++) h.setBlock(x, y, z, Blocks.STONE);
        Mob foe = mob(h, type, 4.2, 4.5);
        strike(p, foe);
        h.runAfterDelay(4, () -> {
            h.assertTrue(FirstDeath.phaseOf(p) == 2, "choosing");
            FirstDeath.answer(p, t.ordinal());
            Staging s = FirstDeath.stagingOf(p);
            h.assertTrue(FirstDeath.phaseOf(p) == 3 && s != null && t.id.equals(id(p)) && count(p, t) == 0, "the scene, as " + t.id);
            if (t == Thought.GOJO) h.assertTrue(s.surface() == surface, "against what is there: " + s.surface());
            Vec3 start = foe.position();
            // Where the script has it is where it is.
            for (int k = 5; k < s.release(); k += 9) {
                int at = k;
                h.runAfterDelay(k + t.lead, () -> {
                    h.assertTrue(p.isAlive() && foe.isAlive(), "both there at " + at);
                    double off = Math.min(foe.position().distanceTo(s.foe(at)), Math.min(foe.position().distanceTo(s.foe(at - 1)), foe.position().distanceTo(s.foe(at + 1))));
                    h.assertTrue(off < 0.02, "on its script at " + at + ": " + off);
                });
            }
            h.runAfterDelay(t.lead + s.release() + 3, () -> {
                h.assertTrue(!foe.isAlive(), "it is over for it (" + foe.getHealth() + ")");
                h.assertTrue(foe.getKillCredit() == p || foe.getLastDamageSource() != null && foe.getLastDamageSource().getEntity() == p, "by the hero's hand");
                if (t == Thought.GOJO && surface == Staging.WALL) {
                    h.assertTrue(foe.position().distanceTo(start) > 1.2, "walked back into the wall");
                    BlockPos hole = BlockPos.containing(s.face().add(s.dir().scale(0.5)).add(0, 1, 0));
                    h.assertTrue(h.getLevel().getBlockState(hole).isAir(), "which gave way: " + h.getLevel().getBlockState(hole));
                }
            });
            h.runAfterDelay(t.lead + t.length(s) + 3, () -> {
                h.assertTrue(FirstDeath.phaseOf(p) == 0 && p.isAlive() && p.getHealth() >= p.getMaxHealth() / 2, "back on their feet");
                h.assertTrue(!FirstDeath.stopped(foe) && t.id.equals(id(p)), "and " + t.id + " from here on");
                h.assertTrue(dev.rick.jjk.progression.tree.Trees.progress(p, t.id) != null, "with the rest of it still to learn");
                h.assertTrue(!dev.rick.jjk.core.anim.Anim.isHolding(p), "no pose left held");
                h.assertTrue(p.position().distanceTo(s.hero(t.length(s))) < 0.5, "where the scene left them");
                h.assertTrue(h.getLevel().getEntitiesOfClass(Entity.class, new AABB(p.blockPosition()).inflate(12), e -> e instanceof dev.rick.jjk.yuta.RikaEntity).isEmpty(), "nobody left behind");
                h.succeed();
            });
        });
    }

    @GameTest(maxTicks = 320, environment = ENV, padding = 26)
    public void gojoCrushesItIntoTheWall(GameTestHelper h) {
        scene(h, Thought.GOJO, EntityTypes.ZOMBIE, Staging.WALL);
    }

    @GameTest(maxTicks = 320, environment = ENV, padding = 26)
    public void gojoCrushesItInTheOpen(GameTestHelper h) {
        scene(h, Thought.GOJO, EntityTypes.SPIDER, Staging.HEAP);
    }

    @GameTest(maxTicks = 320, environment = ENV, padding = 26)
    public void yujiHitsItBack(GameTestHelper h) {
        scene(h, Thought.YUJI, EntityTypes.ZOMBIE, -1);
    }

    @GameTest(maxTicks = 320, environment = ENV, padding = 26)
    public void hakariHitsTheJackpot(GameTestHelper h) {
        scene(h, Thought.HAKARI, EntityTypes.SKELETON, -1);
    }

    @GameTest(maxTicks = 320, environment = ENV, padding = 26)
    public void rikaComesForYuta(GameTestHelper h) {
        scene(h, Thought.YUTA, EntityTypes.ZOMBIE, -1);
    }

    @GameTest(maxTicks = 320, environment = ENV, padding = 26)
    public void ryuFiresEverything(GameTestHelper h) {
        scene(h, Thought.RYU, EntityTypes.ZOMBIE, -1);
    }

    @GameTest(maxTicks = 320, environment = ENV, padding = 26)
    public void miwaCutsItInHalf(GameTestHelper h) {
        scene(h, Thought.MIWA, EntityTypes.SPIDER, -1);
    }

    @GameTest(maxTicks = 320, environment = ENV, padding = 26)
    public void anotherPlayerIsOnlyHurt(GameTestHelper h) {
        ServerPlayer p = nobody(h), o = player(h, 4.2, 4.5);
        CharacterService.assign(o, Characters.get("gojo"));
        o.setHealth(o.getMaxHealth());
        strike(p, o);
        h.runAfterDelay(4, () -> {
            FirstDeath.answer(p, Thought.MIWA.ordinal());
            Staging s = FirstDeath.stagingOf(p);
            h.assertTrue(s != null && s.spared(), "a player is spared");
            h.runAfterDelay(s.thought().lead + s.thought().length(s) + 3, () -> {
                h.assertTrue(o.isAlive() && o.getHealth() < o.getMaxHealth(), "alive, and the worse for it: " + o.getHealth());
                h.assertTrue(FirstDeath.phaseOf(o) == 0 && FirstDeath.phaseOf(p) == 0, "both back");
                h.succeed();
            });
        });
    }
}
