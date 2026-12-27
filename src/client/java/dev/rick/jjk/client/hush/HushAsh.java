package dev.rick.jjk.client.hush;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.SingleQuadParticle;
import net.minecraft.data.AtlasIds;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;

/** A flake of ash in the Hush: it drifts slowly upward, turning, and is gone. */
public final class HushAsh extends SingleQuadParticle {
    private final float sway, turn, most;

    HushAsh(ClientLevel level, double x, double y, double z) {
        super(level, x, y, z, 0, 0, 0, Minecraft.getInstance().getAtlasManager().getAtlasOrThrow(AtlasIds.PARTICLES)
                .getSprite(Identifier.withDefaultNamespace("generic_" + level.getRandom().nextInt(4))));
        float grey = 0.34f + random.nextFloat() * 0.42f;
        rCol = grey * 0.96f;
        gCol = grey;
        bCol = grey * 1.05f;
        quadSize = 0.05f + random.nextFloat() * 0.06f;
        lifetime = 130 + random.nextInt(140);
        hasPhysics = false;
        friction = 1;
        gravity = 0;
        yd = 0.012 + random.nextFloat() * 0.02;
        sway = random.nextFloat() * Mth.TWO_PI;
        turn = (random.nextFloat() - 0.5f) * 0.05f;
        most = 0.5f + random.nextFloat() * 0.4f;
        roll = oRoll = random.nextFloat() * Mth.TWO_PI;
        alpha = 0;
    }

    @Override
    public void tick() {
        xd = Mth.cos(sway + age * 0.031f) * 0.006;
        zd = Mth.sin(sway + age * 0.023f) * 0.006;
        super.tick();
        oRoll = roll;
        roll += turn;
        alpha = most * Math.min(1, Math.min(age / 25f, (lifetime - age) / 25f));
    }

    @Override
    protected Layer getLayer() {
        return Layer.TRANSLUCENT;
    }
}
