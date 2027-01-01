package dev.rick.jjk.bearer;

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
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

/**
 * The curse with a finger in it (docs/FINGER_BEARER.md). So far it only plays with whoever it has found: stands and watches, walks
 * round them, is suddenly right over them, and strolls off again with its back turned. It has no attacks yet.
 */
public class FingerBearer extends PathfinderMob {
    /** What it is up to. */
    public enum Mood { WATCH, CIRCLE, CREEP, LOOM, LEAVE, TAUNT }

    private static final EntityDataAccessor<Integer> WATCHED = SynchedEntityData.defineId(FingerBearer.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> MOOD = SynchedEntityData.defineId(FingerBearer.class, EntityDataSerializers.INT);
    public static final double SEES = 32, NEAR = 2.7, FAR = 9;

    /** Whom it is here for, when that is one person; else whoever is nearest. */
    @Nullable private LivingEntity only;
    private int left = 40, way = 1;
    private Vec3 going = Vec3.ZERO;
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
        if (m == Mood.CIRCLE) way = getRandom().nextBoolean() ? 1 : -1;
    }

    @Override
    protected void customServerAiStep(ServerLevel level) {
        super.customServerAiStep(level);
        LivingEntity who = only != null ? only : level.getNearestPlayer(this, SEES);
        if (who != null && (!who.isAlive() || who.level() != level || who.distanceTo(this) > SEES)) who = null;
        entityData.set(WATCHED, who == null ? 0 : who.getId());
        Vec3 to = who == null ? Vec3.ZERO : who.position().subtract(position()).multiply(1, 0, 1);
        double far = to.length();
        if (--left <= 0) next(who, far);
        Vec3 ahead = far < 0.01 ? Vec3.ZERO : to.scale(1 / far), side = new Vec3(-ahead.z, 0, ahead.x).scale(way), want = Vec3.ZERO;
        double quick = 0.12;
        if (who != null) switch (mood()) {
            case CIRCLE -> want = side.scale(0.11).add(ahead.scale(Mth.clamp((far - 6) * 0.03, -0.06, 0.06)));
            case CREEP -> {
                want = far > NEAR ? ahead.scale(0.085) : Vec3.ZERO;
                if (far <= NEAR) left = Math.min(left, 12);
            }
            // (There is no walk in it: it goes from standing to right over them, and stops dead.)
            case LOOM -> {
                want = far > NEAR ? ahead.scale(Math.min(0.72, (far - NEAR) * 0.45 + 0.05)) : Vec3.ZERO;
                quick = 0.5;
            }
            case LEAVE -> {
                want = ahead.scale(-0.10).add(side.scale(0.03));
                if (far > FAR) left = 0;
            }
            default -> {}
        }
        going = going.add(want.subtract(going).scale(quick));
        if (going.horizontalDistanceSqr() < 1e-5) going = Vec3.ZERO;
        setDeltaMovement(going.x, getDeltaMovement().y, going.z);
        if (far > 0.01) {
            float yaw = (float) (Mth.atan2(-to.x, to.z) * Mth.RAD_TO_DEG);
            setYRot(Mth.approachDegrees(getYRot(), yaw, 12));
            setYBodyRot(getYRot());
            setYHeadRot(getYRot());
        }
    }

    private void next(@Nullable LivingEntity who, double far) {
        var r = getRandom();
        Mood was = mood();
        if (who == null) {
            set(Mood.WATCH, 40);
            return;
        }
        // (After being that close it goes away again, as if they weren't worth it.)
        if (was == Mood.LOOM || was == Mood.CREEP && far < NEAR + 1) {
            if (r.nextInt(3) > 0) set(Mood.LEAVE, 60 + r.nextInt(30));
            else set(Mood.CIRCLE, 40 + r.nextInt(50));
            return;
        }
        int k = r.nextInt(100);
        if (far > FAR + 4) set(k < 50 ? Mood.CREEP : Mood.LOOM, 70);
        else if (was != Mood.WATCH && k < 45) set(Mood.WATCH, 30 + r.nextInt(60));
        else if (k < 62) set(Mood.CIRCLE, 40 + r.nextInt(70));
        else if (k < 76) set(Mood.CREEP, 40 + r.nextInt(50));
        else if (k < 92) set(Mood.LOOM, 50 + r.nextInt(30));
        else set(Mood.TAUNT, 62);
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
