package dev.rick.jjk.curse;

import dev.rick.jjk.registry.ModSounds;
import dev.rick.jjk.config.JJKConfig;
import dev.rick.jjk.core.combat.AttackTag;
import dev.rick.jjk.core.combat.Combat;
import dev.rick.jjk.core.combat.Hit;
import dev.rick.jjk.core.combat.HitResolver;
import dev.rick.jjk.core.combat.HitResult;
import dev.rick.jjk.core.combat.Knockback;
import dev.rick.jjk.core.combat.Targeting;
import dev.rick.jjk.core.fx.Fx;
import dev.rick.jjk.core.fx.Impact;
import dev.rick.jjk.registry.ModEntities;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.InterpolationHandler;
import net.minecraft.world.entity.LinearInterpolationHandler;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

/**
 * The Mannequin (docs/CURSES.md): a few shop dummies standing about, and one of them isn't. It does nothing for as long as somebody has an
 * eye on it. Look away, and it stands somewhere else, nearer, and differently; behind you, its arm goes up, and you can hear that: turn
 * round, and it stands there with its arm up. Hurt it enough and the shell of its head comes off, and it has no end of eyes, and doesn't mind yours
 * any more. Then it goes from one pose to the next with nothing in between, and each of them tells you what comes.
 */
public class Mannequin extends PathfinderMob implements Enemy, Curse {
    public enum Mood {
        /** As it stands. */
        STILL(0),
        /** Behind somebody, with its arm going up. */
        RAISE(15), STRIKE(8),
        /** Its head comes open. */
        CRACK(38),
        /** In some pose or other, and then in the next. */
        HOLD(8),
        /** One arm far back, and all its eyes on you: in a straight line, and it is there. */
        DRAW(15), LUNGE(7),
        /** It put everything into that: its arm is off, and it has to find it. */
        OPEN(46),
        /** Its top half winds up, and lets go. */
        WIND(13), SPIN(15),
        REEL(14);

        public final int ticks;

        Mood(int ticks) {
            this.ticks = ticks;
        }
    }

    /** How it can stand: as they are sold; and otherwise (client/curse/MannequinRenderer has what each of them is). */
    public static final int PLAIN = 0, REACHES = 1, LEANS = 2, CROUCHES = 3, ARMS_UP = 4, TWISTED = 5, STEPS = 6, POSES = 7;

    private static final EntityDataAccessor<Integer> MOOD = SynchedEntityData.defineId(Mannequin.class, EntityDataSerializers.INT), POSE = SynchedEntityData.defineId(Mannequin.class, EntityDataSerializers.INT),
            WATCHED = SynchedEntityData.defineId(Mannequin.class, EntityDataSerializers.INT);
    /** It is only a dummy; its shell is off. */
    private static final EntityDataAccessor<Boolean> LIFELESS = SynchedEntityData.defineId(Mannequin.class, EntityDataSerializers.BOOLEAN), EYES = SynchedEntityData.defineId(Mannequin.class, EntityDataSerializers.BOOLEAN);

    public static final double SEES = 30;
    /** How far it gets while nobody looks, and how long one has to not look (ticks). */
    public static final double HOP = 3.4;
    public static final int UNSEEN = 5, BETWEEN = 11;
    /** When its head comes open (of its health); when the lunge has you, how far that goes, and how far round it the arms reach. */
    public static final float BREAKS = 0.6f;
    public static final double LUNGES = 6.5, AROUND = 3.1;

    @Nullable private LivingEntity only;
    private int did, unseen, hopIn, last = -1, lonely;
    private boolean passing, landed;
    private Vec3 way = new Vec3(0, 0, 1);
    private Mood was = Mood.HOLD;
    /** Client: when this mood began, and this pose (its own ticks). */
    public int began;

    public Mannequin(EntityType<? extends Mannequin> type, Level level) {
        super(type, level);
        xpReward = 0;
    }

    public static AttributeSupplier.Builder attributes() {
        return createMobAttributes().add(Attributes.MAX_HEALTH, JJKConfig.get().mannequin.health).add(Attributes.MOVEMENT_SPEED, 0.3).add(Attributes.ATTACK_DAMAGE, 5)
                .add(Attributes.KNOCKBACK_RESISTANCE, 1).add(Attributes.FOLLOW_RANGE, SEES).add(Attributes.STEP_HEIGHT, 1.1);
    }

    /** One that is, and {@code dummies} that aren't, standing about there; all of them looking somewhere else. The first is the one. */
    public static List<Mannequin> room(ServerLevel level, Vec3 about, int dummies, boolean passing) {
        List<Mannequin> out = new ArrayList<>();
        var r = level.getRandom();
        for (int i = 0; i <= dummies; i++) for (int t = 0; t < 14; t++) {
            double a = Mth.TWO_PI * (i + 0.6 * r.nextDouble()) / (dummies + 1), d = 1.6 + 2.6 * r.nextDouble();
            Mannequin m = new Mannequin(ModEntities.MANNEQUIN, level);
            Vec3 at = m.ground(level, about.add(d * Math.cos(a), 0, d * Math.sin(a)), 4);
            if (at == null || !level.getEntitiesOfClass(Mannequin.class, AABB.ofSize(at.add(0, 1, 0), 1.6, 2, 1.6)).isEmpty()) continue;
            m.snapTo(at.x, at.y, at.z, r.nextFloat() * 360, 0);
            m.turns(m.getYRot());
            m.passing = passing;
            m.setLifeless(i > 0);
            if (level.addFreshEntity(m)) out.add(m);
            break;
        }
        return out;
    }

    /** One that is only a dummy so far ({@link #setLifeless}), on that spot and looking that way. */
    @Nullable
    public static Mannequin stands(ServerLevel level, Vec3 at, float yaw) {
        Mannequin m = new Mannequin(ModEntities.MANNEQUIN, level);
        m.snapTo(at.x, at.y, at.z, yaw, 0);
        m.turns(yaw);
        m.passing = true;
        m.setLifeless(true);
        return level.noCollision(m) && level.addFreshEntity(m) ? m : null;
    }

    @Override
    protected InterpolationHandler createInterpolationHandler() {
        return LinearInterpolationHandler.create(this, 1);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder b) {
        super.defineSynchedData(b);
        b.define(MOOD, 0);
        b.define(POSE, 0);
        b.define(WATCHED, 0);
        b.define(LIFELESS, false);
        b.define(EYES, false);
    }

    @Override
    public void onSyncedDataUpdated(EntityDataAccessor<?> key) {
        super.onSyncedDataUpdated(key);
        if (MOOD.equals(key)) began = tickCount;
    }

    public Mood mood() {
        return Mood.values()[Mth.clamp(entityData.get(MOOD), 0, Mood.values().length - 1)];
    }

    public int pose() {
        return entityData.get(POSE);
    }

    public boolean lifeless() {
        return entityData.get(LIFELESS);
    }

    public void setLifeless(boolean l) {
        entityData.set(LIFELESS, l);
    }

    /** Its shell is off. */
    public boolean eyes() {
        return entityData.get(EYES);
    }

    @Nullable
    public Entity watched() {
        int id = entityData.get(WATCHED);
        return id == 0 ? null : level().getEntity(id);
    }

    public void setOnly(@Nullable LivingEntity who) {
        only = who;
    }

    public void set(Mood m) {
        entityData.set(MOOD, m.ordinal());
        did = 0;
        landed = false;
    }

    private void poses() {
        int p;
        do p = 1 + getRandom().nextInt(POSES - 1); while (p == pose());
        entityData.set(POSE, p);
    }

    // ---------------------------------------------------------------- what it does

    @Override
    protected void customServerAiStep(ServerLevel level) {
        super.customServerAiStep(level);
        setDeltaMovement(0, Math.min(0, getDeltaMovement().y), 0);
        if (passing && tickCount % 20 == 0) {
            lonely = level.getNearestPlayer(this, 64) == null ? lonely + 1 : 0;
            if (lonely > 10) {
                discard();
                return;
            }
        }
        if (lifeless()) return;
        LivingEntity who = only != null ? only : level.getNearestPlayer(getX(), getY(), getZ(), SEES, e -> !e.isSpectator() && e.isAlive());
        if (who != null && (!who.isAlive() || who.level() != level || who.distanceTo(this) > SEES + 4)) who = null;
        entityData.set(WATCHED, who == null ? 0 : who.getId());
        did++;
        Mood m = mood();
        if (who == null) {
            if (m != Mood.STILL && m != Mood.CRACK && did > 20) set(eyes() ? Mood.HOLD : Mood.STILL);
            return;
        }
        switch (m) {
            case STILL -> still(level, who);
            case RAISE -> {
                // (Caught at it, it stands there like that.)
                if (seen(level, this)) {
                    entityData.set(POSE, ARMS_UP);
                    set(Mood.STILL);
                } else if (did >= m.ticks) {
                    faces(who, 180);
                    set(Mood.STRIKE);
                    says(ModSounds.get("real_wood_knock"), 1, 0.6f);
                    if (who.distanceTo(this) < 2.7) hits(level, who, "mannequin_strike", 5, 0.9, 0.3f, 0.7f);
                }
            }
            case STRIKE -> {
                if (did >= m.ticks) {
                    entityData.set(POSE, STEPS);
                    set(Mood.STILL);
                    hopIn = 26;
                }
            }
            case CRACK -> {
                faces(who, 6);
                if (did == 24) {
                    entityData.set(EYES, true);
                    Fx.play(level, "mann_crack", getEyePosition(), Vec3.directionFromRotation(0, getYRot()), 1, getId());
                    says(ModSounds.get("real_wood_break"), 1.2f, 0.6f);
                    says(ModSounds.get("real_scream_small"), 0.8f, 0.5f);
                }
                if (did >= m.ticks) set(Mood.HOLD);
            }
            case HOLD -> {
                if (did >= (getHealth() < getMaxHealth() * 0.3f ? 5 : m.ticks)) next(level, who);
            }
            case DRAW -> {
                if (did < m.ticks - 3) faces(who, 30);
                if (did == m.ticks - 3) way = Vec3.directionFromRotation(0, getYRot());
                if (did >= m.ticks) {
                    set(Mood.LUNGE);
                    says(dev.rick.jjk.registry.ModSounds.get("side_dash"), 0.9f, 0.7f);
                }
            }
            case LUNGE -> lunge(level, m);
            case WIND -> {
                if (did >= m.ticks) {
                    set(Mood.SPIN);
                    says(dev.rick.jjk.registry.ModSounds.get("side_dash"), 1, 1.2f);
                }
            }
            case SPIN -> {
                // (Twice round; and whoever is there the second time was there the first.)
                if (did == 2 || did == 9) for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, getBoundingBox().inflate(AROUND, 0.2, AROUND), e -> e != this && !(e instanceof Mannequin) && e.distanceTo(this) < AROUND + 0.3)) hits(level, e, "mannequin_spin", 3, 1.1, 0.35f, 0.7f);
                if (did >= m.ticks) set(Mood.HOLD);
            }
            case OPEN, REEL -> {
                if (did >= m.ticks) set(Mood.HOLD);
            }
        }
    }

    /** Whether anybody has that in front of them, and nothing in the way. */
    private boolean seen(ServerLevel level, Mannequin it) {
        if (only != null) return sees(only, it);
        for (ServerPlayer p : level.players()) if (!p.isSpectator() && p.isAlive() && sees(p, it)) return true;
        return false;
    }

    public static boolean sees(LivingEntity who, Mannequin it) {
        Vec3 eye = who.getEyePosition(), to = it.position().add(0, 1.1, 0).subtract(eye);
        double d = to.length();
        // (As far round as a screen goes, and a bit.)
        if (d > 48 || d > 0.8 && who.getLookAngle().dot(to.scale(1 / d)) < 0.48) return false;
        return clear(it, eye, it.position().add(0, 1.7, 0)) || clear(it, eye, it.position().add(0, 0.9, 0)) || clear(it, eye, it.position().add(0, 0.2, 0));
    }

    private static boolean clear(Entity by, Vec3 a, Vec3 b) {
        return by.level().clip(new ClipContext(a, b, ClipContext.Block.VISUAL, ClipContext.Fluid.NONE, by)).getType() == net.minecraft.world.phys.HitResult.Type.MISS;
    }

    private void still(ServerLevel level, LivingEntity who) {
        if (hopIn > 0) hopIn--;
        if (seen(level, this)) {
            unseen = 0;
            return;
        }
        if (++unseen < UNSEEN || hopIn > 0) return;
        double far = who.position().subtract(position()).horizontalDistance();
        hopIn = BETWEEN + getRandom().nextInt(5);
        if (far < 2.3 && Math.abs(who.getY() - getY()) < 1.6) {
            if (!Targeting.canTarget(this, who)) return;
            faces(who, 180);
            set(Mood.RAISE);
            says(ModSounds.get("real_joint"), 1.1f, 0.5f);
            says(ModSounds.get("real_wood_knock"), 1f, 0.5f);
            return;
        }
        // Now and then it is another one of them.
        if (getRandom().nextInt(4) == 0) for (Mannequin o : level.getEntitiesOfClass(Mannequin.class, getBoundingBox().inflate(14), o -> o != this && o.lifeless() && o.isAlive())) {
            if (seen(level, o) || o.distanceTo(who) < 2.5) continue;
            Vec3 a = position(), b = o.position();
            float ya = getYRot(), yb = o.getYRot();
            int pa = pose(), pb = o.pose();
            setPos(b);
            turns(yb);
            o.setPos(a);
            o.turns(ya);
            entityData.set(POSE, pb);
            o.entityData.set(POSE, pa);
            return;
        }
        if (hops(level, who, Math.min(HOP, far - 1.5))) {
            poses();
            faces(who, 180);
            says(ModSounds.get("real_wood_knock"), 0.5f, 0.7f + 0.2f * getRandom().nextFloat());
        }
    }

    /** Nearer to them by that much, if it can stand there: it isn't seen to go. */
    private boolean hops(ServerLevel level, LivingEntity who, double by) {
        Vec3 d = who.position().subtract(position()).multiply(1, 0, 1).normalize();
        for (float off : new float[] {0, 0.5f, -0.5f, 1, -1}) for (double k : new double[] {1, 0.6}) {
            Vec3 to = ground(level, position().add(d.yRot(off).scale(by * k)), 1);
            if (to == null || to.distanceTo(who.position()) < 1.1 || !clear(this, position().add(0, 1.3, 0), to.add(0, 1.3, 0))) continue;
            if (!level.getEntitiesOfClass(Mannequin.class, AABB.ofSize(to.add(0, 1, 0), 0.7, 1.6, 0.7), o -> o != this).isEmpty()) continue;
            setPos(to);
            return true;
        }
        return false;
    }

    /** Somewhere to stand there, not more than {@code by} up or down; null if there isn't. */
    @Nullable
    private Vec3 ground(ServerLevel level, Vec3 at, int by) {
        for (int i = 0; i <= 2 * by * 2; i++) {
            double y = (i % 2 == 0 ? -1 : 1) * ((i + 1) / 2) * 0.5;
            AABB box = getDimensions(getPose()).makeBoundingBox(at.x, Math.floor((at.y + y) * 2) / 2, at.z).deflate(0.04, 0, 0.04).move(0, 0.01, 0);
            if (level.noCollision(this, box) && !level.noCollision(this, box.move(0, -0.52, 0))) {
                // (Down to whatever it is exactly.)
                double foot = box.minY;
                for (int s = 0; s < 8 && level.noCollision(this, box.move(0, foot - 0.0625 - box.minY, 0)); s++) foot -= 0.0625;
                return new Vec3(at.x, foot - 0.01, at.z);
            }
        }
        return null;
    }

    /** Its eyes are open: whatever you look at, it has somewhere to be. */
    private void next(ServerLevel level, LivingEntity who) {
        double far = who.position().subtract(position()).horizontalDistance();
        boolean can = Targeting.canTarget(this, who) && Math.abs(who.getY() - getY()) < 2.2;
        faces(who, 180);
        int k = getRandom().nextInt(100);
        if (can && far < AROUND - 0.3 && k < (was == Mood.WIND ? 25 : 62)) {
            set(was = Mood.WIND);
            says(ModSounds.get("real_joint"), 1.1f, 0.7f);
            return;
        }
        if (can && far < LUNGES - 0.8 && k < 78 && clear(this, position().add(0, 1.3, 0), who.position().add(0, 1, 0))) {
            set(was = Mood.DRAW);
            says(ModSounds.get("real_joint"), 1.1f, 0.5f);
            return;
        }
        // Round them, or after them; and like something else again.
        was = Mood.HOLD;
        Vec3 from = position().subtract(who.position()).multiply(1, 0, 1);
        double r = Mth.clamp(far - 2.6, 3.2, 20);
        for (int i = 0; i < 8; i++) {
            Vec3 to = ground(level, who.position().add((from.lengthSqr() < 0.01 ? new Vec3(1, 0, 0) : from.normalize()).yRot((getRandom().nextFloat() - 0.5f) * 2.4f).scale(r)), 2);
            if (to == null || to.distanceTo(position()) > 6 || !clear(this, position().add(0, 1.3, 0), to.add(0, 1.3, 0))) continue;
            setPos(to);
            break;
        }
        poses();
        faces(who, 180);
        set(Mood.HOLD);
        says(ModSounds.get("real_wood_knock"), 0.7f, 0.8f + 0.3f * getRandom().nextFloat());
    }

    private void lunge(ServerLevel level, Mood m) {
        if (did <= 4) {
            Vec3 step = way.scale(LUNGES / 4);
            // (As far as there is room for it, and it goes up a step like anybody.)
            for (int i = 0; i < 4; i++) {
                Vec3 to = position().add(step.scale(0.25)), on = level.noCollision(this, getBoundingBox().move(to.subtract(position()))) ? to : ground(level, to, 1);
                if (on == null) {
                    did = 4;
                    break;
                }
                setPos(on);
                if (landed) continue;
                for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, getBoundingBox().inflate(0.45, 0, 0.45).move(way.scale(0.7)), e -> e != this && !(e instanceof Mannequin))) {
                    if (!hits(level, e, "mannequin_lunge", 7, 1.5, 0.42f, 1.1f)) continue;
                    landed = true;
                    did = 4;
                }
                if (landed) break;
            }
        }
        if (did < m.ticks) return;
        if (landed) set(Mood.HOLD);
        else {
            set(Mood.OPEN);
            Fx.play(level, "mann_arm", position().add(way.scale(0.8)).add(0, 1.3, 0), way, 1, getId());
            says(ModSounds.get("real_wood_fall"), 1.2f, 0.7f);
        }
    }

    /** True if that got to them at all, guard or no guard. */
    private boolean hits(ServerLevel level, LivingEntity who, String what, float damage, double push, float up, float weight) {
        if (!Targeting.canTarget(this, who)) return false;
        Vec3 d = who.position().subtract(position()).multiply(1, 0, 1);
        d = d.lengthSqr() < 0.01 ? Vec3.directionFromRotation(0, getYRot()) : d.normalize();
        var o = HitResolver.resolve(Hit.builder(this, what).damage(damage * JJKConfig.get().mannequin.damage).tag(AttackTag.MELEE).guardDamage(1).fx(damage > 4 ? "hit_heavy" : "hit_light", 1)
                .knockback(Knockback.directional(d, push, up)).origin(position().add(0, 1.3, 0)).hitstun(10).noComboScaling().build(), who).outcome();
        boolean in = o == HitResult.Outcome.HIT || o == HitResult.Outcome.GUARD_BROKEN;
        if (in && who instanceof ServerPlayer p) Impact.freeze(p, weight);
        return in || o == HitResult.Outcome.BLOCKED;
    }

    private void faces(LivingEntity who, float by) {
        Vec3 d = who.position().subtract(position());
        turns(Mth.approachDegrees(getYRot(), (float) (Mth.atan2(-d.x, d.z) * Mth.RAD_TO_DEG), by));
    }

    private void turns(float yaw) {
        setYRot(yaw);
        setYBodyRot(yaw);
        setYHeadRot(yaw);
    }

    private void says(SoundEvent s, float volume, float pitch) {
        level().playSound(null, getX(), getY() + 1, getZ(), s, SoundSource.HOSTILE, volume, pitch);
    }

    // ---------------------------------------------------------------- what you do to it

    @Override
    public boolean hurtServer(ServerLevel level, DamageSource source, float amount) {
        if (source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)) return super.hurtServer(level, source, amount);
        if (source.is(DamageTypeTags.IS_FALL) || source.getEntity() instanceof Mannequin) return false;
        Vec3 from = source.getEntity() != null ? source.getEntity().getEyePosition() : source.getSourcePosition() != null ? source.getSourcePosition() : position().add(0, 1, 1);
        Vec3 dir = position().add(0, 1.2, 0).subtract(from);
        dir = dir.lengthSqr() < 1e-4 ? new Vec3(0, 0, 1) : dir.normalize();
        if (lifeless()) {
            falls(level, dir);
            return true;
        }
        Mood m = mood();
        // (Its head is coming off: that goes as it goes.)
        if (m == Mood.CRACK) amount *= 0.25f;
        boolean breaks = !eyes() && m != Mood.CRACK;
        if (breaks && amount >= getHealth()) amount = Math.max(0.5f, getHealth() - getMaxHealth() * 0.25f);
        if (!super.hurtServer(level, source, amount)) return false;
        if (!isAlive()) return true;
        Fx.play(level, "mann_hit", getBoundingBox().getCenter().add(0, 0.4, 0).subtract(dir.scale(0.25)), dir, Math.min(2, amount / 5), getId());
        says(ModSounds.get("real_wood_knock"), 1, 1.1f);
        if (breaks && getHealth() <= getMaxHealth() * BREAKS) {
            entityData.set(POSE, PLAIN);
            set(Mood.CRACK);
            says(ModSounds.get("real_wood_break"), 0.8f, 1.3f);
        } else if (eyes() && amount >= 9 && m != Mood.OPEN && m != Mood.LUNGE) set(Mood.REEL);
        return true;
    }

    /** There was nothing in that one. */
    public void falls(ServerLevel level, Vec3 dir) {
        if (isRemoved()) return;
        Fx.play(level, "mann_fall", position(), dir, 1, getId());
        says(ModSounds.get("real_wood_break"), 1, 0.9f);
        says(ModSounds.get("real_wood_fall"), 1, 0.8f);
        discard();
    }

    @Override
    public void die(DamageSource source) {
        if (lifeless()) {
            if (level() instanceof ServerLevel l) falls(l, new Vec3(0, 0, 1));
            return;
        }
        super.die(source);
        if (!(level() instanceof ServerLevel level) || isRemoved()) return;
        Vec3 dir = source.getEntity() == null ? new Vec3(0, 0, 1) : position().subtract(source.getEntity().position()).multiply(1, 0, 1).add(0, 0.01, 0).normalize();
        Fx.play(level, "mann_ends", position(), dir, 1, getId());
        says(ModSounds.get("real_wood_break"), 1.3f, 0.6f);
        says(ModSounds.get("real_squish"), 1.2f, 0.7f);
        // (And there is nothing to hold up the others.)
        for (Mannequin o : level.getEntitiesOfClass(Mannequin.class, getBoundingBox().inflate(24), o -> o != this && o.lifeless())) o.falls(level, o.position().subtract(position()).add(0, 0.01, 0).normalize());
        remove(RemovalReason.KILLED);
    }

    // ---------------------------------------------------------------- what it is

    @Override
    public boolean isPushable() {
        return false;
    }

    @Override
    protected void doPush(Entity e) {}

    @Override
    public boolean removeWhenFarAway(double d) {
        return false;
    }

    @Override
    public boolean shouldBeSaved() {
        return !passing && super.shouldBeSaved();
    }

    @Override
    protected void addAdditionalSaveData(net.minecraft.world.level.storage.ValueOutput out) {
        super.addAdditionalSaveData(out);
        out.putBoolean("Lifeless", lifeless());
        out.putBoolean("Eyes", eyes());
        out.putInt("Stands", pose());
    }

    @Override
    protected void readAdditionalSaveData(net.minecraft.world.level.storage.ValueInput in) {
        super.readAdditionalSaveData(in);
        entityData.set(LIFELESS, in.getBooleanOr("Lifeless", false));
        entityData.set(EYES, in.getBooleanOr("Eyes", false));
        entityData.set(POSE, Mth.clamp(in.getIntOr("Stands", 0), 0, POSES - 1));
        if (eyes()) set(Mood.HOLD);
    }
}
