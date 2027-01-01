package dev.rick.jjk.backfire;

import dev.rick.jjk.config.JJKConfig;
import dev.rick.jjk.core.ability.Ability;
import dev.rick.jjk.core.ability.AbilityCaster;
import dev.rick.jjk.core.ability.AbilityContext;
import dev.rick.jjk.core.ability.AbilityInstance;
import dev.rick.jjk.core.ability.AbilitySlot;
import dev.rick.jjk.core.anim.Anim;
import dev.rick.jjk.core.combat.CombatStatus;
import dev.rick.jjk.core.combat.Statuses;
import dev.rick.jjk.core.fx.Fx;
import dev.rick.jjk.sanctum.Lessons;
import dev.rick.jjk.util.Motion;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

/**
 * The first awakening goes wrong (docs/AWAKENING_BACKFIRES.md). Whoever presses the Awakening key with a full meter before they have
 * been through their awakening scene gets this instead, once: it starts, and breaks, each fighter's in its own way
 * ({@link Backfires}, {@link SukunaOut}). That failure is what puts their scene's place into the Hush and the trail to it
 * ({@link Trail}); until they have been there the key does nothing more.
 */
public final class Backfire extends Ability {
    public static final String ID = "backfire";
    private static final Backfire INSTANCE = new Backfire();

    private Backfire() {
        super(ID);
    }

    @Override
    public Kind kind() {
        return Kind.INSTANT;
    }

    @Override
    public boolean isTechnique() {
        return false;
    }

    @Override
    public @Nullable AbilityInstance activate(AbilityContext ctx) {
        return null;
    }

    /** The Awakening key of somebody who hasn't learned it yet. Whether that did something. */
    public static boolean press(AbilityCaster caster) {
        if (!(caster.owner instanceof ServerPlayer p) || caster.character() == null || caster.awakening() < caster.maxAwakening()) return false;
        if (!dev.rick.jjk.progression.mastery.Mastery.unlocked(p, caster.character().id + ".awakening") || !Lessons.unready(p, caster.character().id)) return false;
        // (What he is fighting for is this very thing.)
        if (dev.rick.jjk.bearer.Bout.of(p) != null) {
            p.sendOverlayMessage(net.minecraft.network.chat.Component.literal("Somebody in there is laughing at you. Not yet.").withStyle(net.minecraft.ChatFormatting.GRAY));
            return true;
        }
        return start(caster);
    }

    /** Has it go wrong for {@code caster}, whatever they have learned. False if their fighter has nothing that could. */
    public static boolean start(AbilityCaster caster) {
        if (caster.character() == null || caster.isAwakened() || !(caster.owner.level() instanceof ServerLevel level)) return false;
        AbilityContext ctx = new AbilityContext(caster, caster.owner, level, AbilitySlot.ULTIMATE, 0, 0, null);
        Broken b = switch (caster.character().id) {
            case "ryu" -> new Backfires.Ryu(INSTANCE, ctx);
            case "yuji" -> new SukunaOut(INSTANCE, ctx);
            case "gojo" -> new Backfires.Gojo(INSTANCE, ctx);
            case "yuta" -> new Backfires.Yuta(INSTANCE, ctx);
            case "hakari" -> new Backfires.Hakari(INSTANCE, ctx);
            case "miwa" -> new Backfires.Miwa(INSTANCE, ctx);
            default -> null;
        };
        if (b == null) return false;
        caster.begin(b);
        return true;
    }

    static JJKConfig.Backfire cfg() {
        return JJKConfig.get().backfire;
    }

    /** What they all share: nothing stops it, nobody gets a second one, and at its end the power is gone and the kit is weak. */
    abstract static class Broken extends AbilityInstance {
        final String kit;
        private boolean closed;

        Broken(Ability ability, AbilityContext ctx) {
            super(ability, ctx);
            kit = caster.character().id;
        }

        /** Ticks it takes. */
        abstract int length();

        abstract void begin();

        abstract void step();

        /** It is over, or was cut short: whatever is still about has to go. */
        void clean() {}

        /** What is said afterwards. */
        abstract String after();

        @Override
        public final void start() {
            // (Marked first: leaving in the middle of it doesn't get anybody another one.)
            if (user instanceof ServerPlayer p) Lessons.broke(p, kit);
            setPhase(0, length());
            // (Whose view follows it how: client fx/BackfireCamera.)
            fx("bf_start", user.position(), dev.rick.jjk.hakari.HakariCombat.flat(user), java.util.List.of("yuji", "ryu", "gojo", "yuta", "hakari", "miwa").indexOf(kit));
            begin();
        }

        @Override
        public final void tick() {
            if (!user.isAlive() || user.level() != level) {
                finish();
                return;
            }
            step();
            if (age >= length()) finish();
        }

        /** Rooted, and out of reach of everything, for {@code ticks}. */
        void hold(int ticks) {
            Statuses.apply(user, CombatStatus.AWAKENING, ticks);
        }

        void still() {
            Motion.set(user, new Vec3(0, Math.min(0, user.getDeltaMovement().y), 0));
        }

        void fx(String id, Vec3 at, Vec3 dir, float scale) {
            Fx.play(level, id, at, dir, scale, user.getId());
        }

        void fx(String id, float scale) {
            fx(id, user.position().add(0, 1.2, 0), Vec3.ZERO, scale);
        }

        void sound(String name, float volume) {
            fx("sfx:" + name, user.position().add(0, 1.2, 0), Vec3.ZERO, volume);
        }

        /** The power goes. */
        void shut() {
            caster.endAwakening("backfire");
            caster.setAwakening(0);
        }

        @Override
        public final void end() {
            if (closed) return;
            closed = true;
            clean();
            fx("bf_stop", 1f);
            shut();
            Statuses.remove(user, CombatStatus.AWAKENING);
            if (user instanceof ServerPlayer p) Lessons.failed(p, kit, after());
            if (!user.isAlive()) return;
            weaken();
            Anim.releaseHeld(user);
        }

        /** A while without any techniques. */
        void weaken() {
            Statuses.apply(user, CombatStatus.BURNOUT, cfg().weakTicks);
        }

        @Override
        public boolean uninterruptible() {
            return true;
        }

        @Override
        public boolean longAction() {
            return true;
        }

        @Override
        public float movementMultiplier() {
            return 0f;
        }
    }
}
