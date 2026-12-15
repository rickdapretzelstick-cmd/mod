package dev.rick.jjk.miwa;

import dev.rick.jjk.JJK;
import dev.rick.jjk.core.ability.Ability;
import dev.rick.jjk.core.ability.AbilityCaster;
import dev.rick.jjk.core.ability.AbilityContext;
import dev.rick.jjk.core.ability.AbilityInstance;
import dev.rick.jjk.core.ability.AbilitySlot;
import dev.rick.jjk.core.ability.common.DashAbility;
import dev.rick.jjk.core.ability.common.GuardAbility;
import dev.rick.jjk.core.character.JJKCharacter;
import dev.rick.jjk.core.combat.Combat;
import dev.rick.jjk.core.combat.CombatState;
import dev.rick.jjk.core.combat.CombatStatus;
import dev.rick.jjk.core.combat.melee.MeleeMoveset;
import dev.rick.jjk.core.fx.Fx;
import dev.rick.jjk.hakari.HakariCombat;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/**
 * Kasumi Miwa, New Shadow Style (docs/MIWA_KIT_PROMPT.md). 90 max HP, no innate technique: a sheathed katana and one
 * stance that the whole kit branches from.
 * <ul>
 *   <li>2, Simple Domain (hold): the stance and its circle; release to draw (the Perfect Draw on someone entering).</li>
 *   <li>While holding 2: 1 Rising Draw (someone inside) or Scabbard Lure (nobody), 3 Passing Cut, 4 Piercing Flurry,
 *       R the parry (a parried blow makes 1, 3 or 4 free for a moment).</li>
 *   <li>Off the stance: 1 Scabbard Toss, 3 a short Passing Cut, 4 a short Piercing Flurry, R Iai Step. Their hits take
 *       time off the stance's cooldown.</li>
 *   <li>G: nothing yet (no Awakening); the shared domain counter still answers on it.</li>
 * </ul>
 */
public final class MiwaCharacter extends JJKCharacter {
    public static final String ID = "miwa";
    private static final ResourceLocation HEALTH_ID = JJK.id("new_shadow_health");

    private final MeleeMoveset katana = new MeleeMoveset("miwa_", "miwa_", 0.95f, 1.0f, 1.05f, 1.0f, true, false, MiwaCombat::katanaSwing);

    public MiwaCharacter() {
        super(ID);
        bind(AbilitySlot.DASH, new DashAbility());
        bind(AbilitySlot.GUARD, new GuardAbility());
        bind(AbilitySlot.SKILL_1, new ScabbardAbility());
        bind(AbilitySlot.SKILL_2, new SimpleDomainAbility());
        bind(AbilitySlot.SKILL_3, new PassingCutAbility());
        bind(AbilitySlot.SKILL_4, new PiercingFlurryAbility());
        bind(AbilitySlot.SKILL_5, new IaiStepAbility());
        MiwaCombat.hook();
    }

    @Override
    public String displayName() {
        return "Miwa";
    }

    @Override
    public String title() {
        return "New Shadow Style";
    }

    @Override
    public String description() {
        return "No technique, only a sheathed katana and a stance. Hold 2 to plant Simple Domain and read what comes in: release to draw, or answer with Rising Draw, Passing Cut, Piercing Flurry or a parry.";
    }

    @Override
    public float maxEnergy() {
        return MiwaCombat.cfg().maxCursedEnergy;
    }

    @Override
    public float regenPerSecond() {
        return MiwaCombat.cfg().regenPerSecond;
    }

    @Override
    public MeleeMoveset melee() {
        return katana;
    }

    @Override
    public boolean interceptInput(AbilityCaster caster, AbilitySlot slot, Ability ability, @Nullable Entity targetHint) {
        LivingEntity user = caster.owner;
        if (!(user.level() instanceof ServerLevel level)) return false;
        boolean branchKey = slot == AbilitySlot.SKILL_1 || slot == AbilitySlot.SKILL_3 || slot == AbilitySlot.SKILL_4;
        SimpleDomainAbility.Instance stance = SimpleDomainAbility.stance(user);
        if (stance != null) {
            // R in the stance: the parry (a press while R waits its cooldown does nothing).
            if (slot == AbilitySlot.SKILL_5) {
                stance.pressParry();
                return true;
            }
            if (!branchKey) return false;
            if (!caster.isReady(slot)) return false;
            AbilityContext ctx = new AbilityContext(caster, user, level, slot, 0, 0, targetHint);
            List<LivingEntity> inside = stance.insideNow();
            LivingEntity target = MiwaCombat.pick(inside, targetHint);
            if (slot == AbilitySlot.SKILL_1) {
                if (target != null) {
                    start(caster, slot, ability, ScabbardAbility.rising(ctx, target), false);
                } else if (!MiwaState.of(user).scabbardOut) {
                    // Scabbard Lure: thrown from the stance, which stays up.
                    caster.startCooldown(slot, ability.cooldown(caster));
                    caster.addOverlay(ScabbardAbility.lure(ctx, stance));
                }
                return true;
            }
            if (target == null) {
                Fx.play(level, "miwa_branch_empty", user.position().add(0, 1.0, 0), HakariCombat.flat(user), 1f, user.getId());
                return true;
            }
            start(caster, slot, ability, slot == AbilitySlot.SKILL_3 ? PassingCutAbility.stanceForm(ctx, target) : PiercingFlurryAbility.stanceForm(ctx, target), false);
            return true;
        }
        // A parried blow: for a moment 1, 3 or 4 is free, aimed at whoever threw it.
        MiwaState s = MiwaState.of(user);
        if (branchKey && s.free(level.getGameTime())) {
            LivingEntity t = s.freeTarget;
            s.freeUntil = -1;
            s.freeTarget = null;
            if (MiwaCombat.canTarget(user, t) && t.distanceTo(user) < 8) {
                AbilityContext ctx = new AbilityContext(caster, user, level, slot, 0, 0, t);
                AbilityInstance inst = switch (slot) {
                    case SKILL_1 -> ScabbardAbility.rising(ctx, t);
                    case SKILL_3 -> PassingCutAbility.stanceForm(ctx, t);
                    default -> PiercingFlurryAbility.stanceForm(ctx, t);
                };
                start(caster, slot, ability, inst, true);
                return true;
            }
        }
        return false;
    }

    /** A branch takes over from the stance (ending it, which starts the stance's cooldown). */
    private static void start(AbilityCaster caster, AbilitySlot slot, Ability ability, AbilityInstance inst, boolean free) {
        if (!free) caster.startCooldown(slot, ability.cooldown(caster));
        caster.begin(inst);
        Fx.play((ServerLevel) caster.owner.level(), free ? "miwa_free_follow" : "miwa_branch", caster.owner.position().add(0, 1.0, 0),
                HakariCombat.flat(caster.owner), 1f, caster.owner.getId());
    }

    @Override
    public void tick(AbilityCaster caster) {
        CombatState state = Combat.state(caster.owner);
        if (state.get(CombatStatus.NEW_SHADOW) < 20) state.set(CombatStatus.NEW_SHADOW, 200);
        applyHealth(caster);
    }

    /** New Shadow Style's 90 max HP. */
    private static void applyHealth(AbilityCaster caster) {
        AttributeInstance attr = caster.owner.getAttribute(Attributes.MAX_HEALTH);
        if (attr == null) return;
        double want = MiwaCombat.cfg().maxHealthShare - 1.0;
        AttributeModifier cur = attr.getModifier(dev.rick.jjk.compat.Attr.uuid(HEALTH_ID));
        if (cur != null && Math.abs(cur.getAmount() - want) < 1e-4) return;
        attr.removeModifier(dev.rick.jjk.compat.Attr.uuid(HEALTH_ID));
        if (want < 0) attr.addTransientModifier(dev.rick.jjk.compat.Attr.mod(HEALTH_ID, want, AttributeModifier.Operation.MULTIPLY_TOTAL));
        if (caster.owner.getHealth() > caster.owner.getMaxHealth()) caster.owner.setHealth(caster.owner.getMaxHealth());
    }

    @Override
    public void onAssigned(AbilityCaster caster) {
        applyHealth(caster);
    }

    @Override
    public void onDeath(AbilityCaster caster) {
        MiwaState.clear(caster.owner);
    }

    @Override
    public void onRemoved(AbilityCaster caster) {
        AttributeInstance attr = caster.owner.getAttribute(Attributes.MAX_HEALTH);
        if (attr != null) attr.removeModifier(dev.rick.jjk.compat.Attr.uuid(HEALTH_ID));
        CombatState st = Combat.state(caster.owner);
        st.remove(CombatStatus.NEW_SHADOW);
        st.remove(CombatStatus.KATANA);
        st.remove(CombatStatus.SCABBARD_OUT);
        MiwaState.clear(caster.owner);
    }

    /** Mid-chain she keeps her stance: walking slowly forward in it, never running. */
    @Override
    public float movementMultiplier(dev.rick.jjk.core.ability.AbilityCaster caster) {
        return MiwaCombat.inChain(caster.owner) ? 0.4f : 1f;
    }
}
