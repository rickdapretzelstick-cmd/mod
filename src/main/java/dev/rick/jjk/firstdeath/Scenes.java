package dev.rick.jjk.firstdeath;

import dev.rick.jjk.config.JJKConfig;
import dev.rick.jjk.core.anim.Anim;
import dev.rick.jjk.core.combat.Hit;
import dev.rick.jjk.core.combat.HitResult;
import dev.rick.jjk.core.fx.BlackFlash;
import dev.rick.jjk.core.fx.Fx;
import dev.rick.jjk.miwa.MiwaCombat;
import dev.rick.jjk.ryu.RyuCombat;
import dev.rick.jjk.util.Crater;
import dev.rick.jjk.util.Destruction;
import dev.rick.jjk.util.Motion;
import dev.rick.jjk.yuta.RikaEntity;
import dev.rick.jjk.yuta.TrueLoveBeamProfile;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

/**
 * The six scenes' beats on the server (docs/AWAKENING_SCENES.md): which clip and effect on which tick, what breaks, and when
 * the attacker falls. Where the two stand is {@link Staging}'s; the cameras and the dark are the client's own.
 */
final class Scenes {
    /** What the ground and walls a scene breaks are recorded as (they repair themselves). */
    static final String SOURCE = "first_death";

    private Scenes() {}

    static final class Play {
        final FirstDeath.Pocket p;
        final ServerPlayer hero;
        final ServerLevel level;
        final Staging s;
        private boolean settled;
        @Nullable private RikaEntity rika;
        private final List<Integer> cracks = new ArrayList<>();
        private List<BlockPos> carve = List.of();
        private List<Double> carveAt = List.of();
        private int carved;
        private final java.util.Set<LivingEntity> singed = new java.util.HashSet<>();

        Play(FirstDeath.Pocket p) {
            this.p = p;
            this.hero = p.hero;
            this.level = p.level;
            this.s = p.staging;
        }

        void tick(int t) {
            switch (s.thought()) {
                case GOJO -> gojo(t);
                case YUJI -> yuji(t);
                case HAKARI -> hakari(t);
                case YUTA -> yuta(t);
                case RYU -> ryu(t);
                case MIWA -> miwa(t);
            }
        }

        /** Where their right hand has the item. */
        private Vec3 hand(double ahead, double up) {
            return s.hero(0).add(s.dir().scale(ahead)).add(0, up, 0);
        }

        /** Before the scene: them and their item, {@code t} ticks in. */
        void lead(int t) {
            if (t == 0) Anim.play(hero, "fd_" + s.thought().id + "_item");
            switch (s.thought()) {
                case GOJO -> {
                    if (t == 12) sfx("side_dash", hand(0.3, 1.6), 0.35f);
                    if (t == 23) sfx("miwa_yank", hand(0, 1.6), 0.3f);
                    if (t == 28) sfx("infinity_on", hand(0.3, 1.5), 0.7f);
                }
                case YUJI -> {
                    if (t == 17) sfx("miwa_bite", hand(0.3, 1.6), 0.4f);
                    if (t == 27 || t == 33) {
                        // It fights him for the body, and loses.
                        sfx("miwa_abs_pulse", hand(0, 1.3), 1.4f);
                        Fx.shake(level, hero.position(), 12, 0.35f, 7);
                    }
                    if (t == 27) sfx("divergent_charge", hand(0, 1.3), 0.6f);
                }
                case HAKARI -> {
                    if (t < 20 && t % 4 == 2) sfx("rhythm_tick", hand(0.5, 1.3), 0.6f);
                    if (t == 23) {
                        sfx("gamble_stop", hand(0.5, 1.4), 1f);
                        fx("fd_glint", hand(0.5, 1.5), Vec3.ZERO, 1f);
                    }
                    if (t == 34) fx("fd_scraps", hand(0.55, 1.35), s.dir(), 1f);
                }
                case YUTA -> {
                    if (t == 4) fx("fd_glint", hand(0.45, 1.25), Vec3.ZERO, 0.6f);
                    if (t == 24) {
                        fx("fd_glint", hand(0.25, 1.25), Vec3.ZERO, 1f);
                        sfx("miwa_abs_pulse", hand(0, 1.3), 0.9f);
                    }
                    if (t == 34) sfx("miwa_abs_pulse", hand(0, 1.3), 1.1f);
                }
                case RYU -> {
                    if (t == 9 || t == 20) sfx("ryu_hair", hand(0, 1.8), 0.7f);
                }
                case MIWA -> {
                    if (t == 3) sfx("miwa_stance", hand(0.4, 1.3), 0.5f);
                    if (t == 27) sfx("miwa_sheath", hand(0, 0.9), 0.6f);
                }
            }
        }

        private LivingEntity foe() {
            return p.foe;
        }

        private void fx(String id, Vec3 at, Vec3 dir, float scale) {
            Fx.play(level, id, at, dir, scale, hero.getId());
        }

        private void sfx(String sound, Vec3 at, float volume) {
            fx("sfx:" + sound, at, Vec3.ZERO, volume);
        }

        /** The middle of the space between them, at the height of the blow. */
        private Vec3 between(float t) {
            Vec3 h = s.hero(t);
            return h.add(s.dir().scale(0.72)).add(0, 1.35, 0);
        }

        private Vec3 chest(float t) {
            return s.foe(t).add(0, s.height() * 0.6, 0);
        }

        /** The attacker's end, whichever way this scene brings it (also when the rest is skipped). */
        void settle() {
            if (settled) return;
            settled = true;
            boolean dead = FirstDeath.finish(p);
            LivingEntity foe = foe();
            switch (s.thought()) {
                // Nothing is left to fall over: it went into the wall, or into the light, or to dust.
                case GOJO, RYU, MIWA -> {
                    if (dead) foe.discard();
                    else Motion.set(foe, s.dir().scale(s.thought() == Thought.RYU ? 1.4 : 0.1).add(0, 0.25, 0));
                }
                case YUJI -> {}
                case HAKARI -> Motion.set(foe, s.dir().scale(dead ? 2.4 : 1.3).add(0, 0.55, 0));
                case YUTA -> Motion.set(foe, new Vec3(0, 0.3, 0));
            }
        }

        void end() {
            Anim.releaseHeld(hero);
            if (rika != null && !rika.isRemoved()) {
                Fx.play(level, "rika_dismiss", rika.position().add(0, 1.6, 0), Vec3.ZERO, 1f, rika.getId());
                rika.discard();
            }
            if (s.thought() == Thought.RYU) fx("eld_stop", hero.getEyePosition(), s.dir(), 1f);
        }

        // ------------------------------------------------------------ Gojo: the walk, and the crush

        private void gojo(int t) {
            int contact = s.contact();
            Vec3 gap = s.hero(t).add(s.dir().scale(0.75)).add(0, 1.3, 0);
            if (t == 0) {
                fx("infinity_ripple", gap, s.dir().scale(-1), 1f);
                Anim.play(hero, "fd_gojo_stand");
            }
            if (t < s.crush() && t % 14 == 7) {
                sfx("infinity_hold", gap, t > contact ? 1f : 0.6f);
                if (t > 7 && t < contact) fx("infinity_ripple", gap, s.dir().scale(-1), 0.4f);
            }
            if (t == Staging.STEP) Anim.play(hero, s.surface() < Staging.FLOOR ? "fd_gojo_walk" : "fd_gojo_press", s.surface() < Staging.FLOOR ? 8 / s.stepTicks() : 1);
            if (t >= Staging.STEP && t < contact && s.surface() < Staging.FLOOR) {
                if ((t - Staging.STEP) % Math.round(s.stepTicks()) == 1) step(s.hero(t), 0.55f);
                // Its feet dig in and are pushed along anyway.
                if (t % 3 == 0) grind(s.foe(t).add(s.dir().scale(-s.width() * 0.2)), 1);
            }
            if (t == contact) {
                Anim.play(hero, "fd_gojo_stand");
                Vec3 at = s.foe(t).add(0, s.height() * 0.5, 0);
                fx("ground_impact", at, s.dir(), 0.8f);
                sfx("hit_slam", at, 1f);
                Fx.shake(level, at, 24, 0.5f, 8);
                if (!s.spared()) give();
                crack(1);
            }
            for (int i = 0; i < 3; i++) {
                if (t == s.press(i) - 5) {
                    Anim.play(hero, "fd_gojo_press");
                    step(s.hero(t + 5), 0.8f);
                }
                if (t != s.press(i)) continue;
                Vec3 at = s.foe(t).add(0, s.height() * 0.5, 0);
                sfx("infinity_ripple", gap, 1f);
                Fx.shake(level, at, 24, 0.35f + 0.25f * i, 9);
                if (i < 2) {
                    crack(2 + i);
                    sfx("ground_impact", at, 0.8f + 0.3f * i);
                } else if (s.spared()) {
                    crack(4);
                    settle();
                    sfx("ground_impact", at, 1.4f);
                } else cave();
            }
        }

        /** The wall takes its shape: its first layer of blocks is the client's to bend from here (recorded, like any damage). */
        private void give() {
            for (BlockPos b : s.patch()) {
                BlockState st = level.getBlockState(b);
                if (st.isCollisionShapeFullBlock(level, b) && Destruction.destructible(level, b, st, 60) && Destruction.allowed(level)) {
                    Destruction.remove(level, b, st, false, hero, SOURCE);
                }
            }
        }

        /** Cracks running out from the body's outline, further with every press. */
        private void crack(int reach) {
            Vec3 mid = s.surface() >= Staging.FLOOR ? s.foe(s.contact()).add(0, -0.5, 0) : s.surface() == Staging.HEAP ? s.face().add(0, -0.5, 0)
                    : s.face().add(s.dir().scale(0.5)).add(0, s.height() / 2, 0);
            double r = 1.2 + reach * 0.9 + s.width() / 2;
            int id = 0;
            BlockPos c = BlockPos.containing(mid);
            int n = Mth.ceil(r);
            for (BlockPos b : BlockPos.betweenClosed(c.offset(-n, -n, -n), c.offset(n, n, n))) {
                double d = Vec3.atCenterOf(b).distanceTo(mid);
                if (d > r || ++id > 90) continue;
                if (!Stager.solid(level, b)) continue;
                int stage = Mth.clamp((int) ((1 - d / (r + 0.6)) * (3 + reach * 2)), 0, 9);
                int key = -7_000_000 - Math.floorMod(b.hashCode(), 900_000);
                level.destroyBlockProgress(key, b.immutable(), stage);
            }
        }

        /** The last step: everything behind it goes at once. */
        private void cave() {
            Vec3 at = s.foe(s.crush()).add(0, s.height() * 0.5, 0);
            settle();
            Vec3 in = s.surface() == Staging.WALL ? at.add(s.dir().scale(1.1)) : at.add(0, -s.height() * 0.4, 0);
            double r = 1.3 + Math.max(s.width(), s.height()) * 0.42;
            Destruction.flinging(new Destruction.Fling(at.add(s.dir().scale(-1)), 0.75, 0.35f), () -> Crater.start(level, hero, in, r, 60, 160, SOURCE));
            fx("ground_impact", at, s.dir(), 2f);
            sfx("hit_slam", at, 2f);
            sfx("yuta_crush", at, 1.4f);
            Fx.shake(level, at, 40, 1.2f, 20);
        }

        private void step(Vec3 feet, float volume) {
            BlockState under = level.getBlockState(BlockPos.containing(feet.add(0, -0.4, 0)));
            if (under.isAir()) return;
            var sound = under.getSoundType();
            level.playSound(null, feet.x, feet.y, feet.z, sound.getStepSound(), SoundSource.PLAYERS, volume, 0.75f);
        }

        /** Its feet carving the ground (the client throws up that ground's own dust). */
        private void grind(Vec3 feet, float scale) {
            fx("fd_grind", feet, s.dir(), scale);
        }

        // ------------------------------------------------------------ Yuji: hit it back

        private void yuji(int t) {
            if (t == 0) Anim.play(hero, "fd_yuji_slip");
            if (t == 4) sfx("swing_heavy", between(t), 0.8f);
            if (t == 20) {
                step(s.hero(t), 1f);
                fx("ground_impact", s.hero(t).add(s.dir().scale(0.4)), new Vec3(0, 1, 0), 0.8f);
                Fx.shake(level, s.hero(t), 16, 0.3f, 6);
            }
            if (t == 22) {
                Anim.play(hero, "divergent_windup");
                sfx("divergent_charge", s.hero(t), 0.8f);
            }
            // It holds them both, and he keeps on driving it in; then it goes.
            if (t == 48) Anim.play(hero, "fd_yuji_drive");
            if (t == 74) Anim.play(hero, "fd_yuji_through");
            if (t == 40) Anim.play(hero, "black_flash_punch");
            if (t == 44) {
                Vec3 at = chest(t);
                LivingEntity foe = foe();
                settled = true;
                boolean dead = FirstDeath.finish(p);
                HitResult r = new HitResult(Hit.builder(hero, "black_flash").damage(20).build(), foe, HitResult.Outcome.HIT, 20, 1);
                Motion.set(foe, s.dir().scale(1.6).add(0, 0.5, 0));
                BlackFlash.land(level, hero, foe, r, at, s.dir(), dead ? 1.8f : 1.5f);
            }
        }

        // ------------------------------------------------------------ Hakari: bet everything

        private void hakari(int t) {
            if (t == 0) {
                // The blow does land. It takes his arm.
                fx("hit_heavy", between(t).add(s.dir().scale(-0.4)), s.dir().scale(-1), 1f);
                sfx("hit_slam", between(t), 1f);
                Fx.shake(level, hero.position(), 16, 0.9f, 10);
                Anim.play(hero, "fd_hakari_hit");
            }
            if (t == 10) sfx("gamble_visual", hero.position(), 1f);
            if (t == 20 || t == 34) sfx("gamble_stop", hero.position(), 1.3f);
            if (t == 80) {
                fx("jackpot", hero.position().add(0, 1.2, 0), Vec3.ZERO, 7f);
                Anim.play(hero, "fd_hakari_regrow");
                hero.setHealth(hero.getMaxHealth());
                fx("music:jackpot_music", hero.position(), Vec3.ZERO, 1f);
                Fx.shake(level, hero.position(), 30, 0.8f, 12);
            }
            // Cube by cube, shoulder to fingertips; and the fist closing.
            if (t == Staging.REGROW) sfx("jackpot_heal", hero.position().add(0, 1.4, 0), 1.2f);
            if (t > Staging.REGROW + 4 && t < Staging.REGROW + 32 && t % 4 == 0) sfx("rhythm_tick", hero.position().add(0, 1.4, 0), 0.5f);
            if (t == Staging.REGROW + 36) sfx("gamble_stop", hero.position().add(0, 1.4, 0), 1f);
            if (t > Staging.REGROW + 38 && t < 180 && t % 5 == 0) fx("jackpot_aura", s.hero(t).add(0, 1, 0), Vec3.ZERO, 1f);
            // The first one back is with the new arm.
            if (t == Staging.PUNCH - 3) Anim.play(hero, "light_2");
            if (t == Staging.PUNCH2 - 3) Anim.play(hero, "light_1");
            if (t == Staging.PUNCH || t == Staging.PUNCH2) {
                fx(t == Staging.PUNCH ? "lucky_final" : "hit_heavy", chest(t), s.dir(), 1f);
                sfx("hit_slam", chest(t), 0.8f);
                Fx.shake(level, hero.position(), 16, 0.55f, 6);
            }
            if (t == Staging.KICK - 4) Anim.play(hero, "surge_kick");
            if (t == Staging.KICK) {
                Vec3 at = chest(t);
                settle();
                fx("surge_kick_hit", at, s.dir(), 1.5f);
                fx("hit_launch", at, s.dir(), 1.5f);
                Fx.shake(level, at, 32, 1f, 12);
            }
            if (t == Staging.KICK + 12) Anim.play(hero, "fd_hakari_after");
            if (t == 188) fx("jackpot_end", hero.position().add(0, 1.2, 0), Vec3.ZERO, 1f);
        }

        // ------------------------------------------------------------ Yuta: don't leave me alone

        private void yuta(int t) {
            Vec3 side = new Vec3(-s.dir().z, 0, s.dir().x);
            if (t == 0) Anim.play(hero, "fd_yuta_curl");
            if (t == 8) {
                // She is behind him, and has been for a moment already.
                rika = RikaEntity.summon(level, hero);
                rika.set(RikaEntity.FULL, true);
                Vec3 at = s.hero(t).subtract(s.dir().scale(1.7)).add(side.scale(0.5));
                rika.setPos(at.x, at.y, at.z);
                rika.moveTo(at, 1, 60);
                rika.setTarget(foe());
                Anim.playOn(rika, "rika_summon");
            }
            if (rika == null) return;
            if (t == 20) {
                Anim.playOn(rika, "rika_slam_reach");
                sfx("rika_move", hero.position(), 1.2f);
            }
            if (t == 40) Fx.play(level, "rika_voice", rika.position().add(0, 2.4, 0), Vec3.ZERO, 1f, rika.getId());
            if (t == 48) rika.moveTo(s.hero(t).add(side.scale(1.9)).add(s.dir().scale(0.4)), 0.7, 20);
            if (t == 55) Anim.playOn(rika, "rika_launch_air");
            if (t == 60) {
                Fx.play(level, "rika_launch", chest(t), new Vec3(0, 1, 0), 1.3f, rika.getId());
                fx("hit_launch", chest(t), new Vec3(0, 1, 0), 1f);
                Fx.shake(level, hero.position(), 30, 0.8f, 10);
            }
            if (t == 66) rika.moveTo(s.foe(80).add(s.dir().scale(-2.1)).add(0, -0.7, 0), 1.5, 24);
            if (t == 84) Anim.playOn(rika, "rika_downslam_air");
            if (t > 88 && t < 94) rika.moveTo(s.foe(t).add(s.dir().scale(-1.9)).add(0, 0.2, 0), 3, 14);
            if (t == 94) {
                Vec3 at = s.foe(t);
                settle();
                Fx.play(level, "rika_slam_scene", at, new Vec3(0, -1, 0), 1.6f, rika.getId());
                Fx.shake(level, at, 48, 1.4f, 20);
                Destruction.flinging(new Destruction.Fling(at, 0.8, 0.3f), () -> Crater.start(level, hero, at.add(0, -0.4, 0), 2.6, 60, 90, SOURCE));
            }
            // She comes down with it, onto it.
            if (t == 94) rika.moveTo(s.foe(t).add(s.dir().scale(-1.3)), 3, 12);
            if (t == 104) {
                rika.setTarget(null);
                rika.faceToward(s.hero(t).add(0, 1.4, 0));
                rika.moveTo(s.hero(t).add(s.dir().scale(1.3)).add(side.scale(1.7)), 0.45, 40);
            }
            if (t == 116) Anim.playOn(rika, "rika_slam_reach", 0.45f);
            if (t == 142) {
                Fx.play(level, "rika_dismiss", rika.position().add(0, 1.6, 0), Vec3.ZERO, 1f, rika.getId());
                rika.discard();
            }
        }

        // ------------------------------------------------------------ Ryu: everything he's got

        private static final int FIRE = Staging.FIRE, HOLD = 34;

        /** The way the beam goes: at its middle, a touch down, so the ground it leaves burns to the horizon. */
        private Vec3 line() {
            return s.dir().add(0, Mth.clamp((s.height() * 0.55 - 1.45) / s.gap() * 0.25, -0.06, 0.12), 0).normalize();
        }

        private void ryu(int t) {
            JJKConfig.Ryu cfg = RyuCombat.cfg();
            Vec3 dir = line(), tip = RyuCombat.fingertip(hero, dir);
            if (t == 0) {
                Anim.play(hero, "fd_ryu_catch");
                sfx("hit_slam", between(t), 0.7f);
                Fx.shake(level, hero.position(), 16, 0.35f, 6);
            }
            if (t == 14) {
                Anim.play(hero, "ryu_eld_charge", 1.4f);
                fx("eld_voice", hero.getEyePosition(), dir, 1f);
                fx("eld_charge", tip, dir, FIRE - 14);
            }
            if (t > 14 && t < FIRE && t % 4 == 0) fx("eld_gather", tip, dir, (t - 14f) / (FIRE - 14));
            if (t == FIRE - 12) Anim.play(hero, "ryu_eld_point");
            if (t == FIRE - Anim.LEAD) Anim.play(hero, "ryu_eld_fire");
            if (t == FIRE) {
                fx("eld_shape", tip, new Vec3(cfg.eldRadius, 3, 8), HOLD);
                fx("eld_fire", tip, dir.scale(cfg.eldRange), HOLD);
                Fx.shake(level, tip, 80, 1.5f, 30);
                List<BlockPos> cells = new ArrayList<>();
                List<Double> at = new ArrayList<>();
                TrueLoveBeamProfile.carve(tip, dir, cfg.eldRange, cfg.eldRadius, JJKConfig.get().yuta.beamCarveEdge, cells, at);
                carve = cells;
                carveAt = at;
            }
            if (t >= FIRE && t < FIRE + HOLD) {
                double front = TrueLoveBeamProfile.front(cfg.eldRange, 3, t - FIRE);
                int budget = 70;
                while (carved < carve.size() && budget > 0 && !Destruction.budgetExhausted(level) && carveAt.get(carved) <= front) {
                    BlockPos b = carve.get(carved++);
                    if (!level.getBlockState(b).isAir() && Destruction.destroy(level, b, 60f, hero, SOURCE)) budget--;
                }
                if ((t - FIRE) % 4 == 0) fx("eld_pulse", tip.add(dir.scale(front)), dir, t - FIRE);
                bystanders(tip, dir, front, cfg.eldRadius);
            }
            if (t == s.release()) {
                settle();
                fx("eld_hit", chest(t), dir, 1f);
            }
            if (t == FIRE + HOLD + 8) fx("eld_stop", tip, dir, 1f);
            if (t == Staging.COMB) Anim.play(hero, "fd_ryu_comb");
        }

        /** Anyone else standing in it is thrown aside and singed, never killed by somebody else's moment. */
        private void bystanders(Vec3 from, Vec3 dir, double front, double r) {
            for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, new AABB(from, from.add(dir.scale(front))).inflate(r + 1),
                    e -> e != hero && e != p.foe && e.isAlive() && !e.isSpectator() && !FirstDeath.guarded(e))) {
                Vec3 to = e.getBoundingBox().getCenter().subtract(from);
                double along = to.dot(dir);
                Vec3 off = to.subtract(dir.scale(along));
                if (along < 0 || off.length() > r + e.getBbWidth() / 2 || !singed.add(e)) continue;
                e.setHealth(Math.max(1f, Math.min(e.getHealth(), e.getHealth() - 2f)));
                Vec3 out = off.multiply(1, 0, 1);
                out = out.lengthSqr() < 0.01 ? new Vec3(-dir.z, 0, dir.x) : out.normalize();
                Motion.set(e, out.scale(1.1).add(0, 0.4, 0));
            }
        }

        // ------------------------------------------------------------ Miwa: draw

        private void miwa(int t) {
            if (t == 0) {
                Anim.play(hero, "miwa_batto_enter");
            }
            if (t == 9) Anim.play(hero, "miwa_batto_idle");
            if (t == 28) sfx("miwa_sheath", s.hero(t), 0.8f);
            if (t == 41) {
                sfx("miwa_line", s.hero(t), 1.4f);
                MiwaCombat.drawKatana(hero);
                Anim.play(hero, "fd_miwa_after");
            }
            if (t == 68) Anim.play(hero, "fd_miwa_noto");
            if (t == Staging.CLICK) {
                sfx("miwa_sheath", s.hero(t), 1f);
                MiwaCombat.sheathe(hero);
            }
            if (t == Staging.CLICK + 1) sfx("miwa_perfect", chest(t), 0.7f);
            if (t == s.release()) {
                settle();
                sfx("ragdoll_fall", s.foe(t), 0.8f);
            }
        }
    }
}
