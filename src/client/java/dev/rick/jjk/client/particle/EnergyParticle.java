package dev.rick.jjk.client.particle;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.SingleQuadParticle;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.data.AtlasIds;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

/**
 * Full-bright, tintable particle used for all cursed-energy effects. Supports growing/shrinking, fading, drag,
 * and attraction toward (or repulsion from) a point, which is how Blue's inward spiral is drawn.
 */
public class EnergyParticle extends SingleQuadParticle {
    public enum Sprite {
        GLOW("glow"), CORE("core"), RING("ring"), STAR("star"), SPARK("spark"), SMOKE("smoke"), SHARD("shard");

        final Identifier id;

        Sprite(String name) {
            this.id = Identifier.fromNamespaceAndPath("jjk", name);
        }
    }

    private final boolean smoke;
    private final float startSize, endSize;
    private final float startAlpha;
    @Nullable private Vec3 attractor;
    private double attraction;
    private float spin;
    private boolean fadeIn;

    public EnergyParticle(ClientLevel level, double x, double y, double z, double vx, double vy, double vz, Sprite sprite,
                          float r, float g, float b, float alpha, float startSize, float endSize, int lifetime) {
        super(level, x, y, z, vx, vy, vz, sprite(sprite));
        this.smoke = sprite == Sprite.SMOKE;
        this.xd = vx;
        this.yd = vy;
        this.zd = vz;
        this.hasPhysics = false;
        this.gravity = 0;
        this.friction = 0.92f;
        this.rCol = r;
        this.gCol = g;
        this.bCol = b;
        this.alpha = alpha;
        this.startAlpha = alpha;
        this.startSize = startSize;
        this.endSize = endSize;
        this.quadSize = startSize;
        this.lifetime = Math.max(1, lifetime);
        this.roll = random.nextFloat() * Mth.TWO_PI;
        this.oRoll = roll;
    }

    private static TextureAtlasSprite sprite(Sprite s) {
        TextureAtlasSprite sp = Minecraft.getInstance().getAtlasManager().getAtlasOrThrow(AtlasIds.PARTICLES).getSprite(s.id);
        return sp;
    }

    public EnergyParticle friction(float f) {
        this.friction = f;
        return this;
    }

    public EnergyParticle gravity(float g) {
        this.gravity = g;
        return this;
    }

    public EnergyParticle attract(Vec3 point, double strength) {
        this.attractor = point;
        this.attraction = strength;
        return this;
    }

    public EnergyParticle spin(float radPerTick) {
        this.spin = radPerTick;
        return this;
    }

    public EnergyParticle fadeIn() {
        this.fadeIn = true;
        return this;
    }

    public EnergyParticle physics() {
        this.hasPhysics = true;
        return this;
    }

    @Override
    public void tick() {
        if (attractor != null) {
            Vec3 d = attractor.subtract(x, y, z);
            double len = d.length();
            if (len < 0.15 && attraction > 0) {
                remove();
                return;
            }
            Vec3 pull = d.scale(attraction / Math.max(0.3, len));
            xd += pull.x;
            yd += pull.y;
            zd += pull.z;
        }
        oRoll = roll;
        roll += spin;
        super.tick();
        float life = (float) age / lifetime;
        quadSize = Mth.lerp(life, startSize, endSize);
        float fade = fadeIn ? Math.min(1f, life * 4f) * (1f - life) : 1f - life * life;
        alpha = startAlpha * fade * nearCameraFade();
    }

    /** Particles drifting right past the lens would fill the screen with one flat smear, so they fade out up close. */
    private float nearCameraFade() {
        Vec3 cam = Minecraft.getInstance().gameRenderer.mainCamera().position();
        double d = Math.sqrt(cam.distanceToSqr(x, y, z));
        double near = 0.6 + quadSize * 2.5;
        return (float) Mth.clamp((d - quadSize) / near, 0, 1);
    }

    /** While voxels are on it is a cube, not a picture: three sides of it, each a scrap of plain white from {@code core}, tinted. It dies away by shrinking. */
    @Override
    public void extract(net.minecraft.client.renderer.state.level.QuadParticleRenderState state, net.minecraft.client.Camera camera, float partial) {
        if (!dev.rick.jjk.client.fx.Voxels.on()) {
            super.extract(state, camera, partial);
            return;
        }
        Vec3 cam = camera.position();
        float px = (float) (Mth.lerp(partial, xo, x) - cam.x), py = (float) (Mth.lerp(partial, yo, y) - cam.y), pz = (float) (Mth.lerp(partial, zo, z) - cam.z);
        float dist = Mth.sqrt(px * px + py * py + pz * pz);
        // Black ones are kept small, and their sides told apart: big flat ones hide whoever stands in them.
        boolean dark = Math.max(rCol, Math.max(gCol, bCol)) < 0.12f;
        float h = Math.min(Math.min(dark ? 0.13f : 0.32f, getQuadSize(partial) * (smoke ? 0.2f : 0.34f)) * Mth.sqrt(Mth.clamp(alpha, 0, 1)), (dist - 0.8f) * 0.06f);
        if (h < 0.006f) return;
        TextureAtlasSprite plain = sprite(Sprite.CORE);
        float u = (plain.getU0() + plain.getU1()) / 2, v = (plain.getV0() + plain.getV1()) / 2;
        org.joml.Quaternionf turn = new org.joml.Quaternionf().rotationYXZ(Mth.lerp(partial, oRoll, roll), 0.5f * Mth.sin(roll), 0);
        org.joml.Vector3f to = new org.joml.Vector3f(-px, -py, -pz).rotate(new org.joml.Quaternionf(turn).conjugate());
        for (int axis = 0; axis < 3; axis++) {
            float side = to.get(axis) >= 0 ? 1 : -1;
            // The game's quad faces +z.
            org.joml.Quaternionf q = new org.joml.Quaternionf(turn);
            if (axis == 0) q.rotateY(side * Mth.HALF_PI);
            else if (axis == 1) q.rotateX(-side * Mth.HALF_PI);
            else if (side < 0) q.rotateY(Mth.PI);
            org.joml.Vector3f off = new org.joml.Vector3f(0, 0, h).rotate(q);
            float lit = axis == 1 ? side > 0 ? 1f : 0.62f : axis == 0 ? 0.86f : 0.76f;
            float up = dark ? axis == 1 && side > 0 ? 0.13f : axis == 0 ? 0.07f : 0.035f : 0;
            state.add(Layer.OPAQUE, px + off.x, py + off.y, pz + off.z, q.x, q.y, q.z, q.w, h, u, u, v, v,
                    net.minecraft.util.ARGB.colorFromFloat(1f, rCol * lit + up * 0.85f, gCol * lit + up * 0.7f, bCol * lit + up * 1.15f), getLightCoords(partial));
        }
    }

    public boolean smoke() {
        return smoke;
    }

    @Override
    protected Layer getLayer() {
        return Layer.TRANSLUCENT;
    }

    @Override
    protected int getLightCoords(float partialTick) {
        return 0xF000F0;
    }
}
