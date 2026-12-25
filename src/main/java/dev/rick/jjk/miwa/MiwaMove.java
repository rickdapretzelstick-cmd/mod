package dev.rick.jjk.miwa;

import dev.rick.jjk.core.ability.Ability;
import dev.rick.jjk.core.ability.AbilityContext;
import dev.rick.jjk.core.ability.AbilityInstance;
import dev.rick.jjk.core.combat.Hit;
import dev.rick.jjk.core.combat.HitResult;
import dev.rick.jjk.core.fx.Fx;
import dev.rick.jjk.core.hitbox.HitShape;
import dev.rick.jjk.core.hitbox.HitboxQuery;
import dev.rick.jjk.hakari.HakariCombat;
import dev.rick.jjk.util.Motion;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Function;

/**
 * What every one of Miwa's moves shares: cuts with their own hitbox, each cut striking each target at most once (a
 * multi-cut move tracks who each cut has struck, never one set for the whole move), and whether anything connected, so
 * the presentation that should only follow a landed blow (the camera, the impact frame) is keyed to a hit the server
 * actually resolved ({@link HitResult#connected()}), never to the press.
 */
public abstract class MiwaMove extends AbilityInstance {
    /** Who the current cut has struck (cleared by {@link #nextCut()}). */
    private final Set<Integer> struck = new HashSet<>();
    /** Whether any cut of this move has connected (hit or broke a guard). */
    protected boolean landed;
    /** Who the move has connected with, in order (the first is the one its follow-through goes after). */
    protected final List<LivingEntity> connectedWith = new ArrayList<>();

    protected MiwaMove(Ability ability, AbilityContext ctx) {
        super(ability, ctx);
    }

    /** A new cut: everyone may be struck again (once). */
    protected void nextCut() {
        struck.clear();
    }

    /** Her facing, flat. */
    protected Vec3 facing() {
        return HakariCombat.flat(user);
    }

    /**
     * A horizontal cut in front of her: a box {@code reach} deep and {@code width} wide from just behind her centre,
     * covering her own height and a little more (a cut at the waist still catches someone crouched or a step up).
     */
    protected HitShape sweep(double reach, double width) {
        Vec3 f = facing();
        return HitShape.orientedBox(user.position().add(0, 1.0, 0).subtract(f.scale(0.4)), f, reach + 0.4, width, 2.8);
    }

    /** A rising cut: deeper upward than a sweep (it reaches someone above her). */
    protected HitShape rising(double reach, double width) {
        Vec3 f = facing();
        return HitShape.orientedBox(user.position().add(0, 1.6, 0).subtract(f.scale(0.3)), f, reach + 0.3, width, 4.0);
    }

    /** A thrust: narrow, along her facing. */
    protected HitShape thrust(double reach) {
        Vec3 f = facing();
        Vec3 from = user.position().add(0, 1.1, 0);
        return HitShape.capsule(from, from.add(f.scale(reach)), 0.55);
    }

    /**
     * Strikes everyone in {@code shape} this cut hasn't struck yet (line of sight from her eyes; never herself). Returns
     * every resolved hit, connected or not (blocked, parried, dodged).
     */
    protected List<HitResult> cut(HitShape shape, Function<LivingEntity, Hit.Builder> blow) {
        return cut(shape, blow, t -> true);
    }

    /** As {@link #cut(HitShape, Function)}, only of those {@code among} lets through. */
    protected List<HitResult> cut(HitShape shape, Function<LivingEntity, Hit.Builder> blow, java.util.function.Predicate<LivingEntity> among) {
        List<HitResult> out = new ArrayList<>();
        for (LivingEntity t : HitboxQuery.targets(user, shape, 0.15, true)) {
            if (t == user || !among.test(t) || !MiwaCombat.canTarget(user, t) || !struck.add(t.getId())) continue;
            HitResult r = HakariCombat.hit(blow.apply(t).build(), t);
            out.add(r);
            if (r.connected()) {
                landed = true;
                if (!connectedWith.contains(t)) connectedWith.add(t);
            }
        }
        return out;
    }

    /** Strikes one target (the move's chosen one) if this cut hasn't yet, and if it is still in reach. */
    @Nullable
    protected HitResult cutOne(LivingEntity t, double reach, Function<LivingEntity, Hit.Builder> blow) {
        if (!MiwaCombat.canTarget(user, t) || t.distanceTo(user) > reach + t.getBbWidth() || !struck.add(t.getId())) return null;
        HitResult r = HakariCombat.hit(blow.apply(t).build(), t);
        if (r.connected()) {
            landed = true;
            if (!connectedWith.contains(t)) connectedWith.add(t);
        }
        return r;
    }

    /** Whether any of these connected. */
    protected static boolean anyConnected(List<HitResult> rs) {
        for (HitResult r : rs) if (r.connected()) return true;
        return false;
    }

    /** Holds her where she is (falling still falls): planted for a cut. */
    protected void plant() {
        Motion.set(user, new Vec3(0, Math.min(0, user.getDeltaMovement().y), 0));
    }

    /** Drives her along {@code dir} at {@code speed} blocks a tick (walls stop her; she keeps her footing). */
    protected void drive(Vec3 dir, double speed) {
        HakariCombat.drive(user, dir, speed);
    }

    /** Turns her to face a point. */
    protected void face(LivingEntity t) {
        HakariCombat.faceTowards(user, t.getBoundingBox().getCenter());
    }

    /** Whether {@code t} can still be followed and struck (alive, here, a valid target). */
    protected boolean valid(@Nullable LivingEntity t) {
        return t != null && !t.isRemoved() && t.level() == user.level() && MiwaCombat.canTarget(user, t);
    }

    /** A client effect on her (its id is how MiwaFx tells the moves apart). */
    protected void fx(String id, Vec3 at, Vec3 dir, float scale) {
        Fx.play(level, id, at, dir, scale, user.getId());
    }

    /** Noto: the sword slides home, with its click. */
    protected void noto() {
        if (!dev.rick.jjk.core.combat.Combat.has(user, dev.rick.jjk.core.combat.CombatStatus.KATANA)) return;
        MiwaCombat.sheathe(user);
        fx("miwa_sheath", user.position().add(0, 0.9, 0), facing(), 1f);
    }

    /** Flat direction from her to {@code t} (her facing if none). */
    protected Vec3 toward(@Nullable LivingEntity t) {
        return t == null ? facing() : MiwaCombat.toward(user, t);
    }

    /** The move's first connected target, if it is still there to follow. */
    @Nullable
    protected LivingEntity firstConnected() {
        for (LivingEntity t : connectedWith) if (t.isAlive() && !t.isRemoved()) return t;
        return null;
    }
}
