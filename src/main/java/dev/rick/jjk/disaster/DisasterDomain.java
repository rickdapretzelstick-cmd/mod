package dev.rick.jjk.disaster;

import dev.rick.jjk.config.JJKConfig;
import dev.rick.jjk.core.combat.AttackTag;
import dev.rick.jjk.core.combat.Combat;
import dev.rick.jjk.core.combat.Duel;
import dev.rick.jjk.core.combat.Hit;
import dev.rick.jjk.core.combat.HitResolver;
import dev.rick.jjk.core.combat.Knockback;
import dev.rick.jjk.core.domain.DomainDefinition;
import dev.rick.jjk.core.domain.DomainInstance;
import dev.rick.jjk.core.domain.structure.StructureSpec;
import dev.rick.jjk.core.fx.Fx;
import dev.rick.jjk.registry.ModBlocks;
import dev.rick.jjk.registry.ModDamageTypes;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.phys.Vec3;

/**
 * What each of the three disasters opens, once, when it is half done for. In there it can't miss: what its element does to you finds you
 * every so often wherever you are (behind your guard, half of it). It is out as soon as its owner has been hurt enough in there, or beaten by another domain.
 */
public record DisasterDomain(String id, String displayName, int clashColor, Element element, Block shell, Block floor) implements DomainDefinition {
    /** Jogo's: the inside of a volcano. */
    public static final DisasterDomain COFFIN = new DisasterDomain("coffin_of_the_iron_mountain", "Coffin of the Iron Mountain", 0xFFFF7A2A, Element.FIRE, ModBlocks.COFFIN_BARRIER, ModBlocks.COFFIN_FLOOR);
    /** Hanami's, which the show never gets to see. */
    public static final DisasterDomain SEA_OF_LIGHT = new DisasterDomain("ceremonial_sea_of_light", "Ceremonial Sea of Light", 0xFFF7D56A, Element.WOOD, ModBlocks.GROVE_BARRIER, ModBlocks.GROVE_FLOOR);
    /** Dagon's: a beach, in fine weather. */
    public static final DisasterDomain SKANDHA = new DisasterDomain("horizon_of_the_captivating_skandha", "Horizon of the Captivating Skandha", 0xFF4FC8F0, Element.WATER, ModBlocks.SHORE_BARRIER, ModBlocks.SHORE_FLOOR);

    private static final int RADIUS = 21, EVERY = 24, FIRST = 30;

    public static boolean is(String id) {
        return of(id) != null;
    }

    public static @org.jetbrains.annotations.Nullable DisasterDomain of(String id) {
        return COFFIN.id.equals(id) ? COFFIN : SEA_OF_LIGHT.id.equals(id) ? SEA_OF_LIGHT : SKANDHA.id.equals(id) ? SKANDHA : null;
    }

    @Override
    public double radius(LivingEntity owner) {
        return RADIUS;
    }

    @Override
    public int duration(LivingEntity owner) {
        return JJKConfig.get().disasters.domainTicks;
    }

    @Override
    public int formingTicks() {
        return 26;
    }

    @Override
    public StructureSpec structure(LivingEntity owner) {
        JJKConfig.Domain cfg = JJKConfig.get().domain;
        return new StructureSpec(RADIUS, Math.max(1, cfg.shellThickness), shell.defaultBlockState(), floor.defaultBlockState(), cfg.clearInterior);
    }

    @Override
    public boolean closedBarrier() {
        return true;
    }

    @Override
    public void applySureHit(DomainInstance domain, LivingEntity target, int inside) {
        if (inside < FIRST || inside % EVERY != 0) return;
        boolean guards = Combat.isGuarding(target);
        float damage = 2.2f * JJKConfig.get().disasters.damage * (guards ? 0.5f : 1);
        if (guards) damage = Math.min(damage, Duel.spare(domain.owner, target));
        Fx.play(domain.level, "dis_sure_" + element.id, target.getBoundingBox().getCenter(), Vec3.ZERO, guards ? 0.6f : 1, target.getId());
        if (damage <= 0) return;
        HitResolver.resolve(Hit.builder(domain.owner, id).type(ModDamageTypes.SURE_HIT).damage(damage).tag(AttackTag.SURE_HIT, AttackTag.TECHNIQUE, AttackTag.UNBLOCKABLE, AttackTag.BYPASS_INFINITY)
                .origin(domain.center).knockback(Knockback.NONE).noComboScaling().hitstun(0).build(), target);
    }

    @Override
    public boolean burnoutOnCollapse(DomainInstance domain, DomainInstance.EndReason reason) {
        return false;
    }
}
