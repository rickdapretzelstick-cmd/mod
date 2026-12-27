package dev.rick.jjk.sanctum;

import net.minecraft.world.phys.Vec3;

import java.util.List;

/**
 * What the server and every screen agree on about one place's scene: where its hero is at any tick, and what their body does.
 * All of it is in the place's own terms ({@link Stage}).
 */
public interface Script {
    /** A clip, and the tick it starts on. */
    record Cue(int at, String clip) {}

    Vec3 hero(float t);

    float yaw(float t);

    List<Cue> cues();

    /** Whether somebody there has walked in far enough for it to begin. */
    boolean inside(Vec3 p);

    /** Where the heart is in the template, from its lowest corner (tools/gen_sanctums.py prints it). */
    int[] heart();
}
