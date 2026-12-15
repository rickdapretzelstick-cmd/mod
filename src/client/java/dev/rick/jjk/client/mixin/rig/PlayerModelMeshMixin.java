package dev.rick.jjk.client.mixin.rig;

import dev.rick.jjk.client.anim.rig.MeshSplit;
import net.minecraft.client.model.geom.builders.CubeDeformation;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.PlayerModel;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Gives the player's model (skin, overlays and armour) elbows, wrists, knees, ankles and a waist. */
@Mixin(PlayerModel.class)
public abstract class PlayerModelMeshMixin {
    @Inject(method = "createMesh", at = @At("RETURN"))
    private static void jjk$split(CubeDeformation deformation, boolean slim, CallbackInfoReturnable<MeshDefinition> cir) {
        MeshSplit.split(cir.getReturnValue());
    }

    // 26.3 also split the player armour meshes (createArmorMeshSet). 1.20.1 shares one armour mesh between players and
    // mobs (LayerDefinitions), so armour keeps vanilla's unjointed limbs for now.
}
