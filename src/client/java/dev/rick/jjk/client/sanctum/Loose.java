package dev.rick.jjk.client.sanctum;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.rick.jjk.sanctum.Stage;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * A piece of something that has been cut off it: from {@code born} on it flies ({@code v} blocks a tick), turning about {@code axis},
 * comes down, hops once, slides and lies there, {@code turned} radians from how it was.
 */
record Loose(Solid what, Vector3f mid, Vec3 from, float born, Vec3 v, Vector3f axis, float turned, float lies) {
    private static final double G = 0.032;

    Loose(Solid what, Vec3 origin, float born, Vec3 v, Vector3f axis, float turned, float lies) {
        this(what, what.middle(), origin.add(new Vec3(what.middle())), born, v, axis.normalize(new Vector3f()), turned, lies);
    }

    void draw(SubmitNodeCollector c, PoseStack ps, Vec3 cam, ClientLevel level, Stage s, float t) {
        float dt = Math.max(0, t - born);
        double fall = Math.max(0, from.y - lies), land = (v.y + Math.sqrt(v.y * v.y + 4 * G * fall)) / (2 * G);
        double d = Math.min(dt, land), y = from.y + v.y * d - G * d * d;
        double slide = d;
        float turn = (float) (dt / land);
        if (dt > land) {
            float k = Mth.clamp((dt - (float) land) / 9, 0, 1);
            y = lies + 0.13 * Math.sin(Math.PI * k) * (1 - 0.4 * k);
            slide += 3.2 * (1 - (1 - k) * (1 - k));
            turn = 1;
        }
        Vec3 at = new Vec3(from.x + v.x * slide, y, from.z + v.z * slide);
        // (Turned about its own middle.)
        Quaternionf q = new Quaternionf().rotationAxis(turned * turn, axis);
        Vector3f off = q.transform(new Vector3f(mid)).negate();
        ScenePieces.solid(c, ps, cam, level, s, what, at.add(off.x, off.y, off.z), q);
    }
}
