package dev.rick.jjk.client.render;

import dev.rick.jjk.client.anim.ClientAnimations;
import dev.rick.jjk.client.anim.PoseFrame;
import dev.rick.jjk.client.anim.PoseKeys;
import dev.rick.jjk.compat.client.AvatarRenderState;
import dev.rick.jjk.compat.client.HumanoidRenderState;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;

/**
 * Fills an entity's render state for this frame (what 1.21.2+ did in extractRenderState): the combat pose and visual
 * flags for every living entity, and the cursed tool in hand or on the back for players. Called just before the
 * entity is drawn (EntityRenderDispatcherMixin) and, in first person, before the hands are drawn.
 */
public final class StateExtract {
    private StateExtract() {}

    public static AvatarRenderState extract(Entity entity, float partialTicks) {
        AvatarRenderState state = HumanoidRenderState.of(entity);
        state.refill(entity, partialTicks);
        if (entity instanceof LivingEntity le) {
            float now = le.level().getGameTime() + partialTicks;
            PoseFrame f = ClientAnimations.compute(le, now);
            state.setData(PoseKeys.FRAME, f);
            state.setData(PoseKeys.ENTITY, le.getId());
            int visual = 0;
            if (dev.rick.jjk.core.combat.Combat.has(le, dev.rick.jjk.core.combat.CombatStatus.BLINDFOLD)) visual |= PoseKeys.BLINDFOLD;
            if (dev.rick.jjk.core.combat.Combat.has(le, dev.rick.jjk.core.combat.CombatStatus.AWAKENED)) visual |= PoseKeys.AWAKENED;
            if (dev.rick.jjk.core.combat.Combat.has(le, dev.rick.jjk.core.combat.CombatStatus.SUKUNA)) visual |= PoseKeys.SUKUNA;
            if (dev.rick.jjk.core.combat.Combat.has(le, dev.rick.jjk.core.combat.CombatStatus.CURSED_PARTNERS)) visual |= PoseKeys.CURSED_PARTNERS;
            if (dev.rick.jjk.core.combat.Combat.has(le, dev.rick.jjk.core.combat.CombatStatus.KATANA)) visual |= PoseKeys.KATANA;
            if (dev.rick.jjk.core.combat.Combat.has(le, dev.rick.jjk.core.combat.CombatStatus.STEEL_ARM)) visual |= PoseKeys.STEEL_ARM;
            if (dev.rick.jjk.core.combat.Combat.has(le, dev.rick.jjk.core.combat.CombatStatus.NEW_SHADOW)) visual |= PoseKeys.NEW_SHADOW;
            if (dev.rick.jjk.core.combat.Combat.has(le, dev.rick.jjk.core.combat.CombatStatus.SCABBARD_OUT)) visual |= PoseKeys.SCABBARD_OUT;
            if ((visual & PoseKeys.NEW_SHADOW) != 0 && dev.rick.jjk.client.render.BladeTrail.bladeHidden(le.getId())) visual |= PoseKeys.BLADE_HIDDEN;
            if ((visual & PoseKeys.NEW_SHADOW) != 0 && dev.rick.jjk.client.render.BladeTrail.sheathedPose(le.getId())) visual |= PoseKeys.SHEATHED_POSE;
            state.setData(PoseKeys.VISUAL, visual);
            float t = ClientAnimations.elapsed(le.getId(), "awaken", now);
            state.setData(PoseKeys.BLINDFOLD_OFF, t < 0 ? 0f : net.minecraft.util.Mth.clamp((t - 6f) / 8f, 0f, 1f));
        }
        if (entity instanceof net.minecraft.world.entity.player.Player) gear(entity, state, partialTicks);
        return state;
    }

    private static void gear(Entity entity, AvatarRenderState state, float partialTicks) {
        if (!(entity instanceof net.minecraft.world.entity.player.Player p)) return;
        state.setData(dev.rick.jjk.client.rifle.RifleStance.VIEW, null);
        net.minecraft.world.item.ItemStack tool = dev.rick.jjk.client.gear.CursedGear.equipped(p);
        if (tool.isEmpty()) {
            state.setData(dev.rick.jjk.client.gear.CursedGear.HOLSTERED, null);
            dev.rick.jjk.client.rifle.RifleStance.untrack(p.getId());
            return;
        }
        var grip = dev.rick.jjk.client.gear.CursedGear.grip(tool);
        state.setData(dev.rick.jjk.client.gear.CursedGear.GRIP, grip);
        var resolver = dev.rick.jjk.compat.client.ItemModelResolver.INSTANCE;
        net.minecraft.world.entity.HumanoidArm main = p.getMainArm();
        // Drawn, the tool is what the hands hold (whatever sits in the hotbar slot is put away meanwhile).
        boolean drawn = dev.rick.jjk.client.gear.CursedGear.drawn(p);
        dev.rick.jjk.client.rifle.RifleStance.Carry carry = null;
        if (dev.rick.jjk.progression.tool.rifle.RifleServer.isRifle(tool)) {
            // The rifle's draw and stow take a moment: on the back until the hand has it, in the hands until it's slung.
            carry = dev.rick.jjk.client.rifle.RifleStance.carry(p, drawn, p.level().getGameTime() + partialTicks);
            drawn = carry != dev.rick.jjk.client.rifle.RifleStance.Carry.BACK;
        }
        if (drawn && carry != null) {
            // The rifle fights with the whole body: its stance places the gun and both hands (RifleStance); nothing is
            // drawn in the hands the vanilla way, and the arms take no vanilla pose of their own.
            state.setData(dev.rick.jjk.client.rifle.RifleStance.VIEW, dev.rick.jjk.client.rifle.RifleStance.extract(p, state, partialTicks,
                    carry == dev.rick.jjk.client.rifle.RifleStance.Carry.STOWING));
            state.rightHandItemState.clear();
            state.leftHandItemState.clear();
            state.handsOverridden = true;
            state.rightHandItemStack = net.minecraft.world.item.ItemStack.EMPTY;
            state.leftHandItemStack = net.minecraft.world.item.ItemStack.EMPTY;
            state.rightArmPose = net.minecraft.client.model.HumanoidModel.ArmPose.EMPTY;
            state.leftArmPose = net.minecraft.client.model.HumanoidModel.ArmPose.EMPTY;
            state.setData(dev.rick.jjk.client.gear.CursedGear.HOLSTERED, null);
            return;
        }
        dev.rick.jjk.client.rifle.RifleStance.forget(p.getId());
        if (drawn) {
            var ctx = main == net.minecraft.world.entity.HumanoidArm.RIGHT ? net.minecraft.world.item.ItemDisplayContext.THIRD_PERSON_RIGHT_HAND
                    : net.minecraft.world.item.ItemDisplayContext.THIRD_PERSON_LEFT_HAND;
            if (main == net.minecraft.world.entity.HumanoidArm.RIGHT) {
                state.handsOverridden = true;
                resolver.updateForLiving(state.rightHandItemState, tool, ctx, p);
                state.rightHandItemStack = tool.copy();
            } else {
                state.handsOverridden = true;
                resolver.updateForLiving(state.leftHandItemState, tool, ctx, p);
                state.leftHandItemStack = tool.copy();
            }
            // The rifle's held model is posed for the plain held arm (its own clips raise it); so is everything else.
            var pose = net.minecraft.client.model.HumanoidModel.ArmPose.ITEM;
            if (main == net.minecraft.world.entity.HumanoidArm.RIGHT) state.rightArmPose = pose;
            else state.leftArmPose = pose;
            // A two-handed tool leaves nothing in the other hand.
            if (grip.twoHanded) {
                if (main == net.minecraft.world.entity.HumanoidArm.RIGHT) {
                    state.leftHandItemState.clear();
                    state.leftHandItemStack = net.minecraft.world.item.ItemStack.EMPTY;
                } else {
                    state.rightHandItemState.clear();
                    state.rightHandItemStack = net.minecraft.world.item.ItemStack.EMPTY;
                }
            }
            // Both hands on it: the off arm comes in to the haft, the stock or the grip.
            if (grip.twoHanded && grip != dev.rick.jjk.progression.tool.kit.GripProfile.RANGED) {
                if (main == net.minecraft.world.entity.HumanoidArm.RIGHT) state.leftArmPose = pose;
                else state.rightArmPose = pose;
            }
            state.setData(dev.rick.jjk.client.gear.CursedGear.HOLSTERED, null);
        } else {
            dev.rick.jjk.compat.client.ItemStackRenderState held = state.getData(dev.rick.jjk.client.gear.CursedGear.HOLSTERED);
            if (held == null) held = new dev.rick.jjk.compat.client.ItemStackRenderState();
            resolver.updateForLiving(held, tool, net.minecraft.world.item.ItemDisplayContext.FIXED, p);
            state.setData(dev.rick.jjk.client.gear.CursedGear.HOLSTERED, held);
        }
    }
}
