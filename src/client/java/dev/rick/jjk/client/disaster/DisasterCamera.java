package dev.rick.jjk.client.disaster;

import dev.rick.jjk.client.camera.CameraDirector;
import dev.rick.jjk.client.camera.Entrances;
import dev.rick.jjk.client.camera.Frame;
import dev.rick.jjk.core.combat.Combat;
import dev.rick.jjk.core.combat.CombatStatus;
import dev.rick.jjk.disaster.Act;
import dev.rick.jjk.disaster.Disaster;
import dev.rick.jjk.client.cinematic.TitleCard;
import dev.rick.jjk.client.fx.FreezeFrame;
import dev.rick.jjk.client.fx.ScreenEffects;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

/**
 * The first anybody ever sees of one of the three ({@link Act#ARRIVE}), once for each of them and never again ({@link Entrances}).
 */
public final class DisasterCamera {
    @Nullable private static Disaster by;
    private static float fov = Float.NaN;

    public static final CameraDirector.Stage STAGE = new CameraDirector.Stage() {
        @Override
        public double[] apply(Vec3 pos, float yaw, float pitch) {
            return shot();
        }

        @Override
        public boolean last() {
            return true;
        }

        @Override
        public float fov() {
            return active() ? fov : Float.NaN;
        }
    };

    private DisasterCamera() {}

    public static boolean active() {
        return by != null && CameraDirector.shots();
    }

    public static void tick(Minecraft mc) {
        LocalPlayer p = mc.player;
        Disaster now = null;
        var s = p == null || mc.level == null || !p.isAlive() ? null : Combat.stateOrNull(p);
        if (s != null && s.has(CombatStatus.TOYED)) for (Disaster e : mc.level.getEntitiesOfClass(Disaster.class, p.getBoundingBox().inflate(Disaster.SEES))) if (e.act() == Act.ARRIVE) now = e;
        if (now == null && by != null && p != null && by.isAlive() && active()) {
            Vec3 d = by.getEyePosition().subtract(p.getEyePosition());
            p.setYRot((float) (Mth.atan2(-d.x, d.z) * Mth.RAD_TO_DEG));
            p.setXRot((float) (-Mth.atan2(d.y, d.horizontalDistance()) * Mth.RAD_TO_DEG));
            p.setYHeadRot(p.getYRot());
            p.setOldPosAndRot();
        }
        by = now;
        if (now != null && active()) {
            // (They can't look at anything else.)
            Vec3 d = now.getEyePosition().subtract(p.getEyePosition());
            p.setYRot(Mth.rotLerp(0.3f, p.getYRot(), (float) (Mth.atan2(-d.x, d.z) * Mth.RAD_TO_DEG)));
            p.setXRot(Mth.lerp(0.3f, p.getXRot(), (float) (-Mth.atan2(d.y, d.horizontalDistance()) * Mth.RAD_TO_DEG)));
            p.setYHeadRot(p.getYRot());
            int t = now.into();
            if (t == Act.ARRIVE.lands + 1) {
                ScreenEffects.shake(1.3f, 26);
                FreezeFrame.play(1.6f);
            }
        }
        if (now == null) fov = Float.NaN;
    }

    private static double @Nullable [] shot() {
        Minecraft mc = Minecraft.getInstance();
        Disaster e = by;
        LocalPlayer p = mc.player;
        if (!active() || e == null || p == null) return null;
        float partial = mc.getDeltaTracker().getGameTimeDeltaPartialTick(false), t = e.into() + partial;
        Frame f = Entrances.shot(t, e.getPosition(partial), e.getBbHeight(), p.getPosition(partial), e.element() == dev.rick.jjk.disaster.Element.WOOD ? 1 : -1);
        fov = Entrances.fov;
        return f.array();
    }

    private static final String[][] NAMES = {{"JOGO", "Born of what you fear in the land"}, {"HANAMI", "Born of what you fear in the forest"}, {"DAGON", "Born of what you fear in the sea"}};

    public static void hud(GuiGraphicsExtractor g, float partial) {
        Disaster e = by;
        if (!active() || e == null) return;
        float t = e.into() + partial, from = Act.ARRIVE.lands + 7;
        TitleCard.bars(g, Math.min(t / 6, (Act.ARRIVE.ticks - t) / 8));
        String[] n = NAMES[e.element().ordinal()];
        TitleCard.draw(g, n[0], n[1], switch (e.element()) { case FIRE -> 0xFFA040; case WOOD -> 0xFFB9D4; case WATER -> 0x8AD4FA; }, t - from, Act.ARRIVE.beats[1] - 2 - from);
    }
}
