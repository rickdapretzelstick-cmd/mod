package dev.rick.jjk.curse;

import dev.rick.jjk.registry.ModSounds;
import dev.rick.jjk.config.JJKConfig;
import dev.rick.jjk.core.combat.AttackTag;
import dev.rick.jjk.core.combat.Combat;
import dev.rick.jjk.core.combat.CombatStatus;
import dev.rick.jjk.core.combat.Hit;
import dev.rick.jjk.core.combat.HitResolver;
import dev.rick.jjk.core.combat.HitResult;
import dev.rick.jjk.core.combat.Knockback;
import dev.rick.jjk.core.combat.Statuses;
import dev.rick.jjk.core.combat.Targeting;
import dev.rick.jjk.core.fx.Fx;
import dev.rick.jjk.registry.ModDamageTypes;
import dev.rick.jjk.registry.ModEntities;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/**
 * A Fly Head (docs/CURSES.md): the smallest curse there is, of no one kind ({@link Kind}), and never only one. They hang in the air round you and are somewhere else
 * between one look and the next. A couple at a time have a go: one stops dead, its eyes swell, it screams; then it comes, straight at where you
 * were. Step aside and it goes into the wall behind you; take it on your guard and it drops; or swat it on its way in. Let it reach you and it
 * hangs on, and you are slower for every one that does, until you dash, or shake them off.
 */
public class FlyHead extends PathfinderMob implements Enemy, Curse {
    public enum Mood {
        /** About you, and never there for long. */
        HOVER,
        /** That one is coming next. */
        AIM, DIVE,
        /** Its teeth in you. */
        CLING,
        /** On its back. */
        DAZED,
        /** One of them is dead: everybody off. */
        SCATTER
    }

    private static final EntityDataAccessor<Integer> MOOD = SynchedEntityData.defineId(FlyHead.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> WATCHED = SynchedEntityData.defineId(FlyHead.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> SLOT = SynchedEntityData.defineId(FlyHead.class, EntityDataSerializers.INT);

    public static final double SEES = 26, SWARM = 18;
    /** It screams this long, and knows where it is going this long before it goes (ticks); by itself it takes its time. */
    public static final int AIMS = 15, ALONE = 24, KNOWS = 3;
    /** How fast it comes (blocks a tick), and for how long. */
    public static final double DIVES = 1.05;
    public static final int FLIES = 11;
    /** How many can hang on to one person; for how long; and how many swings of theirs it takes to be rid of them. */
    public static final int HANGS = 3, HOLDS = 76, SHAKES = 4;
    public static final int DAZE = 36;
    /** How long a hop from one place to the next takes: nobody sees more of it than a smear. */
    private static final int HOP = 2;

    @Nullable private LivingEntity only;
    private int did, lasts, turnIn = 30, hopIn = 8, hop, dodgeIn, shaken;
    private float round;
    /** They have just swung at something; and what there was to tell that by, a tick ago. */
    private boolean swung, swinging;
    private float swing;
    @Nullable private Object move;
    private Vec3 spot = Vec3.ZERO, goal = Vec3.ZERO;
    /** It came with a swarm of its own accord, and goes when nobody is there any more. */
    private boolean passing;
    private int lonely;
    /** Client: when this mood began (its own ticks). */
    public int began;

    public FlyHead(EntityType<? extends FlyHead> type, Level level) {
        super(type, level);
        xpReward = 0;
        setNoGravity(true);
        round = getRandom().nextFloat() * Mth.TWO_PI;
    }

    public static AttributeSupplier.Builder attributes() {
        return createMobAttributes().add(Attributes.MAX_HEALTH, JJKConfig.get().progression.flyHeadHealth).add(Attributes.MOVEMENT_SPEED, 0.3).add(Attributes.FLYING_SPEED, 0.3).add(Attributes.ATTACK_DAMAGE, 2)
                .add(Attributes.FOLLOW_RANGE, SEES);
    }

    /** So many of them, about there. */
    public static List<FlyHead> swarm(ServerLevel level, Vec3 about, int n, boolean passing) {
        List<FlyHead> out = new java.util.ArrayList<>();
        int first = level.getRandom().nextInt(8);
        for (int i = 0; i < n; i++) {
            FlyHead f = new FlyHead(ModEntities.FLY_HEAD, level);
            // (Some of each: three on, and round again, comes by every kind before any is there too often.)
            var id = f.getUUID();
            f.setUUID(new java.util.UUID(id.getMostSignificantBits(), id.getLeastSignificantBits() & ~7L | first + 3 * i & 7));
            for (int t = 0; t < 12; t++) {
                var r = f.getRandom();
                Vec3 at = about.add(1.6 * r.nextGaussian(), 0.6 + 1.6 * r.nextDouble(), 1.6 * r.nextGaussian());
                f.snapTo(at.x, at.y, at.z, r.nextFloat() * 360, 0);
                if (level.noCollision(f)) break;
            }
            f.spot = f.position();
            f.passing = passing;
            f.turnIn = 30 + 14 * i;
            if (level.noCollision(f) && level.addFreshEntity(f)) out.add(f);
        }
        return out;
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder b) {
        super.defineSynchedData(b);
        b.define(MOOD, 0);
        b.define(WATCHED, 0);
        b.define(SLOT, 0);
    }

    public Mood mood() {
        return Mood.values()[Mth.clamp(entityData.get(MOOD), 0, Mood.values().length - 1)];
    }

    public void set(Mood m, int ticks) {
        entityData.set(MOOD, m.ordinal());
        did = 0;
        lasts = ticks;
        hop = 0;
        if (m == Mood.HOVER) turnIn = 22 + getRandom().nextInt(40);
    }

    @Nullable
    public Entity watched() {
        int id = entityData.get(WATCHED);
        return id == 0 ? null : level().getEntity(id);
    }

    public void setOnly(@Nullable LivingEntity who) {
        only = who;
    }

    /** Where on somebody it is, holding on: its middle, from their feet; never where they look. */
    public static Vec3 hold(int slot, float yaw) {
        Vec3 o = switch (slot) {
            case 0 -> new Vec3(0.40, 1.22, -0.08);
            case 1 -> new Vec3(-0.40, 1.05, -0.12);
            default -> new Vec3(0.08, 0.90, -0.34);
        };
        return o.yRot(-yaw * Mth.DEG_TO_RAD);
    }

    /** The five kinds there are; some are oftener to be seen than others. */
    public enum Kind { FROG, WAIST, GRUB, BALLOON, HOG }

    private static final Kind[] KINDS = {Kind.FROG, Kind.FROG, Kind.WAIST, Kind.WAIST, Kind.GRUB, Kind.GRUB, Kind.BALLOON, Kind.HOG};

    /** Which it is: it was born that way. */
    public Kind kind() {
        return KINDS[(int) getUUID().getLeastSignificantBits() & 7];
    }

    public int slot() {
        return entityData.get(SLOT);
    }

    // ---------------------------------------------------------------- what it does

    @Override
    protected void customServerAiStep(ServerLevel level) {
        super.customServerAiStep(level);
        LivingEntity who = find(level);
        entityData.set(WATCHED, who == null ? 0 : who.getId());
        did++;
        // (It is new here, or something has put it somewhere else altogether: this is where it hangs now.)
        if (spot == Vec3.ZERO || spot.distanceToSqr(position()) > 64) {
            spot = position();
            hop = 0;
        }
        swings(who);
        if (dodgeIn > 0) dodgeIn--;
        if (passing && tickCount % 20 == 0) {
            lonely = level.getNearestPlayer(this, 60) == null ? lonely + 1 : 0;
            if (lonely > 8) {
                discard();
                return;
            }
        }
        Mood m = mood();
        // (Whoever it was after is gone.)
        if (who == null && (m == Mood.AIM || m == Mood.CLING)) set(m = Mood.HOVER, 0);
        switch (m) {
            case HOVER -> hover(level, who);
            case AIM -> aim(who);
            case DIVE -> dive(level, who);
            case CLING -> cling(level, who);
            case DAZED -> dazed();
            case SCATTER -> scatter(level, who);
        }
    }

    private void swings(@Nullable LivingEntity who) {
        if (who == null) {
            swung = swinging = false;
            move = null;
            return;
        }
        var caster = dev.rick.jjk.core.ability.Casters.getOrNull(who);
        Object m = caster == null ? null : caster.melee.current();
        swung = m != null && m != move || who.isSwinging() && (!swinging || who.getSwingAnimation(1) < swing);
        move = m;
        swinging = who.isSwinging();
        swing = who.getSwingAnimation(1);
    }

    @Nullable
    private LivingEntity find(ServerLevel level) {
        if (only != null) return only.isAlive() && only.level() == level ? only : null;
        Entity was = watched();
        if (was instanceof Player p && p.isAlive() && !p.isSpectator() && p.distanceTo(this) < SEES + 6) return p;
        if (tickCount % 10 != getId() % 10) return null;
        return level.getNearestPlayer(getX(), getY(), getZ(), SEES, e -> !e.isSpectator() && e.isAlive());
    }

    private List<FlyHead> others(ServerLevel level) {
        return level.getEntitiesOfClass(FlyHead.class, getBoundingBox().inflate(SWARM), f -> f != this && f.isAlive());
    }

    private void looks(Vec3 at) {
        Vec3 d = at.subtract(getBoundingBox().getCenter());
        setYRot(Mth.approachDegrees(getYRot(), (float) (Mth.atan2(-d.x, d.z) * Mth.RAD_TO_DEG), 40));
        setXRot(Mth.clamp((float) (-Mth.atan2(d.y, d.horizontalDistance()) * Mth.RAD_TO_DEG), -70, 70));
        setYBodyRot(getYRot());
        setYHeadRot(getYRot());
    }

    private static Vec3 middle(LivingEntity who) {
        return who.position().add(0, who.getBbHeight() * 0.62, 0);
    }

    /** There in two ticks, whatever is in between; if there is nothing in between. */
    private boolean hops(ServerLevel level, Vec3 to) {
        Vec3 from = position();
        if (!level.noCollision(this, getBoundingBox().move(to.subtract(from)))) return false;
        Vec3 up = new Vec3(0, getBbHeight() / 2, 0);
        if (level.clip(new ClipContext(from.add(up), to.add(up), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, this)).getType() != net.minecraft.world.phys.HitResult.Type.MISS) return false;
        goal = spot = to;
        hop = HOP;
        return true;
    }

    /** Somewhere else about them. */
    private boolean about(ServerLevel level, LivingEntity who, double near, double far) {
        for (int i = 0; i < 6; i++) {
            float a = round + (getRandom().nextBoolean() ? 1 : -1) * (0.35f + 0.75f * getRandom().nextFloat());
            double r = Mth.lerp(getRandom().nextDouble(), near, far);
            Vec3 to = who.position().add(Math.cos(a) * r, who.getBbHeight() * 0.55 + 1.5 * getRandom().nextDouble(), Math.sin(a) * r);
            // (Not further than can be believed of it in one go.)
            Vec3 d = to.subtract(position());
            if (d.length() > 3.6) to = position().add(d.normalize().scale(3.6));
            // (Nor where one of the others is, or is on its way to.)
            Vec3 there = to;
            if (i < 5 && level.getEntitiesOfClass(FlyHead.class, AABB.ofSize(to, 5, 5, 5), f -> f != this && f.spot.distanceTo(there) < 1.2).size() > 0) continue;
            if (!hops(level, to)) continue;
            round = a;
            return true;
        }
        return false;
    }

    /** On its way, if it is: true as long as that lasts. */
    private boolean going() {
        if (hop <= 0) return false;
        setDeltaMovement(goal.subtract(position()).scale(1.0 / hop));
        if (--hop == 0) hopIn = 5 + getRandom().nextInt(15);
        return true;
    }

    /** Hanging there, which it can't do without bobbing about. */
    private void floats(double much) {
        double t = tickCount * 0.5 + getId() * 2.4;
        Vec3 to = spot.add(0.12 * Math.sin(t * 0.63), 0.14 * Math.sin(t), 0.12 * Math.cos(t * 0.51)).subtract(position());
        setDeltaMovement(to.scale(0.22 * much));
    }

    private void hover(ServerLevel level, @Nullable LivingEntity who) {
        if (who == null) {
            if (going()) return;
            floats(1);
            if (--hopIn < 0) {
                var r = getRandom();
                if (!hops(level, position().add(1.1 * r.nextGaussian(), 0.4 * r.nextGaussian(), 1.1 * r.nextGaussian()))) hopIn = 6;
            }
            return;
        }
        looks(who.getEyePosition());
        if (going()) return;
        // You swing at it, and it isn't there. Once: then it has to think about it.
        if (dodgeIn <= 0 && swung && who.distanceTo(this) < 4.4 && who.getLookAngle().dot(getBoundingBox().getCenter().subtract(who.getEyePosition()).normalize()) > 0.86) {
            dodgeIn = 34 + getRandom().nextInt(26);
            if (getRandom().nextInt(5) < 3) {
                Vec3 look = who.getLookAngle(), side = new Vec3(-look.z, 0, look.x).normalize().scale(getRandom().nextBoolean() ? 1.5 : -1.5);
                if (hops(level, position().add(side).add(0, 0.5, 0)) || hops(level, position().subtract(side).add(0, 0.5, 0))) {
                    Statuses.apply(this, CombatStatus.EVADING, 4);
                    return;
                }
            }
        }
        double far = who.position().distanceTo(position());
        if (--hopIn < 0 || far > 7 || far < 2) about(level, who, 2.9, 4.8);
        else floats(1);
        if (--turnIn > 0 || far > 8 || !Targeting.canTarget(this, who)) return;
        // (They take turns. Mostly.)
        List<FlyHead> others = others(level);
        long busy = others.stream().filter(f -> f.mood() == Mood.AIM || f.mood() == Mood.DIVE || f.mood() == Mood.CLING).count();
        // (From behind them only now and then: they are to have a chance to see it coming.)
        boolean seen = who.getLookAngle().dot(getBoundingBox().getCenter().subtract(who.getEyePosition()).normalize()) > 0.35;
        if (busy > others.size() / 4 || !hasLineOfSight(who) || !seen && getRandom().nextInt(4) > 0) {
            turnIn = 8 + getRandom().nextInt(12);
            return;
        }
        set(Mood.AIM, others.isEmpty() ? ALONE : AIMS);
        says(ModSounds.get("real_scream_small"), 0.7f, 1.75f + 0.2f * getRandom().nextFloat());
    }

    private void aim(LivingEntity who) {
        Vec3 mid = getBoundingBox().getCenter(), to = middle(who);
        if (did <= lasts - KNOWS) {
            looks(to);
            goal = to;
        }
        // It draws back a little, and hangs there.
        setDeltaMovement(mid.subtract(goal).normalize().scale(did < lasts - 5 ? 0.045 : 0.01));
        if (did < lasts) return;
        goal = goal.subtract(mid).normalize();
        set(Mood.DIVE, FLIES);
        says(dev.rick.jjk.registry.ModSounds.get("side_dash"), 0.7f, 1.7f);
    }

    private void dive(ServerLevel level, @Nullable LivingEntity who) {
        if (did > 1 && (horizontalCollision || verticalCollision)) {
            says(ModSounds.get("real_squish_small"), 1, 0.8f);
            Fx.play(level, "fly_splat", getBoundingBox().getCenter(), goal, 1, getId());
            drops(goal.scale(-0.16).add(0, 0.1, 0), DAZE);
            return;
        }
        if (did > lasts) {
            spot = position();
            set(Mood.HOVER, 0);
            return;
        }
        Vec3 by = goal.scale(DIVES * (did > lasts - 3 ? 0.6 : 1));
        setDeltaMovement(by);
        if (who == null || !Targeting.canTarget(this, who)) return;
        Vec3 mid = getBoundingBox().getCenter();
        AABB box = who.getBoundingBox().inflate(getBbWidth() / 2 - 0.02);
        if (!box.contains(mid) && box.clip(mid, mid.add(by)).isEmpty()) return;
        HitResult.Outcome o = bites(who, 2, 6);
        if (o == HitResult.Outcome.HIT || o == HitResult.Outcome.GUARD_BROKEN) {
            int slot = free(level, who);
            if (slot < 0) {
                spot = position();
                set(Mood.HOVER, 0);
                return;
            }
            entityData.set(SLOT, slot);
            shaken = 0;
            set(Mood.CLING, HOLDS);
        } else if (o != HitResult.Outcome.WHIFF && o != HitResult.Outcome.INVALID) {
            // (Off your guard, and down it goes.)
            says(ModSounds.get("real_squish_small"), 1, 1.1f);
            drops(goal.scale(-0.32).add(0, 0.24, 0), DAZE);
        }
    }

    private HitResult.Outcome bites(LivingEntity who, float damage, int stun) {
        return HitResolver.resolve(Hit.builder(this, "fly_head_bite").damage(damage * JJKConfig.get().progression.flyHeadDamage).tag(AttackTag.MELEE).guardDamage(1).fx("hit_light", 0.6f).knockback(Knockback.NONE)
                .origin(position()).hitstun(stun).noComboScaling().build(), who).outcome();
    }

    private int free(ServerLevel level, LivingEntity who) {
        boolean[] taken = new boolean[HANGS];
        for (FlyHead f : on(level, who)) if (f != this) taken[Mth.clamp(f.slot(), 0, HANGS - 1)] = true;
        for (int i = 0; i < HANGS; i++) if (!taken[i]) return i;
        return -1;
    }

    /** All that hang on to them. */
    public static List<FlyHead> on(Level level, LivingEntity who) {
        return level.getEntitiesOfClass(FlyHead.class, who.getBoundingBox().inflate(2.5), f -> f.isAlive() && f.mood() == Mood.CLING && f.watched() == who);
    }

    private void cling(ServerLevel level, LivingEntity who) {
        Vec3 at = who.position().add(hold(slot(), who.yBodyRot)).subtract(0, getBbHeight() / 2, 0);
        setDeltaMovement(Vec3.ZERO);
        setPos(at);
        looks(who.position().add(0, at.y - who.getY() + getBbHeight() / 2, 0));
        if (swung) shaken++;
        boolean off = Combat.state(who).isEvading() || shaken >= SHAKES;
        if (off || did >= lasts) {
            Vec3 out = at.subtract(who.position()).multiply(1, 0, 1).normalize();
            if (off) {
                says(ModSounds.get("real_squish_small"), 0.8f, 1.3f);
                drops(out.scale(0.42).add(0, 0.3, 0), DAZE);
            } else {
                spot = at.add(out.scale(1.2)).add(0, 0.8, 0);
                set(Mood.HOVER, 0);
            }
            return;
        }
        // What they do to people: everything gets to be a little too much.
        if (did % 5 == 1) who.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, 9, Math.max(0, on(level, who).size() - 1), true, false, false), this);
        if (did % 32 == 0) {
            bites(who, 1, 0);
            says(ModSounds.get("real_bite"), 0.5f, 1.7f);
        }
    }

    /** It is out of the air. */
    private void drops(Vec3 way, int ticks) {
        set(Mood.DAZED, ticks);
        setDeltaMovement(way);
        needsSync = true;
    }

    private void dazed() {
        if (did < lasts) return;
        spot = position().add(0, 1.4, 0);
        set(Mood.HOVER, 0);
    }

    private void scatter(ServerLevel level, @Nullable LivingEntity who) {
        if (who != null) looks(who.getEyePosition());
        if (going()) return;
        floats(1);
        if (did >= lasts) set(Mood.HOVER, 0);
        else if (did % 5 == 1 && who != null) {
            Vec3 off = position().subtract(who.position()).multiply(1, 0, 1);
            if (off.length() < 9) {
                var r = getRandom();
                off = (off.lengthSqr() < 0.01 ? new Vec3(1, 0, 0) : off.normalize()).scale(2.4).add(0.9 * r.nextGaussian(), 0.5 + 0.5 * r.nextDouble(), 0.9 * r.nextGaussian());
                hops(level, position().add(off));
            }
        }
    }

    private void says(SoundEvent s, float volume, float pitch) {
        level().playSound(null, getX(), getY(), getZ(), s, SoundSource.HOSTILE, volume, pitch);
    }

    /** It goes where it is going; out of the air, it falls. */
    @Override
    public void travel(Vec3 input) {
        if (level().isClientSide()) return;
        boolean down = mood() == Mood.DAZED;
        if (down) setDeltaMovement(getDeltaMovement().add(0, -0.055, 0));
        if (mood() != Mood.CLING) move(MoverType.SELF, getDeltaMovement());
        if (down) {
            Vec3 v = getDeltaMovement();
            setDeltaMovement(onGround() ? v.multiply(0.6, 0, 0.6) : v.scale(0.96));
        }
    }

    // ---------------------------------------------------------------- what you do to it

    @Override
    public boolean hurtServer(ServerLevel level, DamageSource source, float amount) {
        boolean past = source.is(DamageTypeTags.BYPASSES_INVULNERABILITY);
        if (!past && (source.is(DamageTypeTags.IS_FALL) || source.is(net.minecraft.world.damagesource.DamageTypes.IN_WALL))) return false;
        if (!past && !ModDamageTypes.isOurs(source) && Combat.state(this).isEvading()) return false;
        if (!super.hurtServer(level, source, amount)) return false;
        if (!isAlive()) return true;
        // (Whatever that was, it is out of the air.)
        Vec3 from = source.getEntity() != null ? source.getEntity().position() : position().add(0, 0, 1), way = position().subtract(from).multiply(1, 0, 1);
        way = way.lengthSqr() < 1e-4 ? new Vec3(0, 0, 1) : way.normalize();
        Fx.play(level, "fly_hit", getBoundingBox().getCenter(), way, 1, getId());
        drops(way.scale(0.55).add(0, 0.28, 0), DAZE - 8);
        return true;
    }

    /** There is nothing left of it; and that the others have seen. */
    @Override
    public void die(DamageSource source) {
        super.die(source);
        if (!(level() instanceof ServerLevel level) || isRemoved()) return;
        Vec3 mid = getBoundingBox().getCenter(), way = source.getEntity() == null ? new Vec3(0, 1, 0) : mid.subtract(source.getEntity().getEyePosition());
        Fx.play(level, "fly_pop", mid, way.lengthSqr() < 1e-4 ? new Vec3(0, 1, 0) : way.normalize(), 1, getId());
        says(ModSounds.get("real_squish"), 0.9f, 1.25f);
        says(ModSounds.get("real_squish_small"), 0.9f, 0.8f);
        for (FlyHead f : others(level)) {
            if (f.distanceTo(this) > 10 || f.mood() != Mood.HOVER && f.mood() != Mood.AIM) continue;
            f.set(Mood.SCATTER, 22 + getRandom().nextInt(16));
        }
        remove(RemovalReason.KILLED);
    }

    // ---------------------------------------------------------------- what it is

    @Override
    public void onSyncedDataUpdated(EntityDataAccessor<?> key) {
        super.onSyncedDataUpdated(key);
        if (MOOD.equals(key)) began = tickCount;
    }

    @Override
    public boolean shouldBeSaved() {
        return !passing && super.shouldBeSaved();
    }

    @Override
    public boolean removeWhenFarAway(double d) {
        return false;
    }

    @Override
    public boolean isPushable() {
        return false;
    }

    @Override
    protected void doPush(Entity e) {}

    @Override
    public boolean onClimbable() {
        return false;
    }

    @Override
    public boolean causeFallDamage(double far, float much, DamageSource source) {
        return false;
    }
}
