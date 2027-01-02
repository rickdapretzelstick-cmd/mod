package dev.rick.jjk.curse;

import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.Nullable;

/**
 * An arm of the shaggy curse's, lying where it came off ({@link Shaggy}). It is still its arm: what is done to it is done to the curse, wherever
 * that is by now. Once.
 */
public class ShaggyArm extends PathfinderMob implements Curse {
    private static final EntityDataAccessor<Boolean> SPENT = SynchedEntityData.defineId(ShaggyArm.class, EntityDataSerializers.BOOLEAN);
    @Nullable private Shaggy of;
    private int gone = -1;

    public ShaggyArm(EntityType<? extends ShaggyArm> type, Level level) {
        super(type, level);
        setPersistenceRequired();
        xpReward = 0;
    }

    public static AttributeSupplier.Builder attributes() {
        return createMobAttributes().add(Attributes.MAX_HEALTH, 100).add(Attributes.MOVEMENT_SPEED, 0).add(Attributes.KNOCKBACK_RESISTANCE, 1);
    }

    void of(Shaggy s) {
        of = s;
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder b) {
        super.defineSynchedData(b);
        b.define(SPENT, false);
    }

    /** It has been struck: nothing in it moves any more. */
    public boolean spent() {
        return entityData.get(SPENT);
    }

    @Override
    public void tick() {
        super.tick();
        if (level().isClientSide()) return;
        if (gone > 0 && --gone == 0 || of == null || of.isRemoved() && gone < 0 || tickCount > 1200) discard();
    }

    @Override
    public boolean hurtServer(ServerLevel level, DamageSource source, float amount) {
        if (source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)) return super.hurtServer(level, source, amount);
        // (Its own curse doesn't strike it; and not in the tick it comes off in, with the same blow.)
        if (gone > 0 || tickCount < 8 || of == null || source.getEntity() == of || !(source.getEntity() instanceof LivingEntity by)) return false;
        entityData.set(SPENT, true);
        gone = 50;
        dev.rick.jjk.core.fx.Fx.play(level, "sh_nail", position().add(0, 0.3, 0), by.getLookAngle(), 1, getId());
        of.feels(level, by);
        return true;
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
