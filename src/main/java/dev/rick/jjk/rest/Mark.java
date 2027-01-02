package dev.rick.jjk.rest;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.rick.jjk.config.JJKConfig;
import dev.rick.jjk.registry.ModAttachments;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;

import java.util.HashMap;
import java.util.Map;

/**
 * What a {@link Rest} has burned into somebody's hand so far: how often they have held on nearly to the end and no further.
 *
 * @param n    how many; {@link #WHOLE}: it lets them have it
 * @param day  the day the last one was made, and {@code tick}: when that was
 */
public record Mark(int n, long day, long tick) {
    /** As many as it takes; and one more: it has come out for them once, and will again. */
    public static final int ALL = 3, WHOLE = 4;
    private static final long DAY = 24000;
    static final Mark NONE = new Mark(0, -1, 0);

    private static final Codec<Mark> ONE = RecordCodecBuilder.create(i -> i.group(Codec.INT.fieldOf("n").forGetter(Mark::n), Codec.LONG.fieldOf("day").forGetter(Mark::day),
            Codec.LONG.fieldOf("tick").forGetter(Mark::tick)).apply(i, Mark::new));
    public static final Codec<Map<String, Mark>> CODEC = Codec.unboundedMap(Codec.STRING, ONE);

    public static Mark of(Player p, Rest r) {
        return p.getAttachedOrElse(ModAttachments.MARKS, Map.of()).getOrDefault(r.id, NONE);
    }

    /** {@code n} of them from now on. {@code cold}: it was made just now, and the place is cold for it. */
    public static void set(ServerPlayer p, Rest r, int n, boolean cold) {
        Map<String, Mark> all = new HashMap<>(p.getAttachedOrElse(ModAttachments.MARKS, Map.of()));
        if (n <= 0) all.remove(r.id);
        else all.put(r.id, new Mark(Math.min(n, WHOLE), cold ? day(p) : -1, p.level().getServer().overworld().getGameTime()));
        p.setAttached(ModAttachments.MARKS, Map.copyOf(all));
    }

    private static long day(ServerPlayer p) {
        return Math.floorDiv(p.level().getServer().overworld().getOverworldClockTime(), DAY);
    }

    /** Whether the one that made this has yet to get warm again: till the next morning, or as long as the config says. */
    public boolean cold(ServerPlayer p) {
        if (day < 0 || n >= WHOLE) return false;
        long since = p.level().getServer().overworld().getGameTime() - tick;
        int minutes = JJKConfig.get().sanctums.markRestMinutes;
        // (Where no day ever passes, one's length has to do.)
        return minutes >= 0 ? since < minutes * 1200L : day(p) == day && since < DAY;
    }
}
