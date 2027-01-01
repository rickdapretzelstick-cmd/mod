package dev.rick.jjk.backfire;

import dev.rick.jjk.core.ability.Ability;
import dev.rick.jjk.core.ability.AbilityContext;
import dev.rick.jjk.core.anim.Anim;
import dev.rick.jjk.core.combat.CombatStatus;
import dev.rick.jjk.core.combat.Statuses;
import dev.rick.jjk.core.combat.Targeting;
import dev.rick.jjk.core.fx.Fx;
import dev.rick.jjk.hakari.HakariCombat;
import dev.rick.jjk.miwa.AbsoluteBattoAbility;
import dev.rick.jjk.miwa.MiwaCombat;
import dev.rick.jjk.ryu.RyuCombat;
import dev.rick.jjk.util.Motion;
import dev.rick.jjk.yuta.RikaAbility;
import dev.rick.jjk.yuta.RikaEntity;
import dev.rick.jjk.yuta.YutaCombat;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** How the first awakening goes wrong for five of the six (Yuji's is {@link SukunaOut}). */
final class Backfires {
    private Backfires() {}

    /**
     * Ryu: his strongest blast yet, and three breaths into it the cannon chokes. Smoke comes out of the pompadour where the beam was. He
     * waves it off; he looks up. Then it catches fire, and he runs about slapping at it until it is out (water does it at once), and
     * for a minute he has to go about with it black and smouldering.
     */
    static final class Ryu extends Backfire.Broken {
        private static final int FIRE = 46, CHOKE = 62, CATCH = 124, BURNS = 130, OUT = 74;
        private Vec3 dir = Vec3.ZERO;
        /** When it went out; 0 while it hasn't. */
        private int out;

        Ryu(Ability ability, AbilityContext ctx) {
            super(ability, ctx);
        }

        @Override
        int length() {
            return out > 0 ? out + OUT : CATCH + BURNS + OUT;
        }

        @Override
        String after() {
            return "Not a drop came out right. And your hair...";
        }

        @Override
        void begin() {
            hold(CATCH);
            Anim.play(user, "ryu_eld_charge");
            fx("eld_voice", user.getEyePosition(), user.getLookAngle(), 1f);
            fx("eld_charge", RyuCombat.pompadour(user), user.getLookAngle(), FIRE);
        }

        @Override
        void step() {
            if (age < CATCH || out > 0) still();
            if (age < FIRE) {
                dir = user.getLookAngle().normalize();
                if ((FIRE - age) % 4 == 0) fx("eld_gather", RyuCombat.pompadour(user), dir, age / (float) FIRE);
            }
            if (age == FIRE - Anim.LEAD) Anim.play(user, "ryu_eld_fire");
            if (age >= FIRE && age < CHOKE) {
                int t = age - FIRE;
                // It comes in gulps, each one shorter than the last.
                if (t % 4 == 0) {
                    fx("bf_sputter", RyuCombat.pompadour(user), dir.scale(22 - t * 1.2), 1 - t / 20f);
                    Fx.shake(level, user.position(), 24, 0.6f, 6);
                }
            }
            if (age == CHOKE) {
                Anim.play(user, "bf_ryu_choke");
                // From here on the hair is the clients' to show: smoking, then alight, then burnt.
                fx("bf_hair", RyuCombat.pompadour(user), new Vec3(CATCH - CHOKE, BURNS, Backfire.cfg().burntHairTicks), 1f);
                fx("bf_choke", RyuCombat.pompadour(user), dir, 1f);
            }
            if (age == CATCH) {
                Anim.play(user, "bf_ryu_fire");
                fx("bf_whoomp", RyuCombat.pompadour(user), Vec3.ZERO, 1f);
            }
            if (age > CATCH && out == 0) {
                if ((age - CATCH) % 24 == 12) fx("bf_hot", user.getEyePosition(), Vec3.ZERO, ((age - CATCH) / 24) % 4);
                if (age >= CATCH + BURNS || age > CATCH + 6 && user.isInWaterOrRain()) {
                    out = age;
                    fx("bf_doused", RyuCombat.pompadour(user), new Vec3(user.isInWaterOrRain() ? 1 : 0, 0, 0), 1f);
                    Anim.play(user, "bf_ryu_out");
                }
            }
        }

        /** He can run while it burns. */
        @Override
        public float movementMultiplier() {
            return age >= CATCH && out == 0 ? 1.25f : 0f;
        }

        @Override
        void clean() {
            if (out == 0 && age > CATCH) fx("bf_doused", RyuCombat.pompadour(user), Vec3.ZERO, 0f);
        }

        /** Overheated all the way, instead: that is his. */
        @Override
        void weaken() {
            RyuCombat.setHeat(user, 100f);
        }
    }

    /**
     * Gojo: the blindfold comes off, and for a moment he has all of it. It goes on coming. Every thing there is, at once, from every side,
     * until there is nothing left to see but white; and when it is over he is on his hands and knees.
     */
    static final class Gojo extends Backfire.Broken {
        private static final int REVEAL = 14, OVER = 44, WHITE = 100, KNEES = 116, DOWN = 196;

        Gojo(Ability ability, AbilityContext ctx) {
            super(ability, ctx);
        }

        @Override
        int length() {
            return DOWN;
        }

        @Override
        String after() {
            return "Too much. All of it, all at once.";
        }

        @Override
        void begin() {
            hold(KNEES);
            Anim.play(user, "awaken");
            fx("awaken_start", 1f);
        }

        @Override
        void step() {
            still();
            if (age == REVEAL) {
                caster.enterAwakening();
                fx("awaken", 1f);
                Fx.shake(level, user.position(), 48, 1.1f, 24);
                Fx.flash(level, user.position(), 40, 0xB0D8F0FF, 14);
            }
            if (age == OVER) {
                Anim.play(user, "bf_gojo_over");
                fx("bf_everything", user.getEyePosition(), user.getLookAngle(), WHITE - OVER);
            }
            // The Infinity goes off round him by itself, harder each time: whoever is near is thrown back. It hurts nobody.
            if (age > OVER && age <= WHITE && (age - OVER) % 14 == 0) {
                float k = (age - OVER) / (float) (WHITE - OVER);
                fx("bf_surge", user.position().add(0, 1, 0), Vec3.ZERO, 3 + 6 * k);
                Fx.shake(level, user.position(), 30, 0.4f + 0.6f * k, 12);
                for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, user.getBoundingBox().inflate(3 + 6 * k), e -> Targeting.canTarget(user, e))) {
                    Vec3 away = e.position().subtract(user.position()).multiply(1, 0, 1);
                    Motion.add(e, (away.lengthSqr() < 1e-4 ? HakariCombat.flat(user) : away.normalize()).scale(0.5 + 0.7 * k).add(0, 0.25, 0));
                }
            }
            if (age == WHITE) fx("bf_white", user.getEyePosition(), Vec3.ZERO, DOWN - WHITE);
            if (age == KNEES) {
                shut();
                fx("awaken_end", 1f);
            }
        }
    }

    /**
     * Yuta: he calls her, and she comes, all of her; and looks at him, and doesn't know him. He holds out his hand. She has never liked
     * strangers near Yuta.
     */
    static final class Yuta extends Backfire.Broken {
        private static final int COMES = 22, LOOKS = 62, WHO = 86, ROARS = 126, STRIKES = 152, GONE = 196, END = 236;
        private Vec3 ahead = Vec3.ZERO;

        Yuta(Ability ability, AbilityContext ctx) {
            super(ability, ctx);
        }

        @Override
        int length() {
            return END;
        }

        @Override
        String after() {
            return "She looked straight at you. She didn't know who you were.";
        }

        @Override
        void begin() {
            hold(STRIKES);
            ahead = HakariCombat.flat(user);
            Anim.play(user, "yuta_true_love");
            fx("true_love_start", COMES + 30);
        }

        @Override
        void step() {
            if (age != STRIKES + 1 && age != STRIKES + 2) Motion.set(user, user.onGround() || age < STRIKES ? new Vec3(0, Math.min(0, user.getDeltaMovement().y), 0) : user.getDeltaMovement());
            RikaEntity r = dev.rick.jjk.yuta.YutaState.of(user).rika();
            if (age == COMES) {
                caster.enterAwakening();
                r = YutaCombat.summonRika(user);
                if (r != null) {
                    r.set(RikaEntity.FULL, true);
                    r.set(RikaEntity.PILOTED, false);
                    r.recall();
                    r.setTarget(null);
                    Anim.playOn(r, "rika_true_love");
                }
                fx("true_love_manifest", user.position().add(0, 1.4, 0), Vec3.ZERO, 1f);
                Fx.shake(level, user.position(), 40, 1.0f, 20);
                Fx.flash(level, user.position(), 32, 0x90F76BFF, 10);
            }
            if (r != null && age >= LOOKS && age < GONE) {
                // Round in front of him; and there she turns.
                r.moveTo(user.position().add(ahead.scale(age < STRIKES - 6 ? 4.2 : 3.4)).add(0, 0.1, 0), 0.35, 5);
                r.faceToward(user.position());
            }
            if (age == LOOKS) {
                Anim.play(user, "bf_yuta_reach");
                if (r != null) Anim.playOn(r, "sws_rika_loom");
            }
            if (age == WHO) fx("bf_who", r == null ? user.position() : r.position().add(0, 3, 0), Vec3.ZERO, r == null ? user.getId() : r.getId());
            if (age == ROARS && r != null) {
                Anim.playOn(r, "sws_rika_roar");
                fx("bf_roar", r.position().add(0, 3, 0), ahead.scale(-1), r.getId());
                Fx.shake(level, user.position(), 40, 1.2f, 24);
            }
            // (Its blow is 700 ms in.)
            if (age == STRIKES - 9 && r != null) Anim.playOn(r, "rika_smash", 1.55f);
            if (age == STRIKES) {
                Anim.play(user, "bf_yuta_fell");
                fx("bf_struck", user.position().add(0, 1.1, 0), ahead.scale(-1), 1f);
                Fx.shake(level, user.position(), 30, 1.3f, 14);
                // (It costs him, but not his life.)
                user.setHealth(Math.max(1f, user.getHealth() - user.getMaxHealth() * 0.2f));
                Motion.set(user, ahead.scale(-1.1).add(0, 0.42, 0));
            }
            if (age == GONE) {
                RikaAbility.dismiss(user);
                shut();
            }
        }

        @Override
        void clean() {
            if (age < GONE) RikaAbility.dismiss(user);
        }
    }

    /** Hakari: seven; seven; and he is already in the air. Six. The lights go out. */
    static final class Hakari extends Backfire.Broken {
        private static final int REELS = 34, FIRST = 30, SECOND = 46, THIRD = 100, DARK = 128, END = 34 + 164;

        Hakari(Ability ability, AbilityContext ctx) {
            super(ability, ctx);
        }

        @Override
        int length() {
            return END;
        }

        @Override
        String after() {
            return "One short. ONE.";
        }

        @Override
        void begin() {
            hold(REELS + THIRD);
            Anim.play(user, "idg_sign");
            fx("idg_charge", 1f);
        }

        @Override
        void step() {
            still();
            int t = age - REELS;
            if (t == 0) {
                Anim.play(user, "bf_hakari_short");
                // The clients run the reels: when each of the three stops, and when it all goes dark.
                fx("bf_reels", user.position().add(0, 0.2, 0), new Vec3(FIRST, SECOND, THIRD), DARK);
                fx("idg_rules", 1f);
            }
            if (t == FIRST || t == SECOND) fx("gamble_hit", 1f);
            if (t == SECOND + 6) fx("gamble_riichi", 1f);
            // It clicks on past the seven.
            if (t == THIRD) fx("gamble_hit", 1f);
            if (t == THIRD + 12) fx("gamble_miss", 1f);
            if (t == DARK) fx("bf_lights", END - REELS - DARK);
        }
    }

    /** Miwa: the vow, the wait, the draw. The blade comes halfway and will not come any further, and then it goes home by itself. */
    static final class Miwa extends Backfire.Broken {
        private static final int VOW = 30, DRAW = 44, HOME = DRAW + 59, END = DRAW + 100;

        Miwa(Ability ability, AbilityContext ctx) {
            super(ability, ctx);
        }

        @Override
        int length() {
            return END;
        }

        @Override
        String after() {
            return "It won't come out. It doesn't believe you.";
        }

        @Override
        void begin() {
            hold(HOME);
            MiwaCombat.drawKatana(user);
            Anim.play(user, "miwa_vow");
            fx("miwa_abs_start", user.position().add(0, 0.9, 0), HakariCombat.flat(user), (float) MiwaCombat.cfg().absRadius);
        }

        @Override
        void step() {
            still();
            Vec3 hip = user.position().add(0, 0.9, 0);
            if (age == 20) MiwaCombat.sheathe(user);
            if (age == VOW) Anim.play(user, "miwa_never_wait");
            if (age == DRAW) {
                Anim.play(user, "bf_miwa_stuck");
                fx("bf_draw", hip, HakariCombat.flat(user), 1f);
            }
            // Each pull, and that it holds.
            if (age == DRAW + 8 || age == DRAW + 24 || age == DRAW + 40) {
                fx("bf_stuck", hip, HakariCombat.flat(user), (age - DRAW) / 16);
                Fx.shake(level, user.position(), 12, 0.35f, 6);
            }
            if (age == HOME) {
                fx("bf_home", hip, HakariCombat.flat(user), 1f);
                fx("miwa_abs_end", user.position().add(0, 0.1, 0), HakariCombat.flat(user), 1f);
            }
        }

        /** Her sword stays shut for a while: as after the vow itself. */
        @Override
        void weaken() {
            MiwaCombat.sheathe(user);
            AbsoluteBattoAbility.seal(caster, Backfire.cfg().weakTicks);
        }
    }
}
