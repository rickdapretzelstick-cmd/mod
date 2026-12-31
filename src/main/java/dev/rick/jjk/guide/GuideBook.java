package dev.rick.jjk.guide;

import dev.rick.jjk.JJK;
import net.fabricmc.fabric.api.creativetab.v1.CreativeModeTabEvents;
import net.minecraft.ChatFormatting;
import net.minecraft.core.Registry;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.component.ItemLore;
import net.minecraft.world.level.Level;

import java.util.List;

/** The player's guide: a book and a lump of coal. What it says is in {@code assets/jjk/guide/guide.json}; the client draws it (client/guide/GuideScreen). */
public final class GuideBook extends Item {
    /** Opens it, on a client. */
    public static Runnable open = () -> {};

    public static final Item ITEM;

    static {
        ResourceKey<Item> key = ResourceKey.create(Registries.ITEM, JJK.id("guide_book"));
        ItemLore lore = new ItemLore(List.of(Component.literal("Every fighter, every key, and the way into the Hush").withStyle(s -> s.withColor(ChatFormatting.GRAY).withItalic(false))));
        ITEM = Registry.register(BuiltInRegistries.ITEM, key, new GuideBook(new Item.Properties().setId(key).stacksTo(1).rarity(Rarity.UNCOMMON).component(DataComponents.LORE, lore)));
    }

    private GuideBook(Properties p) {
        super(p);
    }

    public static void init() {
        CreativeModeTabEvents.modifyOutputEvent(CreativeModeTabs.TOOLS_AND_UTILITIES).register(e -> e.accept(ITEM));
    }

    @Override
    public InteractionResult use(Level level, Player player, InteractionHand hand) {
        if (level.isClientSide()) open.run();
        return InteractionResult.SUCCESS;
    }

    /** One of them. */
    public static ItemStack one() {
        return new ItemStack(ITEM);
    }
}
