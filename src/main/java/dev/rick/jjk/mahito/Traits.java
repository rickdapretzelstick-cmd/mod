package dev.rick.jjk.mahito;

import net.minecraft.core.Holder;
import net.minecraft.tags.EntityTypeTags;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.navigation.FlyingPathNavigation;
import net.minecraft.world.entity.ai.navigation.WaterBoundPathNavigation;
import net.minecraft.util.Mth;

import java.util.List;
import java.util.Set;

/** What a creature's body can do by itself, for a player who is in it. */
public final class Traits {
    /** What is taken over from the creature. */
    static final List<Holder<Attribute>> READ = List.of(Attributes.MAX_HEALTH, Attributes.MOVEMENT_SPEED, Attributes.ATTACK_DAMAGE, Attributes.ARMOR,
            Attributes.ARMOR_TOUGHNESS, Attributes.KNOCKBACK_RESISTANCE, Attributes.JUMP_STRENGTH, Attributes.STEP_HEIGHT, Attributes.ATTACK_KNOCKBACK, Attributes.CAMERA_DISTANCE);
    private static final Set<EntityType<?>> FLOATS = Set.of(EntityTypes.GHAST, EntityTypes.HAPPY_GHAST, EntityTypes.PHANTOM, EntityTypes.VEX, EntityTypes.BAT, EntityTypes.BLAZE);
    private static final Set<EntityType<?>> LEAPS = Set.of(EntityTypes.FROG, EntityTypes.RABBIT, EntityTypes.GOAT, EntityTypes.SLIME, EntityTypes.MAGMA_CUBE, EntityTypes.SULFUR_CUBE, EntityTypes.HORSE,
            EntityTypes.DONKEY, EntityTypes.MULE, EntityTypes.SKELETON_HORSE, EntityTypes.ZOMBIE_HORSE, EntityTypes.CAMEL, EntityTypes.BREEZE);

    private Traits() {}

    static double value(Mob m, Holder<Attribute> a) {
        boolean has = m.getAttribute(a) != null;
        if (a == Attributes.MOVEMENT_SPEED) {
            // A creature's speed counts twice in how it walks (and it hurries when it matters); a player's once.
            double s = has ? m.getAttributeValue(a) : 0.2;
            if (swims(m)) return 0.03;
            return Mth.clamp(s * s * 1.6, 0.05, 0.19);
        }
        if (a == Attributes.ATTACK_DAMAGE) return has ? Math.max(1, m.getAttributeValue(a)) : 1;
        if (a == Attributes.JUMP_STRENGTH) return LEAPS.contains(m.getType()) ? 0.72 : swims(m) ? 0.3 : 0.42;
        if (a == Attributes.STEP_HEIGHT) return Math.max(0.6, has ? m.getAttributeValue(a) : 0.6);
        // Seen from outside, from far enough to see all of it.
        if (a == Attributes.CAMERA_DISTANCE) return Math.max(has ? m.getAttributeValue(a) : 4, 2 + 1.7 * Math.max(m.getBbWidth(), m.getBbHeight()));
        return has ? m.getAttributeValue(a) : 0;
    }

    static boolean flies(Mob m) {
        return FLOATS.contains(m.getType()) || m.getNavigation() instanceof FlyingPathNavigation && m.getType() != EntityTypes.CHICKEN;
    }

    /** At home in water, and slow and clumsy out of it. */
    static boolean swims(Mob m) {
        return m.getNavigation() instanceof WaterBoundPathNavigation || m.getType() == EntityTypes.SQUID || m.getType() == EntityTypes.GLOW_SQUID;
    }

    /** Falls without hurting itself. */
    static boolean lands(Mob m) {
        return m.getType().builtInRegistryHolder().is(EntityTypeTags.FALL_DAMAGE_IMMUNE) || flies(m) || LEAPS.contains(m.getType()) || flutters(m.getType());
    }

    // By type alone (asked on the client too).

    public static boolean flutters(EntityType<?> t) {
        return t == EntityTypes.CHICKEN;
    }

    public static boolean climbs(EntityType<?> t) {
        return t == EntityTypes.SPIDER || t == EntityTypes.CAVE_SPIDER;
    }

    public static boolean breathesWater(EntityType<?> t) {
        return t.builtInRegistryHolder().is(EntityTypeTags.CAN_BREATHE_UNDER_WATER) || t.builtInRegistryHolder().is(EntityTypeTags.AQUATIC);
    }
}
