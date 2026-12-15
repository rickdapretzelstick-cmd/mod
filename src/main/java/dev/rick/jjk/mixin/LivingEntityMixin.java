package dev.rick.jjk.mixin;

import dev.rick.jjk.core.ability.AbilityCaster;
import dev.rick.jjk.core.ability.CasterHolder;
import dev.rick.jjk.core.combat.CombatHolder;
import dev.rick.jjk.core.combat.CombatState;
import dev.rick.jjk.core.combat.CombatTicker;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(LivingEntity.class)
public abstract class LivingEntityMixin implements CombatHolder, CasterHolder {
    /** Falls from height a move created don't hurt: only the drop below the launch point counts. */
    @org.spongepowered.asm.mixin.injection.ModifyVariable(method = "causeFallDamage", at = @At("HEAD"), argsOnly = true, ordinal = 0)
    private float jjk$launchFall(float fallDistance) {
        LivingEntity self = (LivingEntity) (Object) this;
        if (self.level().isClientSide()) return fallDistance;
        return (float) dev.rick.jjk.core.combat.LaunchHeight.adjust(self, fallDistance);
    }

    @Unique private CombatState jjk$combat;
    @Unique private AbilityCaster jjk$caster;

    @Override
    public CombatState jjk$combat() {
        if (jjk$combat == null) jjk$combat = new CombatState();
        return jjk$combat;
    }

    @Override
    public CombatState jjk$combatOrNull() {
        return jjk$combat;
    }

    @Override
    public AbilityCaster jjk$caster() {
        if (jjk$caster == null) jjk$caster = new AbilityCaster((LivingEntity) (Object) this);
        return jjk$caster;
    }

    @Override
    public AbilityCaster jjk$casterOrNull() {
        return jjk$caster;
    }

    @Inject(method = "tick", at = @At("TAIL"))
    private void jjk$tick(CallbackInfo ci) {
        if (jjk$combat != null || jjk$caster != null) CombatTicker.tick((LivingEntity) (Object) this, jjk$combat, jjk$caster);
    }

    /**
     * Statuses that lift or pin an entity scale its gravity (hang time for combos, weightless while pulled). 1.20.1 has
     * no getDefaultGravity: gravity is travel()'s first double local (0.08, or 0.01 with Slow Falling).
     */
    @org.spongepowered.asm.mixin.injection.ModifyVariable(method = "travel", at = @At("STORE"), ordinal = 0)
    private double jjk$gravity(double gravity) {
        if (jjk$combat != null) {
            float scale = jjk$combat.gravityScale();
            if (scale != 1f) return gravity * scale;
        }
        return gravity;
    }

    /** For {@link dev.rick.jjk.compat.DamageEvents#AFTER_DAMAGE}: health + absorption before the outermost hurt(). */
    @Unique private float jjk$hpBefore;
    @Unique private int jjk$hurtDepth;

    @Inject(method = "hurt", at = @At("HEAD"))
    private void jjk$hurtHead(net.minecraft.world.damagesource.DamageSource source, float amount, CallbackInfoReturnable<Boolean> cir) {
        LivingEntity self = (LivingEntity) (Object) this;
        if (jjk$hurtDepth++ == 0) jjk$hpBefore = self.getHealth() + self.getAbsorptionAmount();
        // 1.20.1 has no #minecraft:bypasses_cooldown (later versions do, and the mod tags its damage with it): a tagged
        // hit lands in full even inside the half-second after another, as a combo needs.
        if (source.is(JJK$BYPASSES_COOLDOWN)) self.invulnerableTime = 0;
    }

    @Unique
    private static final net.minecraft.tags.TagKey<net.minecraft.world.damagesource.DamageType> JJK$BYPASSES_COOLDOWN = net.minecraft.tags.TagKey.create(
            net.minecraft.core.registries.Registries.DAMAGE_TYPE, new net.minecraft.resources.ResourceLocation("minecraft", "bypasses_cooldown"));

    @Inject(method = "hurt", at = @At("RETURN"))
    private void jjk$hurtReturn(net.minecraft.world.damagesource.DamageSource source, float amount, CallbackInfoReturnable<Boolean> cir) {
        if (--jjk$hurtDepth > 0) return;
        jjk$hurtDepth = 0;
        LivingEntity self = (LivingEntity) (Object) this;
        if (self.level().isClientSide() || !cir.getReturnValue()) return;
        float taken = Math.max(0f, jjk$hpBefore - (self.getHealth() + self.getAbsorptionAmount()));
        dev.rick.jjk.compat.DamageEvents.AFTER_DAMAGE.invoker().afterDamage(self, source, amount, taken, false);
    }

    /** Movement-locking statuses stop walking and jumping (mobs and players alike, both sides). */
    @Inject(method = "isImmobile", at = @At("RETURN"), cancellable = true)
    private void jjk$immobile(CallbackInfoReturnable<Boolean> cir) {
        if (!cir.getReturnValue() && jjk$combat != null && jjk$combat.movementLocked()) cir.setReturnValue(true);
    }
}
