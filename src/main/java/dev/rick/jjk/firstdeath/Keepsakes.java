package dev.rick.jjk.firstdeath;

import dev.rick.jjk.JJK;
import net.fabricmc.fabric.api.creativetab.v1.CreativeModeTabEvents;
import net.minecraft.ChatFormatting;
import net.minecraft.core.Registry;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.component.ItemLore;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/**
 * One thing of each fighter's (docs/SURVIVAL_AWAKENING_PLAN.md). Carried when the blow lands that should kill somebody who
 * is nobody yet, it decides who they become; the scene opens with it in their hand and it is used up.
 * In survival they are kept in the sanctums ({@link dev.rick.jjk.sanctum.Sanctums}), and one from there only has to be used (tools/gen_keepsakes.py writes the models and the katana's picture).
 */
public final class Keepsakes {
    private static final Map<Thought, Item> ITEMS = new EnumMap<>(Thought.class);

    static {
        item(Thought.GOJO, "blindfold");
        item(Thought.YUJI, "cursed_finger");
        item(Thought.HAKARI, "scratch_off_ticket");
        item(Thought.YUTA, "cursed_ring");
        item(Thought.RYU, "comb");
        item(Thought.MIWA, "worn_katana");
    }

    private Keepsakes() {}

    private static void item(Thought t, String name) {
        ResourceKey<Item> key = ResourceKey.create(Registries.ITEM, JJK.id(name));
        ItemLore lore = new ItemLore(List.of(
                Component.literal("\"" + t.line + "\"").withStyle(s -> s.withColor(t.color).withItalic(true)),
                Component.literal("Carry it. The first blow that should kill you won't.").withStyle(s -> s.withColor(ChatFormatting.GRAY).withItalic(false))));
        ITEMS.put(t, Registry.register(BuiltInRegistries.ITEM, key, new Keepsake(t, new Item.Properties().setId(key).stacksTo(1).rarity(Rarity.UNCOMMON)
                .component(DataComponents.LORE, lore))));
    }

    public static void init() {
        CreativeModeTabEvents.modifyOutputEvent(CreativeModeTabs.TOOLS_AND_UTILITIES).register(e -> ITEMS.values().forEach(e::accept));
    }

    public static boolean is(ItemStack s) {
        return s.getItem() instanceof Keepsake;
    }

    public static Item of(Thought t) {
        return ITEMS.get(t);
    }

    /** One that came out of a sanctum: using it is enough. */
    private static final String FREE = "jjk_free";

    private static final class Keepsake extends Item {
        private final Thought of;

        Keepsake(Thought of, Item.Properties p) {
            super(p);
            this.of = of;
        }

        @Override
        public net.minecraft.world.InteractionResult use(net.minecraft.world.level.Level level, net.minecraft.world.entity.player.Player player, net.minecraft.world.InteractionHand hand) {
            ItemStack s = player.getItemInHand(hand);
            if (!free(s)) return net.minecraft.world.InteractionResult.PASS;
            if (player instanceof ServerPlayer p && !become(p, of, s)) return net.minecraft.world.InteractionResult.FAIL;
            return net.minecraft.world.InteractionResult.SUCCESS;
        }
    }

    private static boolean free(ItemStack s) {
        var data = s.get(DataComponents.CUSTOM_DATA);
        return data != null && data.copyTag().contains(FREE);
    }

    /** Whether {@code s} is the one that {@code t}'s place kept. */
    public static boolean kept(ItemStack s, Thought t) {
        return s.is(of(t)) && free(s);
    }

    /** Uses {@code s} up and makes {@code p} its fighter, if they are nobody yet and it can be had. */
    private static boolean become(ServerPlayer p, Thought t, ItemStack s) {
        String why = !FirstDeath.isNobody(p) ? "You are already a fighter." : FirstDeath.takenByAnother(p, t) ? "Somebody already is." : null;
        var who = dev.rick.jjk.core.character.Characters.get(t.id);
        if (who == null) why = "It does nothing.";
        if (why == null) why = dev.rick.jjk.core.character.CharacterService.switchBlocked(p);
        if (why != null) {
            p.sendSystemMessage(Component.literal(why).withStyle(ChatFormatting.GRAY));
            return false;
        }
        s.shrink(1);
        dev.rick.jjk.core.character.CharacterService.assign(p, who);
        p.level().sendParticles(new net.minecraft.core.particles.DustParticleOptions(t.color, 1.6f), p.getX(), p.getY() + 1, p.getZ(), 70, 0.45, 0.7, 0.45, 0.02);
        p.level().sendParticles(net.minecraft.core.particles.ParticleTypes.END_ROD, p.getX(), p.getY() + 1, p.getZ(), 24, 0.3, 0.6, 0.3, 0.09);
        p.level().playSound(null, p.blockPosition(), net.minecraft.sounds.SoundEvents.TOTEM_USE, net.minecraft.sounds.SoundSource.PLAYERS, 0.7f, 1.2f);
        return true;
    }

    public static boolean has(ServerPlayer p, Thought t) {
        return (carried(p) & 1 << t.ordinal()) != 0;
    }

    /** Puts one that only has to be used in their hand (what was there goes in the pack; with no room, it lies at their feet). */
    public static void hand(ServerPlayer p, Thought t) {
        ItemStack s = new ItemStack(of(t));
        net.minecraft.nbt.CompoundTag tag = new net.minecraft.nbt.CompoundTag();
        tag.putBoolean(FREE, true);
        net.minecraft.world.item.component.CustomData.set(DataComponents.CUSTOM_DATA, s, tag);
        s.set(DataComponents.LORE, new ItemLore(List.of(
                Component.literal("\"" + t.line + "\"").withStyle(x -> x.withColor(t.color).withItalic(true)),
                Component.literal("Use it, and be them.").withStyle(x -> x.withColor(ChatFormatting.GRAY).withItalic(false)))));
        var inv = p.getInventory();
        int free = inv.getFreeSlot();
        ItemStack held = p.getMainHandItem();
        if (held.isEmpty()) p.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, s);
        else if (free >= 0) {
            inv.setItem(free, held.copy());
            p.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, s);
        } else p.level().addFreshEntity(new net.minecraft.world.entity.item.ItemEntity(p.level(), p.getX(), p.getY() + 0.5, p.getZ(), s));
    }

    /** Whose things {@code p} has on them, a bit to a thought. */
    static int carried(ServerPlayer p) {
        int mask = 0;
        var inv = p.getInventory();
        for (int i = 0; i < inv.getContainerSize(); i++) {
            ItemStack s = inv.getItem(i);
            if (!s.isEmpty()) for (Thought t : Thought.values()) if (s.is(of(t))) mask |= 1 << t.ordinal();
        }
        return mask;
    }

    /** Uses one up; whether there was one. */
    static boolean use(ServerPlayer p, Thought t) {
        var inv = p.getInventory();
        for (int i = 0; i < inv.getContainerSize(); i++) {
            ItemStack s = inv.getItem(i);
            if (!s.is(of(t))) continue;
            s.shrink(1);
            return true;
        }
        return false;
    }
}
