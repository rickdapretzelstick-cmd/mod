package dev.rick.jjk.core.domain;

import net.minecraft.world.entity.LivingEntity;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.function.BiPredicate;

/**
 * Who a domain's effects don't reach: someone holding a Simple Domain of their own. A domain does more than hit (Unlimited
 * Void overloads the mind without any attack a defense could answer), so {@link DomainManager} asks here before it does
 * anything to a victim. A warded victim still gets the domain's {@link DomainDefinition#applyWarded damaging sure-hits}, which their own
 * defense then answers one by one.
 */
public final class DomainWards {
    private static final List<BiPredicate<LivingEntity, DomainInstance>> WARDS = new ArrayList<>();

    private DomainWards() {}

    public static synchronized void register(BiPredicate<LivingEntity, DomainInstance> ward) {
        WARDS.add(ward);
    }

    /** Whether {@code victim} is protected from {@code domain} right now (null: an instant domain with no instance). */
    public static boolean warded(LivingEntity victim, @Nullable DomainInstance domain) {
        for (var w : WARDS) if (w.test(victim, domain)) return true;
        return false;
    }
}
