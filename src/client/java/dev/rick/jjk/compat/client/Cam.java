package dev.rick.jjk.compat.client;

import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.Minecraft;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector4f;

/** Camera queries 1.20.1's Camera lacks. */
public final class Cam {
    private Cam() {}

    /** The field of view in degrees (the option, with the player's speed/zoom modifier). */
    public static float fov() {
        Minecraft mc = Minecraft.getInstance();
        float f = mc.options.fov().get();
        if (mc.player != null) f *= mc.player.getFieldOfViewModifier();
        return f;
    }

    /** A world point in normalised device coordinates (x, y in -1..1, z the depth; z > 1 or w <= 0 is behind). */
    public static Vec3 projectPointToScreen(Vec3 world) {
        Minecraft mc = Minecraft.getInstance();
        var cam = mc.gameRenderer.getMainCamera();
        Vec3 d = world.subtract(cam.getPosition());
        Matrix4f view = new Matrix4f().rotation(cam.rotation().conjugate(new org.joml.Quaternionf()));
        Matrix4f proj = new Matrix4f(RenderSystem.getProjectionMatrix());
        Vector4f v = new Vector4f((float) d.x, (float) d.y, (float) d.z, 1f);
        view.transform(v);
        proj.transform(v);
        if (v.w <= 0) return new Vec3(0, 0, 2);
        return new Vec3(v.x / v.w, v.y / v.w, v.z / v.w);
    }
}
