package dev.rick.jjk.miwa;

import dev.rick.jjk.core.ability.Ability;
import dev.rick.jjk.core.ability.AbilityContext;
import dev.rick.jjk.util.Motion;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/**
 * A move that spends Absolute Batto Circle's cuts: they are taken the moment it starts, the circle still guards her until
 * it is over, and however it ends (even cut short) the ultimate ends with it.
 */
abstract class AbsoluteSpend extends MiwaMove {
    protected final int cuts;
    /** Whether her ordinary circle stays up after it, inside someone's domain. */
    private final boolean keepsCircle;
    private boolean over;

    AbsoluteSpend(Ability ability, AbilityContext ctx, boolean keepsCircle) {
        super(ability, ctx);
        this.keepsCircle = keepsCircle;
        MiwaState s = MiwaState.of(ctx.user());
        cuts = s.cuts;
        s.spending = true;
    }

    /** The ultimate ends here (once). */
    protected void over() {
        if (over) return;
        over = true;
        AbsoluteBattoAbility.over(caster, keepsCircle);
    }

    @Override
    public void end() {
        over();
    }

    @Override
    public float movementMultiplier() {
        return 0f;
    }

    /** Runs her down on {@code t} for a tick (up or down to them as well). True once they are in the blade's reach. */
    protected boolean chase(LivingEntity t, double speed) {
        Vec3 to = t.position().subtract(user.position());
        double gap = to.horizontalDistance() - 1.6;
        if (gap <= 0.6 && Math.abs(to.y) < 2.5) {
            plant();
            return true;
        }
        Vec3 dir = to.normalize();
        Motion.set(user, dir.scale(Math.min(speed, Math.max(0.3, to.length() - 1.6))));
        face(t);
        return false;
    }

    /** The end of the run: closes what little is left, unless a wall is in the way. True if they are in reach. */
    protected boolean arrive(LivingEntity t) {
        if (user.distanceTo(t) <= 3.2) return true;
        if (!clear(t)) return false;
        Vec3 back = MiwaCombat.toward(t, user);
        MiwaCombat.blink(user, t.position().add(back.scale(1.7)), user.getYRot());
        face(t);
        return true;
    }

    /** Nothing solid between them, at the chest or at the eyes. */
    protected boolean clear(LivingEntity t) {
        Vec3 to = t.getBoundingBox().getCenter();
        for (Vec3 from : new Vec3[] {user.position().add(0, 1.0, 0), user.getEyePosition()}) {
            if (level.clip(new ClipContext(from, to, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, user)).getType() == HitResult.Type.MISS) return true;
        }
        return false;
    }
}
