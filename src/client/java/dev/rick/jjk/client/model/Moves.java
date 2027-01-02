package dev.rick.jjk.client.model;

/** What is drawn into this ends up somewhere else, so whether a face of it looks at you can only be told once it is there. */
public interface Moves {
    /** Less than nothing if the eye (0, 0, 0) is behind a face with those corners. */
    static float away(float ax, float ay, float az, float bx, float by, float bz, float cx, float cy, float cz, float dx, float dy, float dz) {
        // (From corner to corner crosswise: two that have come together don't matter to that.)
        float ux = cx - ax, uy = cy - ay, uz = cz - az, vx = dx - bx, vy = dy - by, vz = dz - bz;
        return (uy * vz - uz * vy) * ax + (uz * vx - ux * vz) * ay + (ux * vy - uy * vx) * az;
    }
}
