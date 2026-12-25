package dev.rick.jjk.miwa;

import dev.rick.jjk.config.JJKConfig;
import dev.rick.jjk.core.ability.Ability;
import dev.rick.jjk.core.ability.AbilityCaster;
import dev.rick.jjk.core.ability.AbilityContext;
import dev.rick.jjk.core.ability.AbilityInstance;
import dev.rick.jjk.core.ability.AbilitySlot;
import dev.rick.jjk.core.ability.Casters;
import dev.rick.jjk.core.anim.Anim;
import dev.rick.jjk.core.combat.Combat;
import dev.rick.jjk.core.combat.CombatStatus;
import dev.rick.jjk.core.combat.Statuses;
import dev.rick.jjk.core.fx.Fx;
import dev.rick.jjk.hakari.HakariCombat;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import java.util.HashSet;
import java.util.Set;

/**
 * 2 · New Shadow Style: Batto Circle, her Simple Domain. One technique under two names: the drawing stance and the small
 * domain it spreads around her are the same thing. Pressed, she plants her feet, sinks, sets her hand on the hilt and the
 * other on the scabbard, and the circle is etched on the ground round her. While it is up:
 * <ul>
 *   <li>1, 3 and 4 are their draw-cut forms (Perfect Draw, Rising Moon, Batto Rush: {@link MiwaCharacter#BATTO}), R is
 *       the parry; M1 is still her katana chain;</li>
 *   <li>she can't walk, jump or dash in it (a dash leaves it), and everything goes dark for her but what moves (client
 *       render/BattoDark); it reads who crosses into it: whoever came
 *       in within {@code perfectWindow} ticks makes a Perfect Draw on them a true one;</li>
 *   <li>as a Simple Domain nothing an enemy domain does reaches her ({@link dev.rick.jjk.core.domain.DomainWards}, {@link
 *       MiwaDefenses.SimpleDomain}). Holding that off is paid for by a part-filled Awakening meter, and the circle's own time
 *       stands still while it is; with none (or a full one, saved for G) its time burns {@code wardBurn} times as fast;</li>
 *   <li>it ends when she presses 2 again, after {@code battoMaxTicks}, when she is stunned, or when she draws out of it (1, 3 or 4). Its cooldown starts when it ends, however it ends.</li>
 * </ul>
 * The state lives in {@link MiwaState} (server) and the synced {@link CombatStatus#BATTO} status (clients: the circle,
 * her stance idle and walk, the HUD's moveset).
 */
public final class BattoCircleAbility extends Ability {
    public static final String ID = "batto_circle";

    public BattoCircleAbility() {
        super(ID);
    }

    @Override
    public Kind kind() {
        return Kind.INSTANT;
    }

    /** Its cooldown is started when the stance ends ({@link #end}), not on the press. */
    @Override
    public int cooldown(AbilityCaster caster) {
        return 0;
    }

    @Override
    public @Nullable String checkActivation(AbilityContext ctx) {
        return active(ctx.user()) ? "already_active" : null;
    }

    @Override
    public @Nullable AbilityInstance activate(AbilityContext ctx) {
        return new Enter(this, ctx);
    }

    /** Whether the stance is up. */
    public static boolean active(LivingEntity user) {
        return MiwaState.of(user).batto;
    }

    /** The plant: a short cast; the stance (and its moveset) is up from its first tick. */
    public static final class Enter extends AbilityInstance {
        Enter(Ability ability, AbilityContext ctx) {
            super(ability, ctx);
        }

        @Override
        public void start() {
            JJKConfig.Miwa cfg = MiwaCombat.cfg();
            MiwaState s = MiwaState.of(user);
            long now = level.getGameTime();
            // Iai: the sword goes home before the stance (whatever was drawn is sheathed with the plant).
            MiwaCombat.sheathe(user);
            s.batto = true;
            s.battoSince = now;
            s.battoUntil = now + cfg.battoEnterTicks + cfg.battoMaxTicks;
            s.enteredAt.clear();
            // Whoever already stands inside when she plants her feet didn't cross in: no true Perfect Draw on them.
            s.inside = ids(MiwaCombat.inCircle(user, cfg.battoRadius, cfg.circleBelow, cfg.circleAbove));
            Statuses.apply(user, CombatStatus.BATTO, 20);
            Anim.play(user, "miwa_batto_enter");
            setPhase(0, cfg.battoEnterTicks);
            Fx.play(level, "miwa_batto_start", user.position().add(0, 0.9, 0), HakariCombat.flat(user), (float) cfg.battoRadius, user.getId());
            caster.markDirty();
        }

        @Override
        public void tick() {
            Motion.plant(user);
            if (age >= MiwaCombat.cfg().battoEnterTicks) finish();
        }

        @Override
        public float movementMultiplier() {
            return 0f;
        }
    }

    private static Set<Integer> ids(java.util.List<LivingEntity> es) {
        Set<Integer> out = new HashSet<>();
        for (LivingEntity e : es) out.add(e.getId());
        return out;
    }

    /** The enemy domain pressing on her circle right now (an active one), if any. */
    @Nullable
    private static dev.rick.jjk.core.domain.DomainInstance pressing(LivingEntity user) {
        var d = AbsoluteBattoAbility.domain(user);
        return d != null && d.phase() == dev.rick.jjk.core.domain.DomainInstance.Phase.ACTIVE ? d : null;
    }

    /**
     * Each tick while the stance is up (MiwaCharacter#tick): what holding a domain off costs, the end conditions, the status the clients read,
     * and who crossed in.
     */
    static void tick(AbilityCaster caster) {
        LivingEntity user = caster.owner;
        MiwaState s = MiwaState.of(user);
        if (!s.batto || !(user.level() instanceof ServerLevel level)) return;
        JJKConfig.Miwa cfg = MiwaCombat.cfg();
        long now = level.getGameTime();
        if (!user.isAlive()) {
            end(caster, "death");
            return;
        }
        if (Combat.actionsLocked(user)) {
            end(caster, "stunned");
            return;
        }
        if (s.absolute) {
            AbsoluteBattoAbility.tick(caster, level);
            return;
        }
        boolean pressed = pressing(user) != null;
        if (pressed) {
            float meter = caster.awakening(), full = caster.maxAwakening();
            if (meter > 0 && meter < full) {
                caster.setAwakening(meter - full / Math.max(1, cfg.wardMeterTicks));
                s.meterPaidAt = now;
                s.battoUntil++;
            } else {
                s.battoUntil -= cfg.wardBurn - 1;
            }
            if (now % 10 == 0) Fx.play(level, "miwa_simple_domain", user.position().add(0, 0.2, 0), Vec3.ZERO, 0.6f, user.getId());
        }
        if (now >= s.battoUntil) {
            // A draw-cut already under way finishes first (never cut off mid-swing); then the stance lapses.
            boolean mid = caster.cast() instanceof MiwaMove && now < s.battoUntil + 40;
            if (!mid) {
                if (pressed) Fx.play(level, "miwa_circle_break", user.position().add(0, 0.2, 0), Vec3.ZERO, 1f, user.getId());
                end(caster, pressed ? "broken" : "expired");
                return;
            }
        }
        Statuses.apply(user, CombatStatus.BATTO, 10);
        Set<Integer> nowInside = ids(MiwaCombat.inCircle(user, cfg.battoRadius, cfg.circleBelow, cfg.circleAbove));
        for (int id : nowInside) {
            if (s.inside.contains(id)) continue;
            s.enteredAt.put(id, now);
            var e = level.getEntity(id);
            if (e instanceof LivingEntity le) {
                // The circle answers whoever crosses it: a tick and a ripple where they came in (the timing to draw on).
                Vec3 dir = MiwaCombat.toward(user, le);
                Fx.play(level, "miwa_cross", user.position().add(dir.scale(cfg.battoRadius)), dir, (float) cfg.battoRadius, user.getId());
            }
        }
        s.enteredAt.keySet().removeIf(id -> !nowInside.contains(id) && now - s.enteredAt.get(id) > cfg.perfectWindow);
        s.inside = nowInside;
    }

    /** Ends the stance (however it ends): the moveset turns back, the cooldown starts. */
    public static void end(AbilityCaster caster, String reason) {
        LivingEntity user = caster.owner;
        MiwaState s = MiwaState.of(user);
        if (!s.batto) return;
        if (s.absolute) AbsoluteBattoAbility.clear(user);
        s.batto = false;
        s.parryUntil = -1;
        s.inside.clear();
        s.enteredAt.clear();
        Statuses.remove(user, CombatStatus.BATTO);
        caster.startCooldown(AbilitySlot.SKILL_2, MiwaCharacter.BASE, MiwaCombat.cfg().battoCooldown);
        caster.markDirty();
        if (user.level() instanceof ServerLevel level) {
            Fx.play(level, "miwa_batto_end", user.position().add(0, 0.9, 0), HakariCombat.flat(user), "manual".equals(reason) ? 1f : 0f, user.getId());
            // Leaving it by choice: she rises out of the stance (a move or a stun has its own pose).
            if ("manual".equals(reason) && caster.cast() == null) Anim.play(user, "miwa_batto_exit");
        }
    }

    /** The stance's caster, if any. */
    @Nullable
    static AbilityCaster casterOf(LivingEntity user) {
        return Casters.getOrNull(user);
    }

    /** A small helper so the plant reads like the moves' (falling still falls). */
    private static final class Motion {
        static void plant(LivingEntity user) {
            dev.rick.jjk.util.Motion.set(user, new Vec3(0, Math.min(0, user.getDeltaMovement().y), 0));
        }
    }
}
