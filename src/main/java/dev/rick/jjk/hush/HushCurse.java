package dev.rick.jjk.hush;

import dev.rick.jjk.config.JJKConfig;
import dev.rick.jjk.sanctum.Sanctums;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Difficulty;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

/** What every curse of the Hush has in common: it is nowhere else, it isn't saved, and it hunts by what it hears. */
public abstract class HushCurse extends Monster {
    /** How far off each is heard over open ground, in blocks. */
    public static final double SNEAKING = 2.5, WALKING = 11, FIGHTING = 15, SPRINTING = 21;
    /** How much of that is left through a wall, and how near to a fighter's place they still come. */
    private static final double MUFFLED = 0.6, KEEP_OFF = 44;
    /** With nobody within this it is gone. */
    static final double FORGOTTEN = 100;

    private int alone;

    protected HushCurse(EntityType<? extends HushCurse> type, Level level) {
        super(type, level);
    }

    /** Its health and its blows, by the setting. */
    public void strengthen(double by) {
        for (var a : new net.minecraft.core.Holder[] {Attributes.MAX_HEALTH, Attributes.ATTACK_DAMAGE}) {
            @SuppressWarnings("unchecked") var i = getAttribute((net.minecraft.core.Holder<net.minecraft.world.entity.ai.attributes.Attribute>) a);
            if (i != null) i.setBaseValue(i.getBaseValue() * by);
        }
        setHealth(getMaxHealth());
    }

    // ---------------------------------------------------------------- where it may be

    @Override
    public void tick() {
        if (level() instanceof ServerLevel l && (!Hush.is(l) || l.getDifficulty() == Difficulty.PEACEFUL || !JJKConfig.get().hush.curses)) {
            discard();
            return;
        }
        super.tick();
        if (level() instanceof ServerLevel l && tickCount % 20 == 0) {
            alone = l.getNearestPlayer(this, FORGOTTEN) == null ? alone + 1 : 0;
            if (alone > 5) discard();
        }
    }

    @Override
    public void checkDespawn() {}

    @Override
    public boolean canUsePortal(boolean ignorePassenger) {
        return false;
    }

    @Override
    public boolean canBeLeashed() {
        return false;
    }

    // ---------------------------------------------------------------- what it hears

    /** Whether somebody is there for it at all. */
    public static boolean there(ServerPlayer p) {
        return p.isAlive() && !p.isSpectator() && !p.isCreative() && !Sanctums.playing(p) && HushPlaces.near(p.level(), p.position(), KEEP_OFF) == null;
    }

    /** From how far off somebody is heard right now. */
    public static double noise(ServerPlayer p) {
        if (!there(p)) return 0;
        Vec3 v = p.getKnownMovement();
        double n = v.x * v.x + v.z * v.z < 0.0004 ? 0 : p.isShiftKeyDown() || p.isCrouching() ? SNEAKING : p.isSprinting() ? SPRINTING : WALKING;
        if (!p.isShiftKeyDown() && (v.y > 0.1 || p.fallDistance > 1.5)) n = Math.max(n, WALKING);
        return p.isSwinging() || p.hurtTime > 0 ? Math.max(n, FIGHTING) : n;
    }

    /** How clearly it hears somebody: 0 not at all, 1 right beside it. */
    protected double hears(ServerPlayer p) {
        double n = noise(p);
        if (n == 0) return 0;
        double d = p.distanceTo(this);
        if (d > n) return 0;
        if (d > n * MUFFLED && !hasLineOfSight(p)) return 0;
        return 1 - d / n * 0.999;
    }

    /** The one it hears best. */
    protected @Nullable ServerPlayer loudest() {
        ServerPlayer best = null;
        double most = 0;
        for (ServerPlayer p : ((ServerLevel) level()).players()) {
            double h = p.distanceToSqr(this) > SPRINTING * SPRINTING ? 0 : hears(p);
            if (h > most) {
                most = h;
                best = p;
            }
        }
        return best;
    }

    /** Whether somebody is in front of its eyes, with nothing between. */
    protected boolean sees(LivingEntity e, double range) {
        Vec3 to = e.position().subtract(position()).multiply(1, 0, 1);
        double d = to.length();
        return d <= range && (d < 3 || to.scale(1 / d).dot(Vec3.directionFromRotation(0, yBodyRot)) > 0.2) && hasLineOfSight(e);
    }

    // ---------------------------------------------------------------- its end

    /** For how long it lies there. */
    protected abstract int dying();

    @Override
    protected void tickDeath() {
        deathTime++;
        if (!(level() instanceof ServerLevel l)) return;
        if (deathTime > dying() - 14) l.sendParticles(ParticleTypes.WHITE_ASH, getX(), getY() + 0.4, getZ(), 14, getBbWidth() * 0.6, 0.3, getBbWidth() * 0.6, 0.02);
        if (deathTime >= dying() && !isRemoved()) remove(Entity.RemovalReason.KILLED);
    }

    @Override
    public boolean causeFallDamage(double distance, float mod, DamageSource source) {
        return false;
    }
}
