package dev.rick.jjk.curse;

import dev.rick.jjk.bearer.Blows;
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
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.InterpolationHandler;
import net.minecraft.world.entity.LinearInterpolationHandler;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/**
 * The shaggy curse of the empty building in Roppongi (season 1, episode 3; docs/CURSES.md): a great deal of fur, a grin, and a coward, and
 * not stupid. It hops about after you; rakes at you with arms longer than you thought; rolls over you; and would like best to have you in front
 * of it, its claws at your head, where nobody else dares hit it. But it has to reach for you to do that: hit it while it does, and its arm comes
 * off, and then it runs for it. What is left lying there is still its arm. Strike that, and it feels it wherever it has got to.
 *
 * <p>How it moves is the client's ({@code client/curse/ShaggyBody}): here is only where it is and what it is at.
 */
public class Shaggy extends PathfinderMob implements Enemy, Curse {
    /** What it is at; how long that takes; and when in it something lands (ticks). */
    public enum Mood {
        WATCH(16, 0),
        /** Down into its knees, and then it is off the ground till it comes down. */
        HOP(40, 6),
        /** One arm after the other, from out wide. */
        RAKE(38, 13),
        CHOMP(40, 15),
        /** Both arms, at your head. */
        GRAB(40, 17),
        /** It has you. */
        HOLD(46, 0),
        /** A ball of it, straight at you. */
        ROLL(64, 15),
        /** On its back, feet in the air. */
        DIZZY(56, 0),
        /** "Don't hurt me." Its hands over its eyes; but one of them has a gap in it. */
        PLEAD(64, 0),
        REEL(24, 0),
        /** That was its arm. */
        MAIMED(34, 0),
        /** As far as it gets. */
        FLEE(400, 0),
        DOWN(52, 0);

        public final int ticks, lands;

        Mood(int ticks, int lands) {
            this.ticks = ticks;
            this.lands = lands;
        }

        /** Its arms are out, and can be had. */
        public boolean reaches() {
            return this == RAKE || this == GRAB || this == HOLD;
        }

        public boolean open() {
            return this == DIZZY || this == REEL || this == MAIMED;
        }
    }

    private static final EntityDataAccessor<Integer> WATCHED = SynchedEntityData.defineId(Shaggy.class, EntityDataSerializers.INT), MOOD = SynchedEntityData.defineId(Shaggy.class, EntityDataSerializers.INT);
    /** Whether it still has both its arms; and whether what finished it came from its own arm. */
    private static final EntityDataAccessor<Boolean> ARMED = SynchedEntityData.defineId(Shaggy.class, EntityDataSerializers.BOOLEAN), SPIKED = SynchedEntityData.defineId(Shaggy.class, EntityDataSerializers.BOOLEAN);

    public static final double SEES = 32, REACH = 3.7, BITES = 2.7;
    /** How much its arm holds. */
    public static final float ARM = 12;
    /** What a blow to the arm on the floor does to it. */
    public static final float FELT = 22;

    @Nullable private LivingEntity only, prey, hurtBy;
    private int left = 24, did, hurtByFor, alone;
    private Mood last = Mood.WATCH;
    private boolean minds = true, haunts, finished, struck, pleaded;
    private float armSore, had;
    private int held, freeFor, far, hops, grabIn = 60, rollIn = 90;
    private Vec3 aim = Vec3.ZERO;
    @Nullable private ShaggyArm arm;
    /** Client: when this mood began (its own ticks). */
    public int began;

    public Shaggy(EntityType<? extends Shaggy> type, Level level) {
        super(type, level);
        xpReward = 15;
        setPersistenceRequired();
    }

    public static AttributeSupplier.Builder attributes() {
        return createMobAttributes().add(Attributes.MAX_HEALTH, JJKConfig.get().shaggy.health).add(Attributes.MOVEMENT_SPEED, 0.25).add(Attributes.ATTACK_DAMAGE, 4).add(Attributes.KNOCKBACK_RESISTANCE, 0.6)
                .add(Attributes.FOLLOW_RANGE, SEES).add(Attributes.STEP_HEIGHT, 1.1);
    }

    @Override
    protected InterpolationHandler createInterpolationHandler() {
        return LinearInterpolationHandler.create(this, 1);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder b) {
        super.defineSynchedData(b);
        b.define(WATCHED, 0);
        b.define(MOOD, 0);
        b.define(ARMED, true);
        b.define(SPIKED, false);
    }

    @Override
    public void onSyncedDataUpdated(EntityDataAccessor<?> key) {
        super.onSyncedDataUpdated(key);
        if (MOOD.equals(key)) began = tickCount;
    }

    public Mood mood() {
        return Mood.values()[Mth.clamp(entityData.get(MOOD), 0, Mood.values().length - 1)];
    }

    @Nullable
    public Entity watched() {
        int id = entityData.get(WATCHED);
        return id == 0 ? null : level().getEntity(id);
    }

    public boolean armed() {
        return entityData.get(ARMED);
    }

    public boolean spiked() {
        return entityData.get(SPIKED);
    }

    public void setOnly(@Nullable LivingEntity who) {
        only = who;
    }

    public void setMinds(boolean m) {
        minds = m;
    }

    public void setHaunts() {
        haunts = true;
    }

    public void set(Mood m) {
        set(m, m.ticks);
    }

    public void set(Mood m, int ticks) {
        // (The same again is a new one too.)
        if (mood() == m) began = tickCount;
        entityData.set(MOOD, m.ordinal());
        left = ticks;
        did = 0;
        struck = false;
        if (m != Mood.WATCH && m != Mood.HOP) last = m;
        if (m != Mood.HOLD) letGo();
    }

    private void settle() {
        set(armed() ? Mood.WATCH : Mood.FLEE, armed() ? 8 + getRandom().nextInt(10) : Mood.FLEE.ticks);
    }

    // ---------------------------------------------------------------- its day

    /** (Somebody who is stunned has no {@code customServerAiStep}: this goes on all the same.) */
    @Override
    public void tick() {
        super.tick();
        if (!(level() instanceof ServerLevel level) || !isAlive() || isNoAi()) return;
        var state = Combat.state(this);
        Mood m = mood();
        if (!state.actionsLocked()) {
            if (++freeFor > 24) {
                held = 0;
                had = 0;
            }
            return;
        }
        if (m == Mood.DOWN || m == Mood.MAIMED) {
            state.clearAll();
            return;
        }
        freeFor = 0;
        held++;
        if (!m.open()) set(Mood.REEL, 10);
        left = Math.max(left, 5);
        if (held < 70 && had < 26) return;
        // That is enough of that: it gets its feet under it, and is off.
        held = 0;
        had = 0;
        state.clearAll();
        Statuses.apply(this, CombatStatus.EVADING, 12);
        if (armed()) hop(hurtBy, false);
        else set(Mood.FLEE);
    }

    @Override
    protected void customServerAiStep(ServerLevel level) {
        super.customServerAiStep(level);
        LivingEntity who = only != null ? only : level.getNearestPlayer(this, SEES);
        if (who != null && (!who.isAlive() || who.level() != level || who.distanceTo(this) > SEES)) who = null;
        entityData.set(WATCHED, who == null ? 0 : who.getId());
        left--;
        did++;
        grabIn--;
        rollIn--;
        if (--hurtByFor < 0) hurtBy = null;
        Mood m = mood();
        if (m == Mood.DOWN) {
            still(0.5);
            if (left <= 0 && !finished) end(level);
            return;
        }
        if (m == Mood.FLEE) {
            flee(level, who);
            return;
        }
        if (who == null) {
            still(0.5);
            if (m != Mood.WATCH && left <= 0) set(Mood.WATCH);
            if (haunts && ++alone > 240) discard();
            return;
        }
        alone = 0;
        switch (m) {
            case WATCH -> {
                still(0.5);
                face(who.position(), 12);
                if (left <= 0) {
                    if (minds) next(who);
                    else set(Mood.WATCH);
                }
            }
            case HOP -> hopping(level, who);
            case RAKE -> rake(level, who);
            case CHOMP -> chomp(level, who);
            case GRAB -> grab(level, who);
            case HOLD -> hold(level);
            case ROLL -> roll(level, who);
            case PLEAD -> {
                still(0.4);
                face(who.position(), 5);
                // (It was waiting for that.)
                if (did > 14 && distanceTo(who) < BITES + 0.3) set(Mood.CHOMP, Mood.CHOMP.ticks - 7);
                else if (left <= 0) settle();
            }
            default -> {
                still(m == Mood.REEL ? 0.8 : 0.6);
                if (left <= 0) settle();
            }
        }
    }

    private void still(double keeps) {
        Vec3 v = getDeltaMovement();
        if (onGround()) setDeltaMovement(v.x * keeps, v.y, v.z * keeps);
    }

    private static Vec3 flat(Vec3 v) {
        Vec3 f = v.multiply(1, 0, 1);
        return f.lengthSqr() < 1e-4 ? new Vec3(0, 0, 1) : f.normalize();
    }

    private Vec3 facing() {
        return Vec3.directionFromRotation(0, getYRot());
    }

    private void face(Vec3 at, float by) {
        Vec3 d = at.subtract(position());
        if (d.horizontalDistance() < 0.05) return;
        setYRot(Mth.approachDegrees(getYRot(), (float) (Mth.atan2(-d.x, d.z) * Mth.RAD_TO_DEG), by));
        setYBodyRot(getYRot());
        setYHeadRot(getYRot());
    }

    /** What now? */
    private void next(LivingEntity who) {
        double d = distanceTo(who);
        int k = getRandom().nextInt(100);
        if (!pleaded && getHealth() < getMaxHealth() * 0.5f && d > 2) {
            pleaded = true;
            set(Mood.PLEAD);
        } else if (rollIn <= 0 && d > 4 && d < 13 && k < 55) {
            rollIn = 170 + getRandom().nextInt(80);
            set(Mood.ROLL);
        } else if (d < REACH + 0.4 && grabIn <= 0 && k < 60) {
            grabIn = 150 + getRandom().nextInt(60);
            set(Mood.GRAB);
        } else if (d < BITES && k < 80 && last != Mood.CHOMP) set(Mood.CHOMP);
        else if (d < REACH && (k < 78 || last == Mood.WATCH)) set(Mood.RAKE);
        // (Too near for its liking; or not near enough.)
        else hop(who, d > 3.4 || hops++ % 3 != 2);
    }

    // ---------------------------------------------------------------- hop

    private void hop(@Nullable LivingEntity who, boolean at) {
        Vec3 d = who == null ? facing() : flat(who.position().subtract(position()));
        aim = at ? d : d.scale(-1).yRot((getRandom().nextFloat() - 0.5f) * 1.6f);
        if (who != null && at && distanceTo(who) < 5) aim = d.yRot((getRandom().nextBoolean() ? 1 : -1) * 0.7f);
        set(Mood.HOP);
    }

    private void hopping(ServerLevel level, LivingEntity who) {
        if (did < Mood.HOP.lands) {
            still(0.4);
            face(who.position(), 16);
        }
        if (did == Mood.HOP.lands) springs(level, aim, Mth.clamp(distanceTo(who) * 0.085, 0.34, 0.62), 0.44);
        else if (did > Mood.HOP.lands) {
            face(who.position(), 9);
            resetFallDistance();
            if (did > Mood.HOP.lands + 2 && onGround()) {
                Fx.play(level, "sh_land", position(), new Vec3(0, 1, 0), 1, getId());
                set(Mood.WATCH, 3 + getRandom().nextInt(7));
            }
        }
        if (left <= 0) settle();
    }

    private void springs(ServerLevel level, Vec3 way, double fast, double high) {
        setDeltaMovement(way.x * fast, high, way.z * fast);
        needsSync = true;
        Fx.play(level, "sh_hop", position(), way, (float) high * 2, getId());
    }

    // ---------------------------------------------------------------- its arms

    /** When the second of them comes. */
    public static final int SECOND = 21;

    private void rake(ServerLevel level, LivingEntity who) {
        if (did < 11) face(who.position(), 14);
        else if (did > 15 && did < 19) face(who.position(), 9);
        boolean first = did == Mood.RAKE.lands;
        // (It comes after them a little way, arm over arm.)
        Vec3 v = getDeltaMovement(), go = (did > 9 && did < 14 || did > 17 && did < 22) && distanceTo(who) > 1.8 ? facing().scale(0.3) : Vec3.ZERO;
        setDeltaMovement(Mth.lerp(0.5, v.x, go.x), v.y, Mth.lerp(0.5, v.z, go.z));
        if (first || did == SECOND) {
            Vec3 f = facing(), across = new Vec3(-f.z, 0, f.x).scale(first ? 1 : -1);
            Fx.play(level, "sh_swing", position().add(0, 1.2, 0).add(f), f, 1, first ? 0 : 1);
            if (reaches(who, REACH, 0.25)) {
                HitResult r = hits(who, "shaggy_rake", 3, f.add(across.scale(0.7)), first ? 0.35 : 0.95, first ? 0.05 : 0.3, first ? 11 : 13, 2, false);
                if (r.connected()) Blows.frame(who, first ? 0.6f : 0.8f);
                if (r.outcome() == HitResult.Outcome.PARRIED) set(Mood.REEL, 40);
            }
        }
        if (left <= 0) settle();
    }

    private void grab(ServerLevel level, LivingEntity who) {
        if (did < Mood.GRAB.lands - 3) face(who.position(), 11);
        Vec3 v = getDeltaMovement(), go = did > 12 && did <= Mood.GRAB.lands ? facing().scale(0.42) : Vec3.ZERO;
        setDeltaMovement(Mth.lerp(0.5, v.x, go.x), v.y, Mth.lerp(0.5, v.z, go.z));
        if (did == Mood.GRAB.lands && reaches(who, REACH, 0.55)) {
            HitResult r = hits(who, "shaggy_grab", 1, facing(), 0, 0, 10, 20, false);
            if (r.connected()) {
                prey = who;
                Statuses.apply(who, CombatStatus.GRABBED, Mood.HOLD.ticks + 2);
                set(Mood.HOLD);
                return;
            }
            if (r.outcome() == HitResult.Outcome.PARRIED) {
                set(Mood.REEL, 44);
                return;
            }
        }
        if (left <= 0) settle();
    }

    /** In front of it, its claws at their head. Whoever wants it has to come by them. */
    private void hold(ServerLevel level) {
        still(0.3);
        LivingEntity p = prey;
        if (p == null || !p.isAlive() || p.distanceTo(this) > 5 || did > 2 && !Combat.state(p).has(CombatStatus.GRABBED)) {
            set(Mood.REEL, 16);
            return;
        }
        Vec3 f = facing(), at = position().add(f.scale(1.3)).add(0, 0.12, 0);
        Vec3 to = at.subtract(p.position());
        p.setDeltaMovement(to.scale(0.5));
        p.needsSync = true;
        if (did % 13 == 0) {
            hits(p, "shaggy_squeeze", 1, f, 0, 0, 4, 0, true);
            Fx.play(level, "sh_squeeze", p.getEyePosition(), f, 1, p.getId());
        }
        // (It looks about for whoever else there is.)
        if (left <= 0) {
            Combat.state(p).remove(CombatStatus.GRABBED);
            prey = null;
            sends(level, p, hits(p, "shaggy_throw", 2, f, 1.35, 0.45, 12, 20, true), f.scale(1.35), 0.8f);
            set(Mood.WATCH, 20);
        }
    }

    private void letGo() {
        if (prey != null) Combat.state(prey).remove(CombatStatus.GRABBED);
        prey = null;
    }

    private void chomp(ServerLevel level, LivingEntity who) {
        if (did < Mood.CHOMP.lands - 3) face(who.position(), 10);
        int lands = left + did == Mood.CHOMP.ticks ? Mood.CHOMP.lands : Mood.CHOMP.lands - 7;
        Vec3 v = getDeltaMovement(), go = did >= lands - 3 && did <= lands ? facing().scale(0.55) : Vec3.ZERO;
        setDeltaMovement(Mth.lerp(0.6, v.x, go.x), v.y, Mth.lerp(0.6, v.z, go.z));
        if (did == lands) {
            boolean in = reaches(who, BITES, 0.5);
            HitResult r = in ? hits(who, "shaggy_chomp", 5, facing(), 0.9, 0.25, 14, 20, false) : null;
            Fx.play(level, "sh_chomp", position().add(0, 1.4, 0).add(facing().scale(1.1)), facing(), r != null && r.connected() ? 1 : 0.5f, getId());
            if (r != null) sends(level, who, r, facing(), 0.5f);
            if (r != null && r.outcome() == HitResult.Outcome.PARRIED) set(Mood.REEL, 44);
        }
        if (left <= 0) settle();
    }

    private boolean reaches(LivingEntity who, double far, double dot) {
        Vec3 d = who.position().subtract(position());
        return d.horizontalDistance() < far && Math.abs(d.y) < 2 && (d.horizontalDistance() < 0.9 || flat(d).dot(facing()) > dot);
    }

    // ---------------------------------------------------------------- all of it

    private void roll(ServerLevel level, LivingEntity who) {
        if (did < Mood.ROLL.lands) {
            still(0.3);
            face(who.position(), 14);
            aim = facing();
            return;
        }
        if (did == Mood.ROLL.lands) Fx.play(level, "sh_roll", position(), aim, 1, getId());
        // (Round a bend it goes badly.)
        Vec3 to = flat(who.position().subtract(position()));
        if (to.dot(aim) > 0.3) aim = aim.add(to.scale(0.035)).normalize();
        setDeltaMovement(aim.x * 0.62, getDeltaMovement().y, aim.z * 0.62);
        setYRot((float) (Mth.atan2(-aim.x, aim.z) * Mth.RAD_TO_DEG));
        setYBodyRot(getYRot());
        setYHeadRot(getYRot());
        if (!struck) for (LivingEntity e : near(level, 0.45)) {
            HitResult r = hits(e, "shaggy_roll", 4, aim, 1.1, 0.5, 14, 3, false);
            if (r.outcome() == HitResult.Outcome.WHIFF || r.outcome() == HitResult.Outcome.INVALID) continue;
            struck = true;
            sends(level, e, r, aim.scale(1.1), 0.7f);
            if (!r.connected()) {
                // (Off your arms, and over.)
                setDeltaMovement(aim.scale(-0.35).add(0, 0.3, 0));
                set(Mood.DIZZY);
                return;
            }
        }
        if (horizontalCollision && did > Mood.ROLL.lands + 2) {
            Blows.wall(level, this, position().add(0, 1, 0).add(aim.scale(0.9)), aim, 0.3f);
            Combat.state(this).remove(CombatStatus.KNOCKDOWN);
            setDeltaMovement(aim.scale(-0.3).add(0, 0.34, 0));
            set(Mood.DIZZY, 70);
            Fx.play(level, "sh_bonk", position().add(0, 1, 0), aim, 1, getId());
            return;
        }
        if (left <= 0) set(Mood.DIZZY, 34);
    }

    // ---------------------------------------------------------------- away

    private void flee(ServerLevel level, @Nullable LivingEntity who) {
        LivingEntity from = who != null ? who : hurtBy;
        if (onGround() && did % 9 == 5) {
            Vec3 d = from == null ? facing() : flat(position().subtract(from.position())), best = d;
            double most = -99;
            // Away from you; and not into a corner if it can help it.
            for (int i = -4; i <= 4; i++) {
                Vec3 w = d.yRot(i * 0.38f);
                double free = 0;
                for (double k = 1; k <= 7 && level.noCollision(this, getBoundingBox().move(w.scale(k)).move(0, 1.15, 0)); k++) free = k;
                double worth = free - Math.abs(i) * 0.7 + getRandom().nextDouble() * 0.6;
                if (worth > most) {
                    most = worth;
                    best = w;
                }
            }
            springs(level, best, 0.66, 0.5);
            setYRot((float) (Mth.atan2(-best.x, best.z) * Mth.RAD_TO_DEG));
            setYBodyRot(getYRot());
            setYHeadRot(getYRot());
        } else still(0.6);
        resetFallDistance();
        // Far enough, and for long enough: nobody will see that one again.
        far = from == null || from.distanceTo(this) > 24 ? far + 1 : 0;
        if (far > 160 || left <= 0) {
            Fx.play(level, "sh_gone", position().add(0, 1, 0), Vec3.ZERO, 1, getId());
            if (arm != null) arm.discard();
            discard();
        }
    }

    /** Off it comes, and it runs. */
    private void severs(ServerLevel level) {
        if (!armed()) return;
        entityData.set(ARMED, false);
        Vec3 f = facing(), right = new Vec3(-f.z, 0, f.x), at = position().add(f.scale(1.2)).add(right.scale(0.7)).add(0, 0.9, 0);
        Fx.play(level, "sh_sever", at, f, 1, getId());
        Fx.shake(level, position(), 14, 0.5f, 8);
        ShaggyArm a = dev.rick.jjk.registry.ModEntities.SHAGGY_ARM.create(level, net.minecraft.world.entity.EntitySpawnReason.EVENT);
        if (a != null) {
            a.snapTo(at.x, at.y, at.z, getYRot() + 40, 0);
            a.of(this);
            a.setDeltaMovement(f.scale(0.14).add(right.scale(0.10)).add(0, 0.3, 0));
            level.addFreshEntity(a);
            arm = a;
        }
        Combat.state(this).clearAll();
        set(Mood.MAIMED);
    }

    /** Somebody has struck its arm, back there. It knew they would. */
    void feels(ServerLevel level, @Nullable LivingEntity by) {
        if (finished || mood() == Mood.DOWN || !isAlive()) return;
        if (by != null) {
            hurtBy = by;
            hurtByFor = 400;
        }
        boolean last = getHealth() <= FELT;
        entityData.set(SPIKED, true);
        Fx.play(level, "sh_spikes", position().add(0, 1, 0), Vec3.ZERO, 1, getId());
        Fx.shake(level, position(), 18, 0.6f, 10);
        setHealth(Math.max(1, getHealth() - FELT));
        still(0);
        set(last ? Mood.DOWN : Mood.REEL, last ? Mood.DOWN.ticks : 60);
    }

    // ---------------------------------------------------------------- hitting, and being hit

    private List<LivingEntity> near(ServerLevel level, double r) {
        return level.getEntitiesOfClass(LivingEntity.class, getBoundingBox().inflate(r, 0.2, r), e -> e != this && !(e instanceof ShaggyArm) && e.isAlive() && Targeting.canTarget(this, e));
    }

    private HitResult hits(LivingEntity e, String source, float damage, Vec3 dir, double push, double up, int stun, int guard, boolean sure) {
        Hit.Builder b = Hit.builder(this, source).damage(damage * JJKConfig.get().shaggy.damage).tag(AttackTag.MELEE).guardDamage(guard).fx(damage > 2 ? "hit_heavy" : "hit_light", 1)
                .knockback(push <= 0 ? Knockback.NONE : Knockback.directional(flat(dir), push, up)).origin(position().add(0, 1.2, 0)).hitstun(stun).noComboScaling();
        if (sure) b.tag(AttackTag.HEAVY);
        return HitResolver.resolve(b.build(), e);
    }

    /** (Lighter than what Ko-Guy does: nobody would see it for the floor.) */
    private void sends(ServerLevel level, LivingEntity who, HitResult went, Vec3 way, float weight) {
        if (went.connected()) Blows.off(level, this, who, way, weight);
    }

    @Override
    public boolean hurtServer(ServerLevel level, DamageSource source, float amount) {
        if (source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)) return super.hurtServer(level, source, amount);
        Mood m = mood();
        if (m == Mood.DOWN || finished || source.is(DamageTypeTags.IS_FALL)) return false;
        Entity by = source.getEntity();
        // (Somebody is in front of it.)
        if (m == Mood.HOLD && by != prey) amount *= 0.35f;
        if (m == Mood.ROLL && did >= Mood.ROLL.lands) amount *= 0.5f;
        if (m == Mood.DIZZY) amount *= 1.25f;
        boolean fatal = amount >= getHealth();
        if (fatal) amount = Math.max(0.01f, getHealth() - 1);
        if (!super.hurtServer(level, source, amount)) return false;
        if (by instanceof LivingEntity e && e != this) {
            hurtBy = e;
            hurtByFor = 400;
        }
        told(level, source, by, amount);
        had += amount;
        if (fatal) {
            setHealth(1);
            set(Mood.DOWN);
            return true;
        }
        if (m.reaches() && armed()) {
            armSore += amount;
            if (armSore >= ARM) {
                severs(level);
                return true;
            }
            if (m == Mood.HOLD && amount >= 3) set(Mood.REEL, 22);
        }
        if (m == Mood.PLEAD) set(Mood.REEL, 34);
        else if (m == Mood.FLEE && amount >= 2) {
            // (It trips.)
            still(0.2);
            set(Mood.REEL, 16);
        } else if (m == Mood.HOP && !onGround() && amount >= 3) {
            Vec3 d = by == null ? facing().scale(-1) : flat(position().subtract(by.position()));
            setDeltaMovement(d.scale(0.4).add(0, 0.1, 0));
            set(Mood.DIZZY, 46);
        }
        return true;
    }

    /** Where that went in and which way it was going, for everybody to see what came off. */
    private void told(ServerLevel level, DamageSource source, @Nullable Entity by, float amount) {
        Vec3 mid = getBoundingBox().getCenter(), at, dir;
        Entity thing = source.getDirectEntity();
        if (by instanceof LivingEntity e && (thing == null || thing == by)) {
            dir = e.getLookAngle();
            Vec3 eye = e.getEyePosition();
            at = eye.add(dir.scale(Math.max(0.3, mid.subtract(eye).dot(dir))));
            Vec3 off = at.subtract(mid);
            if (off.length() > 0.9) at = mid.add(off.normalize().scale(0.9));
            dir = dir.scale(0.5).add(mid.subtract(eye).normalize().scale(0.5));
        } else {
            at = mid;
            Vec3 o = thing != null ? thing.position() : source.getSourcePosition();
            dir = o == null ? new Vec3(0, -0.2, 1) : mid.subtract(o);
        }
        Fx.play(level, "sh_hurt", at, dir.lengthSqr() < 1e-6 ? new Vec3(0, 0, 1) : dir.normalize(), amount, getId());
    }

    private void end(ServerLevel level) {
        finished = true;
        Fx.play(level, "sh_ends", position(), Vec3.ZERO, 1, getId());
        if (arm != null) arm.discard();
        DamageSource s = hurtBy == null ? damageSources().genericKill() : ModDamageTypes.source(level, ModDamageTypes.MELEE, hurtBy, hurtBy);
        setHealth(0);
        die(s);
        remove(RemovalReason.KILLED);
    }

    @Override
    public void remove(RemovalReason reason) {
        if (!level().isClientSide()) letGo();
        super.remove(reason);
    }

    @Override
    public boolean isPushable() {
        return false;
    }

    @Override
    public boolean removeWhenFarAway(double d) {
        return false;
    }
}
