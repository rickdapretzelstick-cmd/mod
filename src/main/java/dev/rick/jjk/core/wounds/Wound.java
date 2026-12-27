package dev.rick.jjk.core.wounds;

import com.mojang.serialization.Codec;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;

import java.util.ArrayList;
import java.util.List;

/**
 * One mark on a body. It is where it was struck on someone standing straight with their arms down, in the model's own
 * pixels: {@code x} from their right (-8) to their left (8), {@code y} from the top of the head (-8) to the soles (24),
 * {@code z} from their front (-4) to their back (4).
 *
 * @param from   which side it came in by: 0 front, 1 back, 2 their right, 3 their left, 4 above, 5 below
 * @param angle  the way a cut runs, 0..31 for half a turn
 * @param size   what it cost them when it was dealt, as a share of all their health
 * @param amount how much of that has yet to heal
 * @param born   the game time it was dealt at
 */
public record Wound(Kind kind, Hue hue, float x, float y, float z, int from, int angle, float size, float amount, int seed, long born) {
    public enum Kind { BRUISE, CUT, HOLE, SCRAPE, BURN }

    /** What a burn glows with while it is still hot. */
    public enum Hue { FIRE, PURPLE, PINK, BLUE, RED }

    private static final Kind[] KINDS = Kind.values();
    private static final Hue[] HUES = Hue.values();

    /** What is left of it, 1 fresh to 0 gone. */
    public float left() {
        return size <= 0 ? 0 : Math.min(1, amount / size);
    }

    public Wound with(float amount) {
        return new Wound(kind, hue, x, y, z, from, angle, size, amount, seed, born);
    }

    private static long q(double v, double k, int bits) {
        return Math.clamp(Math.round(v * k), 0, (1L << bits) - 1);
    }

    private long pack() {
        return kind.ordinal() | (long) hue.ordinal() << 3 | q(x + 9, 7, 7) << 6 | q(y + 9, 7, 8) << 13 | q(z + 5, 7, 7) << 21 | (long) from << 28
                | (long) (angle & 31) << 31 | q(size, 1000, 10) << 36 | q(amount, 1000, 10) << 46 | (long) (seed & 127) << 56;
    }

    private static Wound unpack(long v, long born) {
        return new Wound(KINDS[(int) (v & 7) % KINDS.length], HUES[(int) (v >> 3 & 7) % HUES.length], (v >> 6 & 127) / 7f - 9, (v >> 13 & 255) / 7f - 9, (v >> 21 & 127) / 7f - 5,
                (int) (v >> 28 & 7) % 6, (int) (v >> 31 & 31), (v >> 36 & 1023) / 1000f, (v >> 46 & 1023) / 1000f, (int) (v >> 56 & 127), born);
    }

    /** Everything on one body. {@code closing}: it is being healed by force (a Jackpot), and shows it. */
    public record Body(List<Wound> wounds, boolean closing) {
        public static final Body NONE = new Body(List.of(), false);

        private static List<Long> flat(Body b) {
            List<Long> out = new ArrayList<>();
            for (Wound w : b.wounds) {
                out.add(w.pack());
                out.add(w.born);
            }
            return out;
        }

        private static Body of(List<Long> v, boolean closing) {
            List<Wound> out = new ArrayList<>();
            for (int i = 0; i + 1 < v.size(); i += 2) out.add(unpack(v.get(i), v.get(i + 1)));
            return new Body(List.copyOf(out), closing);
        }

        public static final Codec<Body> CODEC = Codec.LONG.listOf().xmap(v -> of(v, false), Body::flat);
        public static final StreamCodec<RegistryFriendlyByteBuf, Body> STREAM = StreamCodec.of((buf, b) -> {
            buf.writeBoolean(b.closing);
            buf.writeVarInt(b.wounds.size());
            for (long v : flat(b)) buf.writeLong(v);
        }, buf -> {
            boolean closing = buf.readBoolean();
            int n = Math.min(buf.readVarInt(), 64);
            List<Long> v = new ArrayList<>();
            for (int i = 0; i < n * 2; i++) v.add(buf.readLong());
            return of(v, closing);
        });
    }
}
