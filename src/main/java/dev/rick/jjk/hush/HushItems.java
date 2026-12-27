package dev.rick.jjk.hush;

import dev.rick.jjk.JJK;
import dev.rick.jjk.firstdeath.Keepsakes;
import net.fabricmc.fabric.api.entity.event.v1.ServerEntityLevelChangeEvents;
import net.minecraft.core.Registry;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Unit;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemStackTemplate;
import net.minecraft.world.item.component.BundleContents;
import net.minecraft.world.item.component.ItemContainerContents;

import java.util.ArrayList;
import java.util.List;
import java.util.function.UnaryOperator;

/**
 * Nothing from the Hush comes home. What somebody carries in is marked as theirs, down to what is in their boxes and
 * bundles; on the way out whatever has no mark is gone (not dropped: gone), so it doesn't matter how it was come by. The
 * fighters' own things ({@link Keepsakes}) are what one goes there for, and do come home.
 */
public final class HushItems {
    /** On a stack in the Hush: it was brought from home. */
    public static final DataComponentType<Unit> BROUGHT = Registry.register(BuiltInRegistries.DATA_COMPONENT_TYPE, JJK.id("brought"),
            DataComponentType.<Unit>builder().persistent(Unit.CODEC).networkSynchronized(Unit.STREAM_CODEC).build());

    private HushItems() {}

    static void init() {
        // (Also told of somebody who died there and wakes at home. Once is all it can be done: it takes the marks off.)
        ServerEntityLevelChangeEvents.AFTER_PLAYER_CHANGE_LEVEL.register((p, from, to) -> {
            if (Hush.is(to) && !Hush.is(from)) arrive(p);
            else if (Hush.is(from) && !Hush.is(to)) leave(p);
        });
    }

    public static boolean brought(ItemStack s) {
        return s.has(BROUGHT);
    }

    /** Whether it would come home from the Hush. */
    public static boolean comesHome(ItemStack s) {
        return brought(s) || Keepsakes.is(s);
    }

    /** {@code to} is what became of {@code from}: as much theirs as that was. */
    public static void same(ItemStack from, ItemStack to) {
        if (!to.isEmpty() && brought(from)) to.set(BROUGHT, Unit.INSTANCE);
    }

    private static void arrive(ServerPlayer p) {
        p.doCloseContainer();
        Inventory inv = p.getInventory();
        for (int i = 0; i < inv.getContainerSize(); i++) mark(inv.getItem(i));
    }

    private static void mark(ItemStack s) {
        if (s.isEmpty()) return;
        s.set(BROUGHT, Unit.INSTANCE);
        within(s, in -> {
            mark(in);
            return in;
        });
    }

    private static void leave(ServerPlayer p) {
        p.doCloseContainer();
        Inventory inv = p.getInventory();
        boolean all = p.hasInfiniteMaterials();
        List<ItemStack> loose = new ArrayList<>();
        int before = 0, after = 0;
        for (int i = 0; i < inv.getContainerSize(); i++) {
            ItemStack s = inv.getItem(i);
            if (s.isEmpty()) continue;
            before++;
            ItemStack kept = home(s, all, loose);
            if (!kept.isEmpty()) after++;
            inv.setItem(i, kept);
        }
        // (Their own things, out of a box that isn't.)
        for (ItemStack s : loose) if (!inv.add(s) && !s.isEmpty()) p.drop(s, false, net.minecraft.util.Prediction.SERVER_ONLY);
        if (after < before) p.sendOverlayMessage(Component.translatable("message.jjk.hush.stays"));
    }

    /** What is left of {@code s} at home, without its mark. {@code loose}: what was theirs in something that was not. */
    private static ItemStack home(ItemStack s, boolean all, List<ItemStack> loose) {
        if (s.isEmpty()) return s;
        boolean keep = all || comesHome(s);
        within(s, in -> {
            ItemStack kept = home(in, all, loose);
            if (keep || kept.isEmpty()) return kept;
            loose.add(kept);
            return ItemStack.EMPTY;
        });
        if (!keep) return ItemStack.EMPTY;
        s.remove(BROUGHT);
        return s;
    }

    /** Each stack inside a box or a bundle, changed by {@code f}. */
    private static void within(ItemStack s, UnaryOperator<ItemStack> f) {
        ItemContainerContents box = s.get(DataComponents.CONTAINER);
        if (box != null && box.size() > 0) s.set(DataComponents.CONTAINER, ItemContainerContents.fromItems(box.itemCopies().map(i -> i.isEmpty() ? i : f.apply(i)).toList()));
        BundleContents bundle = s.get(DataComponents.BUNDLE_CONTENTS);
        if (bundle != null && !bundle.items().isEmpty()) {
            s.set(DataComponents.BUNDLE_CONTENTS, new BundleContents(bundle.items().stream().map(ItemStackTemplate::create).map(f).filter(i -> !i.isEmpty()).map(ItemStackTemplate::fromNonEmptyStack).toList()));
        }
    }
}
