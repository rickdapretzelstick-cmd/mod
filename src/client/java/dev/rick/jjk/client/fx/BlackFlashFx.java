package dev.rick.jjk.client.fx;

import dev.rick.jjk.client.particle.EnergyParticle.Sprite;
import dev.rick.jjk.client.render.Flashes;
import dev.rick.jjk.config.JJKConfig;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import static dev.rick.jjk.client.fx.ClientFx.*;

/**
 * Every Black Flash, built around the punch (docs/RIKA_BRIGHT_AND_BLACK_FLASH_PROMPT.md): every layer starts at the
 * striker's arm and fist and drives forward along the blow. The server decides which one plays from the resolved blow
 * ({@code dev.rick.jjk.core.fx.BlackFlash}).
 * <ol>
 *   <li><b>The arm</b>: black arcs crawl down the line of the strike, from the striker's chest into the fist.</li>
 *   <li><b>Contact</b>: a pinpoint of white at the knuckles inside a blot of black pressure, with a thin crimson edge.</li>
 *   <li><b>Impact frame</b>: the crimson/black inked frames (close by only), with a held beat of hit-stop.</li>
 *   <li><b>The push</b>: a vapour cone of thin pressure rings bursting off the fist one after another, air drawn in along
 *   the arm, and black speed lines driven forward through the target.</li>
 *   <li><b>Black lightning</b>: jagged black bolts with a thin crimson rim, thrown forward from the fist in a cone and
 *   re-jagging every tick.</li>
 *   <li><b>Shockwave and after</b>: one sharp ring along the ground, black and crimson embers, scorch lines that fade
 *   (drawn, never placed: no terrain is touched).</li>
 *   <li><b>Audio and camera</b>: the layered Black Flash sounds; a restrained shake and FOV kick, near it only.</li>
 * </ol>
 * The lethal one escalates every layer: a longer inked sequence, a brief slowed-time look, the world washed crimson,
 * more lightning and push, three shockwaves.
 *
 * <p>Everything is drawn along a nearly level blow, so a punch aimed down doesn't bury its effects in the floor. Reduced
 * Flashes keeps the shapes but drops the impact frames, the screen wash and the strobing, and dims every flash; Reduced
 * Shake (and the shake settings) keep the camera calm. Nothing needs shaders.
 */
final class BlackFlashFx {
    static final float[] RED = {1f, 0.06f, 0.1f};
    static final float[] INK = {0.02f, 0.02f, 0.03f};
    static final float[] WHITE_HOT = {1f, 0.96f, 0.92f};
    /** The pale, see-through air of the pressure rings. */
    static final float[] PALE = {0.92f, 0.9f, 0.94f};

    private BlackFlashFx() {}

    static boolean reducedFlashes() {
        return JJKConfig.get().client.reducedFlashes;
    }

    static void play(String id, Minecraft mc, ClientLevel level, Vec3 pos, Vec3 dir, float s, boolean mine, long now, @Nullable Entity attacker) {
        // "_x": the fractured-space style (Yuta's): the giant branching black fractures at the contact lead it.
        boolean fracture = id.endsWith("_x");
        if (fracture) id = id.substring(0, id.length() - 2);
        boolean drawn = lod > 0;
        Vec3 d = dir.lengthSqr() < 1e-4 ? new Vec3(0, 0, 1) : dir.normalize();
        // Drawn along a nearly level blow: a punch aimed down at someone would otherwise drive every bolt and ring into the floor.
        Vec3 flat = new Vec3(d.x, Mth.clamp(d.y, -0.15, 0.4), d.z);
        if (Math.abs(d.y) < 0.95 && flat.lengthSqr() > 1e-4) d = flat.normalize();
        double dist = mc.player == null ? 999 : mc.player.position().distanceTo(pos);
        Vec3 shoulder = shoulder(attacker, pos, d);
        switch (id) {
            case "bf_fizzle" -> {
                // Nothing (or a guard) took it: the flash sparks on the arm and dies, no impact frame.
                sound("black_flash_chain", pos, 0.7f, 1.35f);
                armArcs(shoulder, fist(shoulder, pos), 0.045f, 2, now);
                Flashes.shock(pos, d, 0.15f, 0.7f * s, 0.05f, PALE, dim(0.5f), 0.12f, 5, now);
                if (drawn) {
                    for (int i = 0; i < 3; i++) bolt(pos, randomAround(d, 0.8), 0.8 * s, 0.04f, 1, now, 4);
                    sparks(level, pos, d, q(8), 0.35 * s, INK, 0.09f, 6);
                }
            }
            case "bf_impact" -> {
                if (fracture) fractured(mc, level, pos, d, s, mine, now, dist, false, drawn, shoulder);
                else impact(mc, level, pos, d, s, mine, now, dist, false, drawn, shoulder);
            }
            case "bf_amp" -> amp(mc, level, pos, d, s, mine, now, dist, drawn);
            case "bf_launch" -> {
                launch(mc, level, pos, d, s, mine, now, dist, drawn, fracture);
            }
            case "bf_lethal" -> {
                if (fracture) fractured(mc, level, pos, d, Math.max(1.4f, s), mine, now, dist, true, drawn, shoulder);
                else impact(mc, level, pos, d, Math.max(1.4f, s), mine, now, dist, true, drawn, shoulder);
            }
            default -> {}
        }
    }

    /**
     * Where the strike starts: the attacker's chest when it's there and in reach of the contact, else a point a block
     * behind the contact along the blow.
     */
    private static Vec3 shoulder(@Nullable Entity attacker, Vec3 pos, Vec3 d) {
        if (attacker instanceof LivingEntity e) {
            // From the chest, in the line of the blow: moves throw either arm (Divergent Fist leads with the left), so the
            // arcs run down the middle of the strike rather than off a shoulder that may not be the one punching.
            Vec3 sh = e.position().add(0, e.getBbHeight() * 0.72, 0);
            double reach = sh.distanceTo(pos);
            if (reach > 0.3 && reach < 3.5) return sh;
        }
        return pos.subtract(d.scale(1.0)).add(0, 0.1, 0);
    }

    /**
     * The striking fist: an arm's length from the shoulder toward the contact (the contact itself is on the target's body,
     * which can stand well beyond the knuckles).
     */
    private static Vec3 fist(Vec3 shoulder, Vec3 contact) {
        Vec3 arm = contact.subtract(shoulder);
        double reach = arm.length();
        return reach < 1e-3 ? contact : shoulder.add(arm.scale(Math.min(0.85, reach) / reach));
    }

    /** Black arcs crawling along the arm from shoulder to fist, re-forming a tick apart. */
    private static void armArcs(Vec3 shoulder, Vec3 fist, float width, int count, long now) {
        for (int k = 0; k < count; k++) {
            Flashes.blackBolt(shoulder, fist, width * (1f - 0.15f * k), 0.16f, 0, 1f, 4 + k, now + k);
        }
    }

    /**
     * The push: the air the fist shoves out of the way. A vapour cone of thin pressure rings bursting from the knuckles one
     * after another along the blow, each further ahead and wider and travelling on; air streams drawn in along the arm
     * behind the fist; and speed lines driven forward through the target and out of its back.
     */
    private static void push(Vec3 shoulder, Vec3 fist, Vec3 d, float s, int rings, boolean lethal, long now) {
        for (int k = 0; k < rings; k++) {
            Vec3 at = fist.add(d.scale(0.1 + 0.3 * k));
            float r0 = 0.08f + 0.06f * k, r1 = Math.min(1.3f, (0.3f + 0.18f * k) * s);
            Flashes.shock(at, d, r0, r1, 0.025f + 0.006f * k, PALE, dim(0.7f - 0.08f * k), 0.12f + 0.06f * k, 4 + k, now + k / 2);
            Flashes.shock(at, d, r0 * 0.7f, r1 * 0.8f, 0.02f, INK, 0.9f - 0.1f * k, 0.14f + 0.06f * k, 3 + k, now + k / 2);
        }
        Vec3 side = d.cross(new Vec3(0, 1, 0));
        if (side.lengthSqr() < 1e-4) side = new Vec3(1, 0, 0);
        side = side.normalize();
        Vec3 upv = side.cross(d).normalize();
        Vec3 arm = fist.subtract(shoulder);
        // Air drawn in along the arm, streaming into the fist.
        for (int i = 0; i < (lethal ? 6 : 4); i++) {
            double ang = RNG.nextDouble() * Math.PI * 2, rad = 0.18 + RNG.nextDouble() * 0.2;
            Vec3 off = side.scale(Math.cos(ang) * rad).add(upv.scale(Math.sin(ang) * rad));
            Vec3 a = shoulder.subtract(arm.scale(0.15)).add(off.scale(1.3)), b = fist.add(off.scale(0.3));
            Flashes.blackBolt(a, b, 0.014f, 0f, 0, 0.7f, 3, now);
        }
        // Speed lines blasted forward through the target, fanning out in a cone.
        for (int i = 0; i < (lethal ? 14 : 9); i++) {
            double ang = RNG.nextDouble() * Math.PI * 2, rad = 0.1 + RNG.nextDouble() * 0.5 * s;
            Vec3 off = side.scale(Math.cos(ang) * rad).add(upv.scale(Math.sin(ang) * rad));
            Vec3 a = fist.add(d.scale(0.3 + RNG.nextDouble() * 0.4)).add(off);
            Vec3 b = a.add(d.scale((2.2 + RNG.nextDouble() * 2.2) * s)).add(off.scale(1.4));
            Flashes.blackBolt(a, b, 0.018f + RNG.nextFloat() * 0.012f, 0f, 0, i % 3 == 0 ? 0.9f : 0.6f, 3 + RNG.nextInt(3), now + i % 2);
        }
    }

    private static void impact(Minecraft mc, ClientLevel level, Vec3 pos, Vec3 d, float s, boolean mine, long now, double dist, boolean lethal, boolean drawn,
                               Vec3 shoulder) {
        boolean reduced = reducedFlashes();
        // Audio: the crack, its heavy body, and (lethal) the roar of it.
        sound(lethal ? "black_flash_heavy" : "black_flash", pos, lethal ? 2.2f : 1.5f, lethal ? 0.85f : 1f);
        sound("black_flash_chain", pos, 1f, lethal ? 0.7f : 0.9f);
        if (lethal) sound("kokusen", pos, 1.6f, 0.9f);
        Vec3 fist = fist(shoulder, pos);

        // 1. The arm charged: black arcs crawl along it into the fist.
        armArcs(shoulder, fist, (lethal ? 0.075f : 0.06f) * Math.min(1.5f, s), lethal ? 4 : 3, now);

        // 2. Contact: a pinpoint of white at the knuckles inside a blot of black pressure, a thin crimson edge.
        Flashes.flash(fist, 0.08f * s, 0.45f * s, WHITE_HOT, dim(1f), 2, now);
        Flashes.flash(fist, 0.9f * s, 0.3f, RED, dim(0.55f), 4, now);
        Flashes.ink(fist, 0.25f * s, (lethal ? 1.6f : 1.1f) * s, INK, 0.92f, lethal ? 8 : 6, now);

        // 3. Impact frame and hit-stop look: close by only (never across the map).
        if (!reduced && (mine || dist < (lethal ? 22 : 9))) {
            ImpactFrames.play(lethal ? ImpactFrames.Style.BLACK_FLASH_STORM : ImpactFrames.Style.BLACK_FLASH, lethal ? 1.0f : Math.min(1.4f, 0.8f + 0.3f * s));
            if (lethal) {
                ImpactFrames.slowMotion(1500);
                ScreenEffects.tint(0x70B00010, 34);
            }
        }

        // 4. The push: the vapour cone off the fist, air drawn in along the arm, speed lines out through the target.
        push(shoulder, fist, d, s, lethal ? 5 : 4, lethal, now);

        // 5. Black lightning thrown forward from the fist in a cone, a few arcs snapping back along the arm.
        int trunks = Math.round((lethal ? 6 : 4) * Math.min(1.6f, s));
        for (int i = 0; i < trunks; i++) {
            bolt(fist, randomAround(d, lethal ? 0.6 : 0.45), (lethal ? 3.6 : 2.8) * Math.min(1.6f, s) * (0.75 + RNG.nextDouble() * 0.4),
                    (lethal ? 0.12f : 0.1f) * Math.min(1.5f, s), lethal ? 2 : 1, now + (i % 3 == 0 ? 1 : 0), lethal ? 8 : 6);
        }
        // Re-crackling arcs right on the contact for a few ticks after.
        for (int k = 1; k <= (lethal ? 4 : 2); k++) {
            Vec3 at = fist.add(d.scale(0.5 + 0.3 * k)).add(randomUnit().scale(0.3));
            bolt(at, randomAround(d, 0.9), (0.7 + 0.2 * k) * s, 0.05f * s, 0, now + 2L * k, 4);
        }

        // 6. Shockwave: one sharp ring along the ground (lethal: three).
        Vec3 ground = groundBelow(level, pos).add(0, 0.06, 0);
        for (int w = 0; w < (lethal ? 3 : 1); w++) {
            Flashes.shock(ground, new Vec3(0, 1, 0), 0.4f, (2.4f + w * 1.5f) * s, 0.06f, INK, 0.8f - w * 0.15f, 0f, 9 + w * 3, now + w * 2L);
        }

        // 7. After: black and crimson embers falling, scorch lines on the ground that fade (drawn only; no blocks change).
        if (drawn) {
            sparks(level, fist, d, q(lethal ? 36 : 16), 0.75 * s, INK, 0.13f, 12);
            sparks(level, fist, d, q(lethal ? 24 : 10), 0.65 * s, RED, 0.1f, 10);
            for (int i = 0; i < q(lethal ? 22 : 8); i++) {
                Vec3 v = randomUnit().scale(0.22).add(d.scale(0.35)).add(0, 0.22, 0);
                add(level, fist, v, i % 2 == 0 ? Sprite.SHARD : Sprite.SPARK, i % 3 == 0 ? RED : INK, 0.95f, 0.09f + RNG.nextFloat() * 0.07f, 0.02f,
                        24 + RNG.nextInt(18)).gravity(0.7f).physics();
            }
        }
        int scorch = lethal ? 7 : 3;
        for (int i = 0; i < scorch; i++) {
            double ang = Math.atan2(d.z, d.x) + gauss(lethal ? 1.0 : 0.4);
            Vec3 a = ground.add(gauss(0.3), 0, gauss(0.3));
            Vec3 b = a.add(Math.cos(ang) * (1.2 + RNG.nextDouble() * 1.6) * s, 0, Math.sin(ang) * (1.2 + RNG.nextDouble() * 1.6) * s);
            Flashes.darkBeam(a, b, 0.045f * s, INK, 0.5f, lethal ? 60 : 30, now);
            Flashes.darkBeam(a.add(0, 0.01, 0), b.add(0, 0.01, 0), 0.025f * s, RED, dim(0.7f), 10, now);
        }

        // 8. Camera: a restrained impulse, near it only (and none under the shake settings).
        if (dist < (lethal ? 30 : 18)) {
            float fall = (float) Math.max(0.25, 1 - dist / (lethal ? 30 : 18));
            ScreenEffects.shake((lethal ? 0.9f : 0.5f) * fall, lethal ? 14 : 8);
            if (mine) ScreenEffects.fovPunch(lethal ? 0.12f : 0.05f);
        }
        if (reduced && mine) ScreenEffects.flash(0x30400008, 8);
    }

    /**
     * The fractured-space Black Flash (Yuta's): the anime frame. The blow connects; one blinding white flash; then huge
     * pitch-black fractures erupt from the exact contact and branch outward, crimson cursed energy burning along and
     * between them over a swirling red-black haze, hold a beat crackling, and collapse back into the contact
     * ({@link dev.rick.jjk.client.render.BlackFlashFracture}). Around it, kept from the classic one: the charged arm, the
     * speed lines driven through the target, embers and scorch. No ground ring and no bolt cone: the fractures are the
     * whole statement. Impact frames: white-out, the crimson silhouettes, then the rupture (chromatic split and streaks).
     */
    private static void fractured(Minecraft mc, ClientLevel level, Vec3 pos, Vec3 d, float s, boolean mine, long now, double dist, boolean lethal,
                                  boolean drawn, Vec3 shoulder) {
        boolean reduced = reducedFlashes();
        sound(lethal ? "black_flash_heavy" : "black_flash", pos, lethal ? 2.2f : 1.6f, lethal ? 0.85f : 0.95f);
        sound("black_flash_chain", pos, 1f, lethal ? 0.7f : 0.85f);
        if (lethal) sound("kokusen", pos, 1.6f, 0.9f);
        // The contact: on the struck body's surface, toward the striker.
        Vec3 contact = pos.subtract(d.scale(0.25));
        Vec3 fist = fist(shoulder, pos);

        armArcs(shoulder, fist, (lethal ? 0.075f : 0.06f) * Math.min(1.5f, s), lethal ? 4 : 3, now);
        dev.rick.jjk.client.render.BlackFlashFracture.spawn(contact, d, Math.min(2.2f, 0.75f + 0.35f * s), lethal, now);
        // A white-hot pinpoint right at the contact as it lands.
        Flashes.flash(contact, 0.1f * s, 0.6f * s, WHITE_HOT, dim(1f), 2, now);

        if (!reduced && (mine || dist < (lethal ? 22 : 12))) {
            ImpactFrames.play(lethal ? ImpactFrames.Style.BLACK_FLASH_RUPTURE_LETHAL : ImpactFrames.Style.BLACK_FLASH_RUPTURE,
                    lethal ? 1.2f : Math.min(1.3f, 0.85f + 0.2f * s));
            if (lethal) {
                ImpactFrames.slowMotion(1500);
                ScreenEffects.tint(0x70B00010, 34);
            }
        }
        if (reduced && mine) ScreenEffects.flash(0x30400008, 8);

        // Speed lines driven forward through the target (the push's lines only: its rings would read as a shockwave).
        Vec3 side = d.cross(new Vec3(0, 1, 0));
        if (side.lengthSqr() < 1e-4) side = new Vec3(1, 0, 0);
        side = side.normalize();
        Vec3 upv = side.cross(d).normalize();
        for (int i = 0; i < (lethal ? 16 : 10); i++) {
            double ang = RNG.nextDouble() * Math.PI * 2, rad = 0.1 + RNG.nextDouble() * 0.6 * s;
            Vec3 off = side.scale(Math.cos(ang) * rad).add(upv.scale(Math.sin(ang) * rad));
            Vec3 a = contact.add(d.scale(0.2 + RNG.nextDouble() * 0.4)).add(off);
            Vec3 b = a.add(d.scale((2.4 + RNG.nextDouble() * 2.4) * s)).add(off.scale(1.5));
            Flashes.blackBolt(a, b, 0.018f + RNG.nextFloat() * 0.014f, 0f, 0, i % 3 == 0 ? 0.9f : 0.6f, 3 + RNG.nextInt(3), now + 1 + i % 2);
        }
        if (drawn) {
            // Red-black smoke curling off the contact, and embers.
            for (int i = 0; i < q(lethal ? 18 : 10); i++) {
                Vec3 v = randomUnit().scale(0.06 + RNG.nextDouble() * 0.08).add(0, 0.02, 0);
                add(level, contact.add(randomUnit().scale(0.5)), v, Sprite.SMOKE, i % 3 == 0 ? RED : INK, 0.55f, 0.5f, 1.4f, 20 + RNG.nextInt(14));
            }
            sparks(level, contact, d, q(lethal ? 30 : 14), 0.7 * s, INK, 0.12f, 12);
            sparks(level, contact, d, q(lethal ? 22 : 10), 0.6 * s, RED, 0.1f, 10);
        }
        Vec3 ground = groundBelow(level, pos).add(0, 0.06, 0);
        for (int i = 0; i < (lethal ? 7 : 3); i++) {
            double ang = Math.atan2(d.z, d.x) + gauss(lethal ? 1.0 : 0.4);
            Vec3 a = ground.add(gauss(0.3), 0, gauss(0.3));
            Vec3 b = a.add(Math.cos(ang) * (1.2 + RNG.nextDouble() * 1.6) * s, 0, Math.sin(ang) * (1.2 + RNG.nextDouble() * 1.6) * s);
            Flashes.darkBeam(a, b, 0.045f * s, INK, 0.5f, lethal ? 60 : 30, now);
            Flashes.darkBeam(a.add(0, 0.01, 0), b.add(0, 0.01, 0), 0.025f * s, RED, dim(0.7f), 10, now);
        }
        if (dist < (lethal ? 30 : 18)) {
            float fall = (float) Math.max(0.25, 1 - dist / (lethal ? 30 : 18));
            ScreenEffects.shake((lethal ? 0.95f : 0.6f) * fall, lethal ? 14 : 9);
            if (mine) ScreenEffects.fovPunch(lethal ? 0.12f : 0.06f);
        }
    }

    /**
     * The lethal Black Flash's build-up, every other tick while the body is held in the contact: "the user amps the power
     * up, creating intense sparks" (JJS). Crackling black and crimson arcs round the contact, spark showers thrown out,
     * motes of cursed energy drawn in, a crimson pulse now and then, the world kept washed red; {@code s} grows with it.
     */
    private static void amp(Minecraft mc, ClientLevel level, Vec3 pos, Vec3 d, float s, boolean mine, long now, double dist, boolean drawn) {
        float k = Math.min(2.6f, s);
        if (RNG.nextInt(3) == 0) sound("black_flash_chain", pos, 0.5f + 0.2f * k, 0.8f + RNG.nextFloat() * 0.6f);
        if (RNG.nextInt(5) == 0) sound("resolute_bf_windup", pos, 0.35f, 1.3f + RNG.nextFloat() * 0.3f);
        // The arcs: short black bolts with crimson edges whipping round the contact, re-forking every tick.
        for (int i = 0; i < 2 + Math.round(2 * k); i++) {
            Vec3 a = pos.add(randomUnit().scale(0.2 + 0.4 * RNG.nextDouble()));
            bolt(a, randomAround(randomUnit(), 0.4), (0.9 + RNG.nextDouble() * 1.2) * k, 0.045f * k, 1, now, 3 + RNG.nextInt(3));
        }
                // The heart of it: a white-hot core flickering inside a crimson bloom, black pressure round it.
        Flashes.flash(pos, 0.25f * k, 0.6f * k, WHITE_HOT, dim(0.8f + 0.2f * RNG.nextFloat()), 3, now);
        Flashes.flash(pos, 1.2f * k, 0.4f, RED, dim(0.55f), 3, now);
        if (RNG.nextInt(3) == 0) Flashes.shock(pos, randomUnit(), 0.3f, (1.2f + RNG.nextFloat()) * k, 0.04f, PALE, dim(0.6f), 0f, 5, now);
        if (RNG.nextInt(4) == 0) Flashes.shock(pos, randomUnit(), 0.2f, 1.6f * k, 0.035f, INK, 0.7f, 0f, 4, now);
        if (drawn) {
            // Spark showers: white-hot and crimson, thrown out and falling.
            for (int i = 0; i < q(Math.round(10 * k)); i++) {
                Vec3 v = randomUnit().scale(0.25 + RNG.nextDouble() * 0.35 * k);
                add(level, pos, v, Sprite.SPARK, i % 3 == 0 ? WHITE_HOT : i % 3 == 1 ? RED : INK, 1f, 0.07f + RNG.nextFloat() * 0.06f, 0.01f, 8 + RNG.nextInt(8))
                        .gravity(0.5f).friction(0.9f);
            }
            // Cursed energy drawn into the blow from all round.
            for (int i = 0; i < q(Math.round(4 * k)); i++) {
                Vec3 from = pos.add(randomUnit().scale(2.2 + RNG.nextDouble() * 1.5));
                add(level, from, Vec3.ZERO, Sprite.GLOW, i % 2 == 0 ? RED : INK, 0.8f, 0.18f, 0.04f, 10).attract(pos, 0.07);
            }
        }
        // The world held red, the view straining in toward it.
        if (dist < 26) {
            ScreenEffects.tint(0x58A00010, 6);
            ScreenEffects.shake(0.12f + 0.12f * k, 4);
            if (mine) ScreenEffects.fovPunch(-0.01f * k);
        }
    }

    /**
     * The lethal Black Flash's launch: the frame burnt white with the bodies black on it, then the shockwave rolling out
     * along the ground, the body thrown far along the blow trailing crimson streaks, debris and black and crimson shards
     * flung out, the bolts at their biggest, a held beat of slowed time, and embers and scorch fading after.
     */
    private static void launch(Minecraft mc, ClientLevel level, Vec3 pos, Vec3 d, float s, boolean mine, long now, double dist, boolean drawn, boolean fracture) {
        boolean reduced = reducedFlashes();
        sound("black_flash_heavy", pos, 2.4f, 0.75f);
        sound("kokusen", pos, 2f, 0.85f);
        sound("resolute_bf_finish", pos, 1.6f, 1f);
        if (!reduced && (mine || dist < 24)) {
            ImpactFrames.play(ImpactFrames.Style.BLACK_FLASH_LAUNCH, 1.2f);
            ImpactFrames.slowMotion(900);
            ScreenEffects.tint(0x80B00010, 26);
        }
        if (reduced && mine) ScreenEffects.flash(0x30400008, 10);
        // The blast at the contact.
        Flashes.flash(pos, 0.5f, 4.5f, WHITE_HOT, dim(1f), 5, now);
        Flashes.flash(pos, 5.5f, 0.6f, RED, dim(0.9f), 12, now);
        Flashes.flash(pos, 3.2f, 0.4f, INK, 0.95f, 14, now + 1);
        Vec3 ground = groundBelow(level, pos).add(0, 0.06, 0);
        if (fracture) {
            // Fractured space at its biggest, and no ring: the fractures are the blast.
            dev.rick.jjk.client.render.BlackFlashFracture.spawn(pos, d, 2.0f, true, now);
        } else for (int w = 0; w < 3; w++) Flashes.shock(ground, new Vec3(0, 1, 0), 0.6f, 4.5f + w * 2.6f, 0.09f, INK, 0.85f - w * 0.15f, 0f, 12 + w * 3, now + w * 2L);
        push(pos.subtract(d.scale(1.0)), pos, d, 2.2f, 6, true, now);
        // The biggest tree of bolts, thrown along the launch.
        for (int i = 0; i < 12; i++) bolt(pos, randomAround(d, 1.2), 4.5 * Math.max(1f, s * 0.7f), 0.12f, 3, now + i % 3, 10);
        // Crimson streaks along the line the body takes.
        Vec3 side = d.cross(new Vec3(0, 1, 0));
        if (side.lengthSqr() < 1e-4) side = new Vec3(1, 0, 0);
        side = side.normalize();
        for (int i = 0; i < 16; i++) {
            Vec3 off = side.scale(gauss(0.9)).add(0, gauss(0.7), 0);
            Vec3 a = pos.add(off), b = a.add(d.scale(6 + RNG.nextDouble() * 8)).add(0, 1.2 + RNG.nextDouble(), 0);
            Flashes.blackBolt(a, b, i % 3 == 0 ? 0.04f : 0.025f, 0f, 0, 0.85f, 7 + RNG.nextInt(5), now + i % 4);
        }
        if (drawn) {
            ClientFx.debris(level, pos, q(40), 0.7);
            for (int i = 0; i < q(60); i++) {
                Vec3 v = randomUnit().scale(0.35 + RNG.nextDouble() * 0.5).add(d.scale(0.4)).add(0, 0.3, 0);
                add(level, pos, v, i % 2 == 0 ? Sprite.SHARD : Sprite.SPARK, i % 3 == 0 ? INK : i % 3 == 1 ? RED : WHITE_HOT, 1f,
                        0.12f + RNG.nextFloat() * 0.1f, 0.02f, 30 + RNG.nextInt(30)).gravity(0.8f).physics();
            }
            // Red haze rolling out low.
            for (int i = 0; i < q(24); i++) {
                double a = RNG.nextDouble() * Math.PI * 2;
                Vec3 out = new Vec3(Math.cos(a), 0, Math.sin(a));
                add(level, ground.add(out.scale(0.6)).add(0, 0.2, 0), out.scale(0.22).add(0, 0.01, 0), Sprite.SMOKE, i % 3 == 0 ? INK : RED, 0.5f,
                        0.6f, 1.6f, 26 + RNG.nextInt(12));
            }
        }
        // Scorch: long dark lines burnt across the ground from the blast (drawn only; no block is changed).
        for (int i = 0; i < 9; i++) {
            double ang = Math.atan2(d.z, d.x) + gauss(1.4);
            Vec3 a = ground.add(gauss(0.3), 0, gauss(0.3));
            Vec3 b = a.add(Math.cos(ang) * (2 + RNG.nextDouble() * 3), 0, Math.sin(ang) * (2 + RNG.nextDouble() * 3));
            Flashes.darkBeam(a, b, 0.06f, INK, 0.55f, 90, now);
            Flashes.darkBeam(a.add(0, 0.01, 0), b.add(0, 0.01, 0), 0.03f, RED, dim(0.75f), 14, now);
        }
        if (dist < 40) {
            float fall = (float) Math.max(0.3, 1 - dist / 40);
            ScreenEffects.shake(1.1f * fall, 18);
            if (mine) ScreenEffects.fovPunch(0.18f);
        }
    }

    /** Black lightning thrown from {@code from} along {@code dir}: a hard black core, a thin crimson rim, {@code forks} branches. */
    private static void bolt(Vec3 from, Vec3 dir, double length, float width, int forks, long now, int life) {
        Flashes.blackBolt(from, from.add(dir.scale(length)), width, 0.09f, forks, 1f, life, now);
    }

    /** A direction near {@code d}, spread by about {@code spread}. */
    private static Vec3 randomAround(Vec3 d, double spread) {
        Vec3 v = d.add(randomUnit().scale(spread));
        return v.lengthSqr() < 1e-4 ? d : v.normalize();
    }

    /** An in-world flash's strength, dimmed under Reduced Flashes. */
    private static float dim(float alpha) {
        return reducedFlashes() ? alpha * 0.35f : alpha;
    }
}
