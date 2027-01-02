package dev.rick.jjk.bearer;

import dev.rick.jjk.core.ability.Casters;
import dev.rick.jjk.core.combat.Combat;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

/** What it has noticed about whoever it is playing with: it does nothing for no reason, and this is where the reasons come from. */
final class Reads {
    /** Just now: they swung; they began a move of theirs. */
    boolean swung, cast;
    /** For how long (ticks) they have been behind their guard, have had their back to it, have been running off, have stood there looking at it, have been
     * busy eating or drinking, have been down on their haunches. */
    int guards, back, runs, stands, eats, crouches;
    /** They are looking its way; and which way they are going. */
    boolean sees;
    Vec3 going = Vec3.ZERO;

    @Nullable private LivingEntity who;
    @Nullable private Object move, technique;
    private boolean swinging;
    private float swing;
    private Vec3 was = Vec3.ZERO;

    void look(FingerBearer it, LivingEntity e) {
        if (e != who) {
            who = e;
            forget();
            was = e.position();
            move = technique = null;
            swinging = e.isSwinging();
            swing = e.getSwingAnimation(1);
        }
        Vec3 to = it.position().subtract(e.position()).multiply(1, 0, 1);
        double far = Math.max(0.01, to.length());
        to = to.scale(1 / far);
        // (A player is moved by their own client: where they were is the only thing to go by.)
        going = going.lerp(e.position().subtract(was).multiply(1, 0, 1), 0.5);
        was = e.position();
        double facing = Vec3.directionFromRotation(0, e.getYHeadRot()).dot(to);
        sees = facing > 0.55;

        var caster = Casters.getOrNull(e);
        Object m = caster == null ? null : caster.melee.current(), t = caster == null ? null : caster.cast();
        swung = m != null && m != move || e.isSwinging() && (!swinging || e.getSwingAnimation(1) < swing);
        cast = t != null && t != technique;
        move = m;
        technique = t;
        swinging = e.isSwinging();
        swing = e.getSwingAnimation(1);

        boolean guard = Combat.state(e).isGuarding() || e.isBlocking(), busy = e.isUsingItem() && !guard, off = going.dot(to) < -0.12;
        guards = guard ? guards + 1 : 0;
        eats = busy ? eats + 1 : 0;
        crouches = e.isCrouching() && !guard ? crouches + 1 : 0;
        runs = off && facing < 0.3 ? runs + 1 : Math.max(0, runs - 2);
        back = facing < -0.15 && runs < 6 ? back + 1 : 0;
        stands = sees && going.length() < 0.05 && m == null && t == null && !guard ? stands + 1 : 0;
    }

    /** It has made its point about all that. */
    void forget() {
        guards = back = runs = stands = eats = crouches = 0;
        swung = cast = false;
    }
}
