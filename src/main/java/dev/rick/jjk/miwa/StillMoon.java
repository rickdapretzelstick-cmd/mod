package dev.rick.jjk.miwa;

import dev.rick.jjk.config.JJKConfig;
import dev.rick.jjk.core.ability.Ability;
import dev.rick.jjk.core.ability.AbilityCaster;
import dev.rick.jjk.core.ability.AbilityContext;
import dev.rick.jjk.core.ability.AbilitySlot;
import dev.rick.jjk.core.ability.Casters;
import dev.rick.jjk.core.combat.AttackTag;
import dev.rick.jjk.core.combat.Combat;
import dev.rick.jjk.core.combat.CombatStatus;
import dev.rick.jjk.core.combat.Hit;
import dev.rick.jjk.core.combat.HitResult;
import dev.rick.jjk.core.combat.HitResolver;
import dev.rick.jjk.core.combat.Knockback;
import dev.rick.jjk.core.combat.Statuses;
import dev.rick.jjk.core.domain.DomainDefinition;
import dev.rick.jjk.core.domain.DomainInstance;
import dev.rick.jjk.core.domain.structure.StructureSpec;
import dev.rick.jjk.core.fx.Fx;
import dev.rick.jjk.registry.ModBlocks;
import dev.rick.jjk.registry.ModDamageTypes;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.WeakHashMap;

/**
 * Domain Expansion: Moon on Still Water. Her circle, as wide as the world: black water, a pale moon, and one rule, that
 * whatever moves is cut. (An original domain: she has none in the story.)
 * <ul>
 *   <li>Walking, jumping, dashing, swinging or starting a move breaks the water, and a cut comes for it: one every
 *       {@code stillEvery} ticks for as long as it goes on. It costs blood, never control, so paying for a counterattack is
 *       a choice.</li>
 *   <li>Standing still, guard up or not, nothing comes. But she can walk. Being knocked about by her isn't moving.</li>
 *   <li>At the end she slides the sword home. On the click the moon comes apart, and whoever is moving then takes the last,
 *       heavy cut.</li>
 * </ul>
 */
public final class StillMoon implements DomainDefinition {
    public static final StillMoon INSTANCE = new StillMoon();
    public static final String ID = "still_moon";
    /** How long before the end she starts to sheathe the sword, and when it clicks (tools/gen_miwa_anims.py, miwa_still_shut). */
    static final int SHUT_AT = 50, SHUT_CLICK = 24, SPLIT_AT = SHUT_AT - SHUT_CLICK;

    /** What the water knows about someone standing in it. */
    private static final class Trace {
        Vec3 last;
        int moving;
        long next;
    }

    private static final Map<DomainInstance, Map<UUID, Trace>> WATER = new WeakHashMap<>();

    private StillMoon() {}

    @Override
    public String id() {
        return ID;
    }

    @Override
    public int clashColor() {
        return 0xFFD6E4FF;
    }

    @Override
    public double radius(LivingEntity owner) {
        return MiwaCombat.cfg().stillRadius;
    }

    @Override
    public int duration(LivingEntity owner) {
        return MiwaCombat.cfg().stillDuration;
    }

    @Override
    public String displayName() {
        return "Moon on Still Water";
    }

    @Override
    public int formingTicks() {
        return MiwaCombat.cfg().stillFormationTicks;
    }

    @Override
    public int collapseTicks() {
        return 30;
    }

    @Override
    public StructureSpec structure(LivingEntity owner) {
        JJKConfig.Domain cfg = JJKConfig.get().domain;
        return new StructureSpec(MiwaCombat.cfg().stillRadius, Math.max(1, cfg.shellThickness), ModBlocks.MOON_BARRIER.defaultBlockState(),
                ModBlocks.MOON_FLOOR.defaultBlockState(), cfg.clearInterior);
    }

    @Override
    public boolean closedBarrier() {
        return true;
    }

    /** It is nothing but cuts: each one still comes, for a Simple Domain to turn aside. */
    @Override
    public void applyWarded(DomainInstance domain, LivingEntity target, int ticksInside) {
        applySureHit(domain, target, ticksInside);
    }

    @Override
    public void applySureHit(DomainInstance domain, LivingEntity target, int ticksInside) {
        JJKConfig.Miwa cfg = MiwaCombat.cfg();
        Trace tr = WATER.computeIfAbsent(domain, k -> new HashMap<>()).computeIfAbsent(target.getUUID(), k -> new Trace());
        boolean moving = moving(target, tr.last);
        tr.last = target.position();
        // A moment to understand where they are.
        if (domain.activeAge() <= cfg.stillGrace || !moving) {
            tr.moving = 0;
            return;
        }
        long now = domain.level.getGameTime();
        // The water breaks first; a couple of ticks later the cut is there.
        if (tr.moving++ == 0) Fx.play(domain.level, "miwa_still_ripple", target.position(), Vec3.ZERO, 1f, target.getId());
        if (tr.moving < cfg.stillReact || now < tr.next || domain.remaining() <= SPLIT_AT) return;
        tr.next = now + cfg.stillEvery;
        cut(domain, target, cfg.stillCut, false);
    }

    /** Whether someone is moving of their own will (thrown, stunned or falling doesn't count; nor does a raised guard). */
    static boolean moving(LivingEntity t, @org.jetbrains.annotations.Nullable Vec3 last) {
        if (Combat.actionsLocked(t)) return false;
        if (t.isSwinging()) return true;
        AbilityCaster c = Casters.getOrNull(t);
        if (c != null && (c.melee.isCommitted() || c.isCasting() && !Combat.isGuarding(t))) return true;
        if (t instanceof ServerPlayer p) {
            var in = p.getLastClientInput();
            return in.forward() || in.backward() || in.left() || in.right() || in.jump();
        }
        if (last == null || t.hurtTime > 0 && !t.onGround()) return false;
        double dx = t.getX() - last.x, dz = t.getZ() - last.z;
        return dx * dx + dz * dz > 0.03 * 0.03;
    }

    private static void cut(DomainInstance domain, LivingEntity t, float damage, boolean last) {
        Vec3 at = t.getBoundingBox().getCenter();
        double a = domain.level.getRandom().nextDouble() * Math.PI * 2;
        Vec3 along = new Vec3(Math.cos(a), (domain.level.getRandom().nextDouble() - 0.5) * 1.1, Math.sin(a)).normalize();
        Fx.play(domain.level, "miwa_still_cut", at, along, last ? 2f : 1f, t.getId());
        Hit.Builder b = Hit.builder(domain.owner, ID).type(ModDamageTypes.SURE_HIT).damage(damage)
                .tag(AttackTag.SURE_HIT, AttackTag.UNBLOCKABLE, AttackTag.BYPASS_INFINITY)
                .origin(domain.center).knockback(Knockback.NONE).noComboScaling().hitstun(last ? 20 : 0);
        if (last) b.tag(AttackTag.HEAVY);
        HitResult r = HitResolver.resolve(b.build(), t);
        if (last && r.connected() && t.isAlive()) Statuses.apply(t, CombatStatus.KNOCKDOWN, 30);
    }

    @Override
    public void onActivated(DomainInstance domain) {
        // The circle is the whole world now: she is free to walk it.
        AbilityCaster c = Casters.getOrNull(domain.owner);
        if (c == null) return;
        if (MiwaState.of(domain.owner).absolute) AbsoluteBattoAbility.over(c, false);
        else BattoCircleAbility.end(c, "spent");
    }

    @Override
    public void onTick(DomainInstance domain) {
        int left = domain.remaining();
        AbilityCaster c = Casters.getOrNull(domain.owner);
        if (left == SHUT_AT && c != null && !Combat.actionsLocked(domain.owner)) {
            // Whatever she is in the middle of goes on; the click comes all the same.
            Ability a = c.character() == null ? null : c.character().ability(AbilitySlot.SKILL_5, MiwaCharacter.VOW);
            if (a != null && (c.cast() == null || c.cast().isFinished()) && !c.melee.isCommitted()) {
                c.begin(new StillMoonAbility.Shut(a, new AbilityContext(c, domain.owner, domain.level, AbilitySlot.SKILL_5, 0, 0, null)));
            }
        }
        if (left != SPLIT_AT) return;
        Fx.play(domain.level, "miwa_still_split", domain.owner.position().add(0, 1, 0), Vec3.ZERO, domain.id, domain.owner.getId());
        for (var e : WATER.getOrDefault(domain, Map.of()).entrySet()) {
            if (e.getValue().moving > 0 && domain.level.getEntity(e.getKey()) instanceof LivingEntity t && t.isAlive() && domain.isVictim(t)) {
                cut(domain, t, MiwaCombat.cfg().stillLast, true);
            }
        }
    }

    @Override
    public void onRelease(DomainInstance domain, LivingEntity target) {
        Map<UUID, Trace> m = WATER.get(domain);
        if (m != null) m.remove(target.getUUID());
    }

    /** She has no technique to burn out. */
    @Override
    public boolean burnoutOnCollapse(DomainInstance domain, DomainInstance.EndReason reason) {
        return false;
    }
}
