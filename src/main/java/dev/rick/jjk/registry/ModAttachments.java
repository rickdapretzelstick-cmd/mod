package dev.rick.jjk.registry;

import com.mojang.serialization.Codec;
import dev.rick.jjk.JJK;
import dev.rick.jjk.compat.net.CustomPacketPayload;
import dev.rick.jjk.compat.net.RegistryFriendlyByteBuf;
import dev.rick.jjk.compat.net.StreamCodec;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.fabricmc.fabric.api.entity.event.v1.ServerEntityWorldChangeEvents;
import net.fabricmc.fabric.api.entity.event.v1.ServerPlayerEvents;
import net.fabricmc.fabric.api.networking.v1.EntityTrackingEvents;
import net.fabricmc.fabric.api.networking.v1.PlayerLookup;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

public final class ModAttachments {
    /** Which character a player is playing; survives death and relogging. */
    public static final AttachmentType<String> CHARACTER = AttachmentRegistry.<String>builder()
            .persistent(Codec.STRING).copyOnDeath().buildAndRegister(JJK.id("character"));
    /** The Cursed Rifle's own reserve of cursed energy (it never needs a technique): kept per player, not on the item. */
    public static final AttachmentType<Float> RIFLE_ENERGY = AttachmentRegistry.<Float>builder()
            .persistent(Codec.FLOAT).copyOnDeath().buildAndRegister(JJK.id("rifle_energy"));

    /**
     * The Cursed Item slot: the cursed tool a player has equipped (its moveset is theirs while it is there). Saved with
     * the player, and synced to everyone (others see the weapon drawn) by {@link #sync}. Dropped on death like the
     * inventory, unless keepInventory (then it carries over).
     */
    public static final AttachmentType<ItemStack> CURSED_ITEM = AttachmentRegistry.<ItemStack>builder()
            .persistent(ItemStack.CODEC).buildAndRegister(JJK.id("cursed_item"));
    /** With a technique and a cursed tool: whether the tool's moveset is the one in use (saved; synced for drawing it). */
    public static final AttachmentType<Boolean> TOOL_MOVESET = AttachmentRegistry.<Boolean>builder()
            .persistent(Codec.BOOL).copyOnDeath().buildAndRegister(JJK.id("tool_moveset"));
    /** Whether a player's cursed tool is drawn (its moveset in use), for everyone's view of them. Not saved: recomputed. */
    public static final AttachmentType<Boolean> TOOL_DRAWN = AttachmentRegistry.create(JJK.id("tool_drawn"));

    private ModAttachments() {}

    public static void init() {
        // 1.20.1's attachment API has no client sync: the three synced attachments travel in one small payload, sent
        // when they change and whenever a client starts seeing the player (joining, respawning, changing dimension).
        ServerPlayConnectionEvents.JOIN.register((h, s, server) -> sync(h.player));
        ServerPlayerEvents.AFTER_RESPAWN.register((oldP, newP, alive) -> sync(newP));
        ServerEntityWorldChangeEvents.AFTER_PLAYER_CHANGE_WORLD.register((p, from, to) -> sync(p));
        EntityTrackingEvents.START_TRACKING.register((tracked, viewer) -> {
            if (tracked instanceof Player p) ServerPlayNetworking.send(viewer, SyncPayload.of(p));
        });
    }

    /** Sends a player's synced attachments to them and to everyone tracking them (server side; no-op on the client). */
    public static void sync(Player p) {
        if (!(p instanceof ServerPlayer sp) || sp.connection == null) return;
        SyncPayload msg = SyncPayload.of(sp);
        ServerPlayNetworking.send(sp, msg);
        for (ServerPlayer viewer : PlayerLookup.tracking(sp)) if (viewer != sp) ServerPlayNetworking.send(viewer, msg);
    }

    /** Applies a received sync to the client-side copy of the player. */
    public static void apply(Entity e, SyncPayload p) {
        if (e == null) return;
        if (p.item().isEmpty()) e.removeAttached(CURSED_ITEM); else e.setAttached(CURSED_ITEM, p.item());
        if (p.moveset() == 0) e.removeAttached(TOOL_MOVESET); else e.setAttached(TOOL_MOVESET, p.moveset() == 2);
        if (p.drawn() == 0) e.removeAttached(TOOL_DRAWN); else e.setAttached(TOOL_DRAWN, p.drawn() == 2);
    }

    /** Server → client: one player's synced attachments. moveset/drawn: 0 unset, 1 false, 2 true. */
    public record SyncPayload(int entity, ItemStack item, int moveset, int drawn) implements CustomPacketPayload {
        public static final Type<SyncPayload> TYPE = new Type<>(JJK.id("attachment_sync"));
        public static final StreamCodec<RegistryFriendlyByteBuf, SyncPayload> CODEC = StreamCodec.of((buf, p) -> {
            buf.writeVarInt(p.entity); buf.writeItem(p.item); buf.writeByte(p.moveset); buf.writeByte(p.drawn);
        }, buf -> new SyncPayload(buf.readVarInt(), buf.readItem(), buf.readByte(), buf.readByte()));

        static SyncPayload of(Player p) {
            ItemStack s = p.getAttached(CURSED_ITEM);
            return new SyncPayload(p.getId(), s == null ? ItemStack.EMPTY : s, tri(p.getAttached(TOOL_MOVESET)), tri(p.getAttached(TOOL_DRAWN)));
        }

        private static int tri(Boolean b) {
            return b == null ? 0 : b ? 2 : 1;
        }

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }
}
