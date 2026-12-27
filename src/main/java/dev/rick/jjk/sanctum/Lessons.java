package dev.rick.jjk.sanctum;

import dev.rick.jjk.config.JJKConfig;
import dev.rick.jjk.hush.Hush;
import dev.rick.jjk.registry.ModAttachments;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;

/**
 * What a place teaches that keeps no item ({@link Sanctum#teaches}). The Last Lesson teaches Gojo's Awakening: until a Survival
 * player who is him has been through its scene, a full meter does nothing for them.
 */
public final class Lessons {
    private Lessons() {}

    private static boolean taught() {
        return JJKConfig.get().sanctums.enabled && JJKConfig.get().sanctums.awakeningLearned;
    }

    /** Whether {@code e}, playing {@code kit}, may awaken. (Creative players and everything that isn't a player always may.) */
    public static boolean learned(LivingEntity e, String kit) {
        if (!kit.equals(Sanctum.LAST_LESSON.gives.id) || !(e instanceof ServerPlayer p) || p.gameMode.getGameModeForPlayer().isCreative() || !taught()) return true;
        // (A world without the Hush has nowhere to learn it.)
        return p.hasAttached(ModAttachments.LAST_LESSON) || p.level().getServer().getLevel(Hush.KEY) == null;
    }

    /** Whether they are already the fighter whose place this is, and it has something to teach. */
    static boolean pupil(ServerPlayer p, Sanctum s) {
        return s.teaches && s.gives.id.equals(p.getAttached(ModAttachments.CHARACTER));
    }

    static boolean waiting(ServerPlayer p, Sanctum s) {
        return pupil(p, s) && !p.hasAttached(ModAttachments.LAST_LESSON);
    }

    static void learn(ServerPlayer p, Sanctum s) {
        if (s.teaches) p.setAttached(ModAttachments.LAST_LESSON, true);
    }

    /** Pressed too early. */
    public static void hint(LivingEntity e) {
        if (e instanceof ServerPlayer p) p.sendOverlayMessage(Component.literal("You can't awaken yet. There is one lesson left.").withStyle(ChatFormatting.GRAY));
    }
}
