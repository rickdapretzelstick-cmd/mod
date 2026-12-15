package dev.rick.jjk.compat.client;

import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/** 1.21.9+'s camera render state, read from 1.20.1's main camera. */
public class CameraRenderState {
    public Vec3 pos = Vec3.ZERO;
    public Quaternionf orientation = new Quaternionf();
    public Vector3f upVector = new Vector3f(0, 1, 0), leftVector = new Vector3f(1, 0, 0), lookVector = new Vector3f(0, 0, 1);
    public boolean initialized;

    public static CameraRenderState current() {
        return of(Minecraft.getInstance().gameRenderer.getMainCamera());
    }

    public static CameraRenderState of(Camera c) {
        CameraRenderState s = new CameraRenderState();
        s.pos = c.getPosition();
        s.orientation = new Quaternionf(c.rotation());
        s.upVector = new Vector3f(c.getUpVector());
        s.leftVector = new Vector3f(c.getLeftVector());
        s.lookVector = new Vector3f(c.getLookVector());
        s.initialized = c.isInitialized();
        return s;
    }
}
