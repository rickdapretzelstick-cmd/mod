package dev.rick.jjk.core.ability.common;

import dev.rick.jjk.config.JJKConfig;
import dev.rick.jjk.core.ability.Ability;
import dev.rick.jjk.core.ability.AbilityContext;
import dev.rick.jjk.core.ability.AbilityInstance;
import dev.rick.jjk.core.anim.Anim;
import dev.rick.jjk.core.combat.Combat;
import org.jetbrains.annotations.Nullable;

/** Hold to guard. See {@link GuardDefense} for what guarding does to incoming attacks. */
public class GuardAbility extends Ability {
    public GuardAbility() {
        super("guard");
    }

    @Override
    public Kind kind() {
        return Kind.HOLD;
    }

    @Override
    public boolean isTechnique() {
        return false;
    }

    /** The guard's pose clip for this user. */
    protected String anim(net.minecraft.world.entity.LivingEntity user) {
        return clip(user);
    }

    /** Everyone blocks in their own way (tools/gen_guard_anims.py); each clip has a {@code _parry_l} and {@code _parry_r}. */
    public static String clip(net.minecraft.world.entity.LivingEntity user) {
        // Gojo doesn't need to block (JJS): Infinity lets him just float there at ease.
        var character = dev.rick.jjk.core.ability.Casters.get(user).character();
        if (character != null && dev.rick.jjk.gojo.GojoCharacter.ID.equals(character.id)) return "guard_gojo";
        // Swordsmanship: with the katana out, Yuta blocks with the blade.
        if (character != null && dev.rick.jjk.yuta.YutaCharacter.ID.equals(character.id)
                && Combat.has(user, dev.rick.jjk.core.combat.CombatStatus.KATANA)) return "yuta_guard_katana";
        if (character == null) return "guard";
        if (dev.rick.jjk.yuta.YutaCharacter.ID.equals(character.id)) return "guard_yuta";
        if (dev.rick.jjk.miwa.MiwaCharacter.ID.equals(character.id)) return "miwa_guard";
        if (dev.rick.jjk.hakari.HakariCharacter.ID.equals(character.id)) return "guard_hakari";
        if (dev.rick.jjk.ryu.RyuCharacter.ID.equals(character.id)) return "guard_ryu";
        if (dev.rick.jjk.yuji.YujiCharacter.ID.equals(character.id)) {
            return Combat.has(user, dev.rick.jjk.core.combat.CombatStatus.SUKUNA) ? "guard_sukuna" : "guard_yuji";
        }
        return "guard";
    }

    /** As the guard goes up (a weapon's own guard settles what it was doing first). */
    protected void onGuard(net.minecraft.world.entity.LivingEntity user) {}

    @Override
    public @Nullable AbilityInstance activate(AbilityContext ctx) {
        return new Raised(ctx);
    }

    /** The guard while it is up. */
    public final class Raised extends AbilityInstance {
        /** The clip it is held in. */
        public String clip = "";

        private Raised(AbilityContext ctx) {
            super(GuardAbility.this, ctx);
        }

        @Override
        public void start() {
            Combat.state(user).startGuard(level.getGameTime());
            onGuard(user);
            clip = anim(user);
            if (clip.equals("miwa_guard")) dev.rick.jjk.miwa.MiwaCombat.guardUp(user);
            Anim.play(user, clip);
        }

        @Override
        public void tick() {
            if (!held || !Combat.state(user).isGuarding()) finish();
            else if (clip.equals("miwa_guard")) dev.rick.jjk.miwa.MiwaCombat.drawKatana(user);
        }

        @Override
        public void end() {
            Combat.state(user).stopGuard();
            Anim.stop(user);
            if (clip.equals("miwa_guard")) dev.rick.jjk.miwa.MiwaCombat.guardDown(user);
        }

        @Override
        public float movementMultiplier() {
            return JJKConfig.get().guard.guardMoveSpeed;
        }
    }
}
