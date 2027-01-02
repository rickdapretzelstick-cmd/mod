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
 * What a place teaches that keeps no item ({@link Sanctum#teaches}). The Last Lesson teaches Gojo's Awakening: a Survival
 * player who is him and tries it before they have been through its scene has it go wrong, once; and that shows them the way there.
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

    private static String failure(Sanctum s) {
        return "broke." + s.id;
    }

    private static boolean has(ServerPlayer p, String what) {
        return p.getAttachedOrElse(ModAttachments.LESSONS, List.of()).contains(what);
    }

    private static void keep(ServerPlayer p, String what) {
        if (has(p, what)) return;
        List<String> all = new ArrayList<>(p.getAttachedOrElse(ModAttachments.LESSONS, List.of()));
        all.add(what);
        p.setAttached(ModAttachments.LESSONS, List.copyOf(all));
    }

    /** Whether {@code p} has yet to learn it, and hasn't had it go wrong either ({@link dev.rick.jjk.backfire.Backfire}). */
    public static boolean unready(ServerPlayer p, String kit) {
        Sanctum s = of(kit);
        return s != null && !learned(p, kit) && !has(p, failure(s));
    }

    /** It has gone wrong for them: that happens once. */
    public static void broke(ServerPlayer p, String kit) {
        Sanctum s = of(kit);
        if (s != null) keep(p, failure(s));
    }

    private static String proof(Sanctum s) {
        return "faced." + s.id;
    }

    /** Whether {@code p} has the Finger Bearer to get past before {@code s} ({@code hush/StarCall}): once as each fighter, and again if they come back for the scene. */
    public static boolean facing(ServerPlayer p, Sanctum s) {
        return s.teaches && (!has(p, proof(s)) || knows(p, s));
    }

    /** They have beaten it: whatever comes between, the scene is theirs now. */
    public static void faced(ServerPlayer p, Sanctum s) {
        keep(p, proof(s));
    }

    /** Whether they have seen it make its entrance; they have now. */
    public static boolean met(ServerPlayer p, Sanctum s) {
        return has(p, "met." + s.id);
    }

    public static void meet(ServerPlayer p, Sanctum s) {
        keep(p, "met." + s.id);
    }

    /** The place {@code p} is being led to: they have had it go wrong as the fighter they are, and haven't been there yet. */
    @Nullable
    public static Sanctum called(ServerPlayer p) {
        String kit = p.getAttached(ModAttachments.CHARACTER);
        Sanctum s = kit == null || !taught() ? null : of(kit);
        return s != null && has(p, failure(s)) && !knows(p, s) ? s : null;
    }

    /** What they are told once it is over. */
    public static void failed(ServerPlayer p, String kit, String words) {
        p.sendSystemMessage(Component.literal(words).withStyle(ChatFormatting.GRAY, ChatFormatting.ITALIC));
        if (called(p) != null) p.sendSystemMessage(Component.literal("Something in the Hush heard it. Your way there is lit: by lights in the Hush, and by small flames here at night. Go ready for a fight.").withStyle(ChatFormatting.AQUA));
    }

    /** The scene that teaches the fighter {@code p} is; null for somebody who is none. */
    @Nullable
    public static Sanctum scene(ServerPlayer p) {
        String kit = p.getAttached(ModAttachments.CHARACTER);
        return kit == null || kit.isEmpty() ? null : of(kit);
    }

    /** Whether they are already the fighter whose place this is, and it has something to teach. */
    static boolean pupil(ServerPlayer p, Sanctum s) {
        return s.teaches && s.gives.id.equals(p.getAttached(ModAttachments.CHARACTER));
    }

    /** Whether it is still to be learned by them. */
    public static boolean waiting(ServerPlayer p, Sanctum s) {
        return pupil(p, s) && !knows(p, s);
    }

    static void learn(ServerPlayer p, Sanctum s) {
        if (s.teaches) keep(p, s.id);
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
        if (e instanceof ServerPlayer p) p.sendOverlayMessage(Component.literal(called(p) != null ? "Not again. Go to the Hush: it shows you the way." : "You can't do that yet. There is one lesson left.").withStyle(ChatFormatting.GRAY));
    }
}
