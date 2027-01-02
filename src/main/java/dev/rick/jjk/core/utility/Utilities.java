package dev.rick.jjk.core.utility;

import dev.rick.jjk.config.JJKConfig;
import dev.rick.jjk.core.ability.AbilityCaster;
import dev.rick.jjk.core.ability.AbilitySlot;
import dev.rick.jjk.core.ability.Casters;
import dev.rick.jjk.progression.tool.kit.CursedKits;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.minecraft.server.level.ServerPlayer;

import java.util.EnumMap;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Techniques outside combat. In Vanilla Minecraft mode the combat keys do nothing (building and mining can't set off a
 * technique), but the Special (R) and Awakening (G) keys give each character a small utility kit: Gojo travels with
 * Limitless and gathers with Lapse Blue; Yuta's Rika lifts and carries blocks (chests and all, still usable). The server only answers a player who really is in Vanilla mode, and every use
 * costs cursed energy and has its own cooldown (separate from the combat moves').
 */
public final class Utilities {
    private Utilities() {}

    /** One utility technique. Press starts it; release ends a held one. */
    public interface Utility {
        /** Started (true) or refused (false): a refusal costs nothing and starts no cooldown. */
        boolean press(ServerPlayer player, AbilityCaster caster);

        default void release(ServerPlayer player, AbilityCaster caster) {}

        /** Ticks before it can be used again, counted from the press. */
        int cooldown();
    }

    private static final Map<String, Map<AbilitySlot, Utility>> KITS = new HashMap<>();
    private static final Map<UUID, Map<AbilitySlot, Long>> READY_AT = new HashMap<>();

    public static void register(String characterId, AbilitySlot slot, Utility utility) {
        KITS.computeIfAbsent(characterId, k -> new EnumMap<>(AbilitySlot.class)).put(slot, utility);
    }

    public static void init() {
        dev.rick.jjk.gojo.GojoUtilities.register();
        dev.rick.jjk.yuta.RikaCarry.register();
        ServerTickEvents.END_SERVER_TICK.register(server -> {
            dev.rick.jjk.gojo.GojoUtilities.tick(server);
            dev.rick.jjk.yuta.RikaCarry.tick(server);
        });
        // Whatever Rika is carrying is put down before the world is saved and closed.
        net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents.SERVER_STOPPING.register(dev.rick.jjk.yuta.RikaCarry::stopAll);
        ServerPlayConnectionEvents.DISCONNECT.register((h, s) -> {
            READY_AT.remove(h.player.getUUID());
            dev.rick.jjk.gojo.GojoUtilities.stop(h.player);
            dev.rick.jjk.yuta.RikaCarry.stop(h.player);
        });
    }

    /** The utility on that key for this player's character, if any. */
    public static Utility of(ServerPlayer player, AbilitySlot slot) {
        AbilityCaster c = Casters.getOrNull(player);
        if (c == null || c.character() == null) return null;
        Map<AbilitySlot, Utility> kit = KITS.get(c.character().id);
        return kit == null ? null : kit.get(slot);
    }

    /** A utility key from the client. */
    public static void input(ServerPlayer player, int slotOrdinal, boolean pressed) {
        if (!JJKConfig.get().utility.enabled || slotOrdinal < 0 || slotOrdinal >= AbilitySlot.values().length) return;
        // Combat Mode keeps the combat moves: the utility kit is Vanilla mode's only.
        if (!CursedKits.combatModeOff(player) || !player.isAlive() || player.isSpectator()) return;
        AbilitySlot slot = AbilitySlot.values()[slotOrdinal];
        Utility u = of(player, slot);
        AbilityCaster c = Casters.getOrNull(player);
        if (u == null || c == null) return;
        if (!pressed) {
            u.release(player, c);
            return;
        }
        // (What it is made of has to be learned: Gojo's Limitless, and Rika.)
        String takes = c.character().id.equals("yuta") ? "rika" : c.character().id.equals("gojo") && slot == AbilitySlot.SKILL_5 ? "teleport" : null;
        if (takes != null && !dev.rick.jjk.progression.tree.Trees.allows(player, takes)) {
            dev.rick.jjk.progression.tree.Trees.hint(player);
            return;
        }
        long now = player.level().getGameTime();
        Map<AbilitySlot, Long> ready = READY_AT.computeIfAbsent(player.getUUID(), k -> new EnumMap<>(AbilitySlot.class));
        if (now < ready.getOrDefault(slot, 0L)) return;
        if (u.press(player, c)) ready.put(slot, now + u.cooldown());
    }

    /** Clears every cooldown (tests, /jjk reset). */
    public static void reset(ServerPlayer player) {
        READY_AT.remove(player.getUUID());
    }
}
