package dev.rick.jjk.compat.client;

import net.minecraft.client.model.HumanoidModel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Pose;

import java.util.IdentityHashMap;
import java.util.Map;
import java.util.WeakHashMap;

/**
 * 1.21.2+'s living/humanoid render state, rebuilt for 1.20.1: one per entity, refilled each frame just before the entity
 * is drawn (EntityRenderDispatcherMixin), so models and layers — which on 1.20.1 get the entity — can look it up with
 * {@link #of}.
 */
public class HumanoidRenderState extends EntityRenderState {
    public float bodyRot, yRot, xRot, walkAnimationPos, walkAnimationSpeed, scale = 1f;
    public boolean isCrouching;
    /** Arm poses chosen by the mod this frame (null: vanilla's own). */
    public HumanoidModel.ArmPose rightArmPose, leftArmPose;
    private final Map<RenderStateDataKey<?>, Object> data = new IdentityHashMap<>();

    private static final Map<Entity, AvatarRenderState> STATES = new WeakHashMap<>();

    /** The entity's state for this frame (an {@link AvatarRenderState}, so any humanoid view of it works). */
    public static AvatarRenderState of(Entity e) {
        return STATES.computeIfAbsent(e, k -> new AvatarRenderState());
    }

    @SuppressWarnings("unchecked")
    public <T> T getData(RenderStateDataKey<T> key) {
        return (T) data.get(key);
    }

    public <T> T getDataOrDefault(RenderStateDataKey<T> key, T fallback) {
        T v = getData(key);
        return v == null ? fallback : v;
    }

    public <T> void setData(RenderStateDataKey<T> key, T value) {
        if (value == null) data.remove(key);
        else data.put(key, value);
    }

    /** Clears last frame's mod data and copies this frame's basics from the entity. */
    public void refill(Entity e, float partial) {
        data.clear();
        rightArmPose = leftArmPose = null;
        entityType = e.getType();
        x = net.minecraft.util.Mth.lerp(partial, e.xOld, e.getX());
        y = net.minecraft.util.Mth.lerp(partial, e.yOld, e.getY());
        z = net.minecraft.util.Mth.lerp(partial, e.zOld, e.getZ());
        ageInTicks = e.tickCount + partial;
        partialTick = partial;
        boundingBoxWidth = e.getBbWidth();
        boundingBoxHeight = e.getBbHeight();
        eyeHeight = e.getEyeHeight();
        isInvisible = e.isInvisible();
        isDiscrete = e.isDiscrete();
        outlineColor = e.isCurrentlyGlowing() ? e.getTeamColor() : 0;
        yRot = e.getViewYRot(partial);
        xRot = e.getViewXRot(partial);
        isCrouching = e.getPose() == Pose.CROUCHING;
        if (e instanceof LivingEntity le) {
            bodyRot = net.minecraft.util.Mth.rotLerp(partial, le.yBodyRotO, le.yBodyRot);
            yRot = net.minecraft.util.Mth.rotLerp(partial, le.yHeadRotO, le.yHeadRot);
            walkAnimationPos = le.walkAnimation.position(partial);
            walkAnimationSpeed = le.walkAnimation.speed(partial);
            scale = le.getScale();
        }
    }
}
