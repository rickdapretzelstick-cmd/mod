package dev.rick.jjk.compat.client;

import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.EntityType;

/** 1.21.2+'s entity render state: what a renderer draws from, filled by extractRenderState. */
public class EntityRenderState {
    public EntityType<?> entityType;
    public double x, y, z;
    public float ageInTicks, partialTick;
    public float boundingBoxWidth, boundingBoxHeight, eyeHeight;
    public double distanceToCameraSq;
    public boolean isInvisible, isDiscrete;
    public int lightCoords = 0xF000F0;
    public int outlineColor;
    public Component nameTag;
}
