package dev.rick.jjk.progression.tool;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.UseAnim;
import net.minecraft.world.level.Level;

/**
 * A cursed tool's item. Its swings are cursed-energy damage to curses ({@link dev.rick.jjk.progression.grade.CursedDamage}),
 * scaled by the wielder's Mastery of it; using it runs whatever its tree has unlocked ({@link ToolBehavior}). It never
 * breaks: cursed tools are rare and kept.
 */
public class CursedToolItem extends Item {
    private final CursedToolDefinition definition;

    public CursedToolItem(CursedToolDefinition definition, Properties properties) {
        super(properties);
        this.definition = definition;
    }

    public CursedToolDefinition definition() {
        return definition;
    }

    public ToolBehavior behavior() {
        return CursedTools.behavior(definition.id());
    }

    @Override
    public boolean hurtEnemy(ItemStack stack, LivingEntity target, LivingEntity attacker) {
        if (attacker instanceof ServerPlayer sp && sp.level() instanceof ServerLevel sl) behavior().onHit(sl, sp, stack, target);
        return true;
    }

    @Override
    public com.google.common.collect.Multimap<net.minecraft.world.entity.ai.attributes.Attribute, net.minecraft.world.entity.ai.attributes.AttributeModifier> getDefaultAttributeModifiers(net.minecraft.world.entity.EquipmentSlot slot) {
        if (slot != net.minecraft.world.entity.EquipmentSlot.MAINHAND) return super.getDefaultAttributeModifiers(slot);
        var b = com.google.common.collect.ImmutableMultimap.<net.minecraft.world.entity.ai.attributes.Attribute, net.minecraft.world.entity.ai.attributes.AttributeModifier>builder();
        b.put(net.minecraft.world.entity.ai.attributes.Attributes.ATTACK_DAMAGE, new net.minecraft.world.entity.ai.attributes.AttributeModifier(
                BASE_ATTACK_DAMAGE_UUID, "Tool modifier", definition.damage(), net.minecraft.world.entity.ai.attributes.AttributeModifier.Operation.ADDITION));
        b.put(net.minecraft.world.entity.ai.attributes.Attributes.ATTACK_SPEED, new net.minecraft.world.entity.ai.attributes.AttributeModifier(
                BASE_ATTACK_SPEED_UUID, "Tool modifier", definition.attackSpeed() - 4.0, net.minecraft.world.entity.ai.attributes.AttributeModifier.Operation.ADDITION));
        return b.build();
    }

    @Override
    public net.minecraft.world.InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (hand != InteractionHand.MAIN_HAND) return net.minecraft.world.InteractionResultHolder.pass(stack);
        if (behavior().useDuration(stack) > 0) {
            if (level instanceof ServerLevel sl && player instanceof ServerPlayer sp && !behavior().use(sl, sp, stack)) return net.minecraft.world.InteractionResultHolder.pass(stack);
            player.startUsingItem(hand);
            return net.minecraft.world.InteractionResultHolder.consume(stack);
        }
        if (level instanceof ServerLevel sl && player instanceof ServerPlayer sp && !behavior().use(sl, sp, stack)) return net.minecraft.world.InteractionResultHolder.pass(stack);
        return net.minecraft.world.InteractionResultHolder.success(stack);
    }

    @Override
    public int getUseDuration(ItemStack stack) {
        int d = behavior().useDuration(stack);
        return d > 0 ? 72000 : 0;
    }

    @Override
    public UseAnim getUseAnimation(ItemStack stack) {
        return behavior().useAnimation(stack);
    }

    @Override
    public void releaseUsing(ItemStack stack, Level level, LivingEntity entity, int remaining) {
        if (level instanceof ServerLevel sl && entity instanceof ServerPlayer sp) behavior().release(sl, sp, stack, 72000 - remaining);
    }
}
