package dev.rick.jjk.hush;

import dev.rick.jjk.registry.ModSounds;
import dev.rick.jjk.JJK;
import dev.rick.jjk.config.JJKConfig;
import net.fabricmc.fabric.api.creativetab.v1.CreativeModeTabEvents;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.minecraft.ChatFormatting;
import net.minecraft.core.Registry;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemUseAnimation;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.component.ItemLore;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * The way into the Hush and out of it: held for three seconds, standing still, it burns away and a curtain falls
 * ({@link Curtain}). Moving, letting go or being hit stops it, and it is kept.
 */
public final class Talisman extends Item {
    public static final int HOLD = 60;
    /** How far one may shift and still be standing still (blocks). */
    private static final double STILL = 0.35;

    public static final Item ITEM;
    /** Who is holding one up, and where they stood when they began. */
    private static final Map<UUID, Vec3> HELD = new HashMap<>();

    static {
        ResourceKey<Item> key = ResourceKey.create(Registries.ITEM, JJK.id("hush_talisman"));
        ItemLore lore = new ItemLore(List.of(
                Component.literal("Hold it and stand still. What is close comes with you.").withStyle(s -> s.withColor(ChatFormatting.GRAY).withItalic(false)),
                Component.literal("Sneak and use it to pick who you want to become.").withStyle(s -> s.withColor(ChatFormatting.GRAY).withItalic(false))));
        ITEM = Registry.register(BuiltInRegistries.ITEM, key, new Talisman(new Item.Properties().setId(key).stacksTo(16).rarity(Rarity.UNCOMMON)
                .component(DataComponents.LORE, lore)));
    }

    private Talisman(Properties p) {
        super(p);
    }

    static void init() {
        CreativeModeTabEvents.modifyOutputEvent(CreativeModeTabs.TOOLS_AND_UTILITIES).register(e -> e.accept(ITEM));
        ServerLivingEntityEvents.AFTER_DAMAGE.register((e, source, base, taken, blocked) -> {
            if (e instanceof ServerPlayer p && holding(p)) stop(p, "message.jjk.hush.hit");
        });
    }

    private static boolean holding(LivingEntity e) {
        return e.isUsingItem() && e.getUseItem().is(ITEM);
    }

    private static int cost() {
        return Math.max(0, JJKConfig.get().hush.talismanCost);
    }

    private static int count(Player p) {
        int n = 0;
        for (int i = 0; i < p.getInventory().getContainerSize(); i++) if (p.getInventory().getItem(i).is(ITEM)) n += p.getInventory().getItem(i).getCount();
        return n;
    }

    @Override
    public InteractionResult use(Level level, Player player, InteractionHand hand) {
        // (Sneaking: who do they want to become? For somebody who is somebody it is only a talisman.)
        if (player.isSecondaryUseActive() && player instanceof ServerPlayer p && Seek.ask(p)) return InteractionResult.SUCCESS_SERVER;
        if (player instanceof ServerPlayer p) {
            Component why = p.isPassenger() ? Component.translatable("message.jjk.hush.still") : Curtain.refusal(p.level());
            if (why == null && !p.hasInfiniteMaterials() && count(p) < cost()) why = Component.translatable("message.jjk.hush.more", cost());
            if (why != null) {
                p.sendOverlayMessage(why);
                return InteractionResult.FAIL;
            }
            HELD.put(p.getUUID(), p.position());
            ServerLevel to = Curtain.beyond(p.level());
            Landing.ask(to, p.position());
            Curtain.show(p.level(), p.position(), p.getId(), HushPayload.GATHER);
            p.level().playSound(null, p.getX(), p.getY(), p.getZ(), ModSounds.get("real_page"), SoundSource.PLAYERS, 1f, 0.6f);
        }
        player.startUsingItem(hand);
        return InteractionResult.CONSUME;
    }

    @Override
    public int getUseDuration(ItemStack s, LivingEntity e) {
        return HOLD;
    }

    @Override
    public ItemUseAnimation getUseAnimation(ItemStack s) {
        return ItemUseAnimation.TOOT_HORN;
    }

    @Override
    public void onUseTick(Level level, LivingEntity e, ItemStack s, int left) {
        if (!(e instanceof ServerPlayer p)) return;
        Vec3 from = HELD.get(p.getUUID());
        if (from == null || p.position().distanceToSqr(from) > STILL * STILL) {
            stop(p, "message.jjk.hush.moved");
            return;
        }
        // It smoulders in the hand, more the nearer it is to done.
        if (left % 3 == 0) {
            Vec3 hand = p.getEyePosition().add(p.getLookAngle().scale(0.55)).add(0, -0.18, 0);
            dev.rick.jjk.core.fx.Fx.puff(p.level(), null, left < 24 ? ParticleTypes.SMALL_FLAME : ParticleTypes.SMOKE, hand.x, hand.y, hand.z, 1, 0.05, 0.07);
            dev.rick.jjk.core.fx.Fx.puff(p.level(), null, ParticleTypes.WHITE_ASH, p.getX(), p.getY() + 0.6, p.getZ(), 6, 1.4, 0.5);
        }
        if (left % 20 == 0 && left < HOLD) p.level().playSound(null, p.getX(), p.getY(), p.getZ(), ModSounds.get("real_scream_small"), SoundSource.PLAYERS, 0.9f, 0.5f + (HOLD - left) / 100f);
    }

    /** Ends it early; the talisman is kept. */
    private static void stop(ServerPlayer p, String why) {
        if (HELD.containsKey(p.getUUID())) p.sendOverlayMessage(Component.translatable(why));
        p.stopUsingItem();
        ended(p);
    }

    private static void ended(ServerPlayer p) {
        if (HELD.remove(p.getUUID()) != null) Curtain.show(p.level(), p.position(), p.getId(), HushPayload.LET_GO);
    }

    @Override
    public ItemStack finishUsingItem(ItemStack s, Level level, LivingEntity e) {
        if (!(e instanceof ServerPlayer p) || HELD.remove(p.getUUID()) == null) return s;
        int cost = p.hasInfiniteMaterials() ? 0 : cost();
        if (count(p) < cost || !Curtain.fall(p.level(), p.position(), cost)) {
            Curtain.show(p.level(), p.position(), p.getId(), HushPayload.LET_GO);
            return s;
        }
        // The one in the hand first, then whatever else it takes.
        int more = cost - Math.min(cost, s.getCount());
        s.shrink(cost - more);
        for (int i = 0; more > 0 && i < p.getInventory().getContainerSize(); i++) {
            ItemStack o = p.getInventory().getItem(i);
            if (o == s || !o.is(ITEM)) continue;
            int n = Math.min(more, o.getCount());
            o.shrink(n);
            more -= n;
        }
        dev.rick.jjk.core.fx.Fx.puff(p.level(), null, ParticleTypes.SMALL_FLAME, p.getX(), p.getEyeY(), p.getZ(), 14, 0.2, 0.2);
        return s;
    }

    /** Whoever let go of it, dropped it, died or left. */
    static void tick(net.minecraft.server.MinecraftServer server) {
        if (HELD.isEmpty()) return;
        for (UUID id : List.copyOf(HELD.keySet())) {
            ServerPlayer p = server.getPlayerList().getPlayer(id);
            if (p == null) HELD.remove(id);
            else if (!holding(p)) ended(p);
        }
    }

    static void clear() {
        HELD.clear();
    }
}
