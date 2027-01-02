package dev.rick.jjk.client.curse;

import dev.rick.jjk.curse.KoGuy;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

/** How Ko-Guy means to hold himself, whatever he is at ({@link KoBody} makes of it what it can). Numbers are pixels and degrees. */
final class KoPoses {
    private KoPoses() {}

    /** What of him the game knows. {@code t}: ticks he has been at it; {@code down}: how long he has lain there (-1: he doesn't). */
    record Now(KoGuy.Mood mood, float t, boolean cold, boolean tailed, Vec3 up, float yaw, Vec3 speed, boolean wall, float down, boolean drops) {}

    private static float hump(float t, float from, float to) {
        return t <= from || t >= to ? 0 : Mth.sin(Mth.PI * (t - from) / (to - from));
    }

    private static float ease(float t, float from, float to) {
        return KoBody.smooth((t - from) / (to - from));
    }

    static void pose(KoBody b, Now n) {
        KoBody.Goal g = b.goal;
        float t = n.t;
        // ---- Just standing there. Which for him means bent over, his weight on his toes, and his hands never quite still.
        for (float[] a : new float[][] {g.hip, g.body, g.torso, g.neck, g.head}) java.util.Arrays.fill(a, 0);
        for (float[] a : g.wrist) java.util.Arrays.fill(a, 0);
        g.looks = 1;
        g.wide = 5.0f;
        g.ahead = 1.2f;
        g.air = false;
        g.open = 0.82f;
        g.lift = g.beat = 0;
        g.tail = g.tailRoot = g.tailSide = g.sting = g.pin = 0;
        g.tailLong = 1;
        g.jaw = g.tongue = g.feel = 0;
        g.snap = g.trunk = g.turn = 1;
        g.off = 1.25f;
        g.hip[1] = -1.2f;
        g.hands(0, 5.5f, -3.5f, 9.5f);
        g.hands(2, 5.0f, -6.5f, 7.0f);
        g.elbows(0, 1, -0.6f, -0.3f);
        g.elbows(2, 1, -0.3f, -0.9f);
        for (int i = 0; i < 4; i++) {
            g.curl[i] = 4;
            g.grip[i] = 1;
        }
        float yaw = n.yaw * Mth.DEG_TO_RAD;
        g.ahead3.set(-Mth.sin(yaw), 0, Mth.cos(yaw));
        g.up.set((float) n.up.x, (float) n.up.y, (float) n.up.z);
        float low = n.cold ? 1 : 0;
        // (Cold, he is down lower, and leans at you.)
        g.hip[1] -= 1.6f * low;
        g.torso[0] -= 9 * low;
        g.tail -= 7 * low;
        b.sink = b.point = 0;
        alive(b, n, g);
        switch (n.mood) {
            case STALK -> stalk(b, n, g);
            case CROUCH -> {
                float k = ease(t, 0, 5);
                crouch(b, g, k);
                if (t > 6) shake(b, g, 0.7f);
            }
            case LEAP -> air(b, n, g, t, 10, false);
            case POUNCE -> air(b, n, g, t, 9, true);
            case CLING -> cling(b, n, g, t);
            case FLUTTER -> flutter(b, n, g, t);
            case BITE -> bite(b, g, t);
            case STUCK -> stuck(b, n, g, t);
            case SKID -> {
                g.hip[1] = -6;
                g.torso[0] = -10;
                g.wide = 7.5f;
                g.ahead = 4;
                g.hands(0, 11, 1, 4);
                g.hands(2, 8, -6, 2);
                g.curl[0] = g.curl[1] = -20;
                g.open = 1.5f;
                g.beat = 16 * (1 - ease(t, 0, 12));
                g.tail = -14;
            }
            case FLURRY -> flurry(b, n, g, t);
            case SPIT -> spit(b, n, g, t);
            case SLY -> sly(b, n, g, t);
            case TAIL -> tail(b, g, t);
            case BRAG -> brag(b, g, t);
            case SHH -> shh(b, g, t);
            case REEL -> {
                float k = 1 - ease(t, 8, 24);
                g.torso[0] += 20 * k;
                g.head[2] += 14 * k * b.drift(0.35f, 3);
                g.hip[1] = -3;
                g.hip[2] = 2.5f * k;
                g.wide = 6.5f;
                g.ahead = -4;
                g.hands(0, 9, -6 + 3 * k, 2);
                g.hands(2, 8, -8, -1);
                for (int i = 0; i < 4; i++) g.grip[i] = 0.35f + 0.65f * (1 - k);
                g.trunk = 0.6f;
                g.looks = 1 - 0.7f * k;
                g.jaw = 20 * k;
            }
            case FALL -> fall(b, n, g, t);
            case TURN -> turn(b, g, t);
            case MAIMED -> {
                // Round to see what has become of it; and both hands to it.
                float k = ease(t, 1, 6) * (1 - ease(t, 34, 44));
                g.torso[1] = 48 * k;
                g.torso[0] = 10 * k;
                g.neck[1] = 40 * k;
                g.head[1] = 30 * k;
                g.looks = 1 - k;
                g.hip[1] = -3.5f + 1.6f * Math.abs(Mth.sin(t * 0.75f)) * k;
                g.hands(2, 4, -9, -7 * k);
                g.hand(0, 4, -7, -4);
                g.hand(1, 8, 9 * k, 1);
                g.curl[1] = -25;
                g.elbows(2, 1, 0, -0.6f);
                g.jaw = 34 * k * (0.7f + 0.3f * Mth.sin(t * 1.7f));
                g.tailRoot = -50 * k;
                g.open = 1.5f;
                g.beat = 20 * hump(t, 0, 16);
                shake(b, g, 1.2f * k);
            }
            case DOWN -> {
                float k = ease(t, 0, 10), last = ease(t, 34, 48);
                g.hip[1] = -10.5f * k;
                g.wide = 6;
                g.ahead = 6 * k;
                g.torso[0] = 6 * k - 42 * last;
                g.head[0] = 10 * k - 40 * last;
                g.looks = 1 - last;
                // (Somebody has to see how clever that was.)
                g.hand(0, 2 + 3 * last, 4 * (1 - last) - 12 * last, 12);
                g.hand(1, 3, -7, 3);
                g.hands(2, 5, -12 + hump(t, 10, 34) * 2, 4);
                g.curl[0] = -22 + 30 * last;
                g.open = 0.8f - 0.75f * ease(t, 6, 40);
                g.lift = -14 * k;
                g.tail = 10 * k;
                g.tailRoot = 20 * k;
                g.jaw = 9 + 5 * Mth.sin(t * 0.6f);
                g.trunk = 0.5f;
                for (int i = 0; i < 4; i++) g.grip[i] = 0.5f;
                shake(b, g, 0.8f * (1 - last));
            }
            default -> {}
        }
        if (n.drops && !g.air) {
            // (There is nothing under him.)
            g.air = true;
            g.feet(4, -12 + 2 * Mth.sin(t * 0.8f), 1);
            g.sole[0] = g.sole[1] = 40;
            g.hands(0, 10, 4, 5);
            g.beat = Math.max(g.beat, 26);
        }
        if (n.speed.horizontalDistance() > 0.16 && !g.air && n.mood != KoGuy.Mood.STALK) g.ahead = 0;
    }

    private static void shake(KoBody b, KoBody.Goal g, float k) {
        g.torso[2] += k * Mth.sin(b.clock * 4.1f);
        g.head[2] += 1.6f * k * Mth.sin(b.clock * 4.7f + 1);
        g.hip[0] += 0.14f * k * Mth.sin(b.clock * 4.4f);
        for (int i = 0; i < 4; i++) g.hand[i][1] += 0.3f * k * Mth.sin(b.clock * 4.9f + i * 2);
    }

    // ---------------------------------------------------------------- nothing in particular

    private static float luck(KoBody b, int n, int k) {
        int h = (n * 73856093 ^ k * 19349663) * 1274126177;
        return (h >>> 13 & 1023) / 1023f;
    }

    /** From one place to the next, held there. */
    private static float held(KoBody b, int k, float every) {
        return luck(b, Mth.floor(b.clock / every), k) * 2 - 1;
    }

    private static float burst(KoBody b, int k, float every, float lasts) {
        int n = Mth.floor(b.clock / every);
        float at = b.clock - n * every - luck(b, n, k) * (every - lasts);
        return at < 0 || at > lasts ? 0 : Mth.sin(at / lasts * Mth.PI);
    }

    private static void alive(KoBody b, Now n, KoBody.Goal g) {
        // His head goes over on one side all at once, and stays there.
        float tilt = held(b, 1, 46);
        g.head[2] += 22 * tilt * Math.abs(tilt);
        g.head[0] += 6 * held(b, 2, 37);
        g.neck[1] += 7 * held(b, 3, 61);
        g.torso[1] += 5 * b.drift(0.03f, 2);
        g.hip[0] += 1.3f * b.drift(0.035f, 5);
        g.hip[1] += 0.5f * b.breathing();
        float chatter = burst(b, 4, 80, 22);
        g.jaw += 9 * chatter * (0.5f + 0.5f * Mth.sin(b.clock * 2.3f)) + 14 * burst(b, 5, 190, 26);
        g.beat += 9 * burst(b, 30, 90, 13);
        g.sting += 26 * burst(b, 40, 120, 12);
        g.tailSide += 6 * held(b, 41, 52);
        // (He washes his hands of it, like a fly.)
        float rub = Math.min(1, 2.2f * burst(b, 50, 130, 46));
        if (rub > 0) {
            float r = 1.5f * Mth.sin(b.clock * 1.05f) * rub;
            for (int i = 0; i < 2; i++) {
                float m = i == 0 ? 1 : -1;
                g.hand[i][0] = Mth.lerp(rub, g.hand[i][0], -3.6f);
                g.hand[i][1] = Mth.lerp(rub, g.hand[i][1], -3.0f + r * m);
                g.hand[i][2] = Mth.lerp(rub, g.hand[i][2], 8.6f + r * m * 0.6f);
                g.curl[i] = Mth.lerp(rub, g.curl[i], -6);
            }
        }
        for (int i = 0; i < 4; i++) {
            g.curl[i] += 30 * burst(b, 20 + i, 100, 26);
            g.hand[i][1] += 0.7f * b.drift(0.05f, 11 + i * 3);
            g.hand[i][2] += 0.8f * b.drift(0.043f, 13 + i * 5);
        }
    }

    /** Flat out, low down, his lower hands on the ground; and stock still. */
    private static void stalk(KoBody b, Now n, KoBody.Goal g) {
        float fast = Mth.clamp((float) n.speed.horizontalDistance() / 0.42f, 0, 1);
        // (His legs go where he is going; the rest of him keeps an eye on you.)
        float off = 0;
        if (fast > 0.1f) {
            float go = (float) (Mth.atan2(-n.speed.x, n.speed.z) * Mth.RAD_TO_DEG);
            off = Mth.clamp(Mth.wrapDegrees(go - n.yaw), -68, 68) * fast;
            float yaw = (n.yaw + off) * Mth.DEG_TO_RAD;
            g.ahead3.set(-Mth.sin(yaw), 0, Mth.cos(yaw));
        }
        g.hip[1] = Mth.lerp(fast, -3.5f, -5.2f);
        g.body[0] = -13 * fast;
        g.torso[0] = Mth.lerp(fast, -8, -24);
        // (+: to his right; where he goes is to the other side of where you are.)
        g.torso[1] = off * 0.45f;
        g.wide = Mth.lerp(fast, 6, 3.4f);
        g.tail = -9 * fast;
        g.tailRoot = -14 * fast;
        g.open = Mth.lerp(fast, 0.8f, 0.42f);
        g.feel = 14 * fast;
        g.jaw += 10 * fast;
        g.snap = 1 + 0.7f * fast;
        // Arms: each with the leg across from it, and the lower ones down where there is ground to be had.
        for (int i = 0; i < 2; i++) {
            float m = i == 0 ? 1 : -1, s = -m * b.stride();
            g.hand(i, 6.5f, Mth.lerp(fast, -4, -6 + 2.5f * Math.abs(s)), Mth.lerp(fast, 9.5f, 6 + 8 * s));
            g.hand(2 + i, 6, Mth.lerp(fast, -7, -9.5f + 3 * Math.max(0, s)), Mth.lerp(fast, 6, 3 - 8 * s));
            g.curl[i] = Mth.lerp(fast, 5, -14);
            g.curl[2 + i] = Mth.lerp(fast, 5, -20);
            g.elbow(2 + i, 1, 0.7f, -0.5f);
        }
    }

    private static void crouch(KoBody b, KoBody.Goal g, float k) {
        g.hip[1] = -10 * k;
        g.hip[2] = 2.2f * k;
        g.body[0] = -10 * k;
        g.torso[0] -= 26 * k;
        g.wide = 6.5f;
        g.ahead = 2.5f;
        g.hands(0, 7, -5 - 3 * k, 8);
        g.hands(2, 7, -7 - 2.5f * k, 4);
        g.elbows(0, 1, 0.5f, -0.4f);
        g.elbows(2, 1, 0.8f, -0.5f);
        for (int i = 0; i < 4; i++) g.curl[i] = -16 * k;
        g.open = 0.82f - 0.72f * k;
        g.tail = -13 * k;
        g.tailRoot = -22 * k;
        g.feel = 20 * k;
        g.jaw = 6 * k;
        g.snap = 1.5f;
    }

    // ---------------------------------------------------------------- in the air

    private static void air(KoBody b, Now n, KoBody.Goal g, float t, float len, boolean bites) {
        g.air = true;
        g.turn = 1.9f;
        g.snap = 1.7f;
        Vec3 v = n.speed.lengthSqr() < 1e-4 ? n.up : n.speed.normalize();
        float off = ease(t, 0, 2), down = bites ? 0 : ease(t, b.flight * 0.5f, b.flight * 0.95f);
        // Head first, as long as he is going; and then, feet first, to whatever he comes down on.
        Vector3f way = v.toVector3f();
        if (bites) {
            g.up.set(0, 1, 0).lerp(way, 0.62f).normalize();
            g.ahead3.set(way.x, Math.min(way.y, 0) * 0.5f - 0.25f, way.z);
        } else {
            g.up.lerp(new Vector3f(0, 0.55f, 0).add(way), 1 - down).normalize();
            if (n.up.y > 0.5 || down < 0.5f) g.ahead3.set(way.x, 0.01f, way.z);
        }
        g.off = Mth.lerp(down, 1.25f, n.up.y > 0.5 ? 1.25f : n.up.y < -0.5 ? 1.27f : 0.78f);
        // His legs: straight out behind him; drawn up; out again for the landing.
        float tuck = bites ? ease(t, 2, 6) * 0.35f : ease(t, 1.5f, b.flight * 0.45f) * (1 - down);
        float back = off * (1 - tuck) * (1 - down);
        g.feet(Mth.lerp(tuck, 2.6f, 5.5f) + 2 * down, -15.6f * back - 7.5f * tuck - 11.5f * down, -6 * back + 4.5f * tuck + 2.5f * down);
        g.foot[0][2] += 3 * tuck;
        g.sole[0] = g.sole[1] = 78 * back + 30 * tuck;
        g.torso[0] = 20 * back - 14 * tuck - 8 * down;
        g.body[0] = -4 * tuck;
        if (bites) {
            // Everything he has, open, and coming.
            g.jaw = 48 * ease(t, 0, 4);
            g.tongue = -14;
            g.hands(0, 12, 7, 9);
            g.hands(2, 11, 0, 8);
            g.elbows(0, 1, 0.2f, -0.6f);
            g.elbows(2, 1, -0.2f, -0.6f);
            for (int i = 0; i < 4; i++) g.curl[i] = -34;
            g.torso[0] = 16;
            g.neck[0] = 8;
            g.open = 0.35f;
            g.lift = -8;
            g.beat = 12;
            g.feel = 30;
            g.tail = 7;
            g.tailRoot = 22;
        } else {
            g.hands(0, Mth.lerp(down, 5, 11), Mth.lerp(down, -10 + 6 * tuck, -3), Mth.lerp(down, -5 + 9 * tuck, 7));
            g.hands(2, Mth.lerp(down, 5, 9), Mth.lerp(down, -9 + 4 * tuck, -7), Mth.lerp(down, -5 + 8 * tuck, 5));
            for (int i = 0; i < 4; i++) g.curl[i] = Mth.lerp(down, 26 * tuck, -28);
            g.open = 1.5f;
            g.beat = 46 * off * (1 - 0.6f * down);
            g.jaw = 14 * off;
            g.feel = 24 * (1 - down);
            g.tail = -8 * down + 5 * back;
            g.tailRoot = 26 * back - 26 * down;
        }
    }

    private static void cling(KoBody b, Now n, KoBody.Goal g, float t) {
        boolean floor = n.up.y > 0.5;
        float k = 1 - 0.35f * ease(t, 4, 9);
        g.turn = 2;
        g.snap = 1.5f;
        g.open = 0.5f + 0.9f * (1 - ease(t, 0, 5));
        g.beat = 30 * (1 - ease(t, 0, 4));
        if (floor) {
            crouch(b, g, 0.75f * k);
            return;
        }
        g.off = n.up.y < -0.5 ? 1.27f : 0.78f;
        // All six of them on it, and his head right back to look at you.
        g.hip[1] = -5.5f - 2 * k;
        g.hip[2] = 2;
        g.body[0] = -14;
        g.torso[0] = -20;
        g.wide = 7.5f;
        g.ahead = 3;
        float y = n.up.y < -0.5 ? -7 : -6;
        g.hand(0, 9, y, 10);
        g.hand(1, 8, y, 6);
        g.hand(2, 9, y - 1, 3);
        g.hand(3, 9, y - 1, 1);
        g.elbows(0, 0.8f, 1, 0);
        g.elbows(2, 0.8f, 1, -0.2f);
        for (int i = 0; i < 4; i++) {
            g.curl[i] = -12;
            g.wrist[i][0] = 34;
        }
        g.tail = -15;
        g.tailRoot = -12;
        g.jaw += 8 + 7 * Math.max(0, Mth.sin(b.clock * 2.1f));
    }

    /** Much too heavy for them. They catch him, and everything that hangs on him goes on down; and then up he goes, and it is left behind. */
    private static void flutter(KoBody b, Now n, KoBody.Goal g, float t) {
        g.air = true;
        g.turn = 0.8f;
        float rise = Mth.clamp((float) n.speed.y / 0.22f, -1, 1), on = ease(t, 0, 4);
        // He leans the way he goes, and banks into it.
        Vector3f v = n.speed.toVector3f();
        g.up.set(v.x * 1.5f, 1, v.z * 1.5f).normalize();
        g.off = 1.25f;
        g.open = 1.75f;
        g.beat = on * (38 + 24 * Math.max(0, rise));
        g.lift = -6 * rise;
        g.torso[0] = 6 - 8 * rise;
        g.body[0] = 4;
        // His legs hang, and tread about for something to stand on; one of them is always further up.
        float tread = b.clock * 0.42f;
        for (int i = 0; i < 2; i++) {
            float m = i == 0 ? 1 : -1, s = Mth.sin(tread + (i == 0 ? 0 : 2.4f));
            g.foot[i][0] = 4.2f;
            g.foot[i][1] = -11.2f + 2.4f * s + 1.6f * rise;
            g.foot[i][2] = 1.5f + 3.2f * Mth.cos(tread + (i == 0 ? 0 : 2.4f)) - 1.5f;
            g.sole[i] = 42 + 14 * s;
            g.hand(i, 11, 1.5f - 3 * rise + 1.2f * Mth.sin(tread * 1.3f + i * 2), 4);
            g.hand(2 + i, 8, -6.5f - 2 * rise + 1.5f * Mth.sin(tread * 1.1f + 1 + i * 2.6f), 5);
            g.elbow(i, 0.5f, -1, -0.4f);
            g.curl[i] = -18;
            g.curl[2 + i] = 8;
        }
        g.tail = 4 - 4 * rise;
        g.tailRoot = 30;
        g.tailSide = 5 * Mth.sin(tread * 0.8f);
        g.jaw = 8 + 7 * Math.max(0, rise);
        for (int i = 0; i < 4; i++) g.grip[i] = 0.7f;
    }

    private static void fall(KoBody b, Now n, KoBody.Goal g, float t) {
        if (n.down < 0) {
            // Any way up at all.
            g.air = true;
            g.turn = 1.2f;
            g.snap = 0.8f;
            Vec3 v = n.speed.multiply(1, 0, 1);
            Vector3f w = v.lengthSqr() < 1e-4 ? new Vector3f(g.ahead3).negate() : v.normalize().toVector3f();
            // (On his back, whichever way he was sent.)
            g.ahead3.set(new Vector3f(w).negate().add(0, 1.3f, 0));
            g.up.set(new Vector3f(w).add(0, 0.25f, 0));
            g.feet(4.5f, -9 + 3 * Mth.sin(t * 0.9f), 6 + 3 * Mth.cos(t * 0.8f));
            g.sole[0] = g.sole[1] = 20;
            wave(b, g, t, 1);
            g.open = 1.7f;
            g.beat = 34;
            g.jaw = 34;
            g.looks = 0.3f;
            g.torso[0] = 14;
            return;
        }
        float up = ease(n.down, 21, 28);
        g.turn = up > 0 ? 1.7f : 1.3f;
        if (up < 0.35f) {
            // On his back like a beetle: six legs in the air, and none of them any use.
            Vector3f f = new Vector3f(g.ahead3);
            g.air = true;
            g.up.set(new Vector3f(f).negate().add(0, 0.12f, 0));
            g.ahead3.set(new Vector3f(0, 1, 0).add(f.mul(0.12f)));
            g.off = 1.0f;
            g.hip[2] = 0;
            b.sink = Mth.lerp(ease(n.down, 0, 2), 0, 0.86f);
            float k = 1 - 0.5f * hump(n.down, 9, 15);
            g.feet(5, -8 + 4 * Mth.sin(t * 1.0f), 9);
            g.foot[1][1] = -8 + 4 * Mth.sin(t * 1.0f + 2.5f);
            g.foot[1][2] = 8;
            g.sole[0] = g.sole[1] = 10;
            wave(b, g, t * 1.2f, k);
            g.torso[0] = 12 + 14 * hump(n.down, 12, 21);
            g.open = 1.4f;
            g.beat = 22 * hump(n.down, 3, 19);
            g.tail = -20 + 10 * Mth.sin(t * 0.7f);
            g.tailRoot = 40;
            g.looks = 0.8f;
            g.jaw = 15;
            return;
        }
        crouch(b, g, 0.8f * (1 - ease(n.down, 29, 34)));
        g.beat = 30 * (1 - ease(n.down, 26, 32));
        g.open = 1.3f;
    }

    private static void wave(KoBody b, KoBody.Goal g, float t, float k) {
        for (int i = 0; i < 4; i++) {
            float s = t * 0.95f + i * 1.9f;
            g.hand(i, 7 + 3 * Mth.sin(s), 1 + 5 * Mth.cos(s * 1.1f) * k, 8 + 3 * Mth.sin(s * 0.8f));
            g.curl[i] = 20 * Mth.sin(s * 1.3f);
            g.grip[i] = 1.3f;
        }
    }

    // ---------------------------------------------------------------- with his teeth

    private static void bite(KoBody b, KoBody.Goal g, float t) {
        g.snap = 2.4f;
        g.wide = 7;
        g.ahead = 3.5f;
        g.hip[1] = -4.5f;
        g.open = 1.3f;
        g.looks = 0.15f;
        g.head[2] = 0;
        // All four round you, and then it is all in the neck.
        g.hands(0, -1.5f, -2, 10.5f);
        g.hands(2, -1, -1, 9);
        for (int i = 0; i < 4; i++) g.curl[i] = 34;
        g.torso[0] = -8;
        if (t < 15) {
            float s = t < 4 ? 0 : Mth.sin((t - 4) * 1.15f);
            g.jaw = Math.max(0, 16 - 9 * Math.min(t, 3)) + 20 * hump(t, 4.6f, 7.2f) + 20 * hump(t, 10.6f, 13.2f);
            g.neck[1] = 26 * s;
            g.head[1] = 30 * s;
            g.head[2] = 16 * s;
            g.torso[1] = 14 * s;
            g.tailSide = -14 * s;
            g.beat = 14;
        } else if (t < 19) {
            // (Right back with it...)
            float k = ease(t, 15, 18);
            g.torso[1] = 52 * k;
            g.torso[0] = 12 * k;
            g.neck[1] = 24 * k;
            g.hip[2] = 3 * k;
        } else {
            // ...and away.
            float k = 1 - ease(t, 22, 27);
            g.torso[1] = -46 * k;
            g.torso[0] = -20 * k;
            g.neck[1] = -28 * k;
            g.hip[2] = -4 * k;
            g.jaw = 40 * k;
            g.hands(0, 7, 3, 11);
            g.hands(2, 7, -2, 9);
            for (int i = 0; i < 4; i++) g.curl[i] = -30;
            g.looks = 1 - 0.6f * k;
        }
    }

    /** It doesn't come out. He has his hands against it, and his feet, and it doesn't. */
    private static void stuck(KoBody b, Now n, KoBody.Goal g, float t) {
        float left = (n.cold ? 42 : 50) - t, free = ease(6 - left, 0, 3), in = (1 - free);
        // (A pull; a rest; a longer pull.)
        float pull = (hump(t, 9, 17) + hump(t, 20, 30) + 1.25f * hump(t, 32, 45)) * in, jerk = pull * Mth.sin(t * 2.9f);
        g.looks = 0.15f + 0.85f * free;
        g.snap = 1.9f;
        g.jaw = 9 * in;
        g.head[2] = 5 * jerk;
        g.open = 1.2f + 0.5f * pull;
        g.beat = 42 * pull;
        g.tail = -12 * in - 7 * pull;
        g.tailSide = 15 * jerk;
        for (int i = 0; i < 4; i++) g.curl[i] = -14;
        if (n.wall) {
            g.torso[0] = 8 - 6 * pull;
            g.neck[0] = 12 * pull;
            g.hip[2] = 3 + 4.5f * pull;
            g.hip[1] = -4 - 2 * pull;
            g.body[0] = -8 * pull;
            g.ahead = 5;
            g.hands(0, 6, 1, 12.5f);
            g.hands(2, 6, 0, 11.5f);
            g.elbows(0, 1, 0.2f, 0);
        } else {
            // Down on his face with the rest of him in the air behind.
            g.hip[1] = -2.5f + 1.8f * pull;
            g.hip[2] = 3 + 2.4f * pull;
            g.body[0] = -52 * in;
            g.torso[0] = -44 * in + 4 * jerk;
            g.neck[0] = -14 * in - 8 * pull;
            g.head[0] = -10 * in;
            g.wide = 6.5f;
            g.ahead = 2;
            g.hands(0, 8, -11, 5);
            g.hands(2, 8, -10, 3);
            g.elbows(0, 1, 0.9f, -0.2f);
            g.elbows(2, 1, 0.9f, -0.4f);
            g.tailRoot = 18 * pull;
        }
        if (free > 0) {
            // (And then it does.)
            float k = hump(left, -1, 6);
            g.torso[0] += 34 * k;
            g.hip[2] += 4 * k;
            g.hands(0, 11, 4, 1);
            g.hands(2, 9, -3, 0);
        }
    }

    // ---------------------------------------------------------------- with his hands

    /** Which hand each of them is. */
    private static final int[] HAND = {1, 0, 3, 2, 1, 0};

    private static void flurry(KoBody b, Now n, KoBody.Goal g, float t) {
        int[] at = KoGuy.punches(n.cold);
        float end = n.cold ? 31 : 33;
        g.wide = 6.5f;
        g.ahead = 3;
        g.hip[1] = -3.5f;
        g.snap = 1.8f;
        g.torso[0] = -8;
        g.open = 1;
        g.beat = 7;
        g.jaw = 12 + 9 * Mth.sin(t * 1.1f);
        // (Fists, all four of them, up and going round.)
        for (int i = 0; i < 4; i++) {
            float s = t * 0.55f + i * 1.6f;
            g.hand(i, 4 + Mth.sin(s), (i < 2 ? 1 : -2.5f) + 1.2f * Mth.cos(s), 7);
            g.curl[i] = 58;
        }
        for (int k = 0; k < at.length; k++) {
            float d = t - at[k];
            int i = HAND[k];
            float m = i % 2 == 0 ? 1 : -1;
            if (d > -4.2f && d <= -1.1f) {
                // Back, and his shoulder with it.
                float e = ease(d, -4.2f, -1.6f);
                g.hand(i, 6 + 3 * e, i < 2 ? 2 : -3, 7 - 13 * e);
                g.torso[1] += m * -26 * e;
                g.grip[i] = 1.6f;
            } else if (d > -1.1f && d < 2.4f) {
                // And through; from his hips, which are there first.
                g.hand(i, -3.5f, i < 2 ? 1.5f : 2, 13.5f);
                g.torso[1] += m * 32;
                g.body[1] += m * 9;
                g.hip[2] = -2.6f;
                g.grip[i] = 3.4f;
                g.trunk = 1.8f;
                g.elbow(i, 1, 0.1f, -0.2f);
            }
        }
        if (t > end - 8 && t < end - 1) {
            // All four up over his head, right back on his heels...
            float e = ease(t, end - 8, end - 3);
            g.hip[1] = -1 - 1.5f * e;
            g.hip[2] = 3.5f * e;
            g.torso[0] = 26 * e;
            g.torso[1] = 0;
            g.hands(0, 2, 9 * e + 1, 3 - 7 * e);
            g.hands(2, 7, 5 * e - 2, 4 - 6 * e);
            g.elbows(0, 1, 0.4f, 0.5f);
            g.jaw = 34 * e;
            g.open = 1 + 0.7f * e;
        } else if (t >= end - 1 && t < end + 5) {
            // ...and down with the lot.
            g.hip[1] = -7;
            g.hip[2] = -5;
            g.torso[0] = -38;
            g.torso[1] = 0;
            g.body[0] = -10;
            g.hands(0, -2.5f, -5, 12.5f);
            g.hands(2, -1, -3, 11);
            for (int i = 0; i < 4; i++) g.grip[i] = 3.4f;
            g.trunk = 2;
            g.tail = -22;
            g.jaw = 20;
        } else if (t >= end + 5) {
            float k = 1 - ease(t, end + 6, end + 13);
            g.hip[1] = -3 - 3 * k;
            g.torso[0] = -22 * k;
            g.hands(0, 5, -7, 6);
            g.hands(2, 5, -8, 5);
            for (int i = 0; i < 4; i++) g.curl[i] = 30 * k;
            g.snap = 1;
        }
    }

    private static void spit(KoBody b, Now n, KoBody.Goal g, float t) {
        float in = ease(t, 0, 10), out = t < 13 ? 0 : n.cold && t > 16 && t < 18.2f ? 0.2f : 1 - ease(t, n.cold ? 21 : 17, n.cold ? 29 : 27);
        g.wide = 6.5f;
        g.ahead = 2.5f;
        g.snap = 1.6f;
        if (t < 13) {
            // He fetches it up from a long way down.
            g.torso[0] = 24 * in;
            g.neck[0] = 20 * in - 12 * hump(t, 2, 6) - 10 * hump(t, 6, 10);
            g.head[0] = -16 * in;
            g.hip[2] = 2.8f * in;
            g.hip[1] = -2 - 2 * in;
            g.jaw = 0;
            g.hands(0, 8, -5, 1 - 4 * in);
            g.hands(2, 7, -7, -3 * in);
            g.curl[0] = g.curl[1] = g.curl[2] = g.curl[3] = 45 * in;
            g.open = 0.8f + 0.6f * in;
            g.feel = 18 * in;
            shake(b, g, in * 0.8f);
        } else {
            g.trunk = 2;
            g.torso[0] = -26 * out;
            g.neck[0] = -14 * out;
            g.head[0] = 24 * out;
            g.hip[2] = -4 * out;
            g.hip[1] = -4;
            g.jaw = 50 * out;
            g.tongue = -16 * out;
            g.hands(0, 9, -3 - 2 * out, 5 - 10 * out);
            g.hands(2, 8, -6, 3 - 9 * out);
            g.curl[0] = g.curl[1] = -25 * out;
            g.tail = -15 * out;
            g.beat = 16 * out;
        }
    }

    // ---------------------------------------------------------------- being clever

    private static void sly(KoBody b, Now n, KoBody.Goal g, float t) {
        if (t < 27) {
            // "What's that behind you?" One finger past you; one hand over his mouth; and, behind his back, it comes up.
            float k = ease(t, 2, 8), c = ease(t, 4, 17);
            g.hip[1] = -1.5f - 2.5f * c;
            g.wide = 7;
            g.ahead = 0;
            g.torso[0] = 7 * k - 15 * c;
            g.torso[2] = -6 * k;
            g.head[2] = 17 * k;
            g.head[0] = 4;
            g.hand(0, 2.5f, 6 + 1.2f * Mth.sin(t * 0.8f), 12.6f);
            g.hand(1, -3.5f, 2.5f, 6.5f);
            g.elbow(1, 1, -0.4f, 0);
            g.hands(2, -1, -7, -6.5f);
            g.elbows(2, 1, 0.1f, -0.3f);
            g.curl[0] = 46;
            g.curl[1] = -4;
            g.jaw = 4 + 3 * Mth.sin(t * 2.2f);
            g.tailRoot = -94 * c;
            g.tail = -9 * c;
            g.tailLong = 1 + 1.05f * c;
            g.tailSide = 5 * Mth.sin(t * 0.5f) * c;
            g.sting = -34 * c - 18 * hump(t, 20, 27);
            g.open = 0.8f - 0.3f * c;
            b.point = k;
            if (t > 21) shake(b, g, 0.5f);
        } else if (t < 36) {
            // Down with him, and under him it goes.
            b.point = 0;
            g.snap = 2.6f;
            g.trunk = 1.6f;
            g.hip[1] = -5;
            g.hip[2] = -2.5f;
            g.wide = 8.5f;
            g.ahead = 0;
            g.body[0] = 16;
            g.torso[0] = -22;
            g.hands(0, 12, 2, -2);
            g.hands(2, 10, -4, -3);
            for (int i = 0; i < 4; i++) g.curl[i] = -32;
            g.jaw = 36;
            g.open = 1.6f;
            g.pin = t > 28.6f ? 1 : 0;
            g.tailRoot = t > 28.6f ? 130 : -72;
            g.tail = t > 28.6f ? 10 : -36;
        } else {
            g.hip[1] = -4;
            g.wide = 6.5f;
            g.tailRoot = 20;
        }
    }

    private static void tail(KoBody b, KoBody.Goal g, float t) {
        float left = KoGuy.Mood.TAIL.ticks - t, free = ease(6 - left, 0, 3);
        float pull = (hump(t, 9, 18) + hump(t, 21, 31) + 1.2f * hump(t, 33, 45)) * (1 - free), jerk = pull * Mth.sin(t * 2.7f);
        g.pin = free > 0.3f ? 0 : 1;
        g.snap = 1.6f;
        // He looks at it; he looks at you; he takes hold of it with both lower hands, and leans.
        boolean sees = t < 8;
        g.looks = sees ? 0 : 1;
        if (sees) g.head[0] = -42;
        g.hip[1] = -4.5f - 2.5f * pull;
        g.hip[2] = 4 + 5 * pull;
        g.body[0] = 12 + 9 * pull;
        g.torso[0] = 2 + 12 * pull;
        g.torso[2] = 5 * jerk;
        g.wide = 8;
        g.ahead = 3;
        g.hands(2, -2.5f, -9, 7.5f - 2.5f * pull);
        g.curl[2] = g.curl[3] = 52;
        g.elbows(2, 1, 0.2f, -0.3f);
        g.hands(0, 10, 2 + 3 * pull * Mth.sin(t * 1.3f), 3);
        g.hand[1][1] = 2 + 3 * pull * Mth.sin(t * 1.3f + 2);
        g.curl[0] = g.curl[1] = -26;
        g.open = 1.3f;
        g.beat = 40 * pull;
        g.jaw = 7 + 18 * pull;
        if (free > 0) {
            float k = hump(left, -2, 6);
            g.hip[2] = 6 * k;
            g.torso[0] = 30 * k;
            g.tail = -10;
        }
    }

    private static void brag(KoBody b, KoBody.Goal g, float t) {
        float k = ease(t, 0, 7), talk = 0.5f + 0.5f * Mth.sin(t * 1.35f) * Mth.sin(t * 0.37f);
        // His chest right out, his nose in the air; two hands on his hips, and the other two explain it to you.
        g.hip[1] = 0.4f * k;
        g.hip[2] = -1.5f * k;
        g.torso[0] = 25 * k;
        g.neck[0] = 4 * k;
        g.looks = 0.55f;
        g.head[0] = 11 * k + 6 * Mth.sin(t * 0.5f);
        g.head[2] = 13 * held(b, 60, 11);
        g.hands(2, 2.0f, -7.5f, 0.5f);
        g.elbows(2, 1, 0.1f, -0.5f);
        g.curl[2] = g.curl[3] = 24;
        boolean second = t % 26 > 13;
        // (At himself; and then one finger up, for you to mind.)
        g.hand(0, second ? -1.5f : 8 + 2 * Mth.sin(t * 0.6f), second ? -2.5f : 3, second ? 5.5f : 7);
        g.hand(1, second ? 5 : 8, second ? 9 + 1.3f * Mth.sin(t * 1.2f) : -1 + 2 * Mth.sin(t * 0.55f), second ? 6 : 8);
        g.curl[0] = second ? 10 : -20;
        g.curl[1] = second ? 50 : -14;
        b.point = second ? -1 : 0;
        g.jaw = (5 + 17 * talk) * k;
        g.tail = -9 * k;
        g.tailSide = 16 * Mth.sin(t * 0.22f);
        g.open = 1.15f;
        g.beat = 6 * hump(t % 26, 12, 17);
        g.wide = 6.2f;
        g.ahead = 0;
    }

    /** Both hands over his mouth, and the other two over those. */
    private static void shh(KoBody b, KoBody.Goal g, float t) {
        float k = 1 - ease(t, 25, 32);
        g.snap = 1.8f;
        g.torso[0] = -14 * k;
        g.hip[1] = -4.5f * k;
        g.hip[2] = 2 * k;
        g.wide = 4.2f;
        g.ahead = 0;
        float m = 4.0f;
        g.hands(0, -m, 2.6f, 6.0f);
        g.hands(2, -2.8f, 5.6f, 6.6f);
        g.elbows(0, 1, -0.5f, 0);
        g.elbows(2, 1, -0.8f, 0);
        for (int i = 0; i < 4; i++) {
            g.curl[i] = 16;
            g.grip[i] = 2;
        }
        g.jaw = -3;
        // (Did anybody see that?)
        g.looks = 0.4f;
        g.head[1] = 34 * (t < 9 ? 0 : t < 15 ? 1 : t < 21 ? -1 : 0);
        g.feel = -26 * k;
        g.open = 0.25f;
        g.tail = 9 * k;
        g.tailRoot = 22 * k;
        shake(b, g, 1.1f * k);
    }

    /** It stops being funny. */
    private static void turn(KoBody b, KoBody.Goal g, float t) {
        if (t < 29) {
            float k = ease(t, 2, 20);
            g.hip[1] = -6.5f * k;
            g.torso[0] = -36 * k;
            g.head[0] = -20 * k;
            g.looks = 0.1f;
            g.hands(0, -2, 5 * k, 5);
            g.hands(2, 0, -2, 4);
            for (int i = 0; i < 4; i++) g.curl[i] = 44 * k;
            g.open = 0.82f - 0.8f * k;
            g.tail = 14 * k;
            g.tailRoot = 30 * k;
            g.feel = -20 * k;
            g.wide = 4.5f;
            g.jaw = 2;
            shake(b, g, 0.4f + 2.6f * k);
        } else {
            float k = 1 - ease(t, 45, 56);
            g.snap = 2.6f;
            g.trunk = 1.4f;
            g.hip[1] = -4;
            g.hip[2] = -1;
            g.wide = 8;
            g.ahead = 2;
            g.torso[0] = 32 * k - 8 * (1 - k);
            g.neck[0] = 12 * k;
            g.head[0] = 12 * k;
            g.head[2] = 0;
            g.looks = 1 - 0.7f * k;
            g.hands(0, 12, 6 * k - 3, 2);
            g.hands(2, 11, -3, 2);
            for (int i = 0; i < 4; i++) g.curl[i] = -36 * k;
            g.jaw = 52 * k;
            g.tongue = -18 * k + 7 * Mth.sin(t * 2.4f);
            g.open = 1.9f;
            g.beat = 58 * k;
            g.tail = -24 * k;
            g.tailRoot = -20 * k;
            g.feel = 24 * k;
            shake(b, g, 1.6f * k);
        }
    }
}
