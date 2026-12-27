package dev.rick.jjk.miwa;

import dev.rick.jjk.JJK;
import dev.rick.jjk.config.JJKConfig;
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
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import org.jetbrains.annotations.Nullable;

/**
 * Kasumi Miwa, New Shadow Style (docs/MIWA_MOVESET.md). 90 max HP, no innate technique: a katana, its sheath, and
 * Batto Circle, the Simple Domain her style is built on. Two movesets on the same four keys, like Yuta's Rika mode:
 * <pre>
 *  key | normal                      | in Batto Circle ({@link #BATTO})
 *   1  | Three-Beat Form             | Perfect Draw
 *   2  | Evening Moon                | the parry
 *   3  | Piercing Advance            | Rising Moon
 *   4  | Crosscut Pursuit            | Batto Rush (1, 3 and 4 end the stance)
 *   R  | Batto Circle (enter)        | Batto Circle (leave)
 *   G  | Never Again (the vow)       | Never Again; again: the one swing
 * </pre>
 * No cursed energy: her moves run on their cooldowns, and G on a full Awakening meter ({@link AbsoluteBattoAbility}).
 * A parried blow makes 1, 3 or 4 free against the attacker for a moment. Off-stance hits take time off Batto Circle's
 * cooldown. She never awakens. After Never Again her sword stays sheathed for a while: the sheath, a dash and a guard are all
 * she has ({@link MiwaState#sealed}).
 */
public final class MiwaCharacter extends JJKCharacter {
    public static final String ID = "miwa";
    /** The Batto Circle moveset. */
    public static final int BATTO = 2;
    /** While she waits on the vow: the swing (G) or her domain (R). */
    public static final int VOW = 3;
    private static final Identifier HEALTH_ID = JJK.id("new_shadow_health");
    private static final Identifier ROOT_ID = JJK.id("miwa_root");

    private final MeleeMoveset katana = new MeleeMoveset("miwa_", "miwa_", 0.95f, 1.0f, 1.05f, 1.0f, true, false, MiwaCombat::katanaSwing);

    public MiwaCharacter() {
        super(ID);
        Ability dash = new DashAbility(), guard = new GuardAbility(), batto = new BattoCircleAbility(), absolute = new AbsoluteBattoAbility();
        bind(AbilitySlot.DASH, dash);
        bind(AbilitySlot.GUARD, guard);
        bind(AbilitySlot.SKILL_1, ThreeBeatAbility.create());
        bind(AbilitySlot.SKILL_2, EveningMoonAbility.create());
        bind(AbilitySlot.SKILL_3, PiercingAdvanceAbility.create());
        bind(AbilitySlot.SKILL_4, CrosscutPursuitAbility.create());
        bind(AbilitySlot.SKILL_5, batto);
        bind(AbilitySlot.ULTIMATE, absolute);

        bindMode(BATTO, AbilitySlot.DASH, dash);
        bindMode(BATTO, AbilitySlot.GUARD, guard);
        bindMode(BATTO, AbilitySlot.SKILL_1, PerfectDrawAbility.create());
        bindMode(BATTO, AbilitySlot.SKILL_2, new BattoParryAbility());
        bindMode(BATTO, AbilitySlot.SKILL_3, RisingMoonAbility.create());
        bindMode(BATTO, AbilitySlot.SKILL_4, BattoRushAbility.create());
        bindMode(BATTO, AbilitySlot.SKILL_5, batto);
        bindMode(BATTO, AbilitySlot.ULTIMATE, absolute);
        bindMode(VOW, AbilitySlot.ULTIMATE, absolute);
        bindMode(VOW, AbilitySlot.SKILL_5, new StillMoonAbility());
        MiwaCombat.hook();
    }

    @Override
    public int mode(AbilityCaster caster) {
        MiwaState s = MiwaState.of(caster.owner);
        return s.absolute ? VOW : s.batto ? BATTO : BASE;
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
        return "No technique: a sheathed katana and Batto Circle, her Simple Domain. Off the stance she presses in with Three-Beat Form, Piercing Advance and Crosscut Pursuit; press R to plant the circle and her keys become draw-cuts: Perfect Draw, Rising Moon, Batto Rush and a parry. No cursed energy. Fill the Awakening meter and G is Never Again: she vows the rest of her sword away for one swing. Nothing touches her while she waits, the longer she waits the farther and harder it cuts, and afterwards the sword stays in its sheath. Or press R while she waits: Domain Expansion, Moon on Still Water. Move in it and you are cut.";
    }

    @Override
    public float maxEnergy() {
        return 0;
    }

    @Override
    public float regenPerSecond() {
        return 0;
    }

    @Override
    public MeleeMoveset melee() {
        return katana;
    }

    /** The sheath alone, while the sword is shut in it. */
    @Override
    public MeleeMoveset melee(AbilityCaster caster) {
        if (!MiwaState.of(caster.owner).sealed(caster.owner.level().getGameTime())) return katana;
        JJKConfig.Miwa cfg = MiwaCombat.cfg();
        return new MeleeMoveset("miwa_", "miwa_sheath_", katana.damageMultiplier() * cfg.sealedDamage, 0.8f, 1.05f, cfg.sealedReach, true, false, null);
    }

    /** Not while she waits on the one swing: her hand stays on the hilt. */
    @Override
    public boolean canMelee(AbilityCaster caster) {
        return !MiwaState.of(caster.owner).absolute;
    }

    /** Not while the meter is paying to hold a domain off, nor while the ultimate it bought (or her domain) is up. */
    @Override
    public boolean gainsAwakening(AbilityCaster caster) {
        MiwaState s = MiwaState.of(caster.owner);
        return !s.absolute && dev.rick.jjk.core.domain.DomainManager.ownedBy(caster.owner) == null && caster.owner.level().getGameTime() - s.meterPaidAt > 1;
    }

    @Override
    public boolean interceptInput(AbilityCaster caster, AbilitySlot slot, Ability ability, @Nullable Entity targetHint) {
        LivingEntity user = caster.owner;
        if (!(user.level() instanceof ServerLevel level)) return false;
        MiwaState s = MiwaState.of(user);
        if (s.absolute) {
            // R is her domain instead of the swing.
            if (slot == AbilitySlot.SKILL_5 && !s.spending && (caster.cast() == null || caster.cast().isFinished())) return false;
            // G again is the swing (or lets go of what the blade is holding); nothing else moves her until it is over.
            if (slot == AbilitySlot.ULTIMATE) {
                AbilityInstance cur = caster.cast();
                if (cur instanceof AbsoluteDeflect d) d.letGo();
                else if (cur == null || cur.isFinished()) AbsoluteBattoAbility.swing(caster);
            }
            return true;
        }
        // Someone is opening a domain: hers answers (before the vow would spend the meter it needs).
        if (slot == AbilitySlot.ULTIMATE && dev.rick.jjk.core.domain.DomainCounter.tryCounter(caster)) return true;
        // Her sword is shut in its sheath.
        if (s.sealed(level.getGameTime()) && slot != AbilitySlot.GUARD && slot != AbilitySlot.DASH) return true;
        // She is rooted while a circle is up: a dash leaves the ordinary one; the ultimate she stands in until it is over.
        if (slot == AbilitySlot.DASH && s.batto && !(caster.cast() instanceof MiwaMove) && caster.cooldown(AbilitySlot.DASH) <= 0) BattoCircleAbility.end(caster, "dash");
        // R in the stance: she rises out of it (its cooldown starts). Not mid-move: the move finishes first.
        if (slot == AbilitySlot.SKILL_5 && s.batto) {
            AbilityInstance cur = caster.cast();
            if (cur == null || cur.isFinished() || cur instanceof BattoCircleAbility.Enter) BattoCircleAbility.end(caster, "manual");
            return true;
        }
        // A parried blow: for a moment 1, 3 or 4 is free (no cost, no cooldown), aimed at whoever threw it.
        boolean branchKey = slot == AbilitySlot.SKILL_1 || slot == AbilitySlot.SKILL_3 || slot == AbilitySlot.SKILL_4;
        if (branchKey && s.free(level.getGameTime())) {
            LivingEntity t = s.freeTarget;
            if (MiwaCombat.canTarget(user, t) && t.distanceTo(user) < 9) {
                AbilityInstance cur = caster.cast();
                if (cur != null && !cur.isFinished() && !(cur instanceof BattoParryAbility.Instance)) return false;
                s.freeUntil = -1;
                s.freeTarget = null;
                AbilityContext ctx = new AbilityContext(caster, user, level, slot, 0, 0, t);
                AbilityInstance inst = ability.activate(ctx);
                if (inst == null) return false;
                caster.begin(inst);
                Fx.play(level, "miwa_free_follow", user.position().add(0, 1.0, 0), HakariCombat.flat(user), 1f, user.getId());
                return true;
            }
        }
        return false;
    }

    @Override
    public void tick(AbilityCaster caster) {
        CombatState state = Combat.state(caster.owner);
        if (state.get(CombatStatus.NEW_SHADOW) < 20) state.set(CombatStatus.NEW_SHADOW, 200);
        BattoCircleAbility.tick(caster);
        AbsoluteBattoAbility.tickSeal(caster);
        applyRoot(caster);
        applyHealth(caster);
    }

    /** No jumping while a circle is up (nor walking: {@link #movementMultiplier}). */
    private static void applyRoot(AbilityCaster caster) {
        AttributeInstance attr = caster.owner.getAttribute(Attributes.JUMP_STRENGTH);
        if (attr == null) return;
        boolean rooted = MiwaState.of(caster.owner).batto && MiwaCombat.cfg().battoMoveSpeed <= 0;
        if (rooted == attr.hasModifier(ROOT_ID)) return;
        attr.removeModifier(ROOT_ID);
        if (rooted) attr.addTransientModifier(new AttributeModifier(ROOT_ID, -1, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));
    }

    /** New Shadow Style's 90 max HP. */
    private static void applyHealth(AbilityCaster caster) {
        AttributeInstance attr = caster.owner.getAttribute(Attributes.MAX_HEALTH);
        if (attr == null) return;
        double want = MiwaCombat.cfg().maxHealthShare - 1.0;
        AttributeModifier cur = attr.getModifier(HEALTH_ID);
        if (cur != null && Math.abs(cur.amount() - want) < 1e-4) return;
        attr.removeModifier(HEALTH_ID);
        if (want < 0) attr.addTransientModifier(new AttributeModifier(HEALTH_ID, want, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));
        if (caster.owner.getHealth() > caster.owner.getMaxHealth()) caster.owner.setHealth(caster.owner.getMaxHealth());
    }

    /** Her answer to a domain is her own domain, straight from the meter. */
    @Override
    public boolean awakensOnCounter() {
        return false;
    }

    @Override
    public void onAssigned(AbilityCaster caster) {
        applyHealth(caster);
    }

    @Override
    public void onDeath(AbilityCaster caster) {
        BattoCircleAbility.end(caster, "death");
        MiwaState.clear(caster.owner);
    }

    @Override
    public void onRemoved(AbilityCaster caster) {
        AttributeInstance attr = caster.owner.getAttribute(Attributes.MAX_HEALTH);
        if (attr != null) attr.removeModifier(HEALTH_ID);
        AttributeInstance jump = caster.owner.getAttribute(Attributes.JUMP_STRENGTH);
        if (jump != null) jump.removeModifier(ROOT_ID);
        CombatState st = Combat.state(caster.owner);
        st.remove(CombatStatus.NEW_SHADOW);
        st.remove(CombatStatus.KATANA);
        st.remove(CombatStatus.SCABBARD_OUT);
        st.remove(CombatStatus.BATTO);
        st.remove(CombatStatus.ABSOLUTE_BATTO);
        st.remove(CombatStatus.SWORD_SEALED);
        MiwaState.clear(caster.owner);
    }

    /** While a circle is up she stands where she planted her feet; mid-chain she keeps her footing (never running). */
    @Override
    public float movementMultiplier(dev.rick.jjk.core.ability.AbilityCaster caster) {
        if (MiwaState.of(caster.owner).batto) return MiwaCombat.cfg().battoMoveSpeed;
        return MiwaCombat.inChain(caster.owner) ? 0.4f : 1f;
    }
}
