package dev.rick.jjk.disaster;

import dev.rick.jjk.bearer.Blows;
import dev.rick.jjk.config.JJKConfig;
import dev.rick.jjk.core.combat.AttackTag;
import dev.rick.jjk.core.combat.Combat;
import dev.rick.jjk.core.combat.CombatStatus;
import dev.rick.jjk.core.combat.Hit;
import dev.rick.jjk.core.combat.HitResolver;
import dev.rick.jjk.core.combat.HitResult;
import dev.rick.jjk.core.combat.Knockback;
import dev.rick.jjk.core.combat.Statuses;
import dev.rick.jjk.core.combat.Targeting;
import dev.rick.jjk.core.domain.DomainInstance;
import dev.rick.jjk.core.domain.DomainManager;
import dev.rick.jjk.core.fx.Fx;
import dev.rick.jjk.curse.Curse;
import dev.rick.jjk.registry.ModAttachments;
import dev.rick.jjk.registry.ModDamageTypes;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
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
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Jogo, Hanami and Dagon (docs/DISASTERS.md): what there is to go after once a fighter has awakened. Not one of them comes running. Each
 * stands off and has the land, the woods or the sea do it, and everything it sets going ({@link Hazard}) is to be seen before it is
 * there. Each of them has one way of being brought down to you, and that is where the fight is.
 * <p>Three stages: till it has lost a third it is sure of itself; then it isn't; then it opens its domain, once; and with a quarter
 * left it does the one thing it has been saving.
 */
public abstract class Disaster extends PathfinderMob implements Enemy, Curse {
    public static final double SEES = 56;
    /** Between one hand and the next of a {@link Act#VOLLEY}; until when a {@link Act#BEAM} pours, and how far. */
    public static final int BEAT = 5, POURED = 72;
    public static final double REACH = 34, WIDE = 1.1;
    /** How much is left when it gets serious, when it opens its domain, and when it stops holding back. */
    public static final float SERIOUS = 0.67f, OPENS = 0.48f, LAST = 0.26f;

    private static final EntityDataAccessor<Integer> WATCHED = SynchedEntityData.defineId(Disaster.class, EntityDataSerializers.INT), ACT = SynchedEntityData.defineId(Disaster.class, EntityDataSerializers.INT),
            STAGE = SynchedEntityData.defineId(Disaster.class, EntityDataSerializers.INT), TURN = SynchedEntityData.defineId(Disaster.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Float> AIM_X = SynchedEntityData.defineId(Disaster.class, EntityDataSerializers.FLOAT), AIM_Y = SynchedEntityData.defineId(Disaster.class, EntityDataSerializers.FLOAT),
            /** Whatever it is that builds up in it: {@link Jogo}'s temper, how much is left of {@link Hanami}'s boughs. */
            GAUGE = SynchedEntityData.defineId(Disaster.class, EntityDataSerializers.FLOAT), WHOLE = SynchedEntityData.defineId(Disaster.class, EntityDataSerializers.FLOAT);

    protected int left = 20, did, rest;
    /** What an act is for, this time. */
    protected String what = "";
    protected Act last = Act.WATCH;
    protected String lastWhat = "";
    private boolean minds = true, finished, met, lasted;
    private final List<Hazard> hazards = new ArrayList<>();
    private final Set<Entity> had = new HashSet<>();
    @Nullable private LivingEntity hurtBy;
    private Vec3 to = Vec3.ZERO;
    /** How many things it has done since it last let you breathe. */
    protected int busy;
    private int lastIn, held, reelIn;
    private float sinceOpen;
    protected boolean opened;
    /** Client: when this act began (its own ticks). */
    public int began;

    protected Disaster(EntityType<? extends Disaster> type, Level level) {
        super(type, level);
        xpReward = 80;
        setPersistenceRequired();
        setNoGravity(true);
    }

    public static AttributeSupplier.Builder attributes(double health) {
        return createMobAttributes().add(Attributes.MAX_HEALTH, health).add(Attributes.MOVEMENT_SPEED, 0.3).add(Attributes.ATTACK_DAMAGE, 8)
                .add(Attributes.KNOCKBACK_RESISTANCE, 1).add(Attributes.FOLLOW_RANGE, SEES).add(Attributes.STEP_HEIGHT, 1.1);
    }

    public abstract Element element();

    protected abstract DisasterDomain domain();

    /** How far off the ground it is when nothing is the matter. */
    public double hover() {
        return 0;
    }

    /** What it does next; {@code far}: how far off you are. */
    protected abstract void plans(ServerLevel level, LivingEntity who, double far);

    /** That lands now: the {@code n}th time in this act. */
    protected abstract void lands(ServerLevel level, LivingEntity who, int n);

    /** Somebody is standing in something of its ({@link Hazard.Kind#FIELD}). */
    void dwells(ServerLevel level, Hazard h, LivingEntity e) {}

    /** {@code amount} went in; what of it counts. */
    protected float takes(ServerLevel level, DamageSource source, @Nullable Entity by, float amount) {
        return amount;
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder b) {
        super.defineSynchedData(b);
        b.define(WATCHED, 0);
        b.define(ACT, 0);
        b.define(STAGE, 1);
        b.define(TURN, 0);
        b.define(AIM_X, 0f);
        b.define(AIM_Y, 0f);
        b.define(GAUGE, 0f);
        b.define(WHOLE, 1f);
    }

    @Override
    public void onSyncedDataUpdated(EntityDataAccessor<?> key) {
        super.onSyncedDataUpdated(key);
        // (TURN: the same thing twice running is still twice.)
        if (TURN.equals(key)) began = tickCount;
    }

    public Act act() {
        return Act.values()[Mth.clamp(entityData.get(ACT), 0, Act.values().length - 1)];
    }

    /** Which one of its acts this is. */
    public int turn() {
        return entityData.get(TURN);
    }

    public int into() {
        return level().isClientSide() ? tickCount - began : did;
    }

    /** 1 sure of itself, 2 serious, 3 with nothing left to lose. */
    public int stage() {
        return entityData.get(STAGE);
    }

    public float gauge() {
        return entityData.get(GAUGE);
    }

    protected void gauge(float to) {
        entityData.set(GAUGE, Mth.clamp(to, 0, 1));
    }

    public float whole() {
        return entityData.get(WHOLE);
    }

    /** On the ground, with nothing left. */
    public boolean down() {
        return act() == Act.SPENT || act() == Act.DOWN;
    }

    public @Nullable Entity watched() {
        int id = entityData.get(WATCHED);
        return id == 0 ? null : level().getEntity(id);
    }

    public void setMinds(boolean m) {
        minds = m;
        if (m && !met) set(Act.ENTER);
    }

    public boolean minds() {
        return minds;
    }

    public void set(Act a) {
        set(a, a.ticks, "");
    }

    protected void set(Act a, String what) {
        set(a, a.ticks, what);
    }

    /** It does this now. */
    public void set(Act a, int ticks, String what) {
        entityData.set(ACT, a.ordinal());
        entityData.set(TURN, entityData.get(TURN) + 1);
        this.what = what;
        left = ticks;
        did = 0;
        had.clear();
        if (a != Act.WATCH && a != Act.GLIDE) {
            last = a;
            lastWhat = what;
            busy++;
        }
    }

    /** For trying one out. */
    public void does(Act a, String what) {
        set(a, a.ticks, what);
    }

    /** One of these, and never what it did just now. */
    protected String other(String... of) {
        String w;
        do w = of[getRandom().nextInt(of.length)]; while (w.equals(lastWhat));
        return w;
    }

    /** Away from them, and round a little: close by is not all there is. */
    protected void backs(LivingEntity who, double by) {
        lastWhat = "back";
        glide(position().add(flat(position().subtract(who.position())).yRot((getRandom().nextFloat() - 0.5f) * 1.8f).scale(by)));
    }

    private void settle() {
        // (It has had its rest already, if all it did was move or talk.)
        boolean idle = act() == Act.GLIDE || act() == Act.TAUNT || act() == Act.LAUGH;
        rest = idle ? 3 + getRandom().nextInt(4) : switch (stage()) { case 1 -> 14; case 2 -> 8; default -> 5; } + getRandom().nextInt(10);
        set(Act.WATCH, rest, "");
    }

    private @Nullable Vec3 home;
    private double reach;

    /** It stays within {@code reach} of there. */
    public void home(Vec3 at, double reach) {
        home = at;
        this.reach = reach;
    }

    /** To there, in no time to speak of. */
    protected void glide(Vec3 where) {
        // (Not out of the place it has come for.)
        if (home != null) {
            Vec3 off = where.subtract(home).multiply(1, 0, 1);
            if (off.length() > reach) where = home.add(off.normalize().scale(reach));
        }
        to = where;
        set(Act.GLIDE);
    }

    // ---------------------------------------------------------------- from one moment to the next

    @Override
    public void tick() {
        super.tick();
        if (!(level() instanceof ServerLevel level)) return;
        for (Hazard h : List.copyOf(hazards)) h.tick(level);
        hazards.removeIf(h -> h.over);
        // Nobody keeps one of these standing about for long: what holds it, it has out of its way again.
        var state = Combat.state(this);
        held = state.movementLocked() ? held + 1 : 0;
        if (held > (act() == Act.SPENT ? 60 : act() == Act.DOWN || act() == Act.RAGE || act() == Act.SIGN ? 0 : 14)) {
            for (CombatStatus s : CombatStatus.all()) if (s.locksMovement && s != CombatStatus.CLASHING) Statuses.remove(this, s);
            held = 0;
        }
    }

    @Override
    protected void customServerAiStep(ServerLevel level) {
        super.customServerAiStep(level);
        LivingEntity who = level.getNearestPlayer(getX(), getY(), getZ(), SEES, e -> e instanceof Player p && p.isAlive() && !p.isSpectator() && (!p.isCreative() || !minds || hurtBy == p));
        entityData.set(WATCHED, who == null ? 0 : who.getId());
        entityData.set(WHOLE, getHealth() / getMaxHealth());
        left--;
        did++;
        reelIn--;
        lastIn--;
        Act a = act();
        if (a == Act.DOWN) {
            if (left <= 0 && !finished) end(level);
        } else if (who == null) {
            if (a != Act.WATCH) set(Act.WATCH);
            if (left < 1) left = 20;
        } else {
            double far = who.position().subtract(position()).horizontalDistance();
            if (a == Act.ENTER) enters(who);
            else works(level, who, a);
            if (left <= 0 && act() == a && turnOver(a)) {
                if (!minds) set(Act.WATCH);
                else if (a == Act.WATCH) next(level, who, far);
                else settle();
            }
        }
        moves(level, who);
        faces(who, act());
    }

    private boolean turnOver(Act a) {
        return a != Act.DOWN;
    }

    /** They get a good look at it, the first time they ever see it. */
    private void enters(LivingEntity who) {
        met = true;
        if (did != 1 || !(who instanceof Player)) return;
        String mark = "disaster/" + element().id;
        List<String> seen = who.getAttachedOrElse(ModAttachments.TAUNTED, List.of());
        if (seen.contains(mark)) {
            left = 24;
            return;
        }
        List<String> all = new ArrayList<>(seen);
        all.add(mark);
        who.setAttached(ModAttachments.TAUNTED, List.copyOf(all));
        Statuses.apply(who, CombatStatus.TOYED, Act.ENTER.ticks);
        Statuses.apply(who, CombatStatus.DREAD, Act.ENTER.ticks);
    }

    /** Whatever it has in hand. */
    private void next(ServerLevel level, LivingEntity who, double far) {
        if (!met) {
            set(Act.ENTER);
            return;
        }
        float w = getHealth() / getMaxHealth();
        int s = w <= LAST ? 3 : w <= SERIOUS ? 2 : 1;
        if (s > stage()) {
            entityData.set(STAGE, s);
            set(Act.RAGE);
            return;
        }
        if (!opened && w <= OPENS && JJKConfig.get().disasters.domains && DomainManager.ownedBy(this) == null && far < 18) {
            opened = true;
            set(Act.SIGN);
            return;
        }
        if (s == 3 && lastIn <= 0) {
            lastIn = 700;
            set(Act.RAISE, lasted ? "" : "first");
            lasted = true;
            return;
        }
        // (You get a moment, every so often. And it is pleased with itself.)
        if (busy > 4 + 2 * s && (last == Act.LAUGH || last == Act.TAUNT || last == Act.SPENT)) busy = 0;
        if (busy > 4 + 2 * s) {
            busy = 0;
            set(s == 1 ? getRandom().nextBoolean() ? Act.LAUGH : Act.TAUNT : Act.WATCH, s == 1 ? 40 : 26, "");
            return;
        }
        plans(level, who, far);
        if (act() == Act.WATCH && left <= 0) left = 10;
    }

    private void works(ServerLevel level, LivingEntity who, Act a) {
        switch (a) {
            case SIGN -> {
                if (did == 1) dev.rick.jjk.core.domain.DomainCinematics.opening(this, domain(), a.lands);
                if (did == a.lands) {
                    sinceOpen = 0;
                    DomainManager.expand(this, domain());
                }
            }
            case VOLLEY -> {
                int n = (did - a.lands) / BEAT;
                if (did >= a.lands && (did - a.lands) % BEAT == 0 && n < 4) lands(level, who, n);
            }
            case BEAM -> pours(level, who);
            default -> {
                if (a.lands > 0 && did == a.lands) lands(level, who, 0);
            }
        }
    }

    // ---------------------------------------------------------------- where it is

    private void moves(ServerLevel level, @Nullable LivingEntity who) {
        Act a = act();
        Vec3 v = Vec3.ZERO;
        double over = down() ? 0 : hover();
        if (a == Act.GLIDE) {
            Vec3 d = to.subtract(position()).multiply(1, 0, 1);
            double fast = Math.min(d.length(), 0.85 * Math.min(1, did / 3.0));
            if (d.length() < 0.6 || horizontalCollision && did > 2) left = Math.min(left, 1);
            else v = d.normalize().scale(fast);
        } else if (a == Act.DIVE && who != null) {
            v = dives(level, who);
            if (act() == Act.DIVE && v != null) {
                setDeltaMovement(v);
                return;
            }
            v = Vec3.ZERO;
        } else if (did <= 4 && (a == Act.PALM || a == Act.SWAT) && who != null) {
            // (The last step into it.)
            Vec3 d = who.position().subtract(position()).multiply(1, 0, 1);
            if (d.length() > 1.9) v = d.normalize().scale(Math.min(0.9, (d.length() - 1.7) / (5 - did)));
        }
        Vec3 from = position(), g = Hazard.ground(level, from, 0.6, 12);
        // (So high up that there is no ground to be found: down, and not ever further up.)
        double up = g == from ? -4 : g.y + over - getY();
        // (Over an edge it comes down like anybody.)
        double vy = Math.abs(up) < 0.02 ? 0 : Mth.clamp(up * 0.35, down() ? -0.7 : -0.45, 0.4);
        setDeltaMovement(v.x, vy, v.z);
        resetFallDistance();
    }

    /** Up over your head, and a moment there; and down. */
    private @Nullable Vec3 dives(ServerLevel level, LivingEntity who) {
        if (did < 14) {
            Vec3 top = who.position().add(0, 6, 0), d = top.subtract(position());
            return d.scale(d.length() > 1.3 ? 1.3 / d.length() : 1).scale(0.55);
        }
        if (did < Act.DIVE.lands - 3) {
            to = who.position();
            return new Vec3(0, 0.03, 0);
        }
        boolean there = onGround() || did >= Act.DIVE.lands + 12 || getY() - Hazard.ground(level, position(), 0.4, 12).y < 0.35;
        if (!there) {
            Vec3 d = to.subtract(position()).multiply(1, 0, 1).scale(0.3);
            return new Vec3(d.x, -1.25, d.z);
        }
        lands(level, who, 0);
        return null;
    }

    private void faces(@Nullable LivingEntity who, Act a) {
        if (who == null || a == Act.DOWN || a == Act.SPENT || a == Act.REEL) return;
        // Once it is on its way it goes where it was going.
        boolean set = a.lands > 0 && did > a.lands - 4 && a != Act.VOLLEY && a != Act.RAISE && a != Act.BEAM && a != Act.STOMP;
        if (set) return;
        Vec3 d = who.position().subtract(position());
        float yaw = a == Act.BEAM && did > 6 ? entityData.get(AIM_Y) : (float) (Mth.atan2(-d.x, d.z) * Mth.RAD_TO_DEG);
        setYRot(Mth.approachDegrees(getYRot(), yaw, a == Act.GLIDE ? 30 : 14));
        setYBodyRot(getYRot());
        setYHeadRot(getYRot());
    }

    // ---------------------------------------------------------------- what it has to do it with

    protected Vec3 facing() {
        return Vec3.directionFromRotation(0, getYRot());
    }

    protected static Vec3 flat(Vec3 v) {
        v = v.multiply(1, 0, 1);
        return v.lengthSqr() < 1e-6 ? new Vec3(0, 0, 1) : v.normalize();
    }

    /** Where they will be in so many ticks, if they go on like that (some of it: nobody is hit for running in a straight line every time). */
    protected static Vec3 soon(LivingEntity who, double ticks) {
        Vec3 v = who.getKnownMovement().multiply(1, 0, 1);
        if (v.length() > 0.5) v = v.normalize().scale(0.5);
        return who.position().add(v.scale(ticks * 0.75));
    }

    protected Hazard sets(ServerLevel level, Hazard.Kind kind, Vec3 at, Vec3 way, double size, Hazard.Blow blow) {
        if (kind == Hazard.Kind.COLUMN || kind == Hazard.Kind.FALL || kind == Hazard.Kind.FIELD) at = Hazard.ground(level, at, 3, 8);
        Hazard h = new Hazard(this, kind, at, way, (float) size, blow, null);
        hazards.add(h);
        h.tell(level);
        return h;
    }

    /** From one of its hands to there. */
    protected void throwsAt(ServerLevel level, Vec3 at, boolean right, double size, Hazard.Blow blow) {
        Vec3 f = facing(), from = position().add(0, getBbHeight() * 0.72, 0).add(f.scale(getBbWidth() * 0.9)).add(new Vec3(-f.z, 0, f.x).scale(right ? 0.45 : -0.45));
        sets(level, Hazard.Kind.FLY, from, at.subtract(from), size, blow);
    }

    public int hazards() {
        return hazards.size();
    }

    /** That gets them. Whether it went in. {@code hand}: by its own hand, and not by what it set going. */
    protected boolean strikes(ServerLevel level, LivingEntity e, Hazard.Blow b, Vec3 dir, boolean hand) {
        if (!Targeting.canTarget(this, e)) return false;
        float k = JJKConfig.get().disasters.damage;
        var hit = Hit.builder(this, b.source()).type(ModDamageTypes.TECHNIQUE).damage(b.damage() * k).tag(AttackTag.TECHNIQUE, b.weight() >= 1 ? AttackTag.HEAVY : AttackTag.AREA)
                .knockback(Knockback.directional(dir, b.push(), b.up())).origin(e.position().subtract(dir.scale(2)).add(0, 1, 0)).hitstun(b.weight() >= 1 ? 12 : 6).guardDamage(b.weight() >= 1.3f ? 3 : 1).noComboScaling();
        if (!hand) hit.tag(AttackTag.BLOCKABLE_360);
        var out = HitResolver.resolve(hit.build(), e).outcome();
        boolean went = out == HitResult.Outcome.HIT || out == HitResult.Outcome.GUARD_BROKEN;
        if (went) {
            if (b.weight() >= 0.9f) Blows.off(level, this, e, dir.scale(b.push()), b.weight());
            else Blows.frame(e, b.weight());
            Fx.play(level, "dis_gets_" + element().id, e.getBoundingBox().getCenter(), dir, b.weight(), e.getId());
        }
        return went;
    }

    /** Everybody in front of it, as far as its arm goes. */
    protected boolean swings(ServerLevel level, double reach, double wide, Hazard.Blow b) {
        Vec3 f = facing();
        boolean any = false;
        for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, getBoundingBox().inflate(reach, 1, reach), e -> e != this && e.isAlive())) {
            Vec3 d = e.position().subtract(position()).multiply(1, 0, 1);
            if (d.length() > reach + e.getBbWidth() / 2 || d.length() > 0.5 && d.normalize().dot(f) < wide) continue;
            any |= strikes(level, e, b, f, true);
        }
        return any;
    }

    public Vec3 aim() {
        return Vec3.directionFromRotation(entityData.get(AIM_X), entityData.get(AIM_Y));
    }

    /** Between its palms, held out that way. */
    public Vec3 palms(Vec3 at, Vec3 aim) {
        return at.add(0, getBbHeight() * 0.70, 0).add(aim.multiply(1, 0, 1).normalize().scale(getBbWidth() * 1.15));
    }

    /** How far it gets before something is in the way. */
    public double clear(Vec3 from, Vec3 aim) {
        var hit = level().clip(new ClipContext(from, from.add(aim.scale(REACH)), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, this));
        return hit.getType() == net.minecraft.world.phys.HitResult.Type.MISS ? REACH : hit.getLocation().distanceTo(from);
    }

    protected Hazard.Blow beam() {
        return new Hazard.Blow(2, 0.5, 0.02, 0.5f, getType().builtInRegistryHolder().key().identifier().getPath() + "_beam");
    }

    /** It comes round after you, but slower than you can go. */
    private void pours(ServerLevel level, LivingEntity who) {
        Vec3 mid = who.position().add(0, who.getBbHeight() * 0.55, 0), from = palms(position(), did < 8 ? flat(who.position().subtract(position())) : aim()), d = mid.subtract(from);
        float x = (float) (-Mth.atan2(d.y, d.horizontalDistance()) * Mth.RAD_TO_DEG), y = (float) (Mth.atan2(-d.x, d.z) * Mth.RAD_TO_DEG), by = did < 8 ? 180 : did < Act.BEAM.lands - 6 ? 4 : did < Act.BEAM.lands + 3 ? 0 : 1.7f;
        entityData.set(AIM_X, Mth.approachDegrees(entityData.get(AIM_X), x, by));
        entityData.set(AIM_Y, Mth.approachDegrees(entityData.get(AIM_Y), y, by));
        if (did < Act.BEAM.lands || did >= POURED) return;
        Vec3 aim = aim();
        from = palms(position(), aim);
        double far = clear(from, aim);
        if (did % 6 == 2 && far < REACH - 0.1) dev.rick.jjk.util.Destruction.sphere(level, from.add(aim.scale(far + 0.3)), 1.3, 6, 60, this, s -> true, "finger_bearer");
        if ((did - Act.BEAM.lands) % 5 != 1) return;
        Hazard.Blow b = beam();
        boolean end = did >= POURED - 5;
        if (end) b = new Hazard.Blow(b.damage() * 2, 1.5, 0.45, 1.2f, b.source());
        for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, new AABB(from, from.add(aim.scale(far))).inflate(WIDE), e -> e != this && e.isAlive())) {
            Vec3 m = e.getBoundingBox().getCenter().subtract(from);
            double along = m.dot(aim);
            if (along < 0 || along > far + 0.5 || m.subtract(aim.scale(along)).length() > WIDE + e.getBbWidth() / 2) continue;
            strikes(level, e, b, flat(aim), false);
        }
    }

    /** It sits this one out: here it is. */
    protected void spends(int ticks) {
        set(Act.SPENT, ticks, "");
        busy = 0;
    }

    // ---------------------------------------------------------------- what you do to it

    @Override
    public boolean hurtServer(ServerLevel level, DamageSource source, float amount) {
        if (source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)) return super.hurtServer(level, source, amount);
        Act a = act();
        Entity by = source.getEntity();
        if (a == Act.DOWN || finished || by == this || by instanceof Disaster || source.is(DamageTypeTags.IS_FALL) || source.is(DamageTypeTags.IS_FIRE) || source.is(DamageTypeTags.IS_DROWNING)) return false;
        if (a == Act.RAGE || a == Act.ENTER) amount *= 0.35f;
        if (a == Act.SPENT) amount *= 1.4f;
        else amount = takes(level, source, by, amount);
        boolean fatal = amount >= getHealth();
        if (fatal) amount = Math.max(0.01f, getHealth() - 1);
        if (!super.hurtServer(level, source, amount)) return false;
        if (by instanceof LivingEntity e) hurtBy = e;
        told(level, source, by, amount);
        if (fatal) {
            setHealth(1);
            hazards.clear();
            DomainInstance d = DomainManager.ownedBy(this);
            if (d != null) DomainManager.cancel(d, DomainInstance.EndReason.CANCELLED);
            set(Act.DOWN);
            return true;
        }
        // A domain takes all of its mind: hurt it enough in there, and it loses hold of it.
        DomainInstance d = DomainManager.ownedBy(this);
        if (d != null && d.phase() == DomainInstance.Phase.ACTIVE && (sinceOpen += amount) > getMaxHealth() * 0.09f) {
            DomainManager.cancel(d, DomainInstance.EndReason.CANCELLED);
            spends(100);
            return true;
        }
        if (act() == a && amount >= 9 && reelIn <= 0 && (a.idle() || a == Act.TAUNT || a == Act.LAUGH)) {
            reelIn = 90;
            set(Act.REEL);
        }
        return true;
    }

    private void told(ServerLevel level, DamageSource source, @Nullable Entity by, float amount) {
        Vec3 mid = getBoundingBox().getCenter(), at, dir;
        Entity thing = source.getDirectEntity();
        if (by instanceof LivingEntity e && (thing == null || thing == by)) {
            dir = e.getLookAngle();
            Vec3 eye = e.getEyePosition();
            at = eye.add(dir.scale(Math.max(0.3, mid.subtract(eye).dot(dir))));
            Vec3 off = at.subtract(mid);
            if (off.length() > 1) at = mid.add(off.normalize());
            dir = dir.scale(0.5).add(mid.subtract(eye).normalize().scale(0.5));
        } else {
            at = mid;
            Vec3 o = thing != null ? thing.position() : source.getSourcePosition();
            dir = o == null ? new Vec3(0, -0.2, 1) : mid.subtract(o);
        }
        Fx.play(level, "bearer_hurt", at, dir.lengthSqr() < 1e-6 ? new Vec3(0, 0, 1) : dir.normalize(), amount, getId());
    }

    private void end(ServerLevel level) {
        finished = true;
        Fx.play(level, "dis_ends_" + element().id, position(), Vec3.ZERO, 1, getId());
        DamageSource s = hurtBy == null ? damageSources().genericKill() : ModDamageTypes.source(level, ModDamageTypes.MELEE, hurtBy, hurtBy);
        setHealth(0);
        die(s);
        remove(RemovalReason.KILLED);
    }

    @Override
    public boolean isPushable() {
        return false;
    }

    @Override
    public boolean onClimbable() {
        return false;
    }

    @Override
    public boolean isPushedByFluid() {
        return false;
    }

    @Override
    public boolean removeWhenFarAway(double d) {
        return false;
    }
}
