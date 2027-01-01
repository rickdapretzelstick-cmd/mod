package dev.rick.jjk.client.mixin;

import dev.rick.jjk.client.anim.ClientAnimations;
import dev.rick.jjk.client.anim.PoseFrame;
import dev.rick.jjk.client.anim.PoseKeys;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(EntityRenderer.class)
public abstract class EntityRendererMixin {
    /** Computes this frame's combat pose and stashes it on the render state for the model. */
    @Inject(method = "extractRenderState", at = @At("TAIL"))
    private void jjk$pose(Entity entity, EntityRenderState state, float partialTicks, CallbackInfo ci) {
        // Inside Idle Death Gamble nothing casts a shadow: nothing shows where the floor is.
        if (!state.shadowPieces.isEmpty() && dev.rick.jjk.client.ClientState.inWhiteRoom(entity.position())) state.shadowPieces.clear();
        // In the dark of Batto Circle: how much of it she makes out, and no names.
        if (dev.rick.jjk.client.render.BattoDark.on() && !dev.rick.jjk.client.fx.ImpactFrames.inking()) {
            state.outlineColor = dev.rick.jjk.client.render.BattoDark.color(entity);
            state.nameTag = null;
        }
        else if (dev.rick.jjk.client.render.NeverStill.on() && !dev.rick.jjk.client.fx.ImpactFrames.inking()) {
            state.outlineColor = dev.rick.jjk.client.render.NeverStill.keeps(entity) ? 0xFFFFFFFF : 0;
        }
        else if (dev.rick.jjk.client.hush.HushLook.on() && !dev.rick.jjk.client.fx.ImpactFrames.inking()) {
            state.outlineColor = dev.rick.jjk.client.hush.HushLook.mark(entity, partialTicks);
        }
        if (entity instanceof LivingEntity le) {
            dev.rick.jjk.client.firstdeath.FirstDeathClient.extract(le, state, partialTicks);
            dev.rick.jjk.client.render.NeverStill.extract(le, state, partialTicks);
            dev.rick.jjk.client.mahito.Flesh.extract(le, state);
            float now = le.level().getGameTime() + partialTicks;
            PoseFrame f = ClientAnimations.compute(le, now);
            state.setData(PoseKeys.FRAME, dev.rick.jjk.client.render.RikaGrip.extract(le, state, f, partialTicks));
            state.setData(PoseKeys.ENTITY, le.getId());
            // Two sorcerers in a clash are seen by their own light: in the dark of their domains they were two black shapes.
            if (dev.rick.jjk.core.combat.Combat.has(le, dev.rick.jjk.core.combat.CombatStatus.CLASHING)) state.lightCoords = net.minecraft.util.LightCoordsUtil.FULL_BRIGHT;
            int visual = 0;
            if (dev.rick.jjk.core.combat.Combat.has(le, dev.rick.jjk.core.combat.CombatStatus.BLINDFOLD)) visual |= PoseKeys.BLINDFOLD;
            if (dev.rick.jjk.core.combat.Combat.has(le, dev.rick.jjk.core.combat.CombatStatus.AWAKENED)) visual |= PoseKeys.AWAKENED;
            if (dev.rick.jjk.core.combat.Combat.has(le, dev.rick.jjk.core.combat.CombatStatus.SUKUNA)) visual |= PoseKeys.SUKUNA;
            if (dev.rick.jjk.core.combat.Combat.has(le, dev.rick.jjk.core.combat.CombatStatus.CURSED_PARTNERS)) visual |= PoseKeys.CURSED_PARTNERS;
            if (dev.rick.jjk.core.combat.Combat.has(le, dev.rick.jjk.core.combat.CombatStatus.KATANA)) visual |= PoseKeys.KATANA;
            if (dev.rick.jjk.core.combat.Combat.has(le, dev.rick.jjk.core.combat.CombatStatus.STEEL_ARM)) visual |= PoseKeys.STEEL_ARM;
            if (dev.rick.jjk.core.combat.Combat.has(le, dev.rick.jjk.core.combat.CombatStatus.NEW_SHADOW)) visual |= PoseKeys.NEW_SHADOW;
            if (dev.rick.jjk.core.combat.Combat.has(le, dev.rick.jjk.core.combat.CombatStatus.SCABBARD_OUT)) visual |= PoseKeys.SCABBARD_OUT;
            boolean sealed = dev.rick.jjk.core.combat.Combat.has(le, dev.rick.jjk.core.combat.CombatStatus.SWORD_SEALED);
            if (sealed && dev.rick.jjk.client.render.BladeTrail.sheathInHand(le.getId())) visual |= PoseKeys.SHEATH_HAND;
            if (!sealed && (visual & PoseKeys.NEW_SHADOW) != 0 && dev.rick.jjk.client.render.BladeTrail.bladeHidden(le.getId())) visual |= PoseKeys.BLADE_HIDDEN;
            if ((visual & PoseKeys.NEW_SHADOW) != 0 && dev.rick.jjk.client.render.BladeTrail.sheathedPose(le.getId())) {
                visual |= PoseKeys.SHEATHED_POSE;
                visual |= Math.round(255 * net.minecraft.util.Mth.clamp(dev.rick.jjk.client.render.BladeTrail.slide(le.getId()), 0f, 1f)) << PoseKeys.SLIDE_SHIFT;
            } else if ((visual & PoseKeys.NEW_SHADOW) != 0 && dev.rick.jjk.client.render.BladeTrail.bladeBare(le.getId())) visual |= PoseKeys.BLADE_BARE;
            visual = dev.rick.jjk.client.firstdeath.FirstDeathClient.worn(le.getId(), visual, partialTicks);
            visual = dev.rick.jjk.client.sanctum.SanctumClient.worn(le.getId(), visual, partialTicks);
            state.setData(PoseKeys.VISUAL, visual);
            float scene = dev.rick.jjk.client.sanctum.SanctumClient.possessed(le.getId(), partialTicks);
            state.setData(PoseKeys.MARKED, scene >= 0 ? scene : dev.rick.jjk.client.render.SukunaMarks.spread(le.getId(), (visual & PoseKeys.SUKUNA) != 0, now));
            state.setData(PoseKeys.BURNT, dev.rick.jjk.client.fx.BackfireFx.burnt(le.getId(), partialTicks));
            state.setData(PoseKeys.POMPADOUR, dev.rick.jjk.client.sanctum.SanctumClient.hair(le, partialTicks));
            float t = ClientAnimations.elapsed(le.getId(), "awaken", now);
            float off = dev.rick.jjk.client.sanctum.SanctumClient.off(le.getId(), partialTicks);
            state.setData(PoseKeys.BLINDFOLD_OFF, off >= 0 ? off : t < 0 ? 0f : net.minecraft.util.Mth.clamp((t - 6f) / 8f, 0f, 1f));
        }
    }
}
