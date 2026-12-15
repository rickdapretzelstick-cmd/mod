package dev.rick.jjk.compat;

import net.fabricmc.fabric.api.event.Event;
import net.fabricmc.fabric.api.event.EventFactory;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;

/** Stands in for Fabric API's ServerLivingEntityEvents.AFTER_DAMAGE (not in 1.20.1's); fired by LivingEntityMixin. */
public final class DamageEvents {
    private DamageEvents() {}

    @FunctionalInterface
    public interface AfterDamage {
        void afterDamage(LivingEntity entity, DamageSource source, float baseDamageTaken, float damageTaken, boolean blocked);
    }

    public static final Event<AfterDamage> AFTER_DAMAGE = EventFactory.createArrayBacked(AfterDamage.class, listeners -> (e, s, base, taken, blocked) -> {
        for (AfterDamage l : listeners) l.afterDamage(e, s, base, taken, blocked);
    });
}
