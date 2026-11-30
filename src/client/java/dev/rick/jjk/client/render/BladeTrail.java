package dev.rick.jjk.client.render;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.rick.jjk.client.anim.HandPos;
import dev.rick.jjk.core.combat.Combat;
import dev.rick.jjk.core.combat.CombatStatus;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import java.util.ArrayDeque;
import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;

/**
 * The light a fast katana leaves behind (New Shadow Style): every frame the drawn blade's guard and tip are read off the
 * real hand (client/anim/HandPos, the same transform the sword is drawn with), and the surface the blade swept over the
 * last couple of ticks is drawn as a fading band, bright toward the tip. So a cut's trail is exactly the path the sword
 * took: an arc where it arced, a line where it thrust, nothing while it is held still.
 */
public final class BladeTrail {
    /** One sample of the blade: when, and where its guard and tip were (world). */
    private record Sample(float time, Vec3 base, Vec3 tip) {}

    private static final Map<Integer, ArrayDeque<Sample>> TRAILS = new HashMap<>();
    /** How long the swept light lingers (ticks). */
    private static final float LIFE = 2.6f;
    /** Tip speed (blocks a tick) below which the blade leaves no light, and at which it is full. */
    private static final float SLOW = 0.35f, FAST = 1.4f;
    // The katana in the fist (client/render/YutaGear.miwaKatana, YutaGearLayer): 2 px past the wrist, the blade along -z.
    private static final Vector3f GUARD = new Vector3f(0, 2f, -1.8f);
    private static final Vector3f TIP = YutaGear.miwaTip().add(0, 2f, -0.2f);
    private static final float[] CORE = {1f, 1f, 1f}, EDGE = {0.62f, 0.8f, 1f};

    private BladeTrail() {}

    public static void render(SubmitNodeCollector c, PoseStack ps, Vec3 cam, long now, float partial) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;
        float time = now + partial;
        for (Entity e : mc.level.entitiesForRendering()) {
            if (!(e instanceof LivingEntity le) || e.distanceToSqr(cam) > 64 * 64) continue;
            if (!Combat.has(le, CombatStatus.NEW_SHADOW) || !Combat.has(le, CombatStatus.KATANA)) {
                TRAILS.remove(e.getId());
                continue;
            }
            Matrix4f hand = HandPos.handWorld(le, partial, true);
            if (hand == null) continue;
            Vector3f b = hand.transformPosition(new Vector3f(GUARD)), t = hand.transformPosition(new Vector3f(TIP));
            ArrayDeque<Sample> q = TRAILS.computeIfAbsent(e.getId(), k -> new ArrayDeque<>());
            Sample last = q.peekLast();
            // Frames drawn at the same moment (a paused game, a second pass) add nothing.
            if (last == null || time - last.time > 1e-3f) q.addLast(new Sample(time, new Vec3(b.x, b.y, b.z), new Vec3(t.x, t.y, t.z)));
            while (!q.isEmpty() && time - q.peekFirst().time > LIFE) q.removeFirst();
        }
        TRAILS.keySet().removeIf(id -> mc.level.getEntity(id) == null);
        for (ArrayDeque<Sample> q : TRAILS.values()) draw(c, ps, cam, q, time);
    }

    private static void draw(SubmitNodeCollector c, PoseStack ps, Vec3 cam, ArrayDeque<Sample> q, float time) {
        int n = q.size();
        if (n < 2) return;
        Vector3f[] soft = new Vector3f[n], tip = new Vector3f[n], edge = new Vector3f[n];
        float[] glow = new float[n], core = new float[n], width = new float[n];
        Iterator<Sample> it = q.iterator();
        Sample prev = null;
        boolean any = false;
        for (int i = 0; i < n; i++) {
            Sample s = it.next();
            // The soft sweep covers the outer half of the blade, the hard core only its last fifth: the light gathers
            // where the steel moves fastest.
            soft[i] = rel(s.base.lerp(s.tip, 0.45), cam);
            edge[i] = rel(s.base.lerp(s.tip, 0.8), cam);
            tip[i] = rel(s.tip, cam);
            float speed = 0;
            if (prev != null) {
                double step = s.tip.distanceTo(prev.tip);
                // A teleport (Passing Cut) is a jump, not a swing: no light across it.
                speed = step > 2.4 ? 0 : (float) (step / Math.max(0.05, s.time - prev.time));
            }
            float k = Math.max(0, Math.min(1, (speed - SLOW) / (FAST - SLOW)));
            float fade = Math.max(0, 1 - (time - s.time) / LIFE);
            fade = fade * fade * fade;
            glow[i] = 0.22f * k * fade;
            core[i] = 0.55f * k * fade;
            width[i] = 0.022f * (0.4f + 0.6f * fade);
            any |= k > 0;
            prev = s;
        }
        if (!any) return;
        // Each sample's light reaches back to the one before it, so the band starts where the fast stretch began.
        for (int i = 0; i + 1 < n; i++) {
            glow[i] = Math.max(glow[i], glow[i + 1] * 0.7f);
            core[i] = Math.max(core[i], core[i + 1] * 0.7f);
        }
        float[] arc = new float[n];
        for (int i = 0; i < n; i++) arc[i] = Math.min(1f, core[i] * 1.6f);
        ps.pushPose();
        Glow.sweep(c, ps, soft, tip, glow, 0.0f, EDGE[0], EDGE[1], EDGE[2]);
        Glow.sweep(c, ps, edge, tip, core, 0.1f, CORE[0], CORE[1], CORE[2]);
        // The tip's own path: one thin, hard, bright arc, the line the eye follows.
        Glow.ribbon(c, ps, tip, width, arc, CORE[0], CORE[1], CORE[2]);
        ps.popPose();
    }

    private static Vector3f rel(Vec3 p, Vec3 cam) {
        return new Vector3f((float) (p.x - cam.x), (float) (p.y - cam.y), (float) (p.z - cam.z));
    }
}
