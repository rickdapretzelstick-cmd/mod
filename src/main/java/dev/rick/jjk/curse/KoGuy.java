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
import net.minecraft.core.Direction;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.InterpolationHandler;
import net.minecraft.world.entity.LinearInterpolationHandler;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult.Type;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

/**
 * Ko-Guy, the grasshopper curse Yuji meets first in Shibuya (docs/CURSES.md). He is never still: he springs from floor to wall to ceiling
 * and comes at you teeth first; up close there are four arms to your two; from further off he spits. And he is so very clever: it is
 * his cleverness that undoes him. His teeth stick in whatever you aren't in front of any more; his tail, that was to get you from behind,
 * sticks in the floor, and comes off; and when he stops to tell you how clever he is you can hit him in the mouth.
 *
 * <p>How he moves, down to his weight, is the client's ({@code client/curse/KoBody}): here is only where he is and what he is at.
 */
public class KoGuy extends PathfinderMob implements Enemy, Curse {
    /** What he is at; how long that takes; and when in it something lands (ticks). */
    public enum Mood {
        WATCH(12, 0),
        /** Round you, sideways, looking for a way in. */
        STALK(36, 0),
        /** Down on his haunches: he is about to go. */
        CROUCH(10, 0), LEAP(10, 0),
        /** On a wall, or under a ceiling. */
        CLING(11, 0),
        /** On his wings, such as they are: up, and round over your head, sinking and catching himself. */
        FLUTTER(90, 0),
        /** And now at you, teeth first. */
        POUNCE(9, 0),
        /** He has you. */
        BITE(27, 19),
        /** He hasn't: his teeth are in the floor, or the wall, and won't come out. */
        STUCK(50, 0), SKID(14, 0),
        FLURRY(46, 33), SPIT(34, 14),
        /** "What's that behind you?" */
        SLY(46, 30),
        /** His tail is in the floor. */
        TAIL(50, 0),
        BRAG(58, 0),
        /** Both hands over his mouth. */
        SHH(32, 0),
        REEL(24, 0),
        /** Swatted out of the air. */
        FALL(70, 0),
        /** It stops being funny. */
        TURN(56, 30), MAIMED(44, 0), DOWN(64, 0);

        public final int ticks, lands;

        Mood(int ticks, int lands) {
            this.ticks = ticks;
            this.lands = lands;
        }

        /** In one go, from here to there. */
        public boolean flies() {
            return this == LEAP || this == POUNCE;
        }

        /** Not on the ground, whatever he is holding on to. */
        public boolean up() {
            return flies() || this == CLING || this == FLUTTER;
        }

        /** Nothing he can do about anything just now. */
        public boolean open() {
            return this == STUCK || this == TAIL || this == SHH || this == REEL || this == FALL || this == MAIMED;
        }
    }

    /** What he says; each list for a time of its own. (Ours, not the show's.) */
    public static final String[] LINES = {
            /* 0 */ "Oh! Somebody! I knew you would come. I know everything.", "You look like a two-arm. I am a four-arm. Do you see where this is going?",
            /* 2 */ "I planned all of this. By myself. In my head.", "You are wondering how I got so clever. Everybody does.", "One, two, four. Most of us can't count that far.", "I let you hit me before. To learn. I have learned.",
            /* 6 */ "Hey. What's that behind you?", "Your shoe is undone. No, really. Look.", "Wait. Truce. There is a bird.",
            /* 9 */ "Mmf! Mmmf!", "Thith ith part of the plan!", "I meant to do that!",
            /* 12 */ "...!", "(say nothing. say nothing.)",
            /* 14 */ "My tail! I was USING that!",
            /* 15 */ "No. No, no, no. I am the clever one. ME!",
            /* 16 */ "But I was... being so... clever...",
            /* 17 */ "See? Clever.", "Ha! Did you look? You looked!"};

    private static final EntityDataAccessor<Integer> WATCHED = SynchedEntityData.defineId(KoGuy.class, EntityDataSerializers.INT), MOOD = SynchedEntityData.defineId(KoGuy.class, EntityDataSerializers.INT),
            SURFACE = SynchedEntityData.defineId(KoGuy.class, EntityDataSerializers.INT), SAYS = SynchedEntityData.defineId(KoGuy.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Boolean> COLD = SynchedEntityData.defineId(KoGuy.class, EntityDataSerializers.BOOLEAN), TAILED = SynchedEntityData.defineId(KoGuy.class, EntityDataSerializers.BOOLEAN);

    public static final double SEES = 34, ARM = 3.1, STAB = 6.5;
    /** How much of his health is left when it stops being funny; how much his tail takes, once it is stuck. */
    public static final float TURNS = 0.45f, TAIL_HOLDS = 12;
    /** How far from a wall the middle of him is, and how far up him that is. */
    public static final double OFF = 0.78, MIDDLE = 1.25;

    @Nullable private LivingEntity only;
    private int left = 30, did;
    private Mood last = Mood.WATCH;
    private boolean minds = true, spoke, smug, finished;
    /** From where to where he is flying, how high over the straight line, and in how many ticks. */
    private Vec3 from = Vec3.ZERO, to = Vec3.ZERO;
    private double high;
    private int flight = 1;
    private Direction lands = Direction.UP;
    /** How many more walls before he comes for you. */
    private int bounces;
    private int way = 1, sayIn, bragIn = 200, slyIn = 120, spitIn;
    private float tailSore;
    /** How long he has been held, and how much he has had, without getting a hand free. */
    private int held, freeFor;
    /** When his wings catch him next, and when he may take to them again. */
    private int beat, wingsIn = 160;
    private float had;
    private Vec3 aim = Vec3.ZERO;
    @Nullable private LivingEntity prey, hurtBy;
    private int hurtByFor, alone;
    /** One that haunts the Hush: nobody there, and he goes. */
    private boolean haunts;
    /** Client: when this mood began (his own ticks). */
    public int began;

    private record Shot(Vec3[] at, Vec3 dir, int[] age) {}

    private final List<Shot> shots = new ArrayList<>();

    private record Puddle(Vec3 at, long until) {}

    private final List<Puddle> puddles = new ArrayList<>();

    public KoGuy(EntityType<? extends KoGuy> type, Level level) {
        super(type, level);
        xpReward = 30;
        setPersistenceRequired();
    }

    public static AttributeSupplier.Builder attributes() {
        return createMobAttributes().add(Attributes.MAX_HEALTH, JJKConfig.get().koGuy.health).add(Attributes.MOVEMENT_SPEED, 0.3).add(Attributes.ATTACK_DAMAGE, 5)
                .add(Attributes.KNOCKBACK_RESISTANCE, 0.5).add(Attributes.FOLLOW_RANGE, SEES).add(Attributes.STEP_HEIGHT, 1.1);
    }

    /** (He is where he is: three ticks late and his teeth would be in you before he was.) */
    @Override
    protected InterpolationHandler createInterpolationHandler() {
        return LinearInterpolationHandler.create(this, 1);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder b) {
        super.defineSynchedData(b);
        b.define(WATCHED, 0);
        b.define(MOOD, 0);
        b.define(SURFACE, Direction.UP.get3DDataValue());
        b.define(SAYS, -1);
        b.define(COLD, false);
        b.define(TAILED, true);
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

    /** Which way is up for him: away from what his feet are on. */
    public Direction surface() {
        return Direction.from3DDataValue(entityData.get(SURFACE));
    }

    public boolean cold() {
        return entityData.get(COLD);
    }

    public boolean tailed() {
        return entityData.get(TAILED);
    }

    /** What he is saying: the line, and every time another number (-1: nothing yet). */
    public int says() {
        return entityData.get(SAYS);
    }

    public static String line(int says) {
        return says < 0 ? "" : LINES[says % LINES.length];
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

    /** Where his feet are, standing {@code at} on something that faces {@code up}. */
    public static Vec3 feet(Vec3 at, Direction up) {
        return switch (up) {
            case UP -> at;
            case DOWN -> at.add(0, 2.52, 0);
            default -> at.add(0, MIDDLE, 0).subtract(up.getUnitVec3().scale(OFF));
        };
    }

    private void say(int from, int n) {
        if (sayIn > 0) return;
        sayIn = 50;
        int k = from + getRandom().nextInt(n), was = says();
        entityData.set(SAYS, ((was < 0 ? 0 : was / LINES.length) + 1) * LINES.length + k);
    }

    public void set(Mood m) {
        set(m, m.ticks);
    }

    public void set(Mood m, int ticks) {
        entityData.set(MOOD, m.ordinal());
        left = ticks;
        did = 0;
        if (m != Mood.WATCH && m != Mood.CROUCH && m != Mood.LEAP && m != Mood.CLING) last = m;
        setNoGravity(m.up());
        if (!m.flies() && m != Mood.CLING) entityData.set(SURFACE, Direction.UP.get3DDataValue());
    }

    private void settle() {
        set(Mood.WATCH, cold() ? 4 + getRandom().nextInt(6) : 9 + getRandom().nextInt(12));
    }

    // ---------------------------------------------------------------- his day

    /** (What goes on whether he has his wits about him or not: somebody who is stunned has no {@code customServerAiStep}.) */
    @Override
    public void tick() {
        super.tick();
        if (!(level() instanceof ServerLevel level) || !isAlive() || isNoAi()) return;
        shots(level);
        puddles(level);
        caught(level, mood());
    }

    @Override
    protected void customServerAiStep(ServerLevel level) {
        super.customServerAiStep(level);
        LivingEntity who = only != null ? only : level.getNearestPlayer(this, SEES);
        if (who != null && (!who.isAlive() || who.level() != level || who.distanceTo(this) > SEES)) who = null;
        entityData.set(WATCHED, who == null ? 0 : who.getId());
        left--;
        did++;
        sayIn--;
        bragIn--;
        slyIn--;
        spitIn--;
        wingsIn--;
        if (--hurtByFor < 0) hurtBy = null;
        Mood m = mood();
        if (m == Mood.DOWN) {
            still(0.5);
            if (left <= 0 && !finished) end(level);
            return;
        }
        if (who == null) {
            nobody(level, m);
            return;
        }
        alone = 0;
        if (!spoke && distanceTo(who) < 18) {
            spoke = true;
            say(0, 2);
        }
        switch (m) {
            case WATCH -> {
                still(0.4);
                face(who.position(), 14);
                if (left <= 0) {
                    if (minds) next(level, who);
                    else set(Mood.WATCH);
                }
            }
            case STALK -> stalk(level, who);
            case CROUCH -> {
                still(0.3);
                face(lands == Direction.UP || to.equals(Vec3.ZERO) ? who.position() : to, 20);
                if (left <= 0) go(level, who);
            }
            case LEAP, POUNCE -> fly(level, who, m);
            case FLUTTER -> flutter(level, who);
            case CLING -> {
                setDeltaMovement(Vec3.ZERO);
                setPos(to);
                face(who.position(), 30);
                if (left <= 0) go(level, who);
            }
            case BITE -> bite(level, who);
            case FLURRY -> flurry(level, who);
            case SPIT -> spit(level, who);
            case SLY -> sly(level, who);
            case BRAG -> {
                still(0.5);
                face(who.position(), 8);
                if (did == 4) say(2, 4);
                if (left <= 0) {
                    smug = true;
                    settle();
                }
            }
            case TURN -> {
                still(0.5);
                if (did == 8) {
                    sayIn = 0;
                    say(15, 1);
                }
                if (did == m.lands) {
                    setCold();
                    for (LivingEntity e : near(level, 4.5)) {
                        Vec3 d = flat(e.position().subtract(position()));
                        sends(level, e, hits(e, "ko_guy_wings", 2, d, 1.3, 0.45, 10, 1, false), d.scale(1.3), 0.9f);
                    }
                    Fx.shake(level, position(), 18, 0.7f, 12);
                }
                if (left <= 0) crouch(level, who, 2);
            }
            case FALL -> {
                landed(level);
                if (onGround()) still(0.6);
                if (left <= 0) settle();
            }
            case TAIL -> {
                still(0);
                if (did == 6) say(9, 3);
                if (left <= 0) settle();
            }
            case STUCK -> {
                still(0);
                if (did == 8) say(9, 2);
                if (left <= 0) settle();
            }
            default -> {
                still(m == Mood.SKID || m == Mood.REEL ? 0.8 : 0.5);
                if (m == Mood.SHH && did == 6) say(12, 2);
                if (left <= 0) settle();
            }
        }
    }

    private void setCold() {
        entityData.set(COLD, true);
    }

    private void still(double keeps) {
        Vec3 v = getDeltaMovement();
        setDeltaMovement(v.x * keeps, v.y, v.z * keeps);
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

    private void nobody(ServerLevel level, Mood m) {
        if (m.flies()) fly(level, null, m);
        else if (m != Mood.WATCH && left <= 0 || m == Mood.CLING || m == Mood.FLUTTER) set(Mood.WATCH, 20);
        still(0.5);
        if (haunts && ++alone > 240) discard();
    }

    /** What now? */
    private void next(ServerLevel level, LivingEntity who) {
        double far = distanceTo(who);
        boolean c = cold(), sees = hasLineOfSight(who);
        int k = getRandom().nextInt(100);
        if (bragIn <= 0 && !c && far > 3 && far < 14) {
            bragIn = 420 + getRandom().nextInt(200);
            set(Mood.BRAG);
        } else if (tailed() && slyIn <= 0 && sees && far > 2.2 && far < STAB - 0.5) {
            slyIn = c ? 160 : 240;
            set(Mood.SLY);
        } else if (wingsIn <= 0 && far < 14 && k < 60 && room(level)) {
            wingsIn = (c ? 220 : 320) + getRandom().nextInt(120);
            way = getRandom().nextBoolean() ? 1 : -1;
            beat = 9;
            set(Mood.FLUTTER, 56 + getRandom().nextInt(34));
        } else if (far < ARM + 0.6) {
            if (k < 58 && last != Mood.FLURRY || c && k < 72) set(Mood.FLURRY);
            else crouch(level, who, c ? 2 : 1);
        } else if (sees && spitIn <= 0 && far < 17 && k < 34) {
            spitIn = c ? 90 : 130;
            set(Mood.SPIT);
        } else if (far < 11 && k < 56 && last != Mood.STALK) {
            way = getRandom().nextBoolean() ? 1 : -1;
            set(Mood.STALK, 22 + getRandom().nextInt(26));
        } else crouch(level, who, (c ? 2 : 1) + getRandom().nextInt(2));
    }

    // ---------------------------------------------------------------- round and round

    private void stalk(ServerLevel level, LivingEntity who) {
        Vec3 d = who.position().subtract(position()).multiply(1, 0, 1);
        double far = Math.max(0.1, d.length());
        d = d.scale(1 / far);
        // (He changes his mind about which way, all at once.)
        if (horizontalCollision && did > 3 || getRandom().nextInt(26) == 0) way = -way;
        // As insects go: flat out, and then not at all, and then flat out.
        boolean runs = runs(did, getId());
        Vec3 go = runs ? new Vec3(-d.z, 0, d.x).scale(way).add(d.scale(Mth.clamp((far - 5.2) * 0.35, -0.8, 0.8))).normalize().scale(cold() ? 1.05 : 0.88) : Vec3.ZERO;
        Vec3 v = getDeltaMovement();
        double grip = runs ? 0.42 : 0.5;
        setDeltaMovement(Mth.lerp(grip, v.x, go.x), v.y, Mth.lerp(grip, v.z, go.z));
        face(who.position(), 16);
        if (left <= 0 || far < 2.4) {
            if (far < ARM + 0.8 && getRandom().nextBoolean()) set(Mood.FLURRY);
            else crouch(level, who, cold() ? 2 : 1);
        }
    }

    /** Whether, so far into it, he is running or standing there looking at you. */
    public static boolean runs(int did, int who) {
        int k = did + (who & 7);
        return k % 21 < 13;
    }

    // ---------------------------------------------------------------- on his wings

    /** Nothing over his head. */
    private boolean room(ServerLevel level) {
        return level.noCollision(this, getBoundingBox().move(0, 3.2, 0).inflate(0.5, 0, 0.5));
    }

    /** They were never meant to carry that much: he drops, and they catch him, and he drops. */
    private void flutter(ServerLevel level, LivingEntity who) {
        resetFallDistance();
        Vec3 d = who.position().subtract(position()), f = flat(d);
        double far = d.horizontalDistance(), over = -d.y;
        if (horizontalCollision && did > 4) way = -way;
        Vec3 go = new Vec3(-f.z, 0, f.x).scale(way * (cold() ? 0.34 : 0.27)).add(f.scale(Mth.clamp((far - 5.5) * 0.09, -0.22, 0.22))), v = getDeltaMovement();
        double y = v.y - 0.042;
        if (--beat <= 0 || over < 1.6 && v.y < 0 && beat < 6) {
            // (The harder, the lower he has got.)
            y = Mth.clamp(0.20 + (3.3 - over) * 0.13, 0.12, 0.46);
            beat = 8 + getRandom().nextInt(4);
            Fx.play(level, "ko_beat", position().add(0, 1.6, 0), new Vec3(0, -1, 0), (float) y * 3, getId());
        }
        setDeltaMovement(Mth.lerp(0.12, v.x, go.x), y, Mth.lerp(0.12, v.z, go.z));
        face(who.position(), 9);
        if (did == 30 && spitIn <= 60 && hasLineOfSight(who)) {
            // (And out of the air, too.)
            spitIn = 130;
            aim = who.position().add(0, who.getBbHeight() * 0.4, 0).subtract(mouth()).normalize();
            shots.add(new Shot(new Vec3[] {mouth()}, aim, new int[] {0}));
            Fx.play(level, "ko_spit", mouth(), aim, 1, getId());
        }
        if (left <= 8) setDeltaMovement(getDeltaMovement().multiply(0.6, 0.7, 0.6).add(0, 0.03, 0));
        if (left <= 0) {
            bounces = 0;
            go(level, who);
        }
    }

    // ---------------------------------------------------------------- off the walls

    /** Down, and off: by way of so many walls, and then at {@code who}. */
    public void springs(ServerLevel level, LivingEntity who, int walls) {
        crouch(level, who, walls);
    }

    private void crouch(ServerLevel level, LivingEntity who, int walls) {
        bounces = walls + (smug ? 1 : 0);
        smug = false;
        lands = Direction.UP;
        to = Vec3.ZERO;
        perch(level, who);
        set(Mood.CROUCH, cold() ? 7 : Mood.CROUCH.ticks);
    }

    /** Somewhere to spring to: a wall or a ceiling for choice, or else the ground off to one side of you. False if there is nowhere. */
    private boolean perch(ServerLevel level, LivingEntity who) {
        Vec3 eye = who.getEyePosition(), me = position().add(0, MIDDLE, 0);
        for (int i = 0; i < 22; i++) {
            Vec3 dir = Vec3.directionFromRotation(-(-6 + 76 * getRandom().nextFloat()), 360 * getRandom().nextFloat());
            BlockHitResult hit = level.clip(new ClipContext(eye, eye.add(dir.scale(12)), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, this));
            if (hit.getType() == Type.MISS || hit.getDirection() == Direction.UP) continue;
            Direction n = hit.getDirection();
            Vec3 p = n == Direction.DOWN ? hit.getLocation().add(0, -2.54, 0) : hit.getLocation().add(n.getUnitVec3().scale(OFF)).add(0, -MIDDLE, 0);
            if (p.distanceTo(who.position()) < 3.2 || p.distanceTo(position()) < 2.5 || !clear(level, me, p)) continue;
            to = p;
            lands = n;
            return true;
        }
        for (int i = 0; i < 12; i++) {
            Vec3 p = who.position().add(new Vec3(5 + 3 * getRandom().nextFloat(), 0, 0).yRot(Mth.TWO_PI * getRandom().nextFloat()));
            for (double y : new double[] {0, 1, -1, 2, -2, 3, -3}) {
                Vec3 q = new Vec3(p.x, Math.floor(p.y) + y, p.z);
                if (q.distanceTo(position()) < 3 || !level.noCollision(this, box(q)) || level.noCollision(this, box(q).move(0, -0.6, 0)) || !clear(level, me, q)) continue;
                to = q;
                lands = Direction.UP;
                return true;
            }
        }
        return false;
    }

    private AABB box(Vec3 at) {
        return getDimensions(getPose()).makeBoundingBox(at).deflate(0.06, 0.02, 0.06).move(0, 0.02, 0);
    }

    private boolean clear(ServerLevel level, Vec3 me, Vec3 p) {
        return level.noCollision(this, box(p)) && level.clip(new ClipContext(me, p.add(0, MIDDLE, 0), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, this)).getType() == Type.MISS;
    }

    /** He goes: to the next wall, or for you. */
    private void go(ServerLevel level, LivingEntity who) {
        from = position();
        if (bounces > 0 && (!to.equals(Vec3.ZERO) && mood() == Mood.CROUCH || perch(level, who))) {
            bounces--;
            double far = from.distanceTo(to);
            flight = Mth.clamp((int) Math.round(far / (cold() ? 1.65 : 1.35)), 4, 12);
            high = lands == Direction.UP ? 0.8 + far * 0.18 : 0.25 + far * 0.05;
            set(Mood.LEAP, flight + 2);
            entityData.set(SURFACE, lands.get3DDataValue());
            kicks(level);
            return;
        }
        // At where you are going to be; and that is that: he can't turn in the air.
        Vec3 ahead = who.position().subtract(who.xo, who.yo, who.zo).multiply(1, 0, 1);
        if (ahead.length() > 0.5) ahead = ahead.normalize().scale(0.5);
        double far = from.distanceTo(who.position());
        flight = Mth.clamp((int) Math.round(far / (cold() ? 1.5 : 1.25)), 5, 13);
        Vec3 at = who.position().add(ahead.scale(flight * 0.35));
        to = new Vec3(at.x, who.position().y, at.z);
        high = surface() == Direction.UP ? 0.7 + far * 0.12 : 0.15;
        lands = Direction.UP;
        prey = null;
        face(to, 180);
        set(Mood.POUNCE, flight + 2);
        entityData.set(SURFACE, Direction.UP.get3DDataValue());
        kicks(level);
    }

    /** (What he pushes off from feels it.) */
    private void kicks(ServerLevel level) {
        Fx.play(level, "ko_kick", position(), to.subtract(from).normalize(), flight, getId());
    }

    private void fly(ServerLevel level, @Nullable LivingEntity who, Mood m) {
        setDeltaMovement(Vec3.ZERO);
        resetFallDistance();
        double t = Math.min(1, did / (double) flight);
        // (Off like a shot, and hardly slower when he gets there.)
        double e = t * (1.25 - 0.25 * t);
        Vec3 p = from.lerp(to, e).add(0, high * 4 * e * (1 - e), 0), was = position();
        boolean blocked = t < 1 && did > 1 && !level.noCollision(this, box(p));
        if (!blocked) setPos(p);
        if (m == Mood.LEAP) {
            face(to, 30);
            if (blocked) {
                set(Mood.SKID);
                return;
            }
            if (t >= 1) {
                boolean floor = lands == Direction.UP;
                Fx.play(level, "ko_land", feet(position(), lands), lands.getUnitVec3(), 1, getId());
                set(Mood.CLING, (cold() ? 6 : Mood.CLING.ticks) + getRandom().nextInt(4));
                entityData.set(SURFACE, lands.get3DDataValue());
                if (floor) setNoGravity(false);
            }
            return;
        }
        // His teeth are well in front of him.
        Vec3 dir = to.subtract(from).normalize();
        if (who != null && did > 1) {
            AABB mouth = new AABB(was.add(0, 1.1, 0), position().add(0, 1.1, 0).add(dir.scale(0.9))).inflate(0.55, 0.8, 0.55);
            if (mouth.intersects(who.getBoundingBox()) && Targeting.canTarget(this, who)) {
                HitResult r = hits(who, "ko_guy_bite", 4, flat(dir), 0.2, 0.05, 12, 2, false);
                if (r.connected()) {
                    prey = who;
                    Blows.frame(who, 1f);
                    Statuses.apply(who, CombatStatus.GRABBED, Mood.BITE.lands + 1);
                    set(Mood.BITE);
                    Fx.play(level, "ko_bite", who.getBoundingBox().getCenter(), dir, 1.2f, who.getId());
                    return;
                }
                if (r.outcome().contacted()) {
                    // (Off your arms like off a wall.)
                    setDeltaMovement(flat(dir).scale(-0.5).add(0, 0.35, 0));
                    set(r.outcome() == HitResult.Outcome.PARRIED ? Mood.REEL : Mood.SKID, r.outcome() == HitResult.Outcome.PARRIED ? 38 : 16);
                    return;
                }
            }
        }
        if (blocked || t >= 1) {
            // Whatever is there, he has bitten it.
            Vec3 f = flat(dir), eye = position().add(0, 1.1, 0);
            BlockHitResult wall = level.clip(new ClipContext(eye, eye.add(f.scale(2.3)), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, this));
            boolean into = wall.getType() != Type.MISS;
            set(Mood.STUCK, cold() ? 42 : Mood.STUCK.ticks);
            if (into) Blows.wall(level, this, wall.getLocation(), f, 0.7f);
            else Blows.ground(level, this, position().add(f.scale(1.2)), f, 0.7f);
            setDeltaMovement(Vec3.ZERO);
            Combat.state(this).remove(CombatStatus.KNOCKDOWN);
            Fx.play(level, "ko_bite", into ? wall.getLocation() : position().add(f.scale(1.3)), dir, 1.5f, -1);
        }
    }

    /** He has you by the shoulder: he shakes you, twice, and throws away what is left. */
    private void bite(ServerLevel level, LivingEntity who) {
        still(0.3);
        LivingEntity p = prey;
        if (p == null || !p.isAlive() || p.distanceTo(this) > 4 || did > 2 && did < Mood.BITE.lands && !Combat.state(p).has(CombatStatus.GRABBED)) {
            // (You got out of it.)
            if (did < Mood.BITE.lands) set(Mood.SKID);
            else if (left <= 0) settle();
            return;
        }
        Vec3 f = facing();
        if (did == 7 || did == 13) {
            hits(p, "ko_guy_chew", 1.5f, f, 0, 0, 6, 0, true);
            Blows.frame(p, 0.5f);
            Fx.play(level, "ko_bite", p.getBoundingBox().getCenter(), f, 0.7f, p.getId());
        }
        if (did == Mood.BITE.lands) {
            Combat.state(p).remove(CombatStatus.GRABBED);
            Vec3 out = f.yRot((getRandom().nextBoolean() ? 1 : -1) * 0.5f);
            sends(level, p, hits(p, "ko_guy_throw", 2.5f, out, 1.55, 0.5, 14, 20, true), out.scale(1.55), 1.2f);
            prey = null;
            if (getRandom().nextInt(3) == 0) say(17, 1);
        }
    }

    // ---------------------------------------------------------------- four arms

    /** When each of them lands: one after the other, and then both of the big ones. */
    public static int[] punches(boolean cold) {
        return cold ? new int[] {8, 11, 14, 17, 20, 23} : new int[] {10, 15, 20, 25};
    }

    private void flurry(ServerLevel level, LivingEntity who) {
        boolean c = cold();
        int end = c ? 31 : Mood.FLURRY.lands;
        Vec3 d = who.position().subtract(position());
        // (He comes after you with them; but he turns no faster than you can go round him.)
        face(who.position(), did < 7 ? 18 : did < end - 4 ? c ? 7 : 5 : 0);
        double far = d.horizontalDistance();
        boolean steps = did > 4 && did < end - 5 && far > 1.9;
        Vec3 v = getDeltaMovement(), go = steps ? facing().scale(Math.min(c ? 0.30 : 0.24, (far - 1.8) * 0.5)) : did >= end - 3 && did <= end ? facing().scale(far > 1.7 ? 0.38 : 0.05) : Vec3.ZERO;
        setDeltaMovement(Mth.lerp(0.5, v.x, go.x), v.y, Mth.lerp(0.5, v.z, go.z));
        int[] at = punches(c);
        for (int i = 0; i < at.length; i++) if (did == at[i]) {
            HitResult r = reaches(who, ARM, 0.45) ? hits(who, "ko_guy_punch", 1.3f, facing(), 0.28, 0.02, 9, 1, false) : null;
            Fx.play(level, "ko_swing", position().add(0, 1.5, 0).add(facing()), facing(), 1, i % 4);
            if (r != null && r.outcome() == HitResult.Outcome.PARRIED) {
                set(Mood.REEL, 38);
                return;
            }
            if (r != null && r.connected()) Blows.frame(who, 0.5f);
        }
        if (did == end) {
            Fx.play(level, "ko_swing", position().add(0, 1.5, 0).add(facing()), facing(), 1.8f, 4);
            if (reaches(who, ARM + 0.3, 0.35)) {
                HitResult r = hits(who, "ko_guy_slam", 3.5f, facing(), 1.5, 0.45, 16, 3, false);
                sends(level, who, r, facing().scale(1.5), 1.3f);
                if (r.outcome() == HitResult.Outcome.PARRIED) set(Mood.REEL, 42);
            }
        }
        if (left <= (c ? 4 : 0)) settle();
    }

    private boolean reaches(LivingEntity who, double far, double dot) {
        Vec3 d = who.position().subtract(position());
        return d.horizontalDistance() < far && Math.abs(d.y) < 2.2 && (d.horizontalDistance() < 0.6 || flat(d).dot(facing()) > dot);
    }

    // ---------------------------------------------------------------- what he spits

    private void spit(ServerLevel level, LivingEntity who) {
        still(0.3);
        if (did < 10) face(who.position(), 16);
        if (did == 10) aim = who.position().add(0, who.getBbHeight() * 0.5, 0).subtract(mouth()).normalize();
        if (did == Mood.SPIT.lands || cold() && did == Mood.SPIT.lands + 5) {
            boolean second = did > Mood.SPIT.lands;
            if (second) aim = who.position().add(0, who.getBbHeight() * 0.5, 0).subtract(mouth()).normalize();
            for (int i = cold() ? -1 : 0; i <= (cold() ? 1 : 0); i++) {
                Vec3 d = aim.yRot(i * 0.24f);
                shots.add(new Shot(new Vec3[] {mouth()}, d, new int[] {0}));
                Fx.play(level, "ko_spit", mouth(), d, 1, getId());
            }
        }
        if (left <= 0) settle();
    }

    public static final double SPITS = 1.15;

    private Vec3 mouth() {
        return position().add(0, 1.75, 0).add(facing().scale(1.05));
    }

    private void shots(ServerLevel level) {
        shots.removeIf(s -> {
            Vec3 a = s.at[0], b = a.add(s.dir.scale(SPITS));
            var hit = level.clip(new ClipContext(a, b, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, this));
            boolean wall = hit.getType() != Type.MISS;
            if (wall) b = hit.getLocation();
            for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, new AABB(a, b).inflate(0.45), e -> e != this && e.isAlive() && Targeting.canTarget(this, e))) {
                HitResult r = HitResolver.resolve(Hit.builder(this, "ko_guy_spit").type(ModDamageTypes.TECHNIQUE).damage(scaled(2.5f)).tag(AttackTag.TECHNIQUE, AttackTag.PROJECTILE)
                        .knockback(Knockback.directional(flat(s.dir), 0.25, 0.05)).origin(a).hitstun(5).noComboScaling().build(), e);
                if (r.outcome() == HitResult.Outcome.WHIFF || r.outcome() == HitResult.Outcome.INVALID) continue;
                if (r.connected()) e.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, 50, 1, false, false));
                puddle(level, e.position());
                return true;
            }
            if (wall || ++s.age[0] > 18) {
                puddle(level, b);
                return true;
            }
            s.at[0] = b;
            return false;
        });
    }

    /** Where it comes down it lies, and you stick to it. */
    private void puddle(ServerLevel level, Vec3 at) {
        var hit = level.clip(new ClipContext(at.add(0, 0.3, 0), at.add(0, -6, 0), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, this));
        if (hit.getType() == Type.MISS) return;
        Vec3 p = hit.getLocation();
        puddles.add(new Puddle(p, level.getGameTime() + 130));
        if (puddles.size() > 8) puddles.removeFirst();
        Fx.play(level, "ko_puddle", p, new Vec3(0, 1, 0), 1, getId());
    }

    private void puddles(ServerLevel level) {
        puddles.removeIf(p -> level.getGameTime() > p.until);
        if (tickCount % 4 != 0) return;
        for (Puddle p : puddles) for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, new AABB(p.at, p.at).inflate(1.5, 0.5, 1.5), e -> e != this && e.onGround() && Targeting.canTarget(this, e))) {
            if (e.position().subtract(p.at).horizontalDistance() < 1.5) e.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, 12, 2, false, false));
        }
    }

    // ---------------------------------------------------------------- so clever

    private void sly(ServerLevel level, LivingEntity who) {
        still(0.3);
        if (did == 1) {
            sayIn = 0;
            say(6, 3);
        }
        if (did < 24) face(who.position(), 12);
        if (did != Mood.SLY.lands) {
            if (left <= 0) settle();
            return;
        }
        Vec3 f = facing();
        HitResult got = null;
        for (LivingEntity e : near(level, STAB)) {
            Vec3 d = e.position().subtract(position()).multiply(1, 0, 1);
            double along = d.dot(f);
            if (along < 0 || along > STAB || d.subtract(f.scale(along)).length() > 0.75 + e.getBbWidth() / 2) continue;
            HitResult r = hits(e, "ko_guy_stab", 8, f, 1.2, 0.4, 16, 20, false);
            sends(level, e, r, f.scale(1.2), 1.2f);
            if (r.outcome() != HitResult.Outcome.WHIFF && r.outcome() != HitResult.Outcome.INVALID) got = r;
        }
        Fx.play(level, "ko_stab", position().add(f.scale(got != null ? 3 : 4.3)), f, got != null ? 1 : 1.6f, getId());
        if (got != null && got.outcome() == HitResult.Outcome.PARRIED) severs(level, hurtBy != null ? hurtBy : who);
        else if (got == null) {
            // (Up to the last ring, in the floor.)
            tailSore = 0;
            set(Mood.TAIL);
            Blows.ground(level, this, position().add(f.scale(4.3)), f, 0.5f);
            Combat.state(this).remove(CombatStatus.KNOCKDOWN);
        } else if (getRandom().nextBoolean()) {
            sayIn = 0;
            say(18, 1);
        }
    }

    /** Off it comes. He has no more use for that trick. */
    private void severs(ServerLevel level, @Nullable LivingEntity by) {
        if (!tailed()) return;
        entityData.set(TAILED, false);
        Fx.play(level, "ko_tail", position().add(facing().scale(mood() == Mood.TAIL ? 2.2 : 1)).add(0, 0.5, 0), facing(), 1, getId());
        Fx.shake(level, position(), 14, 0.5f, 8);
        set(Mood.MAIMED);
        sayIn = 0;
        say(14, 1);
        hurtServer(level, by == null ? damageSources().generic() : ModDamageTypes.source(level, ModDamageTypes.MELEE, by, by), 8);
    }

    // ---------------------------------------------------------------- hitting, and being hit

    private List<LivingEntity> near(ServerLevel level, double r) {
        return level.getEntitiesOfClass(LivingEntity.class, getBoundingBox().inflate(r, 1.5, r), e -> e != this && e.isAlive() && Targeting.canTarget(this, e));
    }

    private static float scaled(float damage) {
        return damage * JJKConfig.get().koGuy.damage;
    }

    /** {@code sure}: he has you already, there is no getting out of the way. */
    private HitResult hits(LivingEntity e, String source, float damage, Vec3 dir, double push, double up, int stun, int guard, boolean sure) {
        Hit.Builder b = Hit.builder(this, source).damage(scaled(damage)).tag(AttackTag.MELEE).guardDamage(guard).fx(damage > 2 ? "hit_heavy" : "hit_light", 1)
                .knockback(push <= 0 ? Knockback.NONE : Knockback.directional(dir, push, up)).origin(position().add(0, 1.5, 0)).hitstun(stun).noComboScaling();
        if (sure) b.tag(AttackTag.HEAVY);
        return HitResolver.resolve(b.build(), e);
    }

    private void sends(ServerLevel level, LivingEntity who, HitResult went, Vec3 way, float weight) {
        if (went.connected()) Blows.off(level, this, who, way, weight);
    }

    /** He lies where he fell; from then on it is a matter of getting up. */
    private void landed(ServerLevel level) {
        if (!onGround() || did <= 3 || left <= 34) return;
        left = 34;
        // (No hole: you are to see him lie there.)
        Fx.play(level, "ko_crash", position(), new Vec3(0, 1, 0), 1, getId());
        Combat.state(this).remove(CombatStatus.KNOCKDOWN);
        say(11, 1);
    }

    /** Somebody's combination has him. He takes it, as far as it goes; but not for ever. */
    private void caught(ServerLevel level, Mood m) {
        var state = Combat.state(this);
        if (!state.actionsLocked()) {
            if (++freeFor > 24) {
                held = 0;
                had = 0;
            }
            return;
        }
        if (m == Mood.TURN || m == Mood.DOWN) {
            // (Nobody has him while he is at that.)
            state.clearAll();
            setNoGravity(false);
            return;
        }
        freeFor = 0;
        held++;
        if (m.up()) set(Mood.FALL);
        else if (!m.open()) set(Mood.REEL, 12);
        else if (m == Mood.FALL) {
            did++;
            landed(level);
        }
        setNoGravity(state.has(CombatStatus.GRABBED));
        left = Math.max(left, 6);
        if (held < (cold() ? 46 : 64) && had < (cold() ? 26 : 34)) return;
        // That is enough of that.
        held = 0;
        had = 0;
        state.clearAll();
        setNoGravity(false);
        Statuses.apply(this, CombatStatus.EVADING, 14);
        LivingEntity who = hurtBy != null ? hurtBy : this;
        Fx.play(level, "ko_free", position().add(0, 1.2, 0), flat(position().subtract(who.position())), 1, getId());
        if (who != this) for (LivingEntity e : near(level, 2.6)) {
            Vec3 d = flat(e.position().subtract(position()));
            hits(e, "ko_guy_wings", 0.5f, d, 0.7, 0.2, 4, 1, false);
        }
        if (who == this) settle();
        else crouch(level, who, cold() ? 2 : 1);
        left = 3;
    }

    @Override
    public boolean hurtServer(ServerLevel level, DamageSource source, float amount) {
        if (source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)) return super.hurtServer(level, source, amount);
        Mood m = mood();
        if (m == Mood.DOWN || finished || source.is(DamageTypeTags.IS_FALL)) return false;
        Entity by = source.getEntity();
        if (m == Mood.TURN) amount *= 0.3f;
        // Right in the middle of it: that hurts more, and not only his feelings.
        if (m == Mood.BRAG || m == Mood.STUCK || m == Mood.TAIL || m == Mood.FALL) amount *= 1.25f;
        boolean fatal = amount >= getHealth();
        if (fatal) amount = Math.max(0.01f, getHealth() - 1);
        if (!super.hurtServer(level, source, amount)) return false;
        if (by instanceof LivingEntity e && e != this) {
            hurtBy = e;
            hurtByFor = 200;
        }
        told(level, source, by, amount);
        had += amount;
        if (fatal) {
            setHealth(1);
            sayIn = 0;
            say(16, 1);
            setNoGravity(false);
            set(Mood.DOWN);
            return true;
        }
        if (!cold() && m != Mood.TURN && getHealth() <= getMaxHealth() * TURNS) {
            Combat.state(this).clearAll();
            setNoGravity(false);
            set(Mood.TURN);
            return true;
        }
        switch (m) {
            case BRAG -> {
                sayIn = 0;
                set(Mood.SHH);
            }
            case TAIL -> {
                tailSore += amount;
                if (tailSore >= TAIL_HOLDS) severs(level, hurtBy);
            }
            case SLY -> {
                if (did < 24 && amount >= 3) set(Mood.REEL, 30);
            }
            case LEAP, POUNCE, CLING, FLUTTER -> {
                if (amount >= 3) {
                    // Out of the air with him.
                    Vec3 d = by == null ? facing().scale(-1) : flat(position().subtract(by.position()));
                    set(Mood.FALL);
                    setDeltaMovement(d.scale(0.45).add(0, 0.12, 0));
                    Fx.play(level, "ko_swat", position().add(0, 1.2, 0), d, 1, getId());
                }
            }
            default -> {}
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
            if (off.length() > 1) at = mid.add(off.normalize());
            dir = dir.scale(0.5).add(mid.subtract(eye).normalize().scale(0.5));
        } else {
            at = mid;
            Vec3 o = thing != null ? thing.position() : source.getSourcePosition();
            dir = o == null ? new Vec3(0, -0.2, 1) : mid.subtract(o);
        }
        Fx.play(level, "ko_hurt", at, dir.lengthSqr() < 1e-6 ? new Vec3(0, 0, 1) : dir.normalize(), amount, getId());
    }

    private void end(ServerLevel level) {
        finished = true;
        Fx.play(level, "ko_ends", position(), Vec3.ZERO, 1, getId());
        DamageSource s = hurtBy == null ? damageSources().genericKill() : ModDamageTypes.source(level, ModDamageTypes.MELEE, hurtBy, hurtBy);
        setHealth(0);
        die(s);
        remove(RemovalReason.KILLED);
    }

    @Override
    public boolean isPushable() {
        return false;
    }

    @Override
    public boolean onClimbable() {
        return false;
    }

    @Override
    public boolean removeWhenFarAway(double d) {
        return false;
    }
}
