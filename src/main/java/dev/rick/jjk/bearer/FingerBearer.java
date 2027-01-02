package dev.rick.jjk.bearer;

import dev.rick.jjk.config.JJKConfig;
import dev.rick.jjk.core.combat.AttackTag;
import dev.rick.jjk.core.combat.Combat;
import dev.rick.jjk.core.combat.CombatStatus;
import dev.rick.jjk.core.combat.Hit;
import dev.rick.jjk.core.combat.HitResolver;
import dev.rick.jjk.core.combat.Knockback;
import dev.rick.jjk.core.combat.Statuses;
import dev.rick.jjk.core.combat.Targeting;
import dev.rick.jjk.core.fx.Fx;
import dev.rick.jjk.registry.ModDamageTypes;
import dev.rick.jjk.registry.ModSounds;
import dev.rick.jjk.util.Destruction;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * The curse with a finger in it (docs/FINGER_BEARER.md). Nobody ever sees it hurry: it stands there, and then it stands somewhere
 * else; or it comes for you at a slow walk, because it can. Mostly it doesn't move at all. It waits for you to do something ({@link Reads}), and what
 * it does then is its answer to that: as little as will do, and back to standing dead still. Until you have really hurt it, all of that is play, and it
 * pulls its blows. After that it is not.
 */
public class FingerBearer extends PathfinderMob implements dev.rick.jjk.curse.Curse {
    /** What it is up to; its clip, if that is one; how long that takes; and when in it something lands (ticks). */
    public enum Mood {
        /** Dead still, with its eyes on you. */
        WATCH("", 30, 0),
        /** Bent down to your ear. */
        LOOM("", 50, 0),
        /** Arms wide: go on, then. It means it. */
        TAUNT("taunt", 62, 0), PHASE("", 6, 0), BLAST("blast", 40, 0), STROLL("", 60, 0),
        /** Its top half is not where you hit. */
        SLIP("slip", 14, 0),
        WAG("wag", 32, 0), BECKON("beckon", 37, 0),
        /** Two taps on your guard, and a flick. */
        POKE("poke", 31, 20),
        /** A punch that stops at the end of your nose; it laughs at what you did about that; and then a flick. */
        STOP("stop", 48, 35),
        JAB("jab", 17, 6), SWAT("swat", 27, 10),
        /** Your fist, in its hand; you, off the floor by it, for as long as it cares to look at you; and given back. */
        CATCH("catch", 58, 44),
        PEER("peer", 42, 0),
        /** That one went in. */
        REEL("reel", 27, 0),
        /** It stops playing. */
        TURN("turn", 62, 0),
        DOWN("kneel", 58, 0),
        // ---- What it does on screen (docs/FINGER_BEARER.md has where).
        /** You got one in. It thinks that is funny; and its laugh alone throws everybody back. */
        LAUGH("laugh", 46, 14),
        /** Two fingers, without so much as a look; and there is no feeling in the hand you hit it with. */
        SEVER("sever", 26, 9),
        /** All of it into one fist; it is in front of you; and wherever that lands, nothing is left. Miss, and its arm is in the floor. */
        PUNCH("punch", 50, 26),
        /** Not a shot: it pours it on, and goes on, and turns after you. */
        POUR("pour", 76, 16),
        /** By the collar; a look at you; and both of you are at the nearest wall, you first. */
        DRIVE("drive", 42, 6),
        /** Crowded, it draws everything in, and lets it out on all sides. */
        BURST("burst", 44, 18),
        /** That was not the end of it. */
        RISE("again", 80, 0),
        /** The first they see of it ({@link Entrance}). */
        ARRIVE("arrive", Bout.GIVEN, 0);

        public final String clip;
        public final int ticks, lands;

        Mood(String clip, int ticks, int lands) {
            this.clip = clip;
            this.ticks = ticks;
            this.lands = lands;
        }

        /** Standing about, and open to being interrupted by whatever you do. */
        boolean idle() {
            return this == WATCH || this == LOOM || this == STROLL || this == WAG || this == BECKON || this == PEER;
        }
    }

    /** Where it goes, when it goes. */
    private enum Spot { BEHIND, AWAY, FRONT }

    private static final EntityDataAccessor<Integer> WATCHED = SynchedEntityData.defineId(FingerBearer.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> MOOD = SynchedEntityData.defineId(FingerBearer.class, EntityDataSerializers.INT);
    public static final double SEES = 32, NEAR = 1.4;
    /** As fast as it is ever seen to go (blocks a tick). */
    public static final double STROLLS = 0.055;
    /** The blast: its hand is up and it knows where you are; it lets go; it is over (ticks from when it began). How far, and how wide (half). */
    public static final int AIMS = 13, FIRES = 18, SPENT = 28, LOWERS = 40;
    public static final double REACH = 26, WIDE = 0.9;
    /** It goes, its fist behind it, and is there, in the punch; it has stopped pouring; they go, one with the other, and the wall has you. */
    /** Your feet leave the floor; you are as high as you go; it gives you a shake; it lets go. */
    public static final int LIFTS = 10, UP = 18, SHAKES = 27, DROPS = 43;
    public static final int THERE = 20, POURED = 60, TAKES = 17, MEETS = 20;
    /** Where it has them: that far in front of it, to its right, and off the floor: their eyes where its are. */
    public static final double HANGS_AWAY = 0.68, HANGS_SIDE = -0.35, HANGS_UP = 0.54;
    public static final double BURSTS = 5.5, LAUGHS = 6;
    private static final EntityDataAccessor<Float> AIM_X = SynchedEntityData.defineId(FingerBearer.class, EntityDataSerializers.FLOAT), AIM_Y = SynchedEntityData.defineId(FingerBearer.class, EntityDataSerializers.FLOAT);
    /** How far up close it gets you with its hands; and how near you have to be for it to bother with a swing of yours. */
    public static final double ARM = 2.7, CLOSE = 4.2;
    /** How much of its health it has left when it stops playing; and when the ring in its chest is open. */
    public static final float TURNS = 0.7f, OPENS = 0.3f;
    private static final EntityDataAccessor<Boolean> COLD = SynchedEntityData.defineId(FingerBearer.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Integer> SIDE = SynchedEntityData.defineId(FingerBearer.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Float> WHOLE = SynchedEntityData.defineId(FingerBearer.class, EntityDataSerializers.FLOAT);
    /** How long it stands dead still before it isn't there (ticks). */
    public static final int STILL = 6, AGAIN = 3;
    private static final EntityDataAccessor<Integer> GONE = SynchedEntityData.defineId(FingerBearer.class, EntityDataSerializers.INT);

    /** Whom it is here for, when that is one person; else whoever is nearest. */
    @Nullable private LivingEntity only;
    private int left = 40, did, way = 1;
    private Spot spot = Spot.BEHIND;
    /** What it does when it gets there; null if that is up to where it is. */
    @Nullable private Mood then;
    private final Reads reads = new Reads();
    /** How long yet it just stands there, whatever you do; till it can slip another one; till it bothers to be somewhere else about a move of yours again; till it can be made to reel again. */
    private int rest, slipIn, dodgeIn, reelIn, severIn, burstIn;
    /** Whom it has by the collar, and which way. */
    @Nullable private LivingEntity held;
    /** Until it will have anybody up by the arm again. */
    private int catchIn;
    /** Whom it is making look at it, how much of them there was when that began, and until it will do that again for less than a punch. */
    @Nullable private LivingEntity toy;
    private float toyHealth;
    private int toyIn;
    private Vec3 through = Vec3.ZERO;
    /** Where it is taking them. */
    private @org.jspecify.annotations.Nullable Vec3 takes;
    /** What is to be done when it has gone down, instead of it being over: then it gets up again. */
    @Nullable private Runnable beaten;
    private boolean rises;
    /** How many you have landed in a row; and how long ago the last was; how much it has had in a short time. */
    private int landed, sinceLanded;
    /** How often they have swung at it without much of a pause. */
    private int swings, sinceSwing;
    private float sore;
    /** What it did last, other than stand there. */
    private Mood last = Mood.WATCH;
    private boolean finished;
    /** It minds what you do. (Told not to, it does only what it is told.) */
    private boolean minds = true;
    /** Client: when this mood began (its own ticks). */
    public int began;

    /** Client: how long it has been at that (ticks). */
    public int into() {
        return tickCount - began;
    }
    private final Set<Entity> burnt = new HashSet<>();
    /** How many places it will be before it is behind them; and how often it will be there again when they turn round. */
    private int hops, again;
    /** How often more it looks for a way there, this time. */
    private int tries;
    /** Client: how often it has gone from one place to another with nothing in between, the last time it did, and from where. */
    public int gone, goneAt;
    public Vec3 goneFrom = Vec3.ZERO;
    private Vec3 wasAt = Vec3.ZERO;

    public FingerBearer(EntityType<? extends FingerBearer> type, Level level) {
        super(type, level);
        xpReward = 0;
        setPersistenceRequired();
    }

    public static AttributeSupplier.Builder attributes() {
        return createMobAttributes().add(Attributes.MAX_HEALTH, JJKConfig.get().progression.fingerBearerHealth).add(Attributes.MOVEMENT_SPEED, 0.3).add(Attributes.ATTACK_DAMAGE, 6)
                .add(Attributes.KNOCKBACK_RESISTANCE, 1).add(Attributes.FOLLOW_RANGE, SEES).add(Attributes.STEP_HEIGHT, 1.1);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder b) {
        super.defineSynchedData(b);
        b.define(WATCHED, 0);
        b.define(MOOD, 0);
        b.define(GONE, 0);
        b.define(AIM_X, 0f);
        b.define(AIM_Y, 0f);
        b.define(COLD, false);
        b.define(SIDE, 0);
        b.define(WHOLE, 1f);
    }

    public Mood mood() {
        return Mood.values()[Mth.clamp(entityData.get(MOOD), 0, Mood.values().length - 1)];
    }

    /** It has stopped playing. */
    public boolean cold() {
        return entityData.get(COLD);
    }

    public void setMinds(boolean m) {
        minds = m;
    }

    public void setCold(boolean c) {
        entityData.set(COLD, c);
    }

    /** Which of its clips that is, now. */
    public String clip() {
        Mood m = mood();
        return m == Mood.SLIP ? switch (entityData.get(SIDE)) { case 0 -> "slip_left"; case 1 -> "slip_right"; default -> "slip_back"; } : m.clip;
    }

    /** How much of it is left (0 to 1). */
    public float whole() {
        return entityData.get(WHOLE);
    }

    /** Whoever it has its eyes on. */
    @Nullable
    public Entity watched() {
        int id = entityData.get(WATCHED);
        return id == 0 ? null : level().getEntity(id);
    }

    public void setOnly(@Nullable LivingEntity who) {
        only = who;
    }

    /** What happens once it is beaten. {@code rises}: it doesn't come apart when it goes down but gets up again, and then that happens. */
    public void setBeaten(@Nullable Runnable then, boolean rises) {
        beaten = then;
        this.rises = rises;
    }

    /** It does this now, for so many ticks. */
    public void set(Mood m, int ticks) {
        lets();
        entityData.set(MOOD, m.ordinal());
        left = ticks;
        did = 0;
        burnt.clear();
        if (m != Mood.WATCH && m != Mood.PHASE) last = m;
    }

    private void set(Mood m) {
        set(m, m.ticks);
    }

    /** Done with that: dead still again, and for a moment nothing will make it do anything. */
    private void settle() {
        boolean c = cold();
        rest = c ? 4 + getRandom().nextInt(7) : 9 + getRandom().nextInt(14);
        set(Mood.WATCH, rest + (c ? 8 + getRandom().nextInt(14) : 26 + getRandom().nextInt(34)));
        reads.forget();
    }

    private void go(Spot where, int by, @Nullable Mood next) {
        spot = where;
        hops = by;
        then = next;
        again = where == Spot.BEHIND ? 1 + getRandom().nextInt(2) : 0;
        set(Mood.PHASE, cold() ? STILL - 2 : STILL);
    }

    /** It stands stock still a moment, and is behind whoever it is after; by way of {@code hops} places in front of them. */
    public void phase(int hops) {
        go(Spot.BEHIND, hops, null);
    }

    /** The same, but to somewhere well away from them. */
    public void away() {
        go(Spot.AWAY, 0, null);
    }

    /** The same, but it is right in front of them, and does that. */
    public void rush(Mood next) {
        go(Spot.FRONT, 0, next);
    }

    /** Its palm, with its hand held up that way. */
    public static Vec3 palm(Vec3 at, Vec3 aim) {
        Vec3 flat = aim.multiply(1, 0, 1).normalize();
        return at.add(0, 1.76, 0).add(flat.scale(0.85)).add(new Vec3(-flat.z, 0, flat.x).scale(0.28));
    }

    public Vec3 aim() {
        return Vec3.directionFromRotation(entityData.get(AIM_X), entityData.get(AIM_Y));
    }

    /** How far it gets before something is in the way. */
    public static double clear(Level level, Entity by, Vec3 from, Vec3 aim) {
        var hit = level.clip(new ClipContext(from, from.add(aim.scale(REACH)), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, by));
        return hit.getType() == HitResult.Type.MISS ? REACH : hit.getLocation().distanceTo(from);
    }

    private void blast(ServerLevel level, LivingEntity who) {
        if (did == AIMS) {
            Vec3 flat = who.position().subtract(position()), from = palm(position(), flat), d = who.position().add(0, who.getBbHeight() * 0.55, 0).subtract(from);
            entityData.set(AIM_X, (float) (-Mth.atan2(d.y, d.horizontalDistance()) * Mth.RAD_TO_DEG));
            entityData.set(AIM_Y, (float) (Mth.atan2(-d.x, d.z) * Mth.RAD_TO_DEG));
        }
        if (did < FIRES || did >= SPENT - 2) return;
        Vec3 aim = aim(), from = palm(position(), aim);
        double far = clear(level, this, from, aim);
        if (did == FIRES + 2 && far < REACH - 0.1) breaks(level, from.add(aim.scale(far + 0.4)), 1.9);
        for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, new AABB(from, from.add(aim.scale(far))).inflate(WIDE), e -> e != this && e.isAlive())) {
            Vec3 mid = e.getBoundingBox().getCenter().subtract(from);
            double along = mid.dot(aim);
            // (Narrow at its hand, and all there a few blocks on.)
            double wide = WIDE * Mth.clamp(0.3 + along / 4, 0.3, 1) + e.getBbWidth() / 2;
            if (along < 0 || along > far + 0.5 || mid.subtract(aim.scale(along)).length() > wide || !burnt.add(e)) continue;
            Vec3 way = aim.multiply(1, 0, 1).normalize();
            sends(level, e, HitResolver.resolve(Hit.builder(this, "finger_bearer_blast").type(ModDamageTypes.TECHNIQUE).damage(pulls(e, cold() ? 8 : 5)).tag(AttackTag.TECHNIQUE, AttackTag.HEAVY)
                    .knockback(Knockback.directional(way, 1.5, 0.45)).origin(from).hitstun(14).noComboScaling().build(), e), way.scale(1.5), 1.2f);
        }
    }

    /** That went in: they hang there a moment, and go. */
    private void sends(ServerLevel level, LivingEntity who, dev.rick.jjk.core.combat.HitResult went, Vec3 way, float weight) {
        var o = went.outcome();
        if (o == dev.rick.jjk.core.combat.HitResult.Outcome.HIT || o == dev.rick.jjk.core.combat.HitResult.Outcome.GUARD_BROKEN) Flung.off(level, this, who, way, weight);
        // (A guard takes the blow, and not where it takes them.)
        else if (o == dev.rick.jjk.core.combat.HitResult.Outcome.BLOCKED && weight >= 0.9f) Flung.braces(level, this, who, way, weight);
    }

    /** What is there breaks (and mends). */
    private void breaks(ServerLevel level, Vec3 at, double r) {
        Destruction.sphere(level, at, r, 6, 80, this, s -> true, Flung.SOURCE);
    }

    /** It goes on and on, and comes round after you, but no faster than you can go round it. Behind your arms you last a little longer. */
    private void pour(ServerLevel level, LivingEntity who) {
        Vec3 flat = who.position().subtract(position()).multiply(1, 0, 1), to = who.position().add(0, who.getBbHeight() * 0.55, 0);
        if (did >= AIMS - 2 && did < POURED) {
            Vec3 d = to.subtract(palm(position(), did < Mood.POUR.lands ? flat : aim()));
            float x = (float) (-Mth.atan2(d.y, d.horizontalDistance()) * Mth.RAD_TO_DEG), y = (float) (Mth.atan2(-d.x, d.z) * Mth.RAD_TO_DEG), by = did < AIMS ? 180 : did < Mood.POUR.lands ? 3 : 2.1f;
            entityData.set(AIM_X, Mth.approachDegrees(entityData.get(AIM_X), x, by));
            entityData.set(AIM_Y, Mth.approachDegrees(entityData.get(AIM_Y), y, by));
            setYRot(entityData.get(AIM_Y));
            setYBodyRot(getYRot());
            setYHeadRot(getYRot());
        }
        if (did < Mood.POUR.lands || did >= POURED) return;
        Vec3 aim = aim(), from = palm(position(), aim);
        double far = clear(level, this, from, aim);
        if (did % 7 == 3 && far < REACH - 0.1) breaks(level, from.add(aim.scale(far + 0.3)), 1.4);
        if ((did - Mood.POUR.lands) % 5 != 1) return;
        boolean last = did >= POURED - 5;
        for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, new AABB(from, from.add(aim.scale(far))).inflate(WIDE), e -> e != this && e.isAlive())) {
            Vec3 mid = e.getBoundingBox().getCenter().subtract(from);
            double along = mid.dot(aim);
            if (along < 0 || along > far + 0.5 || mid.subtract(aim.scale(along)).length() > WIDE + e.getBbWidth() / 2) continue;
            Vec3 way = aim.multiply(1, 0, 1).normalize();
            var went = HitResolver.resolve(Hit.builder(this, "finger_bearer_pour").type(ModDamageTypes.TECHNIQUE).damage(pulls(e, last ? 4 : 1.5f)).tag(AttackTag.TECHNIQUE).guardDamage(1)
                    .knockback(Knockback.directional(way, last ? 1.6 : 0.42, last ? 0.45 : 0.02)).origin(from).hitstun(last ? 14 : 4).noComboScaling().build(), e);
            if (last) sends(level, e, went, way.scale(1.6), 1.3f);
        }
    }

    /** Everybody round it, out of its way. */
    private void blows(ServerLevel level, double reach, String source, float damage, double push, double up, float weight, int guard) {
        for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, getBoundingBox().inflate(reach, 2, reach), e -> e != this && e.isAlive())) {
            Vec3 d = e.position().subtract(position()).multiply(1, 0, 1);
            if (d.length() > reach) continue;
            d = d.lengthSqr() < 0.01 ? Vec3.directionFromRotation(0, getYRot()) : d.normalize();
            sends(level, e, HitResolver.resolve(Hit.builder(this, source).type(ModDamageTypes.TECHNIQUE).damage(pulls(e, damage)).tag(AttackTag.TECHNIQUE, AttackTag.HEAVY).guardDamage(guard)
                    .knockback(Knockback.directional(d, push, up)).origin(position().add(0, 1.4, 0)).hitstun(12).noComboScaling().build(), e), d.scale(push), weight);
        }
    }

    /** It is there, all of it behind one fist; and that goes where you were. */
    private void punch(ServerLevel level, LivingEntity who) {
        if (did == THERE && who.distanceTo(this) < SEES) {
            spot = Spot.FRONT;
            moves(level, who);
        }
        if (did != Mood.PUNCH.lands) return;
        Vec3 face = Vec3.directionFromRotation(0, getYRot()), at = position().add(face.scale(1.9));
        boolean went = strikes(who, "finger_bearer_punch", 11, 2.2, 0.5, 18, 4, 0.35, 2);
        if (!went) {
            // (Into the floor, up to the elbow.)
            Flung.ground(level, this, at, face, 1.9f);
            slipIn = 40;
        } else breaks(level, at.add(face.scale(1.4)).add(0, 1.6, 0), 1.6);
    }

    /** By the collar, and into the nearest wall: nobody sees the way there. */
    private void drives(ServerLevel level, LivingEntity who) {
        Vec3 face = Vec3.directionFromRotation(0, getYRot());
        if (did == Mood.DRIVE.lands) {
            held = null;
            Vec3 to = who.position().subtract(position());
            if (to.horizontalDistance() > ARM + 0.3 || Math.abs(to.y) > 1.6 || Combat.state(who).isEvading() || !Targeting.canTarget(this, who) || to.multiply(1, 0, 1).normalize().dot(face) < 0.3) {
                left = 16;
                return;
            }
            held = who;
            Vec3 up = position().add(face.scale(1.1)).add(0, 0.7, 0);
            if (level().noCollision(who, who.getBoundingBox().move(up.subtract(who.position())))) puts(level, who, up);
            dev.rick.jjk.util.Motion.set(who, Vec3.ZERO);
            Statuses.apply(who, CombatStatus.GRABBED, MEETS - did + 1);
            Fx.sound(level, who.getEyePosition(), ModSounds.get("clash_hit"), 0.8f, 0.9f);
        }
        if (held == null || held != who || !who.isAlive()) return;
        if (did == TAKES) {
            Vec3 eye = who.position().add(0, 1, 0);
            var hit = level.clip(new ClipContext(eye, eye.add(face.scale(13)), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, this));
            boolean wall = hit.getType() != HitResult.Type.MISS;
            double far = wall ? hit.getLocation().distanceTo(eye) : 9;
            Vec3 you = null, me = null;
            for (double d = Math.max(0, far - 0.45); d >= 0 && (you == null || me == null); d -= 0.4) {
                you = room(level, who.position().add(face.scale(d)));
                me = you == null ? null : room(level, you.subtract(face.scale(1.15)));
            }
            through = wall ? face : Vec3.ZERO;
            takes = null;
            if (you == null || me == null) return;
            // (What is seen of it going takes a moment: they aren't there before it is.)
            takes = you;
            is(me, face);
        }
        if (did == MEETS - 1 && takes != null) puts(level, who, takes);
        if (did == MEETS) {
            held = null;
            Combat.state(who).remove(CombatStatus.GRABBED);
            var went = HitResolver.resolve(Hit.builder(this, "finger_bearer_drive").damage(pulls(who, 8)).tag(AttackTag.MELEE, AttackTag.HEAVY).guardDamage(20).fx("hit_heavy", 1.3f)
                    .knockback(Knockback.HOLD).origin(position().add(0, 1.5, 0)).hitstun(20).noComboScaling().build(), who);
            if (went.outcome() != dev.rick.jjk.core.combat.HitResult.Outcome.HIT && went.outcome() != dev.rick.jjk.core.combat.HitResult.Outcome.GUARD_BROKEN) return;
            Flung.frame(who, 1.8f);
            if (through.lengthSqr() > 0) Flung.wall(level, who, who.getBoundingBox().getCenter().add(through.scale(0.9)), through, 1.8f);
            else Flung.ground(level, who, who.position(), face, 1.8f);
        }
    }

    /** Whoever it has is there now, and looks at it. */
    private void puts(ServerLevel level, LivingEntity who, Vec3 to) {
        if (who instanceof net.minecraft.server.level.ServerPlayer p) p.teleportTo(level, to.x, to.y, to.z, Set.of(), getYRot() + 180, -12, true);
        else who.setPos(to);
    }

    /** It is there now, and faces that way. */
    private void is(Vec3 to, Vec3 face) {
        setDeltaMovement(Vec3.ZERO);
        setPos(to);
        setYRot((float) (Mth.atan2(-face.x, face.z) * Mth.RAD_TO_DEG));
        setYBodyRot(getYRot());
        setYHeadRot(getYRot());
        entityData.set(GONE, entityData.get(GONE) + 1);
    }

    /** It goes to where it means to be ({@link #spot}); false if there is no getting there. */
    private boolean moves(ServerLevel level, LivingEntity who) {
        Vec3 from = who.position(), look = Vec3.directionFromRotation(0, who.getYHeadRot());
        Vec3 to = null;
        tries = 3;
        if (spot == Spot.FRONT) {
            // (Ahead of them, if they are on the run: they all but walk into it.)
            Vec3 way = reads.going.length() > 0.08 ? reads.going.normalize() : look;
            double by = reads.going.length() > 0.08 ? 2.3 : 1.7;
            for (int i = 0; i < 9 && to == null; i++) to = reach(level, from.add(way.yRot((i % 2 == 0 ? 1 : -1) * ((i + 1) / 2) * 18 * Mth.DEG_TO_RAD).scale(by)));
        } else if (spot == Spot.AWAY) {
            // (In front of them, where they can see it.)
            for (int i = 0; i < 12 && to == null; i++) to = reach(level, from.add(look.yRot((getRandom().nextFloat() - 0.5f) * (60 + 20 * i) * Mth.DEG_TO_RAD).scale(11 - 0.6 * i)));
        } else if (hops > 0) {
            Vec3 d = position().subtract(from).multiply(1, 0, 1);
            double far = Math.max(NEAR + 0.8, d.length() * 0.55);
            d = d.lengthSqr() < 0.01 ? look : d.normalize();
            way = -way;
            for (float a = 50; a >= 20 && to == null; a -= 10) to = reach(level, from.add(d.yRot(way * a * Mth.DEG_TO_RAD).scale(far)));
        } else {
            for (int i = 0; i < 9 && to == null; i++) to = reach(level, from.add(look.yRot((i % 2 == 0 ? 1 : -1) * ((i + 1) / 2) * 20 * Mth.DEG_TO_RAD).scale(-NEAR)));
        }
        if (to != null) is(to, from.subtract(to));
        return to != null;
    }

    /** One of those places, and on to the next. */
    private void hop(ServerLevel level, LivingEntity who) {
        boolean went = moves(level, who);
        if (spot == Spot.BEHIND && hops-- > 0) set(Mood.PHASE, AGAIN);
        else if (then != null && (went || distanceTo(who) < ARM)) {
            Mood m = then;
            then = null;
            set(m);
        } else if (spot != Spot.BEHIND || !went) settle();
        else if (cold()) set(Mood.SWAT);
        else set(Mood.LOOM, 46 + getRandom().nextInt(20));
    }

    /** Somewhere to stand there that it can get to: it is quick, but it doesn't go through things. */
    @Nullable
    private Vec3 reach(ServerLevel level, Vec3 at) {
        Vec3 p = tries <= 0 ? null : room(level, at);
        if (p == null || Route.find(level, Route.between(level, this, position(), p), position(), p) != null) return p;
        tries--;
        return null;
    }

    /** Somewhere to stand, there or a step up or down; null if there isn't. */
    @Nullable
    private Vec3 room(ServerLevel level, Vec3 at) {
        for (double y : new double[] {0, 0.5, 1, -0.5, -1, -2}) {
            Vec3 p = at.add(0, y, 0);
            var box = getDimensions(getPose()).makeBoundingBox(p).deflate(0.05, 0, 0.05).move(0, 0.01, 0);
            if (level.noCollision(this, box) && !level.noCollision(this, box.move(0, -0.55, 0))) return p;
        }
        return null;
    }

    @Override
    public void onSyncedDataUpdated(EntityDataAccessor<?> key) {
        super.onSyncedDataUpdated(key);
        if (MOOD.equals(key)) began = tickCount;
        if (!GONE.equals(key) || !level().isClientSide() || tickCount == 0) return;
        // (There is no way in between: it doesn't glide there.)
        var glide = getInterpolation();
        if (glide.hasActiveInterpolation()) {
            setPos(glide.target().position());
            glide.cancel();
        }
        setOldPosAndRot();
        gone++;
        goneAt = tickCount;
        goneFrom = wasAt;
    }

    @Override
    public void tick() {
        super.tick();
        wasAt = position();
    }

    @Override
    protected void customServerAiStep(ServerLevel level) {
        super.customServerAiStep(level);
        LivingEntity who = only != null ? only : level.getNearestPlayer(this, SEES);
        if (who != null && (!who.isAlive() || who.level() != level || who.distanceTo(this) > SEES)) who = null;
        entityData.set(WATCHED, who == null ? 0 : who.getId());
        entityData.set(WHOLE, getHealth() / getMaxHealth());
        Vec3 to = who == null ? Vec3.ZERO : who.position().subtract(position()).multiply(1, 0, 1);
        double far = to.length();
        left--;
        did++;
        rest--;
        slipIn--;
        if (catchIn > 0) catchIn--;
        if (toyIn > 0) toyIn--;
        dodgeIn--;
        reelIn--;
        severIn--;
        burstIn--;
        sore = Math.max(0, sore - 0.35f);
        if (++sinceLanded > 30) landed = 0;
        if (++sinceSwing > 50) swings = 0;
        if (who != null) reads.look(this, who);
        Mood m = mood();
        if (m == Mood.DOWN) {
            if (left <= 0 && !finished) {
                if (beaten != null && rises) {
                    setHealth(getMaxHealth());
                    set(Mood.RISE);
                } else {
                    end(level, who);
                    if (beaten != null) beaten.run();
                }
            }
        } else if (m == Mood.RISE) {
            if (left <= 0 && beaten != null) {
                Runnable b = beaten;
                beaten = null;
                finished = true;
                b.run();
            }
        } else if (m == Mood.TURN) {
            if (did == 50) {
                setCold(true);
                // (From here on it can kill them: that starts with all of them, whatever was left when it was still a game.)
                if (who != null) who.setHealth(Math.max(who.getHealth(), who.getMaxHealth()));
            }
            if (left <= 0) {
                // (And that is the first you hear of the new one.)
                if (who != null) go(Spot.BEHIND, 1, Mood.SWAT);
                else settle();
            }
        } else if (who == null) {
            if (m != Mood.WATCH || left <= 0) set(Mood.WATCH, 30);
        } else if (m == Mood.PHASE) {
            if (left <= 0) hop(level, who);
        } else if (toys(who, m, far) || !(minds && m.idle() && answers(level, who, far))) {
            if (left <= 0) {
                if (!minds) set(Mood.WATCH);
                else if (m == Mood.WATCH) bored(far);
                else if (m == Mood.LOOM) {
                    if (far < NEAR + 1) set(Mood.STOP);
                    else settle();
                } else if (m == Mood.REEL && !cold()) set(Mood.LAUGH);
                else settle();
            } else if (m == Mood.BLAST) blast(level, who);
            else if (m == Mood.POUR) pour(level, who);
            else if (m == Mood.PUNCH) punch(level, who);
            else if (m == Mood.DRIVE) drives(level, who);
            else if (m.lands > 0) lands(level, who, m);
        }
        m = mood();
        boolean strolls = m == Mood.STROLL && far > 3;
        if (m == Mood.STROLL && !strolls) left = Math.min(left, 2);
        // (A blow that makes it reel moves it; nothing else does.)
        if (m != Mood.REEL || did > 6) {
            // (The last half a step into a blow: that it takes all at once.)
            boolean lunges = did <= 3 && far > 1.6 && far < ARM + 0.8 && (m == Mood.STOP || m == Mood.JAB || m == Mood.SWAT || m == Mood.POKE || m == Mood.CATCH || m == Mood.SEVER || m == Mood.DRIVE);
            Vec3 go = strolls ? to.scale(STROLLS / far) : lunges ? to.scale((far - 1.5) / (4 - did) / far) : Vec3.ZERO;
            setDeltaMovement(go.x, getDeltaMovement().y, go.z);
        }
        if (far > 0.01 && turns(m)) {
            float yaw = (float) (Mth.atan2(-to.x, to.z) * Mth.RAD_TO_DEG);
            setYRot(Mth.approachDegrees(getYRot(), yaw, 12));
            setYBodyRot(getYRot());
            setYHeadRot(getYRot());
        }
    }

    /** Once a blow is on its way it goes where it was going: that is how you get out of it. */
    private boolean turns(Mood m) {
        return switch (m) {
            case BLAST -> did < AIMS;
            // (That is the Bout's to say.)
            case ARRIVE -> false;
            case JAB, SWAT -> did < m.lands - 3;
            case SEVER -> did < 6;
            case DRIVE -> did < Mood.DRIVE.lands - 2;
            case CATCH -> did < 4;
            case PUNCH -> did < THERE;
            case POUR -> did < AIMS - 2;
            case REEL, TURN, DOWN, RISE -> false;
            default -> true;
        };
    }

    // ---------------------------------------------------------------- what you do, and what it does about it

    /** Whether it did anything about what they are up to. */
    private boolean answers(ServerLevel level, LivingEntity who, double far) {
        boolean c = cold(), chance = getRandom().nextBoolean();
        // A punch: it isn't there. That is good for one; the next one is yours. (More than a few of those, and it has you by the wrist.)
        if (reads.swung && reads.sees && far < CLOSE) {
            swings++;
            sinceSwing = 0;
            // (Hemmed in, it has had enough of that.)
            if (c && burstIn <= 0 && (sinceLanded < 24 && landed >= 2 || crowded(level))) {
                burstIn = 170;
                return does(Mood.BURST);
            }
            if (swings > 2 && severIn <= 0 && far < 3.6 && getRandom().nextInt(10) < (c ? 5 : 2)) {
                severIn = c ? 150 : 260;
                slipIn = 24;
                Statuses.apply(this, CombatStatus.EVADING, Mood.SEVER.lands);
                return does(Mood.SEVER);
            }
            if (landed >= (c ? 4 : 3) && far < 3.4 && slipIn < 12 && caught(level, who)) return true;
            return slip(who);
        }
        // (You are behind its arms wide, its finger up, its hand out: that it finishes, unless you hit it.)
        if (mood() == Mood.LOOM) {
            boolean seen = far < NEAR + 1 && reads.sees;
            if (seen && again > 0 && did > 4) {
                again--;
                hops = 0;
                spot = Spot.BEHIND;
                then = null;
                set(Mood.PHASE, AGAIN);
                return true;
            }
            if (far > NEAR + 2) left = Math.min(left, 4);
            return false;
        }
        if (rest > 0 || mood() != Mood.WATCH && mood() != Mood.STROLL) return false;
        // A move of theirs: now and then it is simply behind them, before that has got anywhere.
        if (reads.cast && dodgeIn <= 0 && (c || chance)) {
            dodgeIn = c ? 70 : 120;
            go(Spot.BEHIND, 0, c ? Mood.SWAT : null);
            return true;
        }
        if (reads.swung && reads.sees && far < 9) return does(c ? Mood.BLAST : Mood.WAG);
        // Off? It is there already.
        if (reads.runs > 9 && far > 5) {
            rush(c ? another(Mood.DRIVE, Mood.SWAT, Mood.JAB) : Mood.STOP);
            return true;
        }
        if (reads.back > 20) {
            phase(c ? 1 : 0);
            return true;
        }
        if (reads.guards > (c ? 7 : 12)) {
            if (far < ARM) return does(c ? Mood.SWAT : Mood.POKE);
            if (reads.guards > (c ? 16 : 34)) return does(c ? another(Mood.POUR, Mood.PUNCH) : last == Mood.BECKON ? Mood.BLAST : Mood.BECKON);
        }
        if (reads.eats > 8) {
            if (c) rush(Mood.SWAT);
            else return does(far < ARM ? Mood.PEER : Mood.WAG);
            return true;
        }
        if (reads.crouches > 12 && far < 5 && last != Mood.PEER && !c) return does(Mood.PEER);
        if (far < ARM && !c && who.getHealth() < who.getMaxHealth() * 0.3f && last != Mood.PEER) return does(Mood.PEER);
        // Just standing there? It can do that better than you; and then it can't be bothered to wait.
        if (reads.stands > (c ? 22 : 55)) {
            if (c) return does(far > ARM + 1 ? another(Mood.POUR, Mood.PUNCH, Mood.BLAST) : another(Mood.JAB, Mood.DRIVE, Mood.PUNCH));
            return does(far < ARM ? last == Mood.STOP ? Mood.TAUNT : Mood.STOP : last == Mood.BECKON ? Mood.TAUNT : last == Mood.TAUNT ? Mood.BLAST : Mood.BECKON);
        }
        return false;
    }

    /** More than one of them, and all of them near. */
    private boolean crowded(ServerLevel level) {
        return level.getEntitiesOfClass(net.minecraft.world.entity.player.Player.class, getBoundingBox().inflate(3.2, 1, 3.2), p -> p.isAlive() && !p.isSpectator()).size() > 1;
    }

    /** One of those, and not what it did last. */
    private Mood another(Mood... of) {
        int i = getRandom().nextInt(of.length);
        return of[i] != last ? of[i] : of[(i + 1) % of.length];
    }

    private boolean does(Mood m) {
        set(m);
        return true;
    }

    /** They have given it nothing to go on for a while. */
    private void bored(double far) {
        int k = getRandom().nextInt(100);
        boolean c = cold();
        if (far < ARM) {
            if (c) set(another(Mood.SWAT, Mood.JAB, Mood.DRIVE, Mood.PUNCH));
            else if (k < 40 && last != Mood.STOP) set(Mood.STOP);
            else if (k < 65 && last != Mood.TAUNT) set(Mood.TAUNT);
            else away();
        } else if (c) {
            if (k < 45) set(another(Mood.BLAST, Mood.POUR, Mood.PUNCH));
            else if (k < 72) go(Spot.BEHIND, whole() < OPENS ? 3 : 1, another(Mood.SWAT, Mood.JAB));
            else rush(another(Mood.DRIVE, Mood.JAB, Mood.SWAT));
        } else if (last != Mood.BLAST && k < 42) set(Mood.BLAST);
        else if (far > 5 && last != Mood.STROLL && k < 72) set(Mood.STROLL, 50 + getRandom().nextInt(50));
        else if (last != Mood.TAUNT && k < 86) set(Mood.TAUNT);
        else phase(getRandom().nextInt(2));
    }

    /** It leans out of the way of that, if it can. */
    private boolean slip(LivingEntity who) {
        if (slipIn > 0) return false;
        slipIn = cold() ? 22 : 30;
        entityData.set(SIDE, getRandom().nextInt(3));
        set(Mood.SLIP);
        Statuses.apply(this, CombatStatus.EVADING, 6);
        return true;
    }

    private boolean caught(ServerLevel level, LivingEntity who) {
        if (catchIn > 0 || Combat.state(who).isEvading() || !Targeting.canTarget(this, who)) return false;
        landed = 0;
        slipIn = Mood.CATCH.ticks + 10;
        catchIn = 260;
        set(Mood.CATCH);
        Statuses.apply(this, CombatStatus.EVADING, 6);
        return true;
    }

    /** Where whoever it has by the fist is, that long into it (ticks). */
    public Vec3 hangs(float t) {
        Vec3 face = Vec3.directionFromRotation(0, getYRot()), right = new Vec3(-face.z, 0, face.x);
        float up = Mth.clamp((t - LIFTS) / (UP - LIFTS), 0, 1);
        up = up * up * (3 - 2 * up);
        // (One good shake, as you would a thing to see whether it still does anything.)
        float k = t - SHAKES;
        double shake = k < 0 || k > 6 ? 0 : 0.14 * Math.sin(k * Math.PI * 0.66) * (1 - k / 6);
        return position().add(face.scale(Mth.lerp(up, 1.1, HANGS_AWAY))).add(right.scale(HANGS_SIDE * up + shake)).add(0, HANGS_UP * up + Math.abs(shake) * 0.4, 0);
    }

    /** By the fist, up off the floor, in front of its face. Nothing they do about it makes any difference; somebody else might. */
    private void dangles(ServerLevel level, LivingEntity who) {
        if (did == 1) {
            if (who.distanceTo(this) > 5 || Combat.state(who).isEvading() || !Targeting.canTarget(this, who)) return;
            held = who;
        }
        if (held == null) return;
        if (held != who || !who.isAlive() || who.distanceTo(this) > 5 || Combat.state(who).isEvading()) {
            lets();
            settle();
            return;
        }
        if (did >= DROPS) {
            lets();
            return;
        }
        Statuses.apply(who, CombatStatus.GRABBED, DROPS - did + 4);
        // (The first time, they see it from where it can be seen.)
        if (did == 1 && !knows(who, Mood.CATCH)) Statuses.apply(who, CombatStatus.TOYED, DROPS - did + 4);
        if (did == SHAKES) known(who, Mood.CATCH);
        Vec3 to = hangs(did);
        if (did >= LIFTS) Statuses.apply(who, CombatStatus.DANGLING, DROPS - did + 4);
        if (did == LIFTS && who instanceof net.minecraft.server.level.ServerPlayer p)
            // (Whatever they were looking at, it is this now.)
            p.teleportTo(level, p.getX(), p.getY(), p.getZ(), Set.of(), getYRot() + 180, -4, true);
        who.resetFallDistance();
        // (A player's own game keeps them there, so that nothing about it lags: client/bearer/BearerCamera. This only sees to it that it does.)
        if (who instanceof net.minecraft.world.entity.player.Player) {
            if (did > LIFTS && did % 5 == 0 && who.position().distanceTo(to) > 1.2) who.teleportTo(to.x, to.y, to.z);
            return;
        }
        who.setDeltaMovement(Vec3.ZERO);
        who.move(net.minecraft.world.entity.MoverType.SELF, to.subtract(who.position()));
    }

    /** From when until when in it you are made to see what it is doing to you; null for what is no game. */
    @Nullable
    private static int[] shows(Mood m) {
        return switch (m) {
            case STOP -> new int[] {4, 33};
            case POKE -> new int[] {3, 18};
            case LOOM -> new int[] {3, 34};
            case PEER -> new int[] {4, 38};
            case WAG -> new int[] {4, 29};
            case BECKON -> new int[] {5, 34};
            case TAUNT -> new int[] {5, 48};
            default -> null;
        };
    }

    /**
     * As long as it is only playing it wants you to know that: for a moment you can't move, and you don't get to look where you like either
     * (client/bearer/BearerCamera). What it does up close it always shows you; the rest now and then. Anybody else hurting you ends it.
     */
    private boolean toys(LivingEntity who, Mood m, double far) {
        int[] w = shows(m);
        if (w == null || cold()) return false;
        if (did == w[0] && toy == null) {
            boolean close = m == Mood.STOP || m == Mood.POKE;
            Vec3 face = Vec3.directionFromRotation(0, getYRot()), to = who.position().subtract(position()).multiply(1, 0, 1);
            if (close ? far > ARM || to.normalize().dot(face) < 0.5 : toyIn > 0 || far > 12) return false;
            if (!who.isAlive() || Combat.state(who).isEvading() || !Targeting.canTarget(this, who) || !hasLineOfSight(who)) return false;
            toy = who;
            toyHealth = who.getHealth();
            // (Once they have seen it, it is only a taunt: they can look where they like, and do something about it.)
            if (knows(who, m)) {
                toy = null;
                return false;
            }
            toyIn = 220;
        }
        if (toy == null) return false;
        if (toy != who || did >= w[1] || who.getHealth() < toyHealth || far > 14) {
            unhand();
            return false;
        }
        if (did == w[0] + 10) known(who, m);
        // (All of it at once: said again and again, there is a moment between on their side when it is over.)
        Statuses.apply(who, CombatStatus.TOYED, w[1] - did + 4);
        // (Behind your guard you stay behind your guard.)
        if (m != Mood.POKE) Statuses.apply(who, CombatStatus.DREAD, w[1] - did + 4);
        return true;
    }

    /** Whether it has had their eyes for that before. */
    private static boolean knows(LivingEntity who, Mood m) {
        return who.getAttachedOrElse(dev.rick.jjk.registry.ModAttachments.TAUNTED, List.of()).contains(m.clip);
    }

    private static void known(LivingEntity who, Mood m) {
        if (!(who instanceof net.minecraft.world.entity.player.Player) || knows(who, m)) return;
        List<String> all = new ArrayList<>(who.getAttachedOrElse(dev.rick.jjk.registry.ModAttachments.TAUNTED, List.of()));
        all.add(m.clip);
        who.setAttached(dev.rick.jjk.registry.ModAttachments.TAUNTED, List.copyOf(all));
    }

    private void unhand() {
        if (toy == null) return;
        Statuses.remove(toy, CombatStatus.TOYED);
        Statuses.remove(toy, CombatStatus.DREAD);
        toy = null;
    }

    /** It has nobody, any more. */
    private void lets() {
        unhand();
        LivingEntity who = held;
        held = null;
        if (who == null) return;
        Statuses.remove(who, CombatStatus.GRABBED);
        Statuses.remove(who, CombatStatus.DANGLING);
        Statuses.remove(who, CombatStatus.TOYED);
        if (who.isAlive()) dev.rick.jjk.util.Motion.set(who, Vec3.ZERO);
    }

    /** What is left of a blow, as long as it is only playing: it never takes the last of you. */
    float pulls(LivingEntity who, float damage) {
        damage *= JJKConfig.get().progression.fingerBearerDamage;
        return cold() ? damage * JJKConfig.get().progression.fingerBearerSeriousDamage : Math.max(0, Math.min(damage, who.getHealth() - who.getMaxHealth() * 0.15f));
    }

    private void lands(ServerLevel level, LivingEntity who, Mood m) {
        boolean c = cold();
        if (m == Mood.CATCH) {
            dangles(level, who);
            if (mood() == m && did == m.lands && who.distanceTo(this) < ARM) strikes(who, "finger_bearer_shove", c ? 6 : 2, c ? 1.8 : 1.4, 0.34, 14, 1, -1, c ? 1.4f : 1.05f);
            return;
        }
        // (It taps: nothing, but you feel it.)
        if (m == Mood.POKE && (did == 7 || did == 12) && who.distanceTo(this) < ARM && reads.sees) {
            Fx.sound(level, who.getEyePosition(), ModSounds.get("block"), 0.5f, did == 7 ? 1.7f : 1.9f);
            return;
        }
        if (did != m.lands) return;
        switch (m) {
            case POKE -> strikes(who, "finger_bearer_flick", 1, 1.3, 0.42, 8, 20, 0.5, 0.6f);
            case STOP -> strikes(who, "finger_bearer_flick", 1, 1.2, 0.42, 8, 1, 0.5, 0.6f);
            case JAB -> strikes(who, "finger_bearer_jab", c ? 5 : 3, 1.25, 0.42, 10, 1, 0.75, c ? 1.1f : 0.9f);
            case SWAT -> strikes(who, "finger_bearer_swat", c ? 7 : 3, c ? 1.8 : 1.4, 0.5, 14, 2, 0.1, c ? 1.4f : 1.1f);
            case LAUGH -> blows(level, LAUGHS, "finger_bearer_laugh", 1, 1.35, 0.45, 0.7f, 1);
            case BURST -> {
                blows(level, BURSTS, "finger_bearer_burst", 9, 2.0, 0.6, 1.6f, 20);
                Flung.ground(level, this, position(), Vec3.ZERO, 2.1f);
            }
            case SEVER -> severs(who);
            default -> {}
        }
    }

    /** That, to them, if they are within its reach and not further round from where it faces than that ({@code dot}). */
    private boolean strikes(LivingEntity who, String source, float damage, double push, double up, int stun, int guard, double dot, float weight) {
        Vec3 to = who.position().subtract(position()), flat = to.multiply(1, 0, 1), face = Vec3.directionFromRotation(0, getYRot());
        if (flat.length() > ARM + (dot < 0 ? 2 : 0) || Math.abs(to.y) > 2 || flat.normalize().dot(face) < dot) return false;
        Vec3 way = flat.lengthSqr() < 0.01 ? face : flat.normalize();
        var went = HitResolver.resolve(Hit.builder(this, source).damage(pulls(who, damage)).tag(AttackTag.MELEE).guardDamage(guard).fx(damage > 2 ? "hit_heavy" : "hit_light", 1)
                .knockback(Knockback.directional(way, push, up)).origin(position().add(0, 1.5, 0)).hitstun(stun).noComboScaling().build(), who);
        sends((ServerLevel) level(), who, went, way.scale(push), weight);
        return went.outcome() != dev.rick.jjk.core.combat.HitResult.Outcome.NEGATED && went.outcome() != dev.rick.jjk.core.combat.HitResult.Outcome.INVALID;
    }

    /** Nobody saw it do that. It doesn't knock you anywhere; your hand just isn't any use to you for a while. */
    private void severs(LivingEntity who) {
        Vec3 to = who.position().subtract(position()), flat = to.multiply(1, 0, 1);
        if (flat.length() > ARM + 0.9 || Math.abs(to.y) > 2 || flat.normalize().dot(Vec3.directionFromRotation(0, getYRot())) < 0.5) return;
        var went = HitResolver.resolve(Hit.builder(this, "finger_bearer_sever").damage(pulls(who, cold() ? 4 : 1)).tag(AttackTag.MELEE).guardDamage(1).fx("hit_light", 1)
                .knockback(Knockback.NONE).origin(position().add(0, 1.5, 0)).hitstun(6).noComboScaling().build(), who);
        if (went.outcome() != dev.rick.jjk.core.combat.HitResult.Outcome.HIT) return;
        Flung.frame(who, 0.8f);
        Statuses.apply(who, CombatStatus.NUMB, cold() ? 50 : 32);
        Fx.play((ServerLevel) level(), "bearer_sever", who.getEyePosition(), Vec3.directionFromRotation(0, getYRot()), 1, who.getId());
    }

    // ---------------------------------------------------------------- what you do to it

    @Override
    public boolean hurtServer(ServerLevel level, DamageSource source, float amount) {
        boolean past = source.is(DamageTypeTags.BYPASSES_INVULNERABILITY);
        Mood m = mood();
        if (past) return super.hurtServer(level, source, amount);
        if (m == Mood.DOWN || m == Mood.RISE || finished) return false;
        Entity by = source.getEntity();
        // (A plain hand or sword swung at it: that it slips like any other.)
        if (by instanceof LivingEntity e && source.getDirectEntity() == by && !ModDamageTypes.isOurs(source) && e.distanceTo(this) < CLOSE + 1) {
            if (m == Mood.SLIP && did < 7 || m == Mood.CATCH && did < 5 || m == Mood.SEVER && did < Mood.SEVER.lands) return false;
            if (minds && m.idle() && slip(e)) return false;
        }
        if (m == Mood.TURN) amount *= 0.25f;
        boolean fatal = amount >= getHealth();
        if (fatal) amount = Math.max(0.01f, getHealth() - 1);
        if (!super.hurtServer(level, source, amount)) return false;
        told(level, source, by, amount);
        if (fatal) {
            setHealth(1);
            set(Mood.DOWN);
            return true;
        }
        sore += amount;
        landed++;
        sinceLanded = 0;
        boolean turn = !cold() && m != Mood.TURN && getHealth() <= getMaxHealth() * TURNS;
        if (turn) set(Mood.TURN);
        else if (m != Mood.TURN && !(m == Mood.DRIVE && held != null) && reelIn <= 0 && (sore > 30 || amount >= 16)) {
            reelIn = 110;
            sore = 0;
            slipIn = Math.max(slipIn, 24);
            set(Mood.REEL);
        } else if (m == Mood.WATCH || m == Mood.STROLL) rest = Math.max(rest, 5);
        return true;
    }

    /** Where that went in and which way it was going, for everybody to see what came off. */
    private void told(ServerLevel level, DamageSource source, @Nullable Entity by, float amount) {
        Vec3 mid = position().add(0, 1.3, 0), at, dir;
        Entity from = source.getDirectEntity();
        if (by instanceof LivingEntity e && (from == null || from == by)) {
            // (Along where they were looking, as near the middle of it as that comes.)
            dir = e.getLookAngle();
            Vec3 eye = e.getEyePosition();
            Vec3 flat = mid.subtract(eye).multiply(1, 0, 1);
            double run = Math.max(0.3, dir.horizontalDistance());
            at = eye.add(dir.scale(Math.min(flat.length() / run, flat.length() * 2)));
            // (Wherever they were really looking, it was hit somewhere.)
            Vec3 off = at.subtract(mid).multiply(1, 0, 1);
            if (off.length() > 0.3) at = at.subtract(off.scale(1 - 0.3 / off.length()));
            if (flat.length() > 0.1) dir = dir.scale(0.4).add(flat.normalize().scale(0.6));
        } else {
            Vec3 o = from != null ? from.position() : source.getSourcePosition() != null ? source.getSourcePosition() : mid.add(0, 0, 1);
            at = new Vec3(mid.x, o.y, mid.z);
            dir = mid.subtract(o);
        }
        at = new Vec3(at.x, Mth.clamp(at.y, getY() + 0.25, getY() + 2.15), at.z);
        Fx.play(level, "bearer_hurt", at, dir.lengthSqr() < 1e-6 ? new Vec3(0, 0, 1) : dir.normalize(), amount, getId());
    }

    /** That was it. */
    private void end(ServerLevel level, @Nullable LivingEntity who) {
        finished = true;
        Fx.play(level, "bearer_ends", position(), Vec3.ZERO, 1, getId());
        var s = who == null ? damageSources().genericKill() : ModDamageTypes.source(level, ModDamageTypes.MELEE, who, who);
        setHealth(0);
        die(s);
        remove(RemovalReason.KILLED);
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
