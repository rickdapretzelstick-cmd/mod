package dev.rick.jjk.bearer;

import dev.rick.jjk.config.JJKConfig;
import dev.rick.jjk.curse.Lair;
import dev.rick.jjk.firstdeath.FirstDeath;
import dev.rick.jjk.hush.HushLairs;
import dev.rick.jjk.hush.StarCall;
import dev.rick.jjk.sanctum.Lessons;
import dev.rick.jjk.sanctum.Sanctum;
import dev.rick.jjk.sanctum.Sanctums;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import org.jetbrains.annotations.Nullable;

import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * The detention centre ({@link Lair#DETENTION_CENTRE}): the one place in the Hush that every fighter's awakening leads through. The hall in it is
 * empty, for everybody, always. Only whoever still has the Finger Bearer to beat walks in and finds themselves in another just like it, their
 * own ({@link Bout}), where it has been waiting ({@code hush/StarCall}). So any number can have theirs, at once or years apart.
 */
public final class Chamber {
    private static final Set<UUID> TOLD = new HashSet<>();

    private Chamber() {}

    public static void clear() {
        TOLD.clear();
    }

    /** Where it stands; null while that isn't known. */
    public static @Nullable BlockPos heart(ServerLevel hush) {
        List<HushLairs.Place> all = HushLairs.all(hush).getNow(List.of());
        return all.isEmpty() ? null : all.get(Lair.DETENTION_CENTRE.ordinal()).heart();
    }

    /** Where they are put when it has let go of them: in front of its door. */
    public static BlockPos step(BlockPos heart) {
        return heart.offset(1, 0, -27);
    }

    public static void tick(ServerLevel hush) {
        if (hush.getServer().getTickCount() % 2 != 0 || hush.players().isEmpty()) return;
        BlockPos heart = heart(hush);
        if (heart == null) return;
        for (ServerPlayer p : List.copyOf(hush.players())) {
            double x = p.getX() - heart.getX() - 1, y = p.getY() - heart.getY(), z = p.getZ() - heart.getZ();
            boolean far = Math.abs(x) > 30 || z < -24 || z > 30 || y > 30 || y < -6;
            if (far) TOLD.remove(p.getUUID());
            else if (Math.abs(x) < 19 && y > -1 && y < 18 && z > -18.6 && z < 19) in(hush, p, heart);
        }
    }

    private static void in(ServerLevel hush, ServerPlayer p, BlockPos heart) {
        if (TOLD.contains(p.getUUID()) || p.isSpectator() || !p.isAlive() || StarCall.away(p) || Sanctums.playing(p) || Bout.of(p) != null) return;
        String why = why(p);
        if (why == null && StarCall.enter(p, heart)) return;
        TOLD.add(p.getUUID());
        if (why != null) p.sendSystemMessage(Component.literal(why).withStyle(ChatFormatting.GRAY, ChatFormatting.ITALIC));
    }

    /** Why there is nobody here for them; null: there is. */
    private static @Nullable String why(ServerPlayer p) {
        if (!JJKConfig.get().sanctums.enabled || !JJKConfig.get().sanctums.awakeningLearned) return "The hall is empty.";
        if (FirstDeath.isNobody(p)) return "The hall is empty. Whatever keeps to this place, you are nothing to it yet.";
        Sanctum s = Lessons.scene(p);
        if (s == null || !Lessons.waiting(p, s)) return "The hall is empty. What was here, you have put down.";
        if (p.gameMode.getGameModeForPlayer().isCreative()) return "The hall is empty. (What waits here doesn't show itself to anybody in Creative.)";
        if (!dev.rick.jjk.progression.tree.Trees.allows(p, s.gives.id + ".awakening")) return "The hall is empty. Something has been watching you since the gate; you aren't worth its while yet. Learn more of your tree.";
        return null;
    }
}
