package dev.rick.jjk.core.combat;

import dev.rick.jjk.config.JJKConfig;
import dev.rick.jjk.core.ability.Casters;
import dev.rick.jjk.registry.ModDamageTypes;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import org.jetbrains.annotations.Nullable;

import java.util.Map;
import java.util.WeakHashMap;

/**
 * Player against player. Every damage number in the config is on Jujutsu Shenanigans' scale, where a fighter has 100
 * health; a Minecraft player has 20. On mobs the numbers are used as they are. On another player who has a technique they
 * are worth a fifth (a move that says 15 takes 15% of a full bar), so a fight lasts as long as it does there. Around that:
 * no single blow takes more than a share of the bar however big its number, armour helps but doesn't make anyone immune,
 * and eating doesn't heal through a fight.
 *
 * <p>Moves keep writing plain damage; {@link HitResolver} converts it. Code that compares damage with someone's health has
 * to ask here ({@link #kills}, {@link #health}, {@link #max}), because the two are on different scales.
 */
public final class Duel {
    private Duel() {}

    /** Player → game time another player's technique last hurt them, or theirs hurt another player. */
    private static final Map<LivingEntity, Long> FOUGHT = new WeakHashMap<>();
    /** One of our blows is being taken by a player from a player right now (their armour is read differently). */
    private static boolean landing;

    private static JJKConfig.General cfg() {
        return JJKConfig.get().general;
    }

    public static boolean on(@Nullable LivingEntity attacker, @Nullable LivingEntity target) {
        return attacker instanceof Player && target instanceof Player && attacker != target
                && (Casters.active(target) != null || dev.rick.jjk.mahito.Worn.locks(target));
    }

    /** What one point of a move's damage is worth in {@code target}'s health. */
    public static float scale(@Nullable LivingEntity attacker, @Nullable LivingEntity target) {
        return on(attacker, target) ? Math.max(0.001f, cfg().playerDamage) : 1f;
    }

    /** {@code target}'s health, in the damage numbers of {@code attacker}'s moves. */
    public static float health(LivingEntity attacker, LivingEntity target) {
        return target.getHealth() / scale(attacker, target);
    }

    public static float max(LivingEntity attacker, LivingEntity target) {
        return target.getMaxHealth() / scale(attacker, target);
    }

    /** The most a hit that must not kill may deal (it leaves a health point). */
    public static float spare(LivingEntity attacker, LivingEntity target) {
        return Math.max(0, target.getHealth() - 1f) / scale(attacker, target);
    }

    /** The health a blow of {@code damage} takes. */
    public static float deals(LivingEntity attacker, LivingEntity target, float damage) {
        return on(attacker, target) ? Math.min(damage * scale(attacker, target), target.getMaxHealth() * cfg().playerHitCap) : damage;
    }

    /** Whether a blow of {@code damage} would finish {@code target}. */
    public static boolean kills(LivingEntity attacker, LivingEntity target, float damage) {
        return target.getHealth() <= deals(attacker, target, damage);
    }

    /** Low enough for a finisher ({@code threshold}: the share of a full bar, for anything that isn't a fighter's player). */
    public static boolean finishable(LivingEntity target, float threshold) {
        if (target instanceof Player && Casters.active(target) != null) threshold = Math.min(threshold, cfg().playerFinisher);
        return target.isAlive() && target.getHealth() <= target.getMaxHealth() * threshold;
    }

    /** What a move costs its own user: on the same scale. */
    public static float self(LivingEntity user, float amount) {
        return user instanceof Player ? amount * cfg().playerDamage : amount;
    }

    /** What a move's flat heal gives its user: whole against mobs, on the fight's scale against a player. */
    public static float heal(LivingEntity user, float amount) {
        return fighting(user) ? amount * cfg().playerDamage : amount;
    }

    /** Whether they traded blows with another player a moment ago. */
    public static boolean fighting(LivingEntity e) {
        Long at = FOUGHT.get(e);
        return at != null && e.level().getGameTime() - at < cfg().playerRegenPause && e.level().getGameTime() >= at;
    }

    static void land(LivingEntity attacker, LivingEntity target, Runnable blow) {
        boolean was = landing;
        landing = on(attacker, target);
        if (landing) {
            FOUGHT.put(attacker, attacker.level().getGameTime());
            FOUGHT.put(target, target.level().getGameTime());
        }
        try {
            blow.run();
        } finally {
            landing = was;
        }
    }

    /** Something that isn't a move (a sword out of the hand, an arrow) from one fighter to another: the same scale holds. */
    private static boolean plain(LivingEntity target, DamageSource source) {
        return !landing && !ModDamageTypes.isOurs(source) && !source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)
                && source.getEntity() instanceof LivingEntity a && on(a, target) && Casters.active(a) != null;
    }

    /** Armour points take {@code after} of {@code amount}: in a duel a full set only takes so much off. */
    public static float throughArmor(LivingEntity target, DamageSource source, float amount, float after) {
        if (cursed(source)) return Math.max(after, amount * (1 - cfg().curseArmor * Math.min(1f, target.getArmorValue() / 20f)));
        boolean plain = plain(target, source);
        if (!landing && !plain) return after;
        after = Math.max(after, amount * (1 - cfg().playerArmor * Math.min(1f, target.getArmorValue() / 20f)));
        if (!plain) return after;
        FOUGHT.put((LivingEntity) source.getEntity(), target.level().getGameTime());
        FOUGHT.put(target, target.level().getGameTime());
        return after * cfg().playerDamage;
    }

    /** A curse's doing: armour is next to nothing to it. */
    private static boolean cursed(DamageSource source) {
        return source.getEntity() instanceof dev.rick.jjk.curse.Curse;
    }

    /** The same for enchantments and potions. (Against a curse only what is on the armour counts for nothing; a potion of Resistance does its work.) */
    public static float throughProtection(LivingEntity target, DamageSource source, float amount, float after) {
        if (cursed(source)) {
            var r = target.getEffect(net.minecraft.world.effect.MobEffects.RESISTANCE);
            float left = r == null ? 1 : Math.max(0, 1 - 0.2f * (r.getAmplifier() + 1));
            return Math.max(after, amount * left * (1 - cfg().curseArmor));
        }
        return landing || plain(target, source) ? Math.max(after, amount * (1 - cfg().playerProtection)) : after;
    }
}
