package dev.rick.jjk.bearer;

import dev.rick.jjk.config.JJKConfig;
import dev.rick.jjk.core.combat.AttackTag;
import dev.rick.jjk.core.combat.Hit;
import dev.rick.jjk.core.combat.HitResolver;
import dev.rick.jjk.core.combat.Knockback;
import dev.rick.jjk.registry.ModDamageTypes;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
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

import java.util.HashSet;
import java.util.Set;

/**
 * The curse with a finger in it (docs/FINGER_BEARER.md). Nobody ever sees it hurry: it stands there, and then it stands somewhere
 * else; or it comes for you at a slow walk, because it can. In between it throws its arms wide, leans in over your shoulder, or holds up one hand and lets go of what it has. Everything
 * but that last one is only play, so far.
 */
public class FingerBearer extends PathfinderMob {
    /** What it is up to. */
    public enum Mood { WATCH, LOOM, TAUNT, PHASE, BLAST, STROLL }

    private static final EntityDataAccessor<Integer> WATCHED = SynchedEntityData.defineId(FingerBearer.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> MOOD = SynchedEntityData.defineId(FingerBearer.class, EntityDataSerializers.INT);
    public static final double SEES = 32, NEAR = 1.4;
    /** As fast as it is ever seen to go (blocks a tick). */
    public static final double STROLLS = 0.055;
    /** The blast: its hand is up and it knows where you are; it lets go; it is over (ticks from when it began). How far, and how wide (half). */
    public static final int AIMS = 13, FIRES = 18, SPENT = 28, LOWERS = 40;
    public static final double REACH = 26, WIDE = 0.9;
    private static final EntityDataAccessor<Float> AIM_X = SynchedEntityData.defineId(FingerBearer.class, EntityDataSerializers.FLOAT), AIM_Y = SynchedEntityData.defineId(FingerBearer.class, EntityDataSerializers.FLOAT);
    /** How long it stands dead still before it isn't there (ticks). */
    public static final int STILL = 6, AGAIN = 3;
    private static final EntityDataAccessor<Integer> GONE = SynchedEntityData.defineId(FingerBearer.class, EntityDataSerializers.INT);

    /** Whom it is here for, when that is one person; else whoever is nearest. */
    @Nullable private LivingEntity only;
    private int left = 40, did, way = 1;
    /** Where it goes is away from them, not behind them. */
    private boolean off;
    private final Set<Entity> burnt = new HashSet<>();
    /** How many places it will be before it is behind them; and how often it will be there again when they turn round. */
    private int hops, again;
    /** How often more it looks for a way there, this time. */
    private int tries;
    /** Client: how often it has gone from one place to another with nothing in between, the last time it did, and from where. */
    public int gone, goneAt;
    public Vec3 goneFrom = Vec3.ZERO;
    private Vec3 wasAt = Vec3.ZERO;
    /** Client: how often it has been struck, and where the last one came from. */
    public int struck;
    @Nullable public Vec3 struckFrom;

    public FingerBearer(EntityType<? extends FingerBearer> type, Level level) {
        super(type, level);
        xpReward = 0;
        setPersistenceRequired();
    }

    public static AttributeSupplier.Builder attributes() {
        return createMobAttributes().add(Attributes.MAX_HEALTH, 300).add(Attributes.MOVEMENT_SPEED, 0.3).add(Attributes.ATTACK_DAMAGE, 6)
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
    }

    public Mood mood() {
        return Mood.values()[Mth.clamp(entityData.get(MOOD), 0, Mood.values().length - 1)];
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

    /** It does this now, for so many ticks. */
    public void set(Mood m, int ticks) {
        entityData.set(MOOD, m.ordinal());
        left = ticks;
        did = 0;
        burnt.clear();
    }

    /** It stands stock still a moment, and is behind whoever it is after; by way of {@code hops} places in front of them. */
    public void phase(int hops) {
        this.hops = hops;
        off = false;
        again = 1 + getRandom().nextInt(2);
        set(Mood.PHASE, STILL);
    }

    /** The same, but to somewhere well away from them. */
    public void away() {
        hops = again = 0;
        off = true;
        set(Mood.PHASE, STILL);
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
        for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, new AABB(from, from.add(aim.scale(far))).inflate(WIDE), e -> e != this && e.isAlive())) {
            Vec3 mid = e.getBoundingBox().getCenter().subtract(from);
            double along = mid.dot(aim);
            // (Narrow at its hand, and all there a few blocks on.)
            double wide = WIDE * Mth.clamp(0.3 + along / 4, 0.3, 1) + e.getBbWidth() / 2;
            if (along < 0 || along > far + 0.5 || mid.subtract(aim.scale(along)).length() > wide || !burnt.add(e)) continue;
            HitResolver.resolve(Hit.builder(this, "finger_bearer_blast").type(ModDamageTypes.TECHNIQUE).damage(7 * JJKConfig.get().progression.fingerBearerDamage).tag(AttackTag.TECHNIQUE, AttackTag.HEAVY)
                    .knockback(Knockback.directional(aim.multiply(1, 0, 1).normalize(), 1.5, 0.35)).origin(from).hitstun(14).noComboScaling().build(), e);
        }
    }

    /** One of those places, and on to the next. */
    private void hop(ServerLevel level, LivingEntity who) {
        Vec3 from = who.position(), look = Vec3.directionFromRotation(0, who.getYHeadRot());
        Vec3 to = null;
        tries = 3;
        if (off) {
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
        if (to != null) {
            setDeltaMovement(Vec3.ZERO);
            setPos(to);
            Vec3 d = from.subtract(to);
            setYRot((float) (Mth.atan2(-d.x, d.z) * Mth.RAD_TO_DEG));
            setYBodyRot(getYRot());
            setYHeadRot(getYRot());
            entityData.set(GONE, entityData.get(GONE) + 1);
        }
        if (off) {
            off = false;
            set(getRandom().nextInt(3) == 0 ? Mood.WATCH : Mood.TAUNT, 62);
        } else if (hops-- > 0) set(Mood.PHASE, AGAIN);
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
        Vec3 to = who == null ? Vec3.ZERO : who.position().subtract(position()).multiply(1, 0, 1);
        double far = to.length();
        left--;
        did++;
        if (who == null) {
            if (mood() != Mood.WATCH || left <= 0) set(Mood.WATCH, 30);
        } else if (mood() == Mood.PHASE) {
            if (left <= 0) hop(level, who);
        } else if (left <= 0) next(far);
        else if (mood() == Mood.BLAST) blast(level, who);
        else if (mood() == Mood.LOOM) {
            // (Turn round, and it is behind you again; walk off, and it has had enough of that.)
            boolean seen = far < NEAR + 1 && Vec3.directionFromRotation(0, who.getYHeadRot()).dot(to.scale(-1 / Math.max(far, 0.01))) > 0.75;
            if (seen && again > 0 && did > 4) {
                again--;
                hops = 0;
                set(Mood.PHASE, AGAIN);
            } else if (far > NEAR + 2) left = Math.min(left, 8);
        }
        boolean strolls = mood() == Mood.STROLL && far > 3.5;
        if (mood() == Mood.STROLL && !strolls) left = Math.min(left, 6);
        Vec3 go = strolls ? to.scale(STROLLS / far) : Vec3.ZERO;
        setDeltaMovement(go.x, getDeltaMovement().y, go.z);
        if (far > 0.01 && !(mood() == Mood.BLAST && did >= AIMS)) {
            float yaw = (float) (Mth.atan2(-to.x, to.z) * Mth.RAD_TO_DEG);
            setYRot(Mth.approachDegrees(getYRot(), yaw, 12));
            setYBodyRot(getYRot());
            setYHeadRot(getYRot());
        }
    }

    /** What now: it taunts, it is somewhere else, or it lets go of some of what it has. */
    private void next(double far) {
        var r = getRandom();
        Mood was = mood();
        int k = r.nextInt(100);
        if (was == Mood.LOOM || far < 4) {
            if (k < 75) away();
            else phase(1);
        } else if (was != Mood.BLAST && k < 38) set(Mood.BLAST, LOWERS);
        else if (was != Mood.STROLL && far > 6 && k < 58) set(Mood.STROLL, 50 + r.nextInt(50));
        else if (k < 84) phase(r.nextInt(3));
        else if (was != Mood.TAUNT) set(Mood.TAUNT, 62);
        else set(Mood.WATCH, 20 + r.nextInt(40));
    }

    @Override
    public void handleDamageEvent(DamageSource source) {
        super.handleDamageEvent(source);
        struck++;
        struckFrom = source.getSourcePosition();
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
