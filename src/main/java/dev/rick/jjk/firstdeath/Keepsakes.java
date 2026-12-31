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
 * That is the only way to become one in survival: using it does nothing but say so. They are kept in the sanctums
 * ({@link dev.rick.jjk.sanctum.Sanctums}; tools/gen_keepsakes.py writes the models and the katana's picture).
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
        ITEMS.put(t, Registry.register(BuiltInRegistries.ITEM, key, new Keepsake(t, new Item.Properties().setId(key).stacksTo(1).rarity(Rarity.UNCOMMON)
                .component(DataComponents.LORE, lore(t)))));
    }

    /** What there is to know about them. */
    public static final String HOW = "Carry it. The first blow that should kill you won't.";

    private static ItemLore lore(Thought t) {
        return new ItemLore(List.of(
                Component.literal("\"" + t.line + "\"").withStyle(s -> s.withColor(t.color).withItalic(true)),
                Component.literal(HOW).withStyle(s -> s.withColor(ChatFormatting.GRAY).withItalic(false))));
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

    /** On one that came out of a sanctum: the only one of it there is. */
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
            if (!(player instanceof ServerPlayer p)) return net.minecraft.world.InteractionResult.PASS;
            // (Those from before, which one had only to use, still say so on them.)
            s.set(DataComponents.LORE, lore(of));
            p.sendOverlayMessage(Component.literal(FirstDeath.isNobody(p) ? HOW : "You are already a fighter.").withStyle(ChatFormatting.GRAY));
            return net.minecraft.world.InteractionResult.PASS;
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

    public static boolean has(ServerPlayer p, Thought t) {
        return (carried(p) & 1 << t.ordinal()) != 0;
    }

    /** Puts the one there is in their hand (what was there goes in the pack; with no room, it lies at their feet). */
    public static void hand(ServerPlayer p, Thought t) {
        ItemStack s = new ItemStack(of(t));
        net.minecraft.nbt.CompoundTag tag = new net.minecraft.nbt.CompoundTag();
        tag.putBoolean(FREE, true);
        net.minecraft.world.item.component.CustomData.set(DataComponents.CUSTOM_DATA, s, tag);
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

    /** Uses one up: the one it was, or nothing. */
    static ItemStack use(ServerPlayer p, Thought t) {
        var inv = p.getInventory();
        for (int i = 0; i < inv.getContainerSize(); i++) {
            ItemStack s = inv.getItem(i);
            if (!s.is(of(t))) continue;
            return s.split(1);
        }
        return ItemStack.EMPTY;
    }
}
