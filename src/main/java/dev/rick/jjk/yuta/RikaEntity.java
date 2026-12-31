package dev.rick.jjk.yuta;

import dev.rick.jjk.entity.TechniqueEntity;
import dev.rick.jjk.registry.ModEntities;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Input;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

/**
 * Rika, the Queen of Curses (Cursed Partners). An intangible, invisible-to-hits manifestation that floats at Yuta's
 * side: she can't be struck, pushed or targeted, and every blow she lands is Yuta's.
 *
 * <p>Where she goes is decided every tick, in order: a move driving her somewhere ({@link #moveTo}), Yuta piloting her
 * with his movement keys while her moveset is up, being stationed where she was left, or her place at his side (to
 * his right, partly manifested; behind him once fully manifested in True Love). She always faces her target if she has
 * one, otherwise the way he faces, and never strays further than {@link #MAX_RANGE} from him.
 */
public class RikaEntity extends TechniqueEntity {
    /** Synced look: shown at all, piloted (her moveset is up), fully manifested (True Love), busy with a move. */
    public static final int VISIBLE = 1, PILOTED = 2, FULL = 4, BUSY = 8, STATIONED = 16;
    private static final EntityDataAccessor<Integer> FLAGS = SynchedEntityData.defineId(RikaEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> TARGET = SynchedEntityData.defineId(RikaEntity.class, EntityDataSerializers.INT);
    /**
     * What she carries in her arms (docs/RIKA_CARRY_PROMPT.md): the block, a second half drawn beside it (a double chest's
     * other side) and which way it sits (a direction's index, -1 none), and the flight between the world and her arms:
     * {@link #FLY_IN} lifting from {@link #FLY_POS}, {@link #FLY_OUT} setting down there, since game tick {@link #FLY_START}.
     */
    private static final EntityDataAccessor<net.minecraft.world.level.block.state.BlockState> CARRIED =
            SynchedEntityData.defineId(RikaEntity.class, EntityDataSerializers.BLOCK_STATE);
    private static final EntityDataAccessor<net.minecraft.world.level.block.state.BlockState> CARRIED_2 =
            SynchedEntityData.defineId(RikaEntity.class, EntityDataSerializers.BLOCK_STATE);
    private static final EntityDataAccessor<Integer> CARRIED_2_DIR = SynchedEntityData.defineId(RikaEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> FLY = SynchedEntityData.defineId(RikaEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<net.minecraft.core.BlockPos> FLY_POS = SynchedEntityData.defineId(RikaEntity.class, EntityDataSerializers.BLOCK_POS);
    private static final EntityDataAccessor<Long> FLY_START = SynchedEntityData.defineId(RikaEntity.class, EntityDataSerializers.LONG);
    /** Who is in her grip ({@link #HOLD_LEG}...), or -1: they are drawn in her hand, not where they stand (client/render/RikaGrip). */
    private static final EntityDataAccessor<Integer> HELD = SynchedEntityData.defineId(RikaEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> HOLD = SynchedEntityData.defineId(RikaEntity.class, EntityDataSerializers.INT);
    /** By the ankle in her right fist; round the waist in it; flat on their back under both hands. */
    public static final int HOLD_LEG = 1, HOLD_WAIST = 2, HOLD_PINNED = 3;
    public static final int FLY_NONE = 0, FLY_IN = 1, FLY_OUT = 2;
    /** 100 studs from Yuta. */
    public static final double MAX_RANGE = 28;

    @Nullable private Vec3 destination;
    private double destinationSpeed;
    @Nullable private LivingEntity target;
    @Nullable private Vec3 station;
    /** A point she turns to face when she has no target (a presentation, e.g. a trial's shrine); null: the way Yuta faces. */
    @Nullable private Vec3 faceToward;
    private int moveTicks;
    /** The follow spot's anchor: Yuta's facing and height, eased (so a quick turn or a jump doesn't whip her about). */
    private float anchorYaw = Float.NaN;
    private double anchorY = Double.NaN;

    public RikaEntity(EntityType<? extends RikaEntity> type, Level level) {
        super(type, level);
    }

    public static RikaEntity summon(ServerLevel level, LivingEntity owner) {
        RikaEntity r = new RikaEntity(ModEntities.RIKA, level);
        r.setOwner(owner);
        Vec3 at = r.sideSpot(owner);
        r.setPos(at.x, at.y, at.z);
        r.setYRot(owner.getYRot());
        level.addFreshEntity(r);
        return r;
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(FLAGS, VISIBLE);
        builder.define(TARGET, -1);
        builder.define(CARRIED, net.minecraft.world.level.block.Blocks.AIR.defaultBlockState());
        builder.define(CARRIED_2, net.minecraft.world.level.block.Blocks.AIR.defaultBlockState());
        builder.define(CARRIED_2_DIR, -1);
        builder.define(FLY, FLY_NONE);
        builder.define(FLY_POS, net.minecraft.core.BlockPos.ZERO);
        builder.define(FLY_START, 0L);
        builder.define(HELD, -1);
        builder.define(HOLD, HOLD_LEG);
    }

    public int flags() {
        return entityData.get(FLAGS);
    }

    public boolean has(int flag) {
        return (flags() & flag) != 0;
    }

    public void set(int flag, boolean on) {
        int f = flags();
        int n = on ? f | flag : f & ~flag;
        if (n != f) entityData.set(FLAGS, n);
    }

    // ---------------------------------------------------------------- somebody in her grip

    public void grip(@Nullable LivingEntity who, int how) {
        if (who != null) entityData.set(HOLD, how);
        entityData.set(HELD, who == null ? -1 : who.getId());
    }

    public int held() {
        return entityData.get(HELD);
    }

    public int hold() {
        return entityData.get(HOLD);
    }

    /** Where her right fist is {@code t} ticks into a clip ({@link RikaHands}), for her standing as she does and facing {@code f}. */
    public net.minecraft.world.phys.Vec3 fist(float[][] clip, int t, net.minecraft.world.phys.Vec3 f) {
        float[] h = clip[net.minecraft.util.Mth.clamp(t, 0, clip.length - 1)];
        return position().add(f.scale(h[0])).add(0, h[1], 0).add(-f.z * h[2], 0, f.x * h[2]);
    }

    // ---------------------------------------------------------------- carrying (RikaCarry)

    public net.minecraft.world.level.block.state.BlockState carried() {
        return entityData.get(CARRIED);
    }

    public net.minecraft.world.level.block.state.BlockState carriedSecond() {
        return entityData.get(CARRIED_2);
    }

    /** Where the second half sits from the first, or null. */
    @Nullable
    public net.minecraft.core.Direction carriedSecondDir() {
        int d = entityData.get(CARRIED_2_DIR);
        return d < 0 ? null : net.minecraft.core.Direction.from3DDataValue(d);
    }

    public int fly() {
        return entityData.get(FLY);
    }

    public net.minecraft.core.BlockPos flyPos() {
        return entityData.get(FLY_POS);
    }

    public long flyStart() {
        return entityData.get(FLY_START);
    }

    /** Shows {@code state} (air: nothing) in her arms, with an optional second half beside it. */
    public void carry(net.minecraft.world.level.block.state.BlockState state, net.minecraft.world.level.block.state.BlockState second,
                      @Nullable net.minecraft.core.Direction secondDir) {
        entityData.set(CARRIED, state);
        entityData.set(CARRIED_2, second);
        entityData.set(CARRIED_2_DIR, secondDir == null ? -1 : secondDir.get3DDataValue());
    }

    /** Starts the block's flight between {@code pos} and her arms ({@link #FLY_IN} or {@link #FLY_OUT}; none to stop). */
    public void fly(int kind, net.minecraft.core.BlockPos pos) {
        entityData.set(FLY_POS, pos);
        entityData.set(FLY_START, level().getGameTime());
        entityData.set(FLY, kind);
    }

    /** The entity she faces and attacks, or null. */
    @Nullable
    public LivingEntity target() {
        if (target != null && (!target.isAlive() || target.level() != level())) target = null;
        return target;
    }

    public void setTarget(@Nullable LivingEntity t) {
        target = t;
        entityData.set(TARGET, t == null ? -1 : t.getId());
    }

    /** Client side: the synced target. */
    @Nullable
    public Entity syncedTarget() {
        int id = entityData.get(TARGET);
        return id < 0 ? null : level().getEntity(id);
    }

    /** Drives her to {@code pos} at up to {@code speed} blocks a tick for the next {@code ticks} ticks (a move's hover). */
    public void moveTo(Vec3 pos, double speed, int ticks) {
        destination = pos;
        destinationSpeed = speed;
        moveTicks = ticks;
    }

    /** Leaves her where she is (the special held while recalling her). */
    public void station() {
        station = position();
        set(STATIONED, true);
    }

    /** Faces {@code point} whenever she has no target (null: back to facing the way Yuta faces). Only looks; nothing else. */
    public void faceToward(@Nullable Vec3 point) {
        faceToward = point;
    }

    public void recall() {
        station = null;
        destination = null;
        set(STATIONED, false);
    }

    /**
     * Her place at his side: to his right, a little behind. Fully manifested (True Love) she is twice his size, so she
     * stands further out at his right shoulder rather than straight behind him, out of the line between his camera and
     * him (and what he faces).
     */
    public Vec3 sideSpot(LivingEntity owner) {
        float yaw = (Float.isNaN(anchorYaw) ? owner.getYRot() : anchorYaw) * Mth.DEG_TO_RAD;
        Vec3 fwd = new Vec3(-Mth.sin(yaw), 0, Mth.cos(yaw));
        Vec3 right = new Vec3(-fwd.z, 0, fwd.x);
        Vec3 base = new Vec3(owner.getX(), Double.isNaN(anchorY) ? owner.getY() : anchorY, owner.getZ());
        if (has(FULL)) return base.add(right.scale(2.4)).add(fwd.scale(-1.0)).add(0, 0.1, 0);
        return base.add(right.scale(1.6)).add(fwd.scale(-0.6)).add(0, 0.25, 0);
    }

    /** Eases the follow anchor toward where Yuta is facing and standing. */
    private void easeAnchor(LivingEntity o) {
        if (Float.isNaN(anchorYaw)) anchorYaw = o.getYRot();
        else anchorYaw = Mth.approachDegrees(anchorYaw, o.getYRot(), 14f);
        // His feet's height, followed loosely: a jump is a bob for her, not a leap.
        if (Double.isNaN(anchorY) || Math.abs(o.getY() - anchorY) > 6) anchorY = o.getY();
        else anchorY += (o.getY() - anchorY) * 0.25;
    }

    @Override
    protected net.minecraft.world.entity.InterpolationHandler createInterpolationHandler() {
        // Smooth on every client between the server's position updates (she is driven every tick).
        return net.minecraft.world.entity.LinearInterpolationHandler.create(this, 3);
    }

    @Override
    public void tick() {
        super.tick();
        if (level().isClientSide()) return;
        LivingEntity o = owner;
        if (ownerLost() || o == null) {
            discard();
            return;
        }
        easeAnchor(o);
        Vec3 want;
        double speed;
        if (destination != null && moveTicks > 0) {
            moveTicks--;
            want = destination;
            speed = destinationSpeed;
            if (moveTicks == 0) destination = null;
        } else if (has(PILOTED) && o instanceof ServerPlayer sp) {
            want = position().add(pilot(sp));
            speed = 1.4;
        } else if (station != null) {
            want = station;
            speed = 1.2;
        } else {
            want = sideSpot(o);
            speed = 1.6;
        }
        // Never further than 100 studs from Yuta.
        Vec3 rel = want.subtract(o.position());
        if (rel.length() > MAX_RANGE) want = o.position().add(rel.normalize().scale(MAX_RANGE));
        Vec3 step = want.subtract(position());
        double len = step.length();
        if (len > speed) step = step.scale(speed / len);
        else step = step.scale(Math.min(1, 0.55 + 0.45 * len / Math.max(1e-3, speed)));
        if (len > 64) step = want.subtract(position());
        setPos(getX() + step.x, getY() + step.y, getZ() + step.z);
        setDeltaMovement(step);

        // Face the target if she has one, otherwise the way he faces (or the way she is flying while piloted).
        LivingEntity t = target();
        float yaw;
        if (held() >= 0 && hold() != HOLD_WAIST) {
            // Somebody swung round by her is behind her half the time: she doesn't turn after them.
            yaw = getYRot();
        } else if (t != null) {
            Vec3 d = t.position().subtract(position());
            yaw = (float) (Mth.atan2(d.z, d.x) * Mth.RAD_TO_DEG) - 90f;
        } else if (faceToward != null) {
            Vec3 d = faceToward.subtract(position());
            yaw = (float) (Mth.atan2(d.z, d.x) * Mth.RAD_TO_DEG) - 90f;
        } else if (has(PILOTED) && step.horizontalDistanceSqr() > 0.01) {
            yaw = (float) (Mth.atan2(step.z, step.x) * Mth.RAD_TO_DEG) - 90f;
        } else {
            yaw = o.getYRot();
        }
        setYRot(Mth.approachDegrees(getYRot(), yaw, 25f));
        setYHeadRot(getYRot());
    }

    /** One tick of flight from the player's movement keys, relative to where they look (jump rises, sneak sinks). */
    private Vec3 pilot(ServerPlayer p) {
        Input in = p.getLastClientInput();
        float yaw = p.getYRot() * Mth.DEG_TO_RAD;
        Vec3 fwd = new Vec3(-Mth.sin(yaw), 0, Mth.cos(yaw));
        Vec3 left = new Vec3(fwd.z, 0, -fwd.x);
        Vec3 d = Vec3.ZERO;
        if (in.forward()) d = d.add(fwd);
        if (in.backward()) d = d.subtract(fwd);
        if (in.left()) d = d.add(left);
        if (in.right()) d = d.subtract(left);
        if (in.jump()) d = d.add(0, 0.6, 0);
        if (in.shift()) d = d.add(0, -0.6, 0);
        return d.lengthSqr() < 1e-4 ? Vec3.ZERO : d.normalize().scale(1.4);
    }

    @Override
    public boolean shouldRenderAtSqrDistance(double distance) {
        return distance < 160 * 160;
    }
}
