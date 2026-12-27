package dev.rick.jjk.hush;

import net.minecraft.core.BlockPos;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.util.DefaultRandomPos;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

/**
 * The weak curse of the Hush. It goes about with two small hands of its own over its eyes, muttering, and only listens.
 * Hearing something it stands still; hearing it again it takes the hands away and comes. It has one blow: it rears up,
 * screams, drops, and throws itself where you were. Then it is on its face for more than a second, and yours.
 */
public class Murmur extends HushCurse {
    public enum Doing { WANDER, LISTEN, HUNT, WINDUP, LUNGE, RECOVER, LOST }

    /** Ticks: its warning (it has chosen where to at {@link #AIMED}), the leap, and lying there after. The clips' own too. */
    public static final int WINDUP = 16, AIMED = 11, LUNGE = 8, RECOVER = 26;
    public static final int DYING = 38;
    /** It listens this long before it believes it, hunts this long on nothing, and looks this long where it last knew you. */
    private static final int LISTEN = 34, SURE = 12, HOLDS_ON = 60, LOOKS = 100;
    private static final double SIGHT = 26, LEAPS = 4.6;

    private static final EntityDataAccessor<Integer> DOING = SynchedEntityData.defineId(Murmur.class, EntityDataSerializers.INT);

    /** Ticks at what it is doing, and since it last heard or saw the one it is after. */
    private int t, since;
    private @Nullable ServerPlayer after;
    private Vec3 heardAt = Vec3.ZERO, leap = Vec3.ZERO;
    private boolean struck;

    public Murmur(EntityType<? extends Murmur> type, Level level) {
        super(type, level);
        xpReward = 12;
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Monster.createMonsterAttributes().add(Attributes.MAX_HEALTH, 30).add(Attributes.ATTACK_DAMAGE, 5).add(Attributes.MOVEMENT_SPEED, 0.33)
                .add(Attributes.FOLLOW_RANGE, 40).add(Attributes.STEP_HEIGHT, 1.1).add(Attributes.KNOCKBACK_RESISTANCE, 0.3);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder b) {
        super.defineSynchedData(b);
        b.define(DOING, 0);
    }

    public Doing doing() {
        return Doing.values()[Mth.clamp(entityData.get(DOING), 0, Doing.values().length - 1)];
    }

    /** Whoever it is after. */
    public @Nullable ServerPlayer after() {
        return after;
    }

    @Override
    protected int dying() {
        return DYING;
    }

    private void now(Doing d) {
        entityData.set(DOING, d.ordinal());
        t = 0;
        if (d != Doing.HUNT && d != Doing.LOST) getNavigation().stop();
        if (d == Doing.WANDER || d == Doing.LISTEN) after = null;
        setAggressive(d.ordinal() >= Doing.HUNT.ordinal() && d != Doing.LOST);
        switch (d) {
            case LISTEN -> playSound(SoundEvents.WARDEN_TENDRIL_CLICKS, 1.2f, 0.6f);
            case HUNT -> { if (since == 0) playSound(SoundEvents.ZOMBIE_VILLAGER_AMBIENT, 1.8f, 0.55f); }
            case WINDUP -> playSound(SoundEvents.FOX_SCREECH, 1.6f, 0.62f);
            case LUNGE -> playSound(SoundEvents.PHANTOM_FLAP, 1.3f, 0.7f);
            case RECOVER -> playSound(SoundEvents.HOSTILE_BIG_FALL, 0.9f, 0.7f);
            case LOST -> playSound(SoundEvents.WARDEN_SNIFF, 1f, 1.3f);
            default -> {}
        }
    }

    // ---------------------------------------------------------------- what it does

    @Override
    protected void customServerAiStep(ServerLevel l) {
        super.customServerAiStep(l);
        t++;
        if (isInWater()) getJumpControl().jump();
        Doing d = doing();
        if (after != null && (after.level() != l || !there(after))) {
            after = null;
            if (d == Doing.HUNT || d == Doing.LOST || d == Doing.WINDUP) now(d = Doing.WANDER);
        }
        switch (d) {
            case WANDER -> wander(l);
            case LISTEN -> listen();
            case HUNT -> hunt();
            case WINDUP -> windup();
            case LUNGE -> lunge(l);
            case RECOVER -> {
                if (t >= RECOVER) now(after == null ? Doing.LISTEN : Doing.HUNT);
            }
            case LOST -> lost();
        }
    }

    private void wander(ServerLevel l) {
        ServerPlayer p = loudest();
        if (p != null) {
            heardAt = p.position();
            now(Doing.LISTEN);
            return;
        }
        // Walked into: it doesn't have to hear that.
        for (ServerPlayer q : l.players()) if (there(q) && getBoundingBox().inflate(0.15).intersects(q.getBoundingBox())) {
            comeFor(q);
            return;
        }
        if (!getNavigation().isDone() || t % 20 != 0 || random.nextInt(4) != 0) return;
        // Here and there, but on the whole not away from people.
        var near = l.getNearestPlayer(this, 80);
        Vec3 to = near != null && near.distanceTo(this) > 16 && random.nextInt(5) < 2 ? DefaultRandomPos.getPosTowards(this, 12, 5, near.position(), Math.PI / 2) : DefaultRandomPos.getPos(this, 10, 5);
        if (to != null && HushPlaces.near(l, to, 50) == null) getNavigation().moveTo(to.x, to.y, to.z, 0.6);
    }

    private void listen() {
        turn(heardAt, 9);
        ServerPlayer p = loudest();
        if (p != null) {
            heardAt = p.position();
            // Close by, or a second time.
            if (t >= SURE || hears(p) > 0.75 && t > 4) {
                comeFor(p);
                return;
            }
        }
        if (t >= LISTEN) now(Doing.WANDER);
    }

    private void comeFor(ServerPlayer p) {
        after = p;
        since = 0;
        heardAt = p.position();
        now(Doing.HUNT);
    }

    /** Whether it knows where the one it is after is; if so it remembers it. */
    private boolean knows() {
        if (after == null) return false;
        if (hears(after) > 0 || sees(after, SIGHT)) {
            since = 0;
            heardAt = after.position();
            return true;
        }
        since++;
        return false;
    }

    private void hunt() {
        // (Somebody louder and nearer than the one it is after.)
        ServerPlayer p = loudest();
        if (p != null && p != after && (after == null || p.distanceToSqr(this) < after.distanceToSqr(this) * 0.4)) {
            after = p;
            since = 0;
        }
        boolean knows = knows();
        if (after == null || since > HOLDS_ON) {
            now(Doing.LOST);
            return;
        }
        double flat = after.position().subtract(position()).horizontalDistance();
        if (knows && flat < LEAPS && Math.abs(after.getY() - getY()) < 2.2 && onGround() && hasLineOfSight(after)) {
            now(Doing.WINDUP);
            return;
        }
        if (t % 5 == 1 || getNavigation().isDone()) getNavigation().moveTo(heardAt.x, heardAt.y, heardAt.z, 1.0);
        if (getNavigation().isDone()) turn(heardAt, 12);
        if (t % 70 == 0) playSound(SoundEvents.ZOMBIE_VILLAGER_AMBIENT, 1.5f, 0.5f + random.nextFloat() * 0.1f);
    }

    private void windup() {
        if (t < AIMED && after != null) {
            heardAt = after.position();
            turn(heardAt, 14);
        }
        if (t == AIMED) {
            Vec3 to = heardAt.subtract(position()).multiply(1, 0, 1);
            leap = to.lengthSqr() < 0.01 ? Vec3.directionFromRotation(0, yBodyRot) : to.normalize();
        }
        if (t < WINDUP) return;
        now(Doing.LUNGE);
        struck = false;
        setDeltaMovement(leap.x * 0.78, 0.26, leap.z * 0.78);
        needsSync = true;
    }

    private void lunge(ServerLevel l) {
        if (!struck) for (ServerPlayer p : l.players()) {
            if (!p.isAlive() || p.isSpectator() || !getBoundingBox().inflate(0.3, 0.1, 0.3).move(leap.scale(0.3)).intersects(p.getBoundingBox())) continue;
            struck = true;
            if (p.hurtServer(l, damageSources().mobAttack(this), (float) getAttributeValue(Attributes.ATTACK_DAMAGE))) {
                playSound(SoundEvents.PHANTOM_BITE, 1.4f, 0.6f);
                p.knockback(0.5, -leap.x, -leap.z, damageSources().mobAttack(this), 0);
            }
            setDeltaMovement(getDeltaMovement().multiply(0.35, 1, 0.35));
            break;
        }
        if (t >= LUNGE) now(Doing.RECOVER);
    }

    /** To where it last knew them, and there it turns about and listens. */
    private void lost() {
        if (after != null && knows()) {
            now(Doing.HUNT);
            return;
        }
        ServerPlayer p = loudest();
        if (p != null) {
            comeFor(p);
            return;
        }
        if (t == 1) getNavigation().moveTo(heardAt.x, heardAt.y, heardAt.z, 0.75);
        else if (getNavigation().isDone() && t % 30 == 0) turn(position().add(random.nextGaussian(), 0, random.nextGaussian()), 60);
        if (t >= LOOKS) now(Doing.WANDER);
    }

    private void turn(Vec3 to, float most) {
        double x = to.x - getX(), z = to.z - getZ();
        if (x * x + z * z < 0.01) return;
        float yaw = Mth.approachDegrees(getYRot(), (float) (Mth.atan2(z, x) * Mth.RAD_TO_DEG) - 90, most);
        setYRot(yaw);
        setYBodyRot(yaw);
        setYHeadRot(yaw);
    }

    // ---------------------------------------------------------------- struck, and heard

    @Override
    public boolean hurtServer(ServerLevel l, DamageSource source, float damage) {
        boolean hurt = super.hurtServer(l, source, damage);
        if (hurt && isAlive() && source.getEntity() instanceof ServerPlayer p && there(p)) {
            Doing d = doing();
            if (d == Doing.WANDER || d == Doing.LISTEN || d == Doing.LOST) comeFor(p);
            else if (after == null) after = p;
        }
        return hurt;
    }

    @Override
    protected void playStepSound(BlockPos at, BlockState on) {
        playSound(SoundEvents.STRAY_STEP, doing() == Doing.HUNT ? 0.6f : 0.35f, 0.6f);
    }

    /** Heard from further off than it is seen. */
    @Override
    protected @Nullable SoundEvent getAmbientSound() {
        return switch (doing()) {
            case WANDER, LOST -> SoundEvents.VILLAGER_AMBIENT;
            default -> null;
        };
    }

    @Override
    public int getAmbientSoundInterval() {
        return 90;
    }

    @Override
    protected float getSoundVolume() {
        return 2.4f;
    }

    @Override
    public float getVoicePitch() {
        return 0.42f + random.nextFloat() * 0.12f;
    }

    @Override
    protected SoundEvent getHurtSound(DamageSource source) {
        return SoundEvents.ZOMBIE_VILLAGER_HURT;
    }

    @Override
    protected SoundEvent getDeathSound() {
        return SoundEvents.ZOMBIE_VILLAGER_DEATH;
    }
}
