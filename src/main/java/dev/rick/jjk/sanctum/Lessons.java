package dev.rick.jjk.sanctum;

import dev.rick.jjk.config.JJKConfig;
import dev.rick.jjk.hush.Hush;
import dev.rick.jjk.registry.ModAttachments;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

/**
 * What a place teaches that keeps no item ({@link Sanctum#teaches}). The Last Lesson teaches Gojo's Awakening: until a Survival
 * player who is him has been through its scene, a full meter does nothing for them.
 */
public final class Lessons {
    private Lessons() {}

    private static boolean taught() {
        return JJKConfig.get().sanctums.enabled && JJKConfig.get().sanctums.awakeningLearned;
    }

    /** The place that has something to teach a fighter of {@code kit}, or null. */
    @Nullable
    private static Sanctum of(String kit) {
        for (Sanctum s : Sanctum.values()) if (s.teaches && s.gives.id.equals(kit)) return s;
        return null;
    }

    private static boolean knows(ServerPlayer p, Sanctum s) {
        return p.getAttachedOrElse(ModAttachments.LESSONS, List.of()).contains(s.id);
    }

    /** Whether {@code e}, playing {@code kit}, may use what that kit has on its Awakening key. (Creative players and everything that isn't a player always may.) */
    public static boolean learned(LivingEntity e, String kit) {
        if (!(e instanceof ServerPlayer p) || p.gameMode.getGameModeForPlayer().isCreative() || !taught()) return true;
        Sanctum s = of(kit);
        // (A world without the Hush has nowhere to learn it.)
        return s == null || knows(p, s) || p.level().getServer().getLevel(Hush.KEY) == null;
    }

    /** Whether they are already the fighter whose place this is, and it has something to teach. */
    static boolean pupil(ServerPlayer p, Sanctum s) {
        return s.teaches && s.gives.id.equals(p.getAttached(ModAttachments.CHARACTER));
    }

    static boolean waiting(ServerPlayer p, Sanctum s) {
        return pupil(p, s) && !knows(p, s);
    }

    static void learn(ServerPlayer p, Sanctum s) {
        if (!s.teaches || knows(p, s)) return;
        List<String> all = new ArrayList<>(p.getAttachedOrElse(ModAttachments.LESSONS, List.of()));
        all.add(s.id);
        p.setAttached(ModAttachments.LESSONS, List.copyOf(all));
    }

    /** Who it is for, for somebody it is not for. */
    static String whose(Sanctum s) {
        return "It is for " + switch (s.gives) {
            case GOJO -> "whoever wears the blindfold.";
            case MIWA -> "whoever carries the worn sword.";
            case YUTA -> "whoever has the ring.";
            case YUJI -> "whoever swallowed the finger.";
            case HAKARI -> "whoever holds the winning ticket.";
            case RYU -> "whoever carries the comb.";
        };
    }

    /** Afterwards. */
    static String now(Sanctum s) {
        return switch (s.gives) {
            case MIWA -> "You can make the vow now.";
            case YUTA -> "You can give her everything now.";
            case YUJI -> "He can take over now.";
            case HAKARI -> "You can open the parlour now.";
            case RYU -> "You can serve every last drop now.";
            default -> "You can awaken now.";
        };
    }

    /** Pressed too early. */
    public static void hint(LivingEntity e) {
        if (e instanceof ServerPlayer p) p.sendOverlayMessage(Component.literal("You can't do that yet. There is one lesson left.").withStyle(ChatFormatting.GRAY));
    }
}
