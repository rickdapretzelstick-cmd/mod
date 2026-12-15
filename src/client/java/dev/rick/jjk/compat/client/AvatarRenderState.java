package dev.rick.jjk.compat.client;

import net.minecraft.world.item.ItemStack;

/**
 * 1.21.9+'s player (avatar) render state. The hand stacks start as what the entity holds (by arm, not hand) and the mod
 * may change them; ItemInHandLayerMixin draws what is here.
 */
public class AvatarRenderState extends HumanoidRenderState {
    public final ItemStackRenderState rightHandItemState = new ItemStackRenderState();
    public final ItemStackRenderState leftHandItemState = new ItemStackRenderState();
    public ItemStack rightHandItemStack = ItemStack.EMPTY, leftHandItemStack = ItemStack.EMPTY;
    /** Whether the hand stacks were set by the mod this frame (else vanilla draws what is held). */
    public boolean handsOverridden;

    @Override
    public void refill(net.minecraft.world.entity.Entity e, float partial) {
        super.refill(e, partial);
        handsOverridden = false;
        rightHandItemState.clear();
        leftHandItemState.clear();
        rightHandItemStack = ItemStack.EMPTY;
        leftHandItemStack = ItemStack.EMPTY;
        if (e instanceof net.minecraft.world.entity.LivingEntity le) {
            boolean rightMain = le.getMainArm() == net.minecraft.world.entity.HumanoidArm.RIGHT;
            rightHandItemStack = rightMain ? le.getMainHandItem() : le.getOffhandItem();
            leftHandItemStack = rightMain ? le.getOffhandItem() : le.getMainHandItem();
        }
    }
}
