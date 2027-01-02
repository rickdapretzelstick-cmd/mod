package dev.rick.jjk.client.hush;

import com.mojang.blaze3d.buffers.Std140Builder;
import dev.rick.jjk.client.hud.Vox;
import dev.rick.jjk.hush.HushPayload;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

/**
 * The way to where one is going in the Hush ({@code hush/Seek}), so that nobody has to guess what it is: its name, who is there and
 * how far at the top of the screen, with a pointer that slides to the side it lies on; a tall light over it, and small ones along the
 * ground, in its colour (shaders/post/hush.fsh: whatever else has a colour there loses it).
 */
public final class HushGuide {
    private static final int WISPS = 11;
    /** How close the small lights lead, and how long the name stays big when it is new. */
    private static final double THERE = 34;
    private static final int NEW = 70, AHEAD = 27;

    @Nullable private static HushPayload.Way way;
    private static final Vec3[] AT = new Vec3[WISPS], WAS = new Vec3[WISPS];
    private static final float[] LIT = new float[WISPS];
    private static int age;
    private static float shown, shownOld;

    private HushGuide() {}

    public static void on(HushPayload.Way w) {
        HushPayload.Way last = way;
        way = w.name().isEmpty() ? null : w;
        if (way != null && (last == null || !last.name().equals(w.name()) || !last.who().equals(w.who()))) age = 0;
    }

    public static void clear() {
        way = null;
        shown = shownOld = 0;
        java.util.Arrays.fill(AT, null);
    }

    private static double far(Minecraft mc) {
        return way == null || mc.player == null ? 0 : way.at().subtract(mc.player.position()).horizontalDistance();
    }

    public static void tick(Minecraft mc) {
        if (!HushLook.on() || mc.player == null || mc.level == null) {
            if (way != null) clear();
            return;
        }
        if (mc.isPaused()) return;
        age++;
        double far = far(mc);
        shownOld = shown;
        shown = Mth.clamp(shown + (way != null && far > 22 ? 0.06f : -0.06f), 0, 1);
        Vec3 me = mc.player.position();
        for (int i = 0; i < WISPS; i++) {
            WAS[i] = AT[i];
            if (way == null || far < THERE) {
                AT[i] = null;
                continue;
            }
            Vec3 dir = way.at().subtract(me).multiply(1, 0, 1).normalize(), side = new Vec3(-dir.z, 0, dir.x);
            // They run on ahead, one after another, and not quite straight.
            double run = (age * 0.16 + i * (double) AHEAD / WISPS) % AHEAD, d = 3 + run, sway = Math.sin(d * 0.35 + age * 0.006) * 0.8;
            double x = me.x + dir.x * d + side.x * sway, z = me.z + dir.z * d + side.z * sway;
            double y = ground(mc.level, x, z, mc.player.getBlockY());
            if (Double.isNaN(y)) {
                AT[i] = null;
                continue;
            }
            Vec3 to = new Vec3(x, y + 0.55 + 0.1 * Math.sin(age * 0.12 + i), z);
            boolean again = WAS[i] == null || WAS[i].distanceToSqr(to) > 36;
            if (again) WAS[i] = to;
            // (Up a step gently.)
            AT[i] = again ? to : new Vec3(to.x, Mth.lerp(0.3, WAS[i].y, to.y), to.z);
            LIT[i] = (float) (Mth.clamp(run / 3, 0, 1) * Mth.clamp((AHEAD - run) / 5, 0, 1));
        }
    }

    private static boolean stands(ClientLevel level, BlockPos at) {
        var s = level.getBlockState(at);
        return !s.getFluidState().isEmpty() || !s.getCollisionShape(level, at).isEmpty();
    }

    /** The ground nearest their own height, not the top of the cliff they stand under. */
    private static double ground(ClientLevel level, double x, double z, int feet) {
        BlockPos.MutableBlockPos at = new BlockPos.MutableBlockPos();
        int bx = Mth.floor(x), bz = Mth.floor(z);
        for (int i = 0; i < 40; i++) {
            int up = (i & 1) == 0 ? -i / 2 : i / 2 + 1;
            if (stands(level, at.set(bx, feet + up - 1, bz)) && !stands(level, at.set(bx, feet + up, bz))) return feet + up;
        }
        return Double.NaN;
    }

    /** Its part of the shader's HushLens block. */
    static void lens(Std140Builder b, Vec3 cam, float partial) {
        HushPayload.Way w = way;
        float k = w == null ? 0 : Mth.lerp(partial, shownOld, shown);
        Vec3 at = w == null ? Vec3.ZERO : w.at().subtract(cam);
        b.putVec4((float) at.x, (float) at.y, (float) at.z, k * (float) Mth.clamp((at.horizontalDistance() - 20) / 25, 0, 1));
        int c = w == null ? 0 : w.color();
        b.putVec4((c >> 16 & 255) / 255f, (c >> 8 & 255) / 255f, (c & 255) / 255f, 0);
        for (int i = 0; i < WISPS; i++) {
            Vec3 p = AT[i] == null || WAS[i] == null ? null : WAS[i].lerp(AT[i], partial).subtract(cam);
            if (p == null) b.putVec4(0, 0, 0, 0);
            else b.putVec4((float) p.x, (float) p.y, (float) p.z, LIT[i] * k);
        }
    }

    public static void hud(GuiGraphicsExtractor g, float partial) {
        Minecraft mc = Minecraft.getInstance();
        HushPayload.Way w = way;
        if (w == null || mc.player == null || !HushLook.on() || mc.gui.screen() != null) return;
        var font = mc.font;
        double far = far(mc);
        float t = age + partial, in = Mth.clamp(t / 8, 0, 1), big = 1 - Mth.clamp((t - NEW) / 12, 0, 1);
        big = big * big * (3 - 2 * big);
        in = 1 - (1 - in) * (1 - in);
        float mid = g.guiWidth() / 2f, y = Mth.lerp(big, 7, g.guiHeight() * 0.2f) - (1 - in) * 14, size = Mth.lerp(big, 1, 2);
        int a = Math.round(in * 255) << 24, tint = a | w.color() & 0xFFFFFF;
        if (a == 0) return;
        Vox.text(g, font, w.name().toUpperCase(java.util.Locale.ROOT), mid, y, size, tint, 0);
        String left = far < THERE ? "you are here" : Math.round(far / 5) * 5 + " blocks";
        Vox.text(g, font, w.who() + "  -  " + left, mid, y + 10 * size + 1, Mth.lerp(big, 1, 1.3f), a | 0xE8E8EE, 0);
        if (far < THERE) return;
        // The pointer: under the name when it is straight ahead, and at the end of its line when it is behind one.
        float line = y + 10 * size + 13 + 3 * big, half = 70;
        Vec3 to = w.at().subtract(mc.player.position());
        float off = Mth.wrapDegrees((float) Math.toDegrees(Math.atan2(-to.x, to.z)) - mc.player.getViewYRot(partial));
        int x = Math.round(mid + Mth.clamp(off / 75, -1, 1) * half), ly = Math.round(line);
        g.fill(Math.round(mid - half), ly + 2, Math.round(mid + half), ly + 3, a >>> 1 & 0xFF000000 | 0xB8BCC8);
        g.fill(Math.round(mid), ly + 1, Math.round(mid) + 1, ly + 4, a | 0xB8BCC8);
        g.fill(x - 3, ly, x + 4, ly + 5, a);
        g.fill(x - 2, ly + 1, x + 3, ly + 4, tint);
        if (Math.abs(off) > 75) Vox.text(g, font, off > 0 ? ">" : "<", x + (off > 0 ? 9 : -8), ly - 1, 1, tint, 0);
    }
}
