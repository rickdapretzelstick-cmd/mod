package dev.rick.jjk.client.mixin.rig;

import net.minecraft.client.model.geom.builders.CubeDefinition;
import net.minecraft.client.model.geom.builders.CubeDeformation;
import net.minecraft.client.model.geom.builders.UVPair;
import net.minecraft.core.Direction;
import org.joml.Vector3fc;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
import org.spongepowered.asm.mixin.gen.Invoker;

import java.util.Set;

@Mixin(CubeDefinition.class)
public interface CubeDefinitionAccessor {
    @Accessor("comment") String jjk$comment();
    @Accessor("origin") org.joml.Vector3f jjk$origin();
    @Accessor("dimensions") org.joml.Vector3f jjk$dimensions();
    @Accessor("grow") CubeDeformation jjk$grow();
    @Accessor("mirror") boolean jjk$mirror();
    @Accessor("texCoord") UVPair jjk$texCoord();
    @Accessor("texScale") UVPair jjk$texScale();
    @Accessor("visibleFaces") Set<Direction> jjk$faces();

    /** 1.20.1's constructor is protected. */
    @Invoker("<init>")
    static net.minecraft.client.model.geom.builders.CubeDefinition jjk$create(String comment, float texU, float texV, float x, float y, float z, float w, float h,
                                                                              float d, CubeDeformation grow, boolean mirror, float texScaleU, float texScaleV,
                                                                              Set<Direction> faces) {
        throw new AssertionError();
    }
}
