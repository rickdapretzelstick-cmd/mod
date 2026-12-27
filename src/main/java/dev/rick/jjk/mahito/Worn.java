package dev.rick.jjk.mahito;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.rick.jjk.JJK;
import dev.rick.jjk.config.JJKConfig;
import dev.rick.jjk.core.ability.AbilityCaster;
import dev.rick.jjk.core.ability.Casters;
import dev.rick.jjk.core.character.CharacterService;
import dev.rick.jjk.core.character.Characters;
import dev.rick.jjk.core.combat.Combat;
import dev.rick.jjk.core.combat.CombatStatus;
import dev.rick.jjk.mixin.LivingSoundsAccessor;
import dev.rick.jjk.mixin.MobAccessor;
import dev.rick.jjk.registry.ModAttachments;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.entity.event.v1.ServerPlayerEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.player.AttackBlockCallback;
import net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.fabricmc.fabric.api.event.player.UseEntityCallback;
import net.fabricmc.fabric.api.event.player.UseItemCallback;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.tags.EntityTypeTags;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import java.util.Map;
import java.util.UUID;
import java.util.WeakHashMap;

/**
 * A player Mahito has transfigured: not dead, but in another creature's body until it wears off. They are its size, see from
 * its eyes, have its health, speed and blows and whatever else it can do ({@link Traits}, {@link Powers}), and nothing of
 * their own: no technique, no cursed tool, no hands. If that body is killed, so are they.
 *
 * @param form  the creature's entity type
 * @param by    who did it
 * @param until the game time they are themselves again
 * @param from  the game time it began
 */
public record Worn(String form, UUID by, long until, long from) {
    public static final Codec<Worn> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.STRING.fieldOf("form").forGetter(Worn::form),
            net.minecraft.core.UUIDUtil.CODEC.fieldOf("by").forGetter(Worn::by),
            Codec.LONG.fieldOf("until").forGetter(Worn::until),
            Codec.LONG.fieldOf("from").forGetter(Worn::from)).apply(i, Worn::new));
    private static final Identifier MOD = JJK.id("worn_body");

    /** One of each body, never in the world: what its attributes, sounds and kind are read from. */
    private static final Map<Player, Mob> BODIES = new WeakHashMap<>();
    /** The form each player was last seen in, on either side (their size changes with it). */
    private static final Map<Player, String> SEEN = java.util.Collections.synchronizedMap(new WeakHashMap<>());

    private static JJKConfig.Mahito cfg() {
        return JJKConfig.get().mahito;
    }

    @Nullable
    public static Worn of(@Nullable Entity e) {
        return e instanceof Player p ? p.getAttached(ModAttachments.WORN) : null;
    }

    @Nullable
    public static EntityType<?> type(@Nullable Entity e) {
        Worn w = of(e);
        return w == null ? null : Shapes.type(w.form);
    }

    /** Still being remade: neither moves nor can be hurt. */
    public static boolean changing(Player p) {
        Worn w = of(p);
        return w != null && p.level().getGameTime() - w.from < cfg().changeTicks;
    }

    @Nullable
    public static EntityDimensions size(Entity e) {
        EntityType<?> t = type(e);
        return t == null ? null : t.getDimensions();
    }

    /** The body a player is in, server side. */
    @Nullable
    public static Mob body(Player p) {
        EntityType<?> t = type(p);
        if (t == null) {
            BODIES.remove(p);
            return null;
        }
        Mob m = BODIES.get(p);
        if (m == null || m.getType() != t || m.level() != p.level()) {
            if (!(t.create(p.level(), EntitySpawnReason.LOAD) instanceof Mob made)) return null;
            Shapes.arm(m = made);
            BODIES.put(p, m);
        }
        m.setPos(p.position());
        return m;
    }

    // ---------------------------------------------------------------- in and out

    public static void wear(ServerPlayer p, String form, LivingEntity by) {
        if (!(p.level() instanceof ServerLevel level) || Shapes.type(form) == null) return;
        // (In a peaceful world there are no monsters to be.)
        if (!(Shapes.type(form).create(level, EntitySpawnReason.LOAD) instanceof Mob)) form = "minecraft:cow";
        long now = level.getGameTime();
        Worn was = of(p);
        AbilityCaster c = Casters.get(p);
        c.shutdown("transfigured");
        // (Who they are stays written down on them: they get it back.)
        c.setCharacter(null);
        c.setToolKit(null);
        p.stopRiding();
        p.ejectPassengers();
        p.closeContainer();
        Shapes.send(level, p, p, cfg().changeTicks);
        p.setAttached(ModAttachments.WORN, new Worn(form, by.getUUID(), now + cfg().changeTicks + cfg().playerTicks, now));
        if (was != null) loseBody(p);
        CharacterService.sync(p);
        refresh(p);
        fit(p);
        Powers.fresh(p);
        p.setHealth(p.getMaxHealth());
        p.clearFire();
        hold(p, cfg().changeTicks);
    }

    /** Themselves again: with what they are, and part of their health. */
    public static void back(ServerPlayer p) {
        if (of(p) == null) return;
        ServerLevel level = (ServerLevel) p.level();
        if (p.isAlive()) Shapes.send(level, p, p, cfg().changeTicks / 2);
        p.removeAttached(ModAttachments.WORN);
        loseBody(p);
        refresh(p);
        if (!p.isAlive()) return;
        p.setHealth(Math.max(1, p.getMaxHealth() * cfg().playerBackHealth));
        hold(p, cfg().changeTicks / 2);
        restoreKit(p);
    }

    private static void restoreKit(ServerPlayer p) {
        String id = p.getAttached(ModAttachments.CHARACTER);
        if (id != null && !id.isEmpty()) CharacterService.assign(p, Characters.get(id));
        else CharacterService.sync(p);
    }

    private static final Map<Player, Long> SAFE = new WeakHashMap<>();

    private static void hold(ServerPlayer p, int ticks) {
        SAFE.put(p, p.level().getGameTime() + ticks);
        Combat.state(p).set(CombatStatus.RESHAPED, ticks);
        p.setDeltaMovement(Vec3.ZERO);
    }

    /** Done changing: they can move, and be hurt. */
    public static void release(ServerPlayer p) {
        SAFE.remove(p);
        Combat.state(p).set(CombatStatus.RESHAPED, 0);
    }

    private static void loseBody(ServerPlayer p) {
        BODIES.remove(p);
        for (Holder<Attribute> a : Traits.READ) {
            AttributeInstance i = p.getAttribute(a);
            if (i != null) i.removeModifier(MOD);
        }
        p.gameMode.getGameModeForPlayer().updatePlayerAbilities(p.getAbilities());
        p.getAbilities().setFlyingSpeed(0.05f);
        p.onUpdateAbilities();
        p.setNoGravity(false);
    }

    /** Both sides, every tick: the size follows the form. */
    public static void refresh(Player p) {
        Worn w = of(p);
        String now = w == null ? "" : w.form, was = SEEN.getOrDefault(p, "");
        if (now.equals(was)) return;
        SEEN.put(p, now);
        p.refreshDimensions();
    }

    // ---------------------------------------------------------------- being it

    /** Its numbers in place of theirs, whatever they wear or hold. */
    private static void fit(ServerPlayer p) {
        Mob m = body(p);
        if (m == null) return;
        for (Holder<Attribute> a : Traits.READ) {
            AttributeInstance i = p.getAttribute(a);
            if (i == null) continue;
            AttributeModifier mine = i.getModifier(MOD);
            double add = 0;
            for (AttributeModifier o : i.getModifiers()) if (o.operation() == AttributeModifier.Operation.ADD_VALUE && !o.is(MOD)) add += o.amount();
            double want = Traits.value(m, a) - i.getBaseValue() - add;
            if (mine == null || Math.abs(mine.amount() - want) > 1e-6) i.addOrUpdateTransientModifier(new AttributeModifier(MOD, want, AttributeModifier.Operation.ADD_VALUE));
        }
        boolean flies = Traits.flies(m);
        var ab = p.getAbilities();
        if (flies && !ab.mayfly) {
            ab.mayfly = ab.flying = true;
            ab.setFlyingSpeed(0.03f);
            p.onUpdateAbilities();
        } else if (!flies && ab.mayfly && !p.isCreative() && !p.isSpectator()) {
            ab.mayfly = ab.flying = false;
            p.onUpdateAbilities();
        }
    }

    private static void tick(ServerPlayer p) {
        Worn w = of(p);
        if (w == null || !p.isAlive()) return;
        ServerLevel level = (ServerLevel) p.level();
        long now = level.getGameTime();
        // Whatever was handed to them meanwhile isn't theirs to use.
        AbilityCaster c = Casters.get(p);
        if (c.character() != null) {
            c.shutdown("transfigured");
            c.setCharacter(null);
            CharacterService.sync(p);
        }
        if (now >= w.until || type(p) == null) {
            back(p);
            return;
        }
        fit(p);
        Mob m = body(p);
        if (m == null || changing(p)) return;
        if (m.getType().fireImmune()) p.clearFire();
        if (Traits.swims(m) && p.isInWater()) p.addEffect(new MobEffectInstance(MobEffects.DOLPHINS_GRACE, 12, 0, true, false, false));
        if (now % 20 == 0 && m.getType().builtInRegistryHolder().is(EntityTypeTags.BURN_IN_DAYLIGHT) && level.isBrightOutside() && !p.isInWaterOrRain()
                && level.canSeeSky(p.blockPosition().above())) p.igniteForSeconds(3);
        if (p.getRandom().nextInt(170) == 0) voice(p, ((MobAccessor) m).jjk$ambient());
    }

    static void voice(ServerPlayer p, @Nullable SoundEvent s) {
        Mob m = body(p);
        if (s != null && m != null) p.level().playSound(null, p.getX(), p.getY(), p.getZ(), s, p.getSoundSource(), 1f, m.getVoicePitch());
    }

    /** The cry of the body they are in (null: their own). */
    @Nullable
    public static SoundEvent cry(Player p, @Nullable DamageSource hurt) {
        if (p.level().isClientSide() || type(p) == null) return null;
        Mob m = body(p);
        return m == null ? null : hurt == null ? ((LivingSoundsAccessor) m).jjk$death() : ((LivingSoundsAccessor) m).jjk$hurt(hurt);
    }

    public static void init() {
        ServerTickEvents.END_LEVEL_TICK.register(level -> {
            for (ServerPlayer p : java.util.List.copyOf(level.players())) tick(p);
        });
        ServerLivingEntityEvents.ALLOW_DAMAGE.register((e, source, amount) -> {
            if (!(e instanceof ServerPlayer p) || source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)) return true;
            Long safe = SAFE.get(p);
            if (safe != null && p.level().getGameTime() < safe) return false;
            EntityType<?> t = type(p);
            if (t == null) return true;
            if (source.is(net.minecraft.world.damagesource.DamageTypes.IN_WALL)) return false;
            if (source.is(DamageTypeTags.IS_FIRE) && t.fireImmune()) return false;
            if (source.is(DamageTypeTags.IS_FREEZING) && t.builtInRegistryHolder().is(EntityTypeTags.FREEZE_IMMUNE_ENTITY_TYPES)) return false;
            Mob m = body(p);
            return !(source.is(DamageTypeTags.IS_FALL) && m != null && Traits.lands(m));
        });
        ServerLivingEntityEvents.AFTER_DAMAGE.register((e, source, base, taken, blocked) -> {
            if (source.getDirectEntity() instanceof ServerPlayer p && of(p) != null && e.isAlive() && !blocked) Powers.struck(p, body(p), e);
        });
        // It has no hands: nothing is used, placed or mined.
        UseItemCallback.EVENT.register((p, level, hand) -> of(p) == null ? InteractionResult.PASS : InteractionResult.FAIL);
        UseBlockCallback.EVENT.register((p, level, hand, hit) -> of(p) == null ? InteractionResult.PASS : InteractionResult.FAIL);
        UseEntityCallback.EVENT.register((p, level, hand, e, hit) -> of(p) == null ? InteractionResult.PASS : InteractionResult.FAIL);
        AttackBlockCallback.EVENT.register((p, level, hand, pos, side) -> of(p) == null ? InteractionResult.PASS : InteractionResult.FAIL);
        PlayerBlockBreakEvents.BEFORE.register((level, p, pos, state, be) -> of(p) == null);
        // Killed in it, they wake up as themselves.
        ServerPlayerEvents.AFTER_RESPAWN.register((old, p, alive) -> {
            if (!alive && of(p) != null) p.removeAttached(ModAttachments.WORN);
        });
    }

    /** Whether nothing of their own answers them right now. */
    public static boolean locks(@Nullable Entity e) {
        return of(e) != null;
    }

    static String name(EntityType<?> t) {
        return BuiltInRegistries.ENTITY_TYPE.getKey(t).toString();
    }
}
