package dev.rick.jjk.client.disaster;

import dev.rick.jjk.client.camera.CameraDirector;
import dev.rick.jjk.client.camera.Shots;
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
 * The first anybody ever sees of one of the three ({@link Act#ARRIVE}), once for each of them and never again: somebody small, and in front of them the
 * ground heaping up; what it makes of itself, piece by piece; all of it, up in the air, and its name; and then it is down here with them.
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
            if (t == 1) ScreenEffects.shake(0.3f, 30);
            if (t == 30) ScreenEffects.shake(0.5f, 24);
            if (t == Act.ARRIVE.lands + 1) {
                ScreenEffects.shake(1.5f, 26);
                FreezeFrame.play(1.6f);
            }
        }
        if (now == null) fov = Float.NaN;
    }

    private static double go(double a, double b, double k) {
        return Mth.lerp(Shots.ease(Mth.clamp(k, 0, 1)), a, b);
    }

    private static double @Nullable [] shot() {
        Minecraft mc = Minecraft.getInstance();
        Disaster e = by;
        LocalPlayer p = mc.player;
        if (!active() || e == null || p == null) return null;
        float partial = mc.getDeltaTracker().getGameTimeDeltaPartialTick(false), t = e.into() + partial;
        double h = e.getBbHeight();
        Vec3 at = e.getPosition(partial), me = p.getPosition(partial), n = Shots.flatDir(at, me), side = new Vec3(-n.z, 0, n.x), floor = new Vec3(at.x, me.y, at.z);
        Frame f;
        if (t < 56) {
            // Somebody small; and that.
            double k = t / 56;
            fov = (float) go(58, 50, k);
            f = Shots.place(floor.add(0, go(1.4, 3.3, k * 1.3), 0), me.add(n.scale(go(3.4, 2.5, k))).add(side.scale(go(1.9, 1.3, k))).add(0, go(0.45, 0.8, k), 0));
        } else if (t < 75) {
            // From under it: feet, out of nothing.
            double k = (t - 56) / 19;
            fov = 52;
            f = Shots.place(at.add(0, h * go(0.10, 0.30, k), 0), at.add(n.scale(2.0)).add(side.scale(go(1.5, 1.1, k))).add(0, go(-0.9, -0.4, k), 0));
        } else if (t < 94) {
            // Along an arm.
            double k = (t - 75) / 19;
            fov = 46;
            f = Shots.place(at.add(0, h * go(0.50, 0.62, k), 0), at.add(n.scale(go(2.4, 2.7, k))).subtract(side.scale(go(2.3, 1.7, k))).add(0, h * go(0.42, 0.58, k), 0));
        } else if (t < Act.ARRIVE.lands) {
            // The last of it is its face; and it isn't awake.
            double k = (t - 94) / (Act.ARRIVE.lands - 94);
            fov = (float) go(44, 32, k);
            f = Shots.place(at.add(0, h * 0.84, 0), at.add(n.scale(go(2.7, 2.2, k))).add(side.scale(go(0.8, 0.25, k))).add(0, h * go(0.60, 0.70, k), 0));
        } else if (t < Act.ARRIVE.beats[1] - 2) {
            // All of it.
            double k = (t - Act.ARRIVE.lands) / (Act.ARRIVE.beats[1] - 2 - Act.ARRIVE.lands), out = Math.min(1, (t - Act.ARRIVE.lands) / 5);
            fov = (float) go(64, 54, out) - 4 * (float) k;
            f = Shots.place(at.add(0, h * 0.36, 0), at.add(n.scale(go(3.9, 5.5, out) - 0.5 * k)).add(side.scale(0.9 - 1.8 * k)).add(0, -0.6, 0));
        } else {
            // Down it comes; over their shoulder, and then it is their own eyes again.
            double k = (t - Act.ARRIVE.beats[1] + 2) / (Act.ARRIVE.ticks - Act.ARRIVE.beats[1] + 2);
            fov = (float) go(56, 68, k);
            f = Shots.place(at.add(0, h * go(0.6, 0.8, k), 0), me.add(n.scale(go(2.3, 0.7, k))).add(side.scale(go(0.95, 0.1, k))).add(0, go(1.75, 1.72, k), 0));
        }
        return f.array();
    }

    private static final String[][] NAMES = {{"JOGO", "Born of what you fear in the land"}, {"HANAMI", "Born of what you fear in the forest"}, {"DAGON", "Born of what you fear in the sea"}};

    public static void hud(GuiGraphicsExtractor g, float partial) {
        Disaster e = by;
        if (!active() || e == null) return;
        float t = e.into() + partial, from = Act.ARRIVE.lands + 9;
        TitleCard.bars(g, Math.min(t / 6, (Act.ARRIVE.ticks - t) / 8));
        String[] n = NAMES[e.element().ordinal()];
        TitleCard.draw(g, n[0], n[1], switch (e.element()) { case FIRE -> 0xFFA040; case WOOD -> 0xFFB9D4; case WATER -> 0x8AD4FA; }, t - from, Act.ARRIVE.beats[1] - 2 - from);
        // (The light goes out of everything for a moment before it is there.)
        float dark = t < Act.ARRIVE.lands - 5 || t > Act.ARRIVE.lands ? 0 : (t - Act.ARRIVE.lands + 5) / 5;
        if (dark > 0) g.fill(0, 0, g.guiWidth(), g.guiHeight(), Math.round(190 * dark) << 24);
    }
}
