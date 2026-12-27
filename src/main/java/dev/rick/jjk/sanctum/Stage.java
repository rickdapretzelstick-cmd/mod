package dev.rick.jjk.sanctum;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.world.phys.Vec3;

/** Where one sanctum stands: its heart, and the way it was turned when it was placed. One walks in along the place's own +z. */
public record Stage(Sanctum sanctum, Vec3 heart, float yaw) {
    /** A spot of the place's own, in the world. */
    public Vec3 at(double x, double y, double z) {
        double a = Math.toRadians(yaw), c = Math.cos(a), s = Math.sin(a);
        return new Vec3(heart.x + x * c - z * s, heart.y + y, heart.z + x * s + z * c);
    }

    public Vec3 at(Vec3 p) {
        return at(p.x, p.y, p.z);
    }

    /** The world's spot, in the place's own terms. */
    public Vec3 local(Vec3 world) {
        double a = Math.toRadians(-yaw), c = Math.cos(a), s = Math.sin(a), x = world.x - heart.x, z = world.z - heart.z;
        return new Vec3(x * c - z * s, world.y - heart.y, x * s + z * c);
    }

    /** Where the hero is {@code t} ticks in, and which way they face. */
    public Vec3 hero(float t) {
        return at(sanctum.script.hero(t));
    }

    public float heroYaw(float t) {
        return sanctum.script.yaw(t) + yaw;
    }

    void write(FriendlyByteBuf b) {
        b.writeEnum(sanctum);
        b.writeDouble(heart.x);
        b.writeDouble(heart.y);
        b.writeDouble(heart.z);
        b.writeFloat(yaw);
    }

    static Stage read(FriendlyByteBuf b) {
        return new Stage(b.readEnum(Sanctum.class), new Vec3(b.readDouble(), b.readDouble(), b.readDouble()), b.readFloat());
    }
}
