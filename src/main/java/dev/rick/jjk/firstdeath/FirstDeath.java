package dev.rick.jjk.firstdeath;

import dev.rick.jjk.JJK;
import dev.rick.jjk.config.JJKConfig;
import dev.rick.jjk.core.anim.Anim;
import dev.rick.jjk.core.character.CharacterService;
import dev.rick.jjk.core.character.Characters;
import dev.rick.jjk.core.combat.Combat;
import dev.rick.jjk.core.combat.CombatStatus;
import dev.rick.jjk.registry.ModAttachments;
import dev.rick.jjk.registry.ModDamageTypes;
import dev.rick.jjk.util.Motion;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.entity.event.v1.ServerPlayerEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.fabricmc.fabric.api.tag.convention.v2.ConventionalEntityTypeTags;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.boss.enderdragon.EnderDragon;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.level.storage.TagValueInput;
import net.minecraft.world.level.storage.TagValueOutput;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * "Your first death doesn't kill you" (docs/SURVIVAL_AWAKENING_PLAN.md, docs/AWAKENING_SCENES.md). In survival with
 * {@code firstDeath} on, everyone starts as nobody. The first time a living thing strikes them down, the two of them are
 * lifted out of time ({@link Pocket}): six thoughts, one to a fighter, of which there are as many as they carry the items of
 * ({@link Keepsakes}; with none it is an ordinary death). The one they pick is who they are from then on, and
 * that fighter's biggest moment is what saves them.
 *
 * <p>The server never stops. Only the pair do (and, when nobody else is near, whatever was flying or standing about them):
 * they don't tick, nothing reaches them, and both are put where the scene's script says ({@link Staging}), which every
 * client reads as well.
 */
public final class FirstDeath {
    /** How far around the pair everything else hangs still when they are alone. */
    public static final double STILL = 24;
    static final double TELL = 128;
    private static final int ALL = (1 << Thought.values().length) - 1;

    private static final List<Pocket> POCKETS = new ArrayList<>();
    private static final Set<Entity> STOPPED = new HashSet<>();
    private static final Map<UUID, Long> SAFE = new HashMap<>();
    /** The scene's own blow on its own attacker: the one thing that gets through. */
    private static boolean striking;

    private FirstDeath() {}

    enum Phase { WAITING, CHOICE, SCENE }

    /** One first death: the pair, and how far along it is. */
    static final class Pocket {
        final ServerPlayer hero;
        final ServerLevel level;
        @Nullable LivingEntity foe;
        @Nullable CompoundTag gone;
        @Nullable Entity missile;
        Phase phase = Phase.WAITING;
        long start;
        int limit;
        boolean still;
        final Set<Entity> about = new HashSet<>();
        Vec3 heroAt, foeAt = Vec3.ZERO;
        @Nullable Staging staging;
        @Nullable Scenes.Play play;
        boolean released;
        /** The last beat played: each exactly once, though the server ticks on while the game's clock is stopped (or skips). */
        int played = -1, led = -1;
        /** The thoughts there are to choose from: whose item they carry. */
        final int open;
        net.minecraft.world.item.ItemStack used = net.minecraft.world.item.ItemStack.EMPTY;

        Pocket(ServerPlayer hero, LivingEntity foe, int open) {
            this.open = open;
            this.hero = hero;
            this.level = hero.level();
            this.foe = foe;
            this.heroAt = hero.position();
        }

        int age() {
            return (int) (level.getGameTime() - start);
        }

        boolean holds(Entity e) {
            return e == hero || e == foe && !released;
        }
    }

    public static void init() {
        ServerLivingEntityEvents.ALLOW_DEATH.register(FirstDeath::mayDie);
        ServerLivingEntityEvents.ALLOW_DAMAGE.register((entity, source, amount) -> striking || source.is(DamageTypeTags.BYPASSES_INVULNERABILITY) || !guarded(entity));
        ServerTickEvents.END_SERVER_TICK.register(server -> tick());
        ServerPlayerEvents.LEAVE.register(FirstDeath::left);
        ServerLivingEntityEvents.AFTER_DEATH.register((entity, source) -> {
            Pocket p = of(entity);
            if (p != null && p.hero == entity) close(p, false);
        });
        ServerLifecycleEvents.SERVER_STOPPED.register(s -> {
            POCKETS.clear();
            STOPPED.clear();
            SAFE.clear();
        });
    }

    private static JJKConfig.FirstDeath cfg() {
        return JJKConfig.get().firstDeath;
    }

    // ---------------------------------------------------------------- the lethal blow

    private static boolean mayDie(LivingEntity entity, DamageSource source, float amount) {
        if (!(entity instanceof ServerPlayer hero)) {
            // An attacker held in someone's first death can only fall to the scene.
            return striking || !guarded(entity);
        }
        if (of(hero) != null) return source.is(DamageTypeTags.BYPASSES_INVULNERABILITY);
        if (dev.rick.jjk.mahito.Worn.locks(hero) || dev.rick.jjk.mahito.Shapes.takes(hero)) return true;
        if (!cfg().enabled || !isNobody(hero) || source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)) return true;
        if (!(source.getEntity() instanceof LivingEntity foe) || foe == hero || foe instanceof EnderDragon || foe.level() != hero.level()) return true;
        if (holdsTotem(hero)) return true;
        int open = cfg().itemNeeded ? Keepsakes.carried(hero) : ALL;
        if (cfg().oneOfEach && (open & ~taken(hero)) != 0) open &= ~taken(hero);
        if (open == 0) {
            hero.sendSystemMessage(net.minecraft.network.chat.Component.literal("Nobody answered. Carry something of a fighter's next time, and you could be them.")
                    .withStyle(net.minecraft.ChatFormatting.GRAY));
            return true;
        }
        hero.setHealth(1f);
        Pocket p = new Pocket(hero, foe, open);
        // A creeper is already gone, and an archer may have died since: a double of it stands in.
        if (!foe.isAlive() || foe.isRemoved()) {
            p.gone = save(foe);
            p.foe = null;
            p.foeAt = foe.position();
        } else p.foeAt = foe.position();
        if (source.getDirectEntity() instanceof Projectile shot) p.missile = shot;
        hero.stopRiding();
        hero.ejectPassengers();
        POCKETS.add(p);
        hold(hero);
        if (p.foe != null) hold(p.foe);
        JJK.LOGGER.debug("[first death] {} struck down by {}", hero.getName().getString(), foe.getType());
        return false;
    }

    /** Joined, and never yet anybody. */
    public static boolean isNobody(ServerPlayer p) {
        String id = p.getAttached(ModAttachments.CHARACTER);
        return id == null || id.isEmpty();
    }

    private static boolean holdsTotem(LivingEntity e) {
        for (InteractionHand h : InteractionHand.values()) if (e.getItemInHand(h).has(DataComponents.DEATH_PROTECTION)) return true;
        return false;
    }

    private static CompoundTag save(LivingEntity foe) {
        TagValueOutput out = TagValueOutput.createWithContext(ProblemReporter.DISCARDING, foe.registryAccess());
        foe.saveWithoutId(out);
        CompoundTag tag = out.buildResult();
        for (String k : new String[] {"UUID", "Fuse", "ignited", "DeathTime", "Health", "HurtTime", "Passengers"}) tag.remove(k);
        tag.putString("id", net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.getKey(foe.getType()).toString());
        return tag;
    }

    /** The double that stands in for an attacker that no longer exists. */
    @Nullable
    private static LivingEntity revive(Pocket p) {
        var in = TagValueInput.create(ProblemReporter.DISCARDING, p.level.registryAccess(), p.gone);
        Entity e = net.minecraft.world.entity.EntityType.create(in, p.level, new net.minecraft.world.entity.EntitySpawnRequest(EntitySpawnReason.TRIGGERED, false)).orElse(null);
        if (!(e instanceof LivingEntity le)) return null;
        le.setHealth(le.getMaxHealth());
        le.snapTo(p.foeAt.x, p.foeAt.y, p.foeAt.z, e.getYRot(), 0);
        p.level.addFreshEntity(le);
        return le;
    }

    // ---------------------------------------------------------------- what is held

    /** Whether {@code e} is out of time right now (it doesn't tick). */
    public static boolean stopped(Entity e) {
        return !STOPPED.isEmpty() && STOPPED.contains(e);
    }

    /** In a pocket, or just out of one: nothing hurts it. */
    public static boolean guarded(LivingEntity e) {
        for (Pocket p : POCKETS) if (p.holds(e)) return true;
        Long until = SAFE.get(e.getUUID());
        return until != null && e.level().getGameTime() < until;
    }

    @Nullable
    static Pocket of(Entity e) {
        for (Pocket p : POCKETS) if (p.hero == e || p.foe == e) return p;
        return null;
    }

    private static void hold(LivingEntity e) {
        Combat.state(e).set(CombatStatus.FIRST_DEATH, 40);
        Motion.set(e, Vec3.ZERO);
        e.resetFallDistance();
        e.clearFire();
        if (!(e instanceof Player)) STOPPED.add(e);
    }

    private static void letGo(LivingEntity e) {
        Combat.state(e).set(CombatStatus.FIRST_DEATH, 0);
        STOPPED.remove(e);
        e.resetFallDistance();
    }

    // ---------------------------------------------------------------- the clock

    private static void tick() {
        if (POCKETS.isEmpty()) {
            if (!SAFE.isEmpty()) SAFE.clear();
            return;
        }
        for (Pocket p : List.copyOf(POCKETS)) {
            try {
                tick(p);
            } catch (RuntimeException ex) {
                // Whatever goes wrong, nobody is left hanging.
                JJK.LOGGER.error("[first death] scene failed", ex);
                close(p, true);
            }
        }
    }

    private static void tick(Pocket p) {
        if (p.hero.isRemoved() || p.hero.level() != p.level) {
            close(p, false);
            return;
        }
        if (p.gone != null) {
            p.foe = revive(p);
            p.gone = null;
        }
        if (p.foe != null && !p.released && (p.foe.isRemoved() || p.foe.level() != p.level)) {
            // It logged out, or was taken away: its double finishes the scene. Before one has begun there is nothing to finish.
            if (p.phase == Phase.SCENE && !(p.foe instanceof Player)) {
                STOPPED.remove(p.foe);
                p.gone = save(p.foe);
                p.foe = revive(p);
                p.gone = null;
            } else p.foe = null;
        }
        if (p.foe == null && !p.released) {
            close(p, true);
            return;
        }
        hold(p.hero);
        if (!p.released) hold(p.foe);
        switch (p.phase) {
            case WAITING -> {
                put(p.hero, p.heroAt, p.hero.getYRot());
                p.foe.setPos(p.foeAt);
                for (Pocket o : POCKETS) {
                    if (o == p) break;
                    if (o.level == p.level && o.heroAt.distanceTo(p.heroAt) < cfg().apart) return;
                }
                choose(p);
            }
            case CHOICE -> {
                put(p.hero, p.heroAt, p.hero.getYRot());
                p.foe.setPos(p.foeAt);
                if (p.limit == 0 && crowd(p)) {
                    // Someone has come along: the world about them moves again, and there is a clock on it.
                    p.start = p.level.getGameTime();
                    p.limit = cfg().choiceTicksNear;
                    still(p, false);
                    tell(p, new FirstDeathPayload(FirstDeathPayload.CHOICE, p.hero.getId(), p.foe.getId(), p.start, p.limit, taken(p), p.open, false, null));
                }
                // (With only one of the six on them there is nothing to choose: it comes to them.)
                if (p.limit > 0 && p.age() >= p.limit || Integer.bitCount(p.open) == 1 && p.age() >= cfg().aloneTicks) begin(p, open(p, Thought.YUJI));
            }
            case SCENE -> {
                Staging s = p.staging;
                int t = p.age();
                Vec3 h = s.hero(t);
                put(p.hero, h, s.heroYaw(t));
                if (!p.released) {
                    p.foe.setPos(s.foe(t));
                    p.foe.setYRot(s.foeYaw());
                    p.foe.setYHeadRot(s.foeYaw());
                    p.foe.setYBodyRot(s.foeYaw());
                }
                while (p.led < Math.min(t + s.thought().lead, s.thought().lead - 1)) p.play.lead(++p.led);
                while (p.played < Math.min(t, s.thought().length(s)) && POCKETS.contains(p)) p.play.tick(++p.played);
                if (t >= s.thought().length(s)) close(p, true);
            }
        }
    }

    private static void put(ServerPlayer hero, Vec3 at, float yaw) {
        hero.setPos(at);
        hero.setYBodyRot(yaw);
        hero.connection.resetPosition();
    }

    /** Whether anyone else is near enough for the moment to be theirs too. */
    private static boolean crowd(Pocket p) {
        double r = cfg().nearRange;
        for (ServerPlayer o : p.level.players()) {
            if (o != p.hero && o != p.foe && !o.isSpectator() && o.position().distanceToSqr(p.heroAt) < r * r) return true;
        }
        return false;
    }

    private static void still(Pocket p, boolean on) {
        STOPPED.removeAll(p.about);
        p.about.clear();
        p.still = on;
        if (!on) return;
        for (Entity e : p.level.getEntities(p.hero, p.hero.getBoundingBox().inflate(STILL), FirstDeath::canHang)) if (e != p.foe) p.about.add(e);
        STOPPED.addAll(p.about);
    }

    /** What hangs still round a lone first death (both sides ask). */
    public static boolean canHang(Entity e) {
        return !(e instanceof Player) && !(e instanceof dev.rick.jjk.entity.TechniqueEntity);
    }

    private static int taken(Pocket p) {
        return taken(p.hero);
    }

    /** One of each to a server, and {@code t} is somebody else already. */
    static boolean takenByAnother(ServerPlayer hero, Thought t) {
        return (taken(hero) & 1 << t.ordinal()) != 0;
    }

    private static int taken(ServerPlayer hero) {
        if (!cfg().oneOfEach) return 0;
        int mask = 0;
        for (ServerPlayer o : hero.level().getServer().getPlayerList().getPlayers()) {
            if (o == hero) continue;
            String id = o.getAttached(ModAttachments.CHARACTER);
            for (Thought t : Thought.values()) if (t.id.equals(id)) mask |= 1 << t.ordinal();
        }
        return mask == (1 << Thought.values().length) - 1 ? 0 : mask;
    }

    private static Thought open(Pocket p, Thought want) {
        int taken = taken(p);
        for (int i = 0; i < Thought.values().length; i++) {
            Thought t = Thought.at((want.ordinal() + i) % Thought.values().length);
            if ((p.open & 1 << t.ordinal()) != 0 && (taken & 1 << t.ordinal()) == 0 && Characters.get(t.id) != null) return t;
        }
        for (Thought t : Thought.values()) if ((p.open & 1 << t.ordinal()) != 0) return t;
        return want;
    }

    // ---------------------------------------------------------------- choice, scene, return

    private static void choose(Pocket p) {
        p.phase = Phase.CHOICE;
        p.start = p.level.getGameTime();
        boolean crowd = crowd(p);
        p.limit = p.foe instanceof Player ? cfg().choiceTicksPlayer : crowd ? cfg().choiceTicksNear : 0;
        p.foe.stopRiding();
        p.foe.ejectPassengers();
        still(p, p.limit == 0);
        // Whatever threw the blow is right in front of them, an arrow's archer where it stood.
        Vec3 way = p.foe.position().subtract(p.heroAt).multiply(1, 0, 1);
        float yaw = (float) Math.toDegrees(Math.atan2(-way.x, way.z));
        p.hero.setYRot(yaw);
        p.hero.setYHeadRot(yaw);
        p.foe.setYRot(yaw + 180);
        p.foe.setYHeadRot(yaw + 180);
        p.foe.setYBodyRot(yaw + 180);
        if (p.missile != null) p.missile.discard();
        tell(p, new FirstDeathPayload(FirstDeathPayload.CHOICE, p.hero.getId(), p.foe.getId(), p.start, p.limit, taken(p), p.open, p.still, null));
    }

    /** What the client answered: a thought, or to skip the rest. */
    public static void answer(ServerPlayer player, int thought) {
        Pocket p = of(player);
        if (p == null || p.hero != player) return;
        if (thought == FirstDeathAnswerPayload.SKIP) {
            if (p.phase == Phase.SCENE) {
                if (!p.released) p.play.settle();
                close(p, true);
            }
            return;
        }
        if (p.phase != Phase.CHOICE || thought < 0 || thought >= Thought.values().length) return;
        Thought t = Thought.at(thought);
        if ((p.open & 1 << thought) == 0 || (taken(p) & 1 << thought) != 0 || Characters.get(t.id) == null) return;
        begin(p, t);
    }

    private static void begin(Pocket p, Thought t) {
        LivingEntity foe = p.foe;
        boolean spared = foe instanceof Player || foe.getMaxHealth() > cfg().bossHealth || foe.getType().builtInRegistryHolder().is(ConventionalEntityTypeTags.BOSSES);
        p.staging = Stager.stage(p.level, t, p.heroAt, foe.position().subtract(p.heroAt), foe.getBbWidth(), foe.getBbHeight(), spared);
        p.phase = Phase.SCENE;
        // Their item first (scene time below 0), then the scene.
        p.start = p.level.getGameTime() + t.lead;
        p.used = Keepsakes.use(p.hero, t);
        dev.rick.jjk.progression.tree.Trees.begin(p.hero, t.id);
        CharacterService.assign(p.hero, Characters.get(t.id));
        p.play = new Scenes.Play(p);
        float yaw = p.staging.yaw();
        p.hero.setYRot(yaw);
        p.hero.setYHeadRot(yaw);
        p.hero.setXRot(0);
        foe.setXRot(0);
        put(p.hero, p.staging.hero(0), yaw);
        tell(p, new FirstDeathPayload(FirstDeathPayload.SCENE, p.hero.getId(), foe.getId(), p.start, t.length(p.staging), 0, 0, p.still, p.staging));
        p.play.lead(p.led = 0);
    }

    /** The scene lets its attacker go: from here it falls, flies or dies like anything else. */
    static void release(Pocket p) {
        if (p.released) return;
        p.released = true;
        letGo(p.foe);
    }

    /**
     * The end of the attacker: killed for real, by the hero (its drops, its experience, its kill). One that is spared (a
     * player, a boss) is only badly hurt. Returns whether it died.
     */
    static boolean finish(Pocket p) {
        release(p);
        LivingEntity foe = p.foe;
        if (p.staging.spared()) {
            foe.setHealth(Math.max(1f, foe.getHealth() - foe.getMaxHealth() * cfg().sparedShare));
            SAFE.put(foe.getUUID(), p.level.getGameTime() + cfg().safeTicks);
            return false;
        }
        striking = true;
        try {
            foe.hurtServer(p.level, ModDamageTypes.source(p.level, ModDamageTypes.TECHNIQUE, p.hero, p.hero), foe.getMaxHealth() * 20 + 2000);
            // Something in it refuses to die: then it lives, struck down to nothing.
            if (foe.isAlive()) foe.setHealth(1f);
        } finally {
            striking = false;
        }
        return !foe.isAlive();
    }

    /** Back to the world: both free and safe for a moment; {@code whole} the hero is on their feet with half their health. */
    private static void close(Pocket p, boolean whole) {
        if (!POCKETS.remove(p)) return;
        if (p.play != null) p.play.end();
        still(p, false);
        long until = p.level.getGameTime() + cfg().safeTicks;
        if (p.foe != null) {
            letGo(p.foe);
            if (p.foe.isAlive() && (p.phase != Phase.SCENE || p.staging.spared())) SAFE.put(p.foe.getUUID(), until);
        }
        letGo(p.hero);
        SAFE.put(p.hero.getUUID(), until);
        if (whole && !p.hero.isRemoved()) {
            Motion.set(p.hero, Vec3.ZERO);
            boolean became = p.phase == Phase.SCENE;
            if (became) {
                Vec3 at = p.staging.hero(Math.min(p.age(), p.staging.thought().length(p.staging)));
                p.hero.teleportTo(p.level, at.x, at.y, at.z, Set.of(), p.staging.heroYaw(p.age()), 0, true);
                p.hero.setHealth(Math.max(p.hero.getHealth(), p.hero.getMaxHealth() / 2));
                Anim.stop(p.hero);
            }
        }
        tell(p, new FirstDeathPayload(FirstDeathPayload.END, p.hero.getId(), p.foe == null ? -1 : p.foe.getId(), p.level.getGameTime(), 0, 0, 0, false, null));
    }

    /** Gone mid-moment: alive at one heart, and still nobody. The next blow that should kill them starts it over. */
    public static void left(ServerPlayer player) {
        Pocket p = of(player);
        if (p == null) return;
        if (p.hero == player) {
            if (p.phase == Phase.SCENE) {
                if (!p.released) p.play.settle();
                CharacterService.assign(player, null);
                // (The very one: it may be the only one there is.)
                if (!p.used.isEmpty()) player.getInventory().add(p.used.copy());
            }
            player.setHealth(1f);
            close(p, false);
        } else if (p.phase != Phase.SCENE) {
            close(p, true);
        } else {
            // The attacker left: they were always going to live. The rest of it plays on whatever is still there.
            p.play.settle();
            close(p, true);
        }
    }

    private static void tell(Pocket p, FirstDeathPayload payload) {
        for (ServerPlayer o : p.level.players()) {
            if (o == p.hero || o == p.foe || o.position().distanceToSqr(p.heroAt) < TELL * TELL) ServerPlayNetworking.send(o, payload);
        }
    }

    // ---------------------------------------------------------------- tests

    /** 0 not in one, 1 waiting for another to end, 2 choosing, 3 its scene. */
    public static int phaseOf(Entity e) {
        Pocket p = of(e);
        return p == null ? 0 : p.phase.ordinal() + 1;
    }

    /** The other of the pair, or null. */
    @Nullable
    public static LivingEntity foeOf(ServerPlayer hero) {
        Pocket p = of(hero);
        return p == null ? null : p.foe;
    }

    @Nullable
    public static Staging stagingOf(ServerPlayer hero) {
        Pocket p = of(hero);
        return p == null ? null : p.staging;
    }
}
