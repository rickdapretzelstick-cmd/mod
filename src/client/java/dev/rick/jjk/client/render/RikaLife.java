package dev.rick.jjk.client.render;

import dev.rick.jjk.client.anim.AnimLibrary;
import dev.rick.jjk.client.anim.AnimPlayer;
import dev.rick.jjk.client.anim.ClientAnimations;
import dev.rick.jjk.client.anim.Clip;
import dev.rick.jjk.client.anim.PoseFrame;
import dev.rick.jjk.client.fx.ClientFx;
import dev.rick.jjk.client.model.BbModel;
import dev.rick.jjk.client.particle.EnergyParticle.Sprite;
import dev.rick.jjk.yuta.RikaEntity;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import java.util.HashMap;
import java.util.Map;

/**
 * What no clip of Rika's can know: who she is looking at, how fast she is flying and turning, and what her own last blow did
 * to the long loose parts of her. Laid over whatever she is playing: her head follows whoever matters, she leans into her
 * flight and banks through turns, her tail, crests and fingers trail behind it all and whip on after she stops. Left alone she
 * finds something to do (the {@code rika_idle_*} clips, tools/rika_moves.py).
 */
final class RikaLife {
    private static final String[] BORED = {"rika_idle_peer", "rika_idle_claws", "rika_idle_snarl", "rika_idle_stretch"};
    private static final Map<Integer, RikaLife> ALL = new HashMap<>();

    /** Something heavy on something springy (degrees; ticks). */
    private static final class Spring {
        float x, v;
        final float stiff, damp;

        Spring(float stiff, float damp) {
            this.stiff = stiff;
            this.damp = damp;
        }

        void step(float to, float dt) {
            v += ((to - x) * stiff - v * damp) * dt;
            x += v * dt;
        }
    }

    private final Spring lookYaw = new Spring(0.10f, 0.48f), lookPitch = new Spring(0.10f, 0.50f), tilt = new Spring(0.06f, 0.36f);
    private final Spring lean = new Spring(0.07f, 0.40f), bank = new Spring(0.07f, 0.36f), swing = new Spring(0.05f, 0.24f), lift = new Spring(0.05f, 0.26f);
    private final Spring crest = new Spring(0.16f, 0.30f), chase = new Spring(0.35f, 0.70f);
    /** The tail: each half a beat behind the one above it. */
    private final float[] hair = new float[5], sway = new float[5];
    private final float[] trailYaw = new float[12], trailPitch = new float[12];
    private float last = Float.NaN, yawWas, twistWas, bowWas, busy, seen;
    private long next = Long.MIN_VALUE;
    private int act = -1;
    private boolean changed;
    private float arrival = -1;

    private RikaLife() {}

    static RikaLife of(RikaEntity e) {
        if (ALL.size() > 32) ALL.clear();
        return ALL.computeIfAbsent(e.getId(), k -> new RikaLife());
    }

    /** Whether nothing is asked of her: hers to fill. Now and then she does. */
    static void idle(RikaEntity e, float now) {
        AnimPlayer p = ClientAnimations.player(e.getId());
        RikaLife l = of(e);
        long t = (long) now;
        // (Changing, she drops whatever she was toying with; and once she has, everyone is told.)
        String doing = ClientAnimations.current(e.getId());
        if (RikaForm.changing(e)) {
            l.changed = true;
            if (doing != null && doing.startsWith("rika_idle_")) ClientAnimations.play(e.getId(), "rika_idle", 1f, now);
            return;
        }
        if (l.changed) {
            l.changed = false;
            l.next = t + 200;
            if ("rika_idle".equals(doing) && !e.has(RikaEntity.PILOTED) && !e.has(RikaEntity.BUSY) && AnimLibrary.get("rika_idle_snarl") != null) {
                ClientAnimations.play(e.getId(), "rika_idle_snarl", 1f, now);
                ClientFx.sound("rika_move", e.position().add(0, 2, 0), 0.7f, 0.6f);
            }
            return;
        }
        boolean free = p != null && !e.has(RikaEntity.PILOTED) && !e.has(RikaEntity.BUSY) && e.carried().isAir() && e.getDeltaMovement().horizontalDistanceSqr() < 0.01
                && "rika_idle".equals(ClientAnimations.current(e.getId())) && !dev.rick.jjk.client.firstdeath.FirstDeathClient.filming();
        if (!free || l.next == Long.MIN_VALUE || l.next > t + 400) {
            l.next = t + 90 + e.level().getRandom().nextInt(110);
            return;
        }
        if (t < l.next) return;
        // (Never the same thing twice running; and somebody she has it in for only gets the snarl or the lean in.)
        int n = e.level().getRandom().nextInt(BORED.length);
        if (e.syncedTarget() != null) n = e.level().getRandom().nextBoolean() ? 0 : 2;
        else if (n == l.act) n = (n + 1) % BORED.length;
        l.act = n;
        l.next = t + 190 + e.level().getRandom().nextInt(160);
        if (AnimLibrary.get(BORED[n]) == null) return;
        ClientAnimations.play(e.getId(), BORED[n], 1f, now);
        if (n == 2) ClientFx.sound("rika_move", e.position().add(0, 2, 0), 0.35f, 0.7f);
    }

    /** Her pose, alive. */
    BbModel.Posing over(RikaEntity e, @Nullable PoseFrame f, float now, float partial) {
        String clip = ClientAnimations.current(e.getId());
        if (clip == null) clip = "";
        arriving(e, clip, now);
        step(e, f, clip, now, partial);
        BbModel.Posing under = RikaRenderer.posing(f);
        float w = now * 0.21f, move = busy;
        return RikaForm.over(e, new BbModel.Posing() {
            @Override
            public float @Nullable [] rot(String bone) {
                float[] base = under.rot(bone);
                float x = 0, y = 0, z = 0;
                if (bone.startsWith("tail_")) {
                    int i = Integer.parseInt(bone.substring(5));
                    float k = 0.5f + i / 12f;
                    // In her moves nothing else keeps it going: a wave of its own, and always what it trails behind.
                    x = trailPitch[i] + move * 3f * k * Mth.sin(w * 1.7f - i * 0.55f);
                    y = trailYaw[i] + move * 7f * k * Mth.sin(w - i * 0.5f);
                } else if (bone.contains("_crest_")) {
                    int i = bone.charAt(bone.length() - 1) - '0', m = bone.startsWith("right") ? 1 : -1;
                    x = crest.x * (1 - i * 0.08f) + move * 4 * Mth.sin(w * 2.3f - i * 0.7f);
                    z = m * move * 3 * Mth.sin(w * 1.9f - i * 0.6f) - swing.x * 0.25f;
                } else if (bone.contains("_strand_")) {
                    // The hair, length by length, each later than the one it hangs off.
                    int n = bone.length(), i = bone.charAt(n - 3) - '0', k = bone.charAt(n - 1) - '0', m = bone.startsWith("right") ? 1 : -1;
                    x = 2.6f * Mth.sin(w * 0.62f - k * 0.75f - i * 0.5f) + hair[k] * (0.75f - i * 0.05f) + move * 4 * Mth.sin(w * 2.1f - k * 0.9f - i * 0.6f);
                    z = 1.8f * m * Mth.sin(w * 0.45f - k * 0.6f - i * 0.8f) + sway[k] * 0.6f;
                } else if (move > 0 && bone.contains("_finger_")) {
                    int i = bone.charAt(bone.length() - 1) - '0';
                    x = move * 7 * Mth.sin(w * 1.8f + i * 0.8f);
                } else switch (bone) {
                    case "body" -> {
                        x = lean.x;
                        z = bank.x;
                        y = chase.x * 0.2f;
                    }
                    case "spine" -> {
                        x = lean.x * 0.25f;
                        y = lookYaw.x * 0.10f * seen;
                        z = bank.x * 0.3f;
                    }
                    case "chest" -> {
                        x = move * 2.2f * Mth.sin(w * 1.3f);
                        y = lookYaw.x * 0.14f * seen;
                    }
                    case "neck" -> {
                        x = lookPitch.x * 0.3f * seen - lean.x * 0.5f;
                        y = lookYaw.x * 0.26f * seen;
                    }
                    case "head" -> {
                        // (Flying flat out, her face still points where she is going.)
                        x = lookPitch.x * 0.7f * seen - lean.x * 0.6f;
                        y = lookYaw.x * 0.5f * seen;
                        z = tilt.x * seen - bank.x * 0.6f;
                    }
                    case "jaw" -> x = move * 2.5f * (1 + Mth.sin(w * 2.9f));
                    case "right_upper_arm", "left_upper_arm" -> {
                        // Her arms are left behind by what the rest of her does.
                        x = lean.x * 0.7f + lift.x * 0.35f;
                        z = -swing.x * 0.22f;
                    }
                    default -> {
                        return base;
                    }
                }
                // (Worked out in degrees; a pose is in radians.)
                x *= Mth.DEG_TO_RAD;
                y *= Mth.DEG_TO_RAD;
                z *= Mth.DEG_TO_RAD;
                return base == null ? new float[] {x, y, z} : new float[] {base[0] + x, base[1] + y, base[2] + z};
            }

            @Override
            public float @Nullable [] pos(String bone) {
                return under.pos(bone);
            }

            @Override
            public float @Nullable [] scale(String bone) {
                return under.scale(bone);
            }
        }, now, lookYaw.x, lookPitch.x);
    }

    private void step(RikaEntity e, @Nullable PoseFrame f, String clip, float now, float partial) {
        float yaw = Mth.rotLerp(partial, e.yRotO, e.getYRot());
        float[] body = f == null ? null : f.named("body", Clip.ROT), spine = f == null ? null : f.named("spine", Clip.ROT), chest = f == null ? null : f.named("chest", Clip.ROT);
        float twist = (at(body, 1) + at(spine, 1) + at(chest, 1)) * Mth.RAD_TO_DEG, bow = (at(body, 0) + at(spine, 0) + at(chest, 0)) * Mth.RAD_TO_DEG;
        if (Float.isNaN(last) || now - last > 20 || now < last) {
            last = now;
            yawWas = yaw;
            twistWas = twist;
            bowWas = bow;
            return;
        }
        float dt = now - last;
        // (Asked more than once a frame, for an effect in her hand: the same answer.)
        if (dt < 0.02f) return;
        last = now;
        float turned = Mth.clamp(Mth.wrapDegrees(yaw - yawWas) / dt, -40, 40), whip = Mth.clamp((twist - twistWas) / dt, -45, 45), nod = Mth.clamp((bow - bowWas) / dt, -45, 45);
        yawWas = yaw;
        twistWas = twist;
        bowWas = bow;
        boolean calm = clip.isEmpty() || clip.startsWith("rika_idle"), summon = clip.equals("rika_summon"), held = clip.equals("rika_carry");
        busy += ((calm || summon || held ? 0 : 1) - busy) * Math.min(1, dt * 0.2f);
        seen += ((calm ? clip.equals("rika_idle") || clip.isEmpty() ? 1 : 0.25f : held ? 0.6f : 0) - seen) * Math.min(1, dt * 0.18f);

        // Her flight, in her own terms (blocks a tick).
        Vec3 v = new Vec3(e.getX() - e.xOld, e.getY() - e.yOld, e.getZ() - e.zOld);
        double a = yaw * Mth.DEG_TO_RAD, ahead = v.x * -Math.sin(a) + v.z * Math.cos(a), right = v.x * -Math.cos(a) + v.z * -Math.sin(a);
        float k = summon ? 0 : calm || held ? 1 : 0.35f;
        float wantLean = (float) Mth.clamp(ahead * 62, -20, 34) * k, wantBank = (float) Mth.clamp(right * 55, -22, 22) * k + Mth.clamp(turned * 1.1f, -16, 16) * k;
        look(e, yaw, now);
        for (float left = Math.min(dt, 4); left > 0; left -= 0.25f) {
            float s = Math.min(0.25f, left);
            lean.step(wantLean, s);
            bank.step(wantBank, s);
            chase.step(Mth.clamp(-turned * 1.5f, -30, 30), s);
            swing.step(Mth.clamp(-(turned + whip) * 2.4f - (float) right * 60, -60, 60), s);
            lift.step(Mth.clamp((float) ahead * 70 + nod * 1.6f - (float) v.y * 60, -50, 60), s);
            // (Hair, not horns: it lifts off her back and streams, and never stands on end.)
            crest.step(Mth.clamp((float) ahead * 40 + nod * 0.9f + (float) v.y * -30, -14, 26), s);
            for (int n = 1; n < 5; n++) {
                float q = Math.min(1, 0.5f * s);
                hair[n] = Mth.clamp(hair[n] + ((n == 1 ? crest.x * 0.4f : hair[n - 1] * 0.9f) - hair[n]) * q, -6, 10);
                sway[n] = Mth.clamp(sway[n] + ((n == 1 ? -swing.x * 0.25f : sway[n - 1] * 0.9f) - sway[n]) * q, -10, 10);
            }
            for (int i = 0; i < 12; i++) {
                // (A tail an arm's length behind the hips takes longer to hear of it.)
                float ty = i == 0 ? swing.x * 0.12f : trailYaw[i - 1], tx = i == 0 ? lift.x * 0.10f : trailPitch[i - 1], q = Math.min(1, 0.42f * s);
                trailYaw[i] = Mth.clamp(trailYaw[i] + (ty - trailYaw[i]) * q, -9, 9);
                trailPitch[i] = Mth.clamp(trailPitch[i] + (tx - trailPitch[i]) * q, -8, 11);
            }
        }
    }

    private static float at(float @Nullable [] v, int i) {
        return v == null ? 0 : v[i];
    }

    /** Whoever she fights; else him, mostly, and whoever else is about, a few seconds each. */
    private void look(RikaEntity e, float yaw, float now) {
        Entity at = e.syncedTarget();
        long slot = (long) (now / 58) * 31 + e.getId();
        float h = (float) (Math.abs((slot * 0x9E3779B97F4A7C15L) >>> 40) % 1000) / 1000f;
        if (at == null) {
            LivingEntity him = e.owner();
            if (h < 0.55f) at = him;
            else if (h < 0.85f) {
                double best = 14 * 14;
                for (LivingEntity o : e.level().getEntitiesOfClass(LivingEntity.class, e.getBoundingBox().inflate(14), o -> o != him && o.isAlive() && !o.isInvisible())) {
                    double d = o.distanceToSqr(e);
                    if (d < best) {
                        best = d;
                        at = o;
                    }
                }
            }
        }
        float ty = (h - 0.5f) * 50, tp = 6 * Mth.sin(slot), tz = (h * 7 % 1 - 0.5f) * 26;
        if (at != null) {
            Vec3 d = at.getEyePosition().subtract(e.position().add(0, 2.5, 0));
            ty = Mth.wrapDegrees((float) (Mth.atan2(-d.x, d.z) * Mth.RAD_TO_DEG) - yaw);
            tp = (float) (-Mth.atan2(d.y, d.horizontalDistance()) * Mth.RAD_TO_DEG);
            // (Right behind her she doesn't turn her head off.)
            if (Math.abs(ty) > 135) ty = 0;
        }
        wantLook(Mth.clamp(ty, -72, 72), Mth.clamp(tp, -30, 46), tz, now);
    }

    private float lookedAt = Float.NaN;

    private void wantLook(float y, float p, float z, float now) {
        float dt = Float.isNaN(lookedAt) ? 0 : Mth.clamp(now - lookedAt, 0, 4);
        lookedAt = now;
        for (float left = dt; left > 0; left -= 0.25f) {
            float s = Math.min(0.25f, left);
            lookYaw.step(y, s);
            lookPitch.step(p, s);
            tilt.step(z, s);
        }
    }

    /** What her coming does to the place: the black welling up, the floor under her claws, and the roar. */
    private void arriving(RikaEntity e, String clip, float now) {
        float t = clip.equals("rika_summon") ? ClientAnimations.elapsed(e.getId(), clip, now) : -1;
        if (t < 0) {
            arrival = -1;
            return;
        }
        float from = arrival;
        arrival = t;
        if (!(e.level() instanceof ClientLevel level) || t <= from) return;
        var r = level.getRandom();
        Vec3 at = e.position();
        float yaw = e.getYRot() * Mth.DEG_TO_RAD;
        Vec3 fwd = new Vec3(-Mth.sin(yaw), 0, Mth.cos(yaw)), side = new Vec3(-fwd.z, 0, fwd.x);
        // Up to the haul: the dark wells up in a ring and runs in under her.
        if (t < 9 && (int) t != (int) from) for (int i = 0; i < ClientFx.q(9); i++) {
            double a = r.nextDouble() * Math.PI * 2, d = 0.9 + r.nextDouble() * 1.3;
            Vec3 out = new Vec3(Math.cos(a), 0, Math.sin(a));
            ClientFx.add(level, at.add(out.scale(d)).add(0, 0.1, 0), out.scale(-0.07).add(0, 0.035 + r.nextDouble() * 0.05, 0), Sprite.SMOKE, new float[] {0, 0, 0}, 0.9f, 0.8f, 1.9f, 18);
        }
        // Each claw takes hold.
        if (from < 6.6f && t >= 6.6f) {
            for (int m = -1; m <= 1; m += 2) {
                Vec3 grip = at.add(fwd.scale(1.1)).add(side.scale(m * 1.0));
                ClientFx.debris(level, grip, ClientFx.q(12), 0.28);
            }
            ClientFx.sound("yuta_slam", at, 0.5f, 1.35f);
            ClientFx.distanceShake(at, 14, 0.25f);
        }
        // Out: everything loose is blown off her.
        if (from < 13 && t >= 13) {
            for (int i = 0; i < ClientFx.q(34); i++) {
                double a = r.nextDouble() * Math.PI * 2, s = 0.16 + r.nextDouble() * 0.2;
                ClientFx.add(level, at.add(Math.cos(a) * 0.6, 0.6 + r.nextDouble() * 2.2, Math.sin(a) * 0.6), new Vec3(Math.cos(a) * s, 0.03 + r.nextDouble() * 0.08, Math.sin(a) * s),
                        Sprite.SMOKE, new float[] {0, 0, 0}, 0.8f, 0.8f, 2.0f, 20);
            }
            ClientFx.distanceShake(at, 20, 0.5f);
        }
    }
}
