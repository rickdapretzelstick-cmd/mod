package dev.rick.jjk.firstdeath;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

/**
 * Where a scene is played and how: worked out once by the server, sent to everyone, and from then on both bodies' places
 * are a plain function of the scene's clock ({@link #hero}, {@link #foe}). The server and every client read the same
 * script, so nobody can fall out of step, and it is smooth at any frame rate.
 *
 * @param hero    where the hero stands when it starts (feet)
 * @param dir     the flat way from the hero to the attacker
 * @param width   the attacker's width
 * @param height  the attacker's height
 * @param run     Gojo: how far he walks until its back meets the surface. Yuta: how high it can be thrown
 * @param surface Gojo: what it is crushed against ({@link #WALL}...)
 * @param spared  the attacker lives through it (a player, a boss)
 * @param ground  how far the ground rises or falls from the hero's feet, every half block along the way
 */
public record Staging(Thought thought, Vec3 hero, Vec3 dir, float width, float height, float run, int surface, boolean spared,
                      float[] ground) {
    public static final int WALL = 0, HEAP = 1, FLOOR = 2, AIR = 3;

    // --- The beats of Gojo's scene (ticks) ---
    public static final int STEP = 26, WALK = 46;
    /** Miwa: the tick the guard meets the scabbard, and what she cut comes apart. */
    public static final int CLICK = 97;

    /** Hakari: his arm begins to grow back; his two punches; the kick that ends it. */
    public static final int REGROW = 90, PUNCH = 134, PUNCH2 = 143, KICK = 154;

    /** Ryu: the beam goes; it is over and he sweeps his hair back. */
    public static final int FIRE = 48, COMB = 106;

    /** How far apart the two stand. */
    public double gap() {
        return 1.25 + width / 2;
    }

    /** Half of what the body takes up between his palm and the surface: flat against it, it is only as thick as itself. */
    public double thick() {
        return Math.min(width / 2, 0.16 + width * 0.12);
    }

    /** The tick its back meets the surface. */
    public int contact() {
        return surface >= FLOOR ? WALK : WALK + Mth.clamp(Math.round((run - 0.9f) / 0.1f), 18, 90);
    }

    /** How many ticks one of his steps takes (a pace of about three quarters of a block, whatever the walk's length). */
    public float stepTicks() {
        double pace = Math.max(0.03, (run - 0.9) / 0.925 / Math.max(1, contact() - WALK));
        return (float) Mth.clamp(0.74 / pace, 5, 11);
    }

    /** The three presses after it, and the last one, which ends it. */
    public int press(int i) {
        return contact() + 16 + i * 20;
    }

    public int crush() {
        return press(2);
    }

    /** How far it is pressed, 0..1 (it is over at 1). */
    public float pressed(float t) {
        float p = 0;
        for (int i = 0; i < 3; i++) p += ease((t - press(i) + 4) / 7f) / 3f;
        return p;
    }

    /** How far its body has been laid onto the surface, 0..1. */
    public float laid(float t) {
        return ease((t - contact() + 2) / 6f);
    }

    /** How far he has walked at {@code t}. */
    private double walked(float t) {
        if (surface >= FLOOR) return 0.35 * ease((t - STEP) / 9f);
        double first = 0.9 * ease((t - STEP) / 9f);
        double k = Mth.clamp((t - WALK) / Math.max(1f, contact() - WALK), 0, 1);
        // Up to his pace over the first steps, then no change at all until it can go no further.
        double way = k < 0.15 ? k * k / 0.3 : k - 0.075;
        double on = first + (run - 0.9) * way / 0.925;
        return on + 0.34 * pressed(t);
    }

    /** The tick the attacker is let go: struck, thrown or finished. Until then the script holds it. */
    public int release() {
        return switch (thought) {
            case GOJO -> crush();
            case YUJI -> 44;
            case HAKARI -> KICK;
            case YUTA -> 94;
            case RYU -> 74;
            case MIWA -> 132;
        };
    }

    /** The ground {@code along} blocks down the line, on slopes instead of steps. */
    public double rise(double along) {
        if (ground.length == 0) return 0;
        double k = Mth.clamp(along * 2, 0, ground.length - 1);
        int i = Math.min((int) k, Math.max(0, ground.length - 2));
        return ground.length == 1 ? ground[0] : Mth.lerp(k - i, ground[i], ground[i + 1]);
    }

    /** A spot {@code along} blocks down the line, on the ground. */
    public Vec3 spot(double along) {
        return hero.add(dir.scale(along)).add(0, rise(along), 0);
    }

    /** The middle of the surface its back meets, at its feet. */
    public Vec3 face() {
        double along = gap() + width / 2 + run;
        return hero.add(dir.scale(along)).add(0, rise(gap() + run), 0);
    }

    /** The blocks of the wall that take its shape: the face's first layer, round where the body lies. */
    public java.util.List<net.minecraft.core.BlockPos> patch() {
        java.util.List<net.minecraft.core.BlockPos> cells = new java.util.ArrayList<>();
        if (thought != Thought.GOJO || surface != WALL) return cells;
        Vec3 face = face(), side = new Vec3(-dir.z, 0, dir.x);
        net.minecraft.core.BlockPos mid = net.minecraft.core.BlockPos.containing(face.add(dir.scale(0.5)).add(0, 0.05, 0));
        int wide = (int) Math.ceil(width / 2 + 1), tall = (int) Math.ceil(height + 1);
        for (int j = 0; j <= tall; j++) for (int i = -wide; i <= wide; i++) {
            double x = i / (width / 2 + 1.7), y = (j + 0.5 - height / 2) / (height / 2 + 1.6);
            if (x * x + y * y <= 1) cells.add(mid.offset((int) Math.round(side.x * i), j, (int) Math.round(side.z * i)));
        }
        return cells;
    }

    /** The hero's feet at {@code t}. */
    public Vec3 hero(float t) {
        return spot(switch (thought) {
            case GOJO -> walked(t);
            case YUJI -> 0.35 * ease((t - 14) / 8f);
            case HAKARI -> 0.5 * ease((t - PUNCH + 5) / 5f) + 0.55 * ease((t - KICK + 5) / 4f);
            // She is simply past it (never seen on the way: the dark covers it).
            case MIWA -> t < 41 ? 0 : gap() * 2 + 0.7;
            default -> 0;
        });
    }

    /** The attacker's feet at {@code t}, for as long as the scene holds it. */
    public Vec3 foe(float t) {
        double at = gap();
        return switch (thought) {
            case GOJO -> {
                if (surface >= FLOOR) yield spot(at + 0.35 * ease((t - STEP) / 9f));
                double on = Math.min(walked(t), run);
                // Against the surface: from standing in front of it to flat on it, then into it.
                double flat = laid(t) * (width / 2 - thick());
                yield spot(at + on).add(dir.scale(flat + 0.2 * pressed(t)));
            }
            case HAKARI -> spot(at + 0.4 * ease((t - PUNCH) / 3f) + 0.55 * ease((t - PUNCH2) / 3f));
            case YUTA -> {
                double up = run * out((t - 60) / 11f);
                if (t > 88) up *= 1 - Mth.clamp((t - 88) / 6f, 0, 1) * Mth.clamp((t - 88) / 6f, 0, 1);
                yield spot(at + 1.6 * ease((t - 60) / 9f)).add(0, up, 0);
            }
            default -> spot(at);
        };
    }

    public float yaw() {
        return (float) (Mth.atan2(-dir.x, dir.z) * Mth.RAD_TO_DEG);
    }

    /** Which way the hero faces: Miwa, once past it, never looks back. */
    public float heroYaw(float t) {
        return yaw();
    }

    public float foeYaw() {
        return Mth.wrapDegrees(yaw() + 180);
    }

    public static float ease(float k) {
        k = Mth.clamp(k, 0, 1);
        return k * k * (3 - 2 * k);
    }

    private static double out(float k) {
        k = Mth.clamp(k, 0, 1);
        return 1 - (1 - k) * (1 - k) * (1 - k);
    }

    void write(RegistryFriendlyByteBuf b) {
        b.writeByte(thought.ordinal());
        b.writeDouble(hero.x);
        b.writeDouble(hero.y);
        b.writeDouble(hero.z);
        b.writeDouble(dir.x);
        b.writeDouble(dir.z);
        b.writeFloat(width);
        b.writeFloat(height);
        b.writeFloat(run);
        b.writeByte(surface);
        b.writeBoolean(spared);
        b.writeByte(ground.length);
        for (float g : ground) b.writeFloat(g);
    }

    static Staging read(RegistryFriendlyByteBuf b) {
        Thought thought = Thought.at(b.readByte());
        Vec3 hero = new Vec3(b.readDouble(), b.readDouble(), b.readDouble());
        Vec3 dir = new Vec3(b.readDouble(), 0, b.readDouble());
        float width = b.readFloat(), height = b.readFloat(), run = b.readFloat();
        int surface = b.readByte();
        boolean spared = b.readBoolean();
        float[] ground = new float[Math.max(0, Math.min(64, b.readByte()))];
        for (int i = 0; i < ground.length; i++) ground[i] = b.readFloat();
        return new Staging(thought, hero, dir, width, height, run, surface, spared, ground);
    }
}
