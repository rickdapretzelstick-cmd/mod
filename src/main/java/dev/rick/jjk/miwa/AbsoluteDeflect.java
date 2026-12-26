package dev.rick.jjk.miwa;

import dev.rick.jjk.config.JJKConfig;
import dev.rick.jjk.core.ability.Ability;
import dev.rick.jjk.core.ability.AbilityCaster;
import dev.rick.jjk.core.ability.AbilityContext;
import dev.rick.jjk.core.ability.AbilityInstance;
import dev.rick.jjk.core.ability.Casters;
import dev.rick.jjk.core.anim.Anim;
import dev.rick.jjk.core.clash.BeamClashManager;
import dev.rick.jjk.core.clash.BeamStops;
import dev.rick.jjk.core.clash.ClashBeam;
import dev.rick.jjk.core.clash.ClashCommon;
import dev.rick.jjk.core.combat.AttackTag;
import dev.rick.jjk.core.combat.Hit;
import dev.rick.jjk.core.combat.HitResult;
import dev.rick.jjk.core.combat.Knockback;
import dev.rick.jjk.core.fx.Fx;
import dev.rick.jjk.core.hitbox.HitShape;
import dev.rick.jjk.core.hitbox.HitboxQuery;
import dev.rick.jjk.entity.HollowPurpleEntity;
import dev.rick.jjk.hakari.HakariCombat;
import dev.rick.jjk.registry.ModDamageTypes;
import dev.rick.jjk.util.Destruction;
import dev.rick.jjk.yuta.TrueLoveBeamProfile;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * An ultimate beam caught on the flat of her blade. The beam stops at her; what leaves the blade goes where a mirror held at
 * that angle would send it: square to the beam, straight back; tilted by t, turned by 2t. Her movement keys tilt it (left
 * and right, forward for up, back for down) and it stays where she leaves it. A beam streams on while she steers; Hollow
 * Purple is held and thrown when she lets it go (G) or can't hold it any longer. Twice as strong as it came. Then she
 * goes back to waiting.
 */
public final class AbsoluteDeflect extends AbsoluteSpend {
    static final String ID = "absolute_deflect";
    /** Ticks from the catch to the beam leaving the blade. */
    static final int CATCH = 4;
    private static final int RECOVER = 14;

    private final LivingEntity attacker;
    private final String kind;
    private final float base;
    @Nullable private final HollowPurpleEntity ball;
    @Nullable private ClashBeam beam;
    /** Where it meets the blade, and the way straight back up the beam (a unit vector). */
    private Vec3 blade = Vec3.ZERO, back = Vec3.ZERO;
    private final Vec3 cameFrom;
    /** The blade's tilt off square, degrees: to her right, and up. */
    private float right, up;
    /** How fast the tilt is changing: it swings into a turn and settles out of it. */
    private float turnRight, turnUp;
    private Vec3 out = Vec3.ZERO;
    private double front;
    /** As wide and as long as the beam that hit her. */
    private double half, range;
    private final List<BlockPos> carve = new ArrayList<>();
    private final List<Double> carveAt = new ArrayList<>();
    private int carved;
    @Nullable private Vec3 dugAlong;
    private int thrownAt = -1;
    /** What each one has taken from it, and when they are due more. */
    private final Map<LivingEntity, Float> dealt = new HashMap<>();
    private final Map<LivingEntity, Integer> due = new HashMap<>();

    AbsoluteDeflect(Ability ability, AbilityContext ctx, LivingEntity attacker, String kind, float damage, Vec3 cameFrom, @Nullable HollowPurpleEntity ball) {
        super(ability, ctx);
        this.attacker = attacker;
        this.kind = kind;
        this.base = damage;
        this.cameFrom = cameFrom;
        this.ball = ball;
    }

    /** The beam's own caster's cast, or the one the clash manager knows of (the rifle's is no cast). */
    @Nullable
    private static ClashBeam beamOf(LivingEntity attacker) {
        AbilityCaster c = Casters.getOrNull(attacker);
        if (c != null) {
            if (c.cast() instanceof ClashBeam b) return b;
            for (AbilityInstance o : c.overlays()) if (o instanceof ClashBeam b && !o.isFinished()) return b;
        }
        return BeamClashManager.liveOf(attacker);
    }

    @Override
    public void start() {
        beam = ball == null ? beamOf(attacker) : null;
        half = beam != null ? beam.beamHalf() : MiwaCombat.cfg().deflectRadius;
        range = beam != null ? beam.beamRange() : MiwaCombat.cfg().deflectRange;
        Vec3 chest = user.position().add(0, 1.25, 0);
        Vec3 in = beam != null ? beam.beamDir() : ball != null && ball.getDeltaMovement().lengthSqr() > 1e-6 ? ball.getDeltaMovement() : chest.subtract(cameFrom);
        back = in.lengthSqr() < 1e-6 ? facing() : in.normalize().scale(-1);
        // The beam is wider than she is: whichever part of it the blade meets, square to it means back at whoever fired it.
        Vec3 home = attacker.getBoundingBox().getCenter().subtract(chest);
        if (home.lengthSqr() > 1e-4 && home.normalize().dot(back) > Math.cos(Math.toRadians(20))) back = home.normalize();
        ClashCommon.face(user, user.getEyePosition().add(back.scale(8)));
        Vec3 flat = new Vec3(back.x, 0, back.z);
        blade = chest.add((flat.lengthSqr() < 1e-4 ? facing() : flat.normalize()).scale(0.9));
        out = back;
        MiwaCombat.drawKatana(user);
        Anim.play(user, "miwa_deflect_catch");
        setPhase(0, MiwaCombat.cfg().deflectTicks);
        fx("miwa_deflect", blade, back, kindScale());
        stopBeam();
    }

    /** The look the clients give it: 0 pink, 1 blue, 2 purple, 3 the rifle's. */
    private float kindScale() {
        return switch (kind) {
            case "every_last_drop" -> 1f;
            case "hollow_purple" -> 2f;
            case "cursed_rifle_beam" -> 3f;
            default -> 0f;
        };
    }

    /** Pressed G: let go of it now. */
    void letGo() {
        if (thrownAt < 0 && age >= CATCH) thrownAt = age + 1;
    }

    /** (Tests.) */
    Vec3 direction() {
        return out;
    }

    private void stopBeam() {
        if (beam == null) return;
        double along = Math.max(1, blade.subtract(beam.beamOrigin()).dot(beam.beamDir()));
        BeamStops.stop(attacker, along, 2);
        if (age % 4 == 0) Fx.play(level, "miwa_beam_stop", blade, Vec3.ZERO, (float) along, attacker.getId());
    }

    @Override
    public void tick() {
        JJKConfig.Miwa cfg = MiwaCombat.cfg();
        plant();
        if (thrownAt >= 0) {
            if (age == thrownAt) letFly(cfg);
            if (age == thrownAt + RECOVER) noto();
            if (age >= thrownAt + RECOVER + 4) finish();
            return;
        }
        steer(cfg);
        stopBeam();
        if (ball != null) {
            if (ball.isRemoved()) thrownAt = age + 1;
            else ball.hold(blade.add(back.scale(ball.radius() + 0.3)), 3);
        } else if (age >= CATCH) {
            stream(cfg);
        }
        fx("miwa_deflect_aim", blade, out, ball != null ? 0f : 1f);
        fx("miwa_deflect_tilt", blade, new Vec3(right, up, half), kindScale());
        boolean spent = beam != null && !beam.beamLive() && age >= CATCH + 8;
        if (thrownAt < 0 && (age >= cfg.deflectTicks || spent)) thrownAt = age + 1;
    }

    /** Tilts the blade by her keys, and works out where that sends the beam. */
    private void steer(JJKConfig.Miwa cfg) {
        float x = 0, y = 0;
        float[] test = MiwaState.of(user).steer;
        if (test != null) {
            x = test[0];
            y = test[1];
        } else if (user instanceof ServerPlayer p) {
            var in = p.getLastClientInput();
            x = (in.right() ? 1 : 0) - (in.left() ? 1 : 0);
            y = (in.forward() ? 1 : 0) - (in.backward() ? 1 : 0);
        }
        float rate = cfg.deflectRate * (kind.equals("every_last_drop") || ball != null ? 0.7f : kind.equals("true_love_beam") ? 0.8f : 1f);
        turnRight += (x * rate - turnRight) * 0.35f;
        turnUp += (y * rate - turnUp) * 0.35f;
        right += turnRight;
        up += turnUp;
        float tilt = (float) Math.sqrt(right * right + up * up);
        if (tilt > cfg.deflectTilt) {
            right *= cfg.deflectTilt / tilt;
            up *= cfg.deflectTilt / tilt;
        }
        out = mirror(back, right, up);
    }

    /**
     * Where a beam coming down {@code -back} leaves a mirror whose face is tilted {@code right} and {@code up} degrees off square:
     * r = d - 2(d.n)n. Never down into the ground at her feet (unless that is where it came from).
     */
    public static Vec3 mirror(Vec3 back, float right, float up) {
        Vec3 flat = new Vec3(back.x, 0, back.z);
        flat = flat.lengthSqr() < 1e-6 ? new Vec3(0, 0, 1) : flat.normalize();
        Vec3 side = new Vec3(-flat.z, 0, flat.x);
        Vec3 over = side.cross(back).normalize();
        double tilt = Math.toRadians(Math.sqrt(right * right + up * up));
        Vec3 n = back;
        if (tilt > 1e-5) {
            Vec3 lean = side.scale(right).add(over.scale(up)).normalize();
            n = back.scale(Math.cos(tilt)).add(lean.scale(Math.sin(tilt)));
        }
        Vec3 d = back.scale(-1);
        Vec3 r = d.subtract(n.scale(2 * d.dot(n)));
        double low = Math.min(-0.25, back.y);
        if (r.y < low) {
            Vec3 h = new Vec3(r.x, 0, r.z);
            double keep = Math.sqrt(1 - low * low);
            r = (h.lengthSqr() < 1e-6 ? flat : h.normalize()).scale(keep).add(0, low, 0);
        }
        return r.normalize();
    }

    /** A tick of the turned beam: it bores into whatever it meets, and strikes everyone along it. */
    private void stream(JJKConfig.Miwa cfg) {
        front = Math.min(range, front + range / 3);
        dig(cfg);
        fx("miwa_deflect_beam", blade, out.scale(front), kindScale());
        for (LivingEntity t : HitboxQuery.targets(user, HitShape.capsule(blade, blade.add(out.scale(front)), half * 1.5), 0.15, false)) {
            if (!inside(t)) continue;
            if (t == user || !MiwaCombat.canTarget(user, t) || age < due.getOrDefault(t, -1)) continue;
            due.put(t, age + cfg.deflectHitEvery);
            float full = base * cfg.deflectStrength;
            float had = dealt.getOrDefault(t, 0f);
            float dmg = Math.min(dealt.containsKey(t) ? full * cfg.deflectTickShare : full, dev.rick.jjk.core.combat.Duel.max(user, t) * cfg.absCap - had);
            if (dmg <= 0.05f) continue;
            HitResult r = HakariCombat.hit(blow(dmg).build(), t);
            dealt.put(t, had + (r.connected() ? dmg : 0f));
        }
    }

    /** Inside the square, exactly as it is drawn, and as wide as it was before she turned it. */
    private boolean inside(LivingEntity e) {
        double body = e.getBbWidth() / 2 + 0.15;
        for (Vec3 p : new Vec3[] {e.position().add(0, 0.2, 0), e.getBoundingBox().getCenter(), e.getEyePosition()}) {
            if (TrueLoveBeamProfile.contains(blade, out, front, half, 1f, p, body)) return true;
        }
        return false;
    }

    /** It tears the same square tunnel wherever it is turned, nearest first, a budget of blocks a tick. */
    private void dig(JJKConfig.Miwa cfg) {
        if (!out.equals(dugAlong)) {
            carve.clear();
            carveAt.clear();
            carved = 0;
            dugAlong = out;
            TrueLoveBeamProfile.carve(blade, out, range, half, JJKConfig.get().yuta.beamCarveEdge, carve, carveAt);
        }
        int budget = 70;
        while (carved < carve.size() && budget > 0 && carveAt.get(carved) <= front && !Destruction.budgetExhausted(level)) {
            BlockPos p = carve.get(carved++);
            if (!level.getBlockState(p).isAir() && Destruction.destroy(level, p, 60f, user, ID)) budget--;
        }
    }

    private Hit.Builder blow(float damage) {
        return Hit.builder(user, ID).type(ModDamageTypes.TECHNIQUE).damage(damage).origin(blade)
                .tag(AttackTag.PROJECTILE, AttackTag.TECHNIQUE, AttackTag.UNBLOCKABLE, AttackTag.OTG)
                .knockback(Knockback.set(out.scale(1.1).add(0, 0.3, 0))).hitstun(MiwaCombat.cfg().deflectHitEvery + 6).noComboScaling().fx("miwa_abs_hit", 1.4f);
    }

    /** The end of it: Purple is thrown on, or the beam is shoved off the blade and spent. */
    private void letFly(JJKConfig.Miwa cfg) {
        Anim.play(user, "miwa_deflect_throw");
        fx("miwa_deflect_throw", blade, out, kindScale());
        if (ball != null && !ball.isRemoved()) {
            ball.setPos(blade.add(out.scale(ball.radius() + 0.5)));
            ball.sendBack(user, out, base * cfg.deflectStrength, cfg.absCap);
        }
        spendBeam();
    }

    private void spendBeam() {
        BeamStops.clear(attacker);
        if (beam != null && beam.beamLive()) beam.leaveClash(false, 0);
        beam = null;
    }

    @Override
    public void end() {
        // Cut short with it still on the blade (she died, or left): the beam is spent all the same.
        spendBeam();
        fx("miwa_deflect_end", blade, out, 1f);
        // (The last of it may still be on its way.)
        MiwaState.of(user).sentBackUntil = Math.max(MiwaState.of(user).sentBackUntil, level.getGameTime() + 20);
        super.end();
    }
}
