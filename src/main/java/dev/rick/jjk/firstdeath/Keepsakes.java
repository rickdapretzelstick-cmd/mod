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
 * is nobody yet, it decides who they become; the scene opens with it in their hand and it is used up. There is no
 * way to come by one in survival yet (tools/gen_keepsakes.py writes the models and the katana's picture).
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
        ITEMS.put(t, Registry.register(BuiltInRegistries.ITEM, key, new Item(new Item.Properties().setId(key).stacksTo(1).rarity(Rarity.UNCOMMON)
                .component(DataComponents.LORE, lore))));
    }

    public static void init() {
        CreativeModeTabEvents.modifyOutputEvent(CreativeModeTabs.TOOLS_AND_UTILITIES).register(e -> ITEMS.values().forEach(e::accept));
    }

    public static Item of(Thought t) {
        return ITEMS.get(t);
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
