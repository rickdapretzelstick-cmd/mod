package dev.rick.jjk.disaster;

import dev.rick.jjk.bearer.Entrance;
import dev.rick.jjk.bearer.Blows;
import dev.rick.jjk.bearer.Route;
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
    /** How far off it can still get you with what goes straight; how far a flame goes ({@link Act#FLAME}), and how wide it is to either side (degrees). */
    public static final double REACH = 34, FLAME_FAR = 8.5, FLAME_WIDE = 15;
    /** When a flame ends, and how far to either side it starts and stops. */
    public static final int FLAMED = 54, FLAME_FROM = 52;
    /** How much is left when it gets serious, when it opens its domain, and when it stops holding back. */
    public static final float SERIOUS = 0.67f, OPENS = 0.48f, LAST = 0.26f;

    private static final EntityDataAccessor<Integer> WATCHED = SynchedEntityData.defineId(Disaster.class, EntityDataSerializers.INT), ACT = SynchedEntityData.defineId(Disaster.class, EntityDataSerializers.INT),
            STAGE = SynchedEntityData.defineId(Disaster.class, EntityDataSerializers.INT), TURN = SynchedEntityData.defineId(Disaster.class, EntityDataSerializers.INT),
            /** What it is by now: {@link Hanami} with its arm bare, {@link Dagon} with a name. */
            FORM = SynchedEntityData.defineId(Disaster.class, EntityDataSerializers.INT),
            /** How often it has been in one place and then in another. */
            GONE = SynchedEntityData.defineId(Disaster.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Float> AIM_X = SynchedEntityData.defineId(Disaster.class, EntityDataSerializers.FLOAT), AIM_Y = SynchedEntityData.defineId(Disaster.class, EntityDataSerializers.FLOAT),
            /** Whatever it is that builds up in it: {@link Jogo}'s temper, how much is left of {@link Hanami}'s boughs. */
            GAUGE = SynchedEntityData.defineId(Disaster.class, EntityDataSerializers.FLOAT), WHOLE = SynchedEntityData.defineId(Disaster.class, EntityDataSerializers.FLOAT),
            /** How far what it is pouring out gets, just now; 0: it isn't. */
            BEAM = SynchedEntityData.defineId(Disaster.class, EntityDataSerializers.FLOAT);
    /** There is nothing there, yet. */
    private static final EntityDataAccessor<Boolean> BIDES = SynchedEntityData.defineId(Disaster.class, EntityDataSerializers.BOOLEAN);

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
    private int lastIn, held, reelIn, greatIn = 170;
    /** Which of the great ones it is at. */
    protected int great;
    @Nullable protected DisasterBeam pours;
    private float sinceOpen;
    protected boolean opened;
    /** Client: when this act began (its own ticks). */
    public int began;
    /** Client: how often it has done that, when it last did, and from where. */
    public int gone, goneAt;
    public Vec3 goneFrom = Vec3.ZERO;
    private Vec3 wasAt = Vec3.ZERO;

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

    /** What else comes of something that goes on by itself ({@link Hazard.Kind#MOUNT}). */
    void goesOn(ServerLevel level, Hazard h, int t) {}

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
        b.define(FORM, 0);
        b.define(GONE, 0);
        b.define(AIM_X, 0f);
        b.define(AIM_Y, 0f);
        b.define(GAUGE, 0f);
        b.define(WHOLE, 1f);
        b.define(BEAM, 0f);
        b.define(BIDES, false);
    }

    @Override
    public void onSyncedDataUpdated(EntityDataAccessor<?> key) {
        super.onSyncedDataUpdated(key);
        // (TURN: the same thing twice running is still twice.)
        if (TURN.equals(key)) began = tickCount;
        if (FORM.equals(key)) refreshDimensions();
        if (!GONE.equals(key) || !level().isClientSide() || tickCount == 0) return;
        // (There is no way in between: it doesn't glide there.)
        var glides = getInterpolation();
        if (glides.hasActiveInterpolation()) {
            setPos(glides.target().position());
            glides.cancel();
        }
        setOldPosAndRot();
        gone++;
        goneAt = tickCount;
        goneFrom = wasAt;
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

    public int form() {
        return entityData.get(FORM);
    }

    public void form(int to) {
        entityData.set(FORM, to);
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

    /** How far its beam gets, if there is one. */
    public float beam() {
        return entityData.get(BEAM);
    }

    void beam(float far) {
        entityData.set(BEAM, far);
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

    /** It hasn't noticed anybody yet, and nobody gets anywhere with it till it has: it stands there with its back to them. */
    public void bide() {
        entityData.set(BIDES, true);
    }

    public boolean bides() {
        return entityData.get(BIDES);
    }

    /** Whether {@code p} has seen one of them arrive. */
    public static boolean seen(Player p, Element e) {
        return p.getAttachedOrElse(ModAttachments.TAUNTED, List.of()).contains("disaster/" + e.id);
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

    // ---------------------------------------------------------------- what it has set going that is not a place

    private record Later(int at, Runnable what) {}

    private final List<Later> later = new ArrayList<>();

    /** That, in so many ticks; unless it is done for by then. */
    protected void later(int ticks, Runnable what) {
        later.add(new Later(tickCount + ticks, what));
    }

    private int round, went, roundSince;
    @Nullable private Hazard.Blow bites;
    private double bitesWide;

    /** How many are still about it ({@link Hazard#orbits}). */
    public int about() {
        return round - went;
    }

    /** So many of them come, hang about it, and then go for you one by one, whatever it is doing by then. */
    protected void calls(ServerLevel level, int n, double wide, Hazard.Blow b) {
        round = n;
        went = 0;
        roundSince = tickCount;
        bites = b;
        bitesWide = wide;
        Fx.play(level, "dis_orbit_" + element().id, position(), Vec3.ZERO, n, getId());
    }

    private void loses(ServerLevel level) {
        if (about() > 0) Fx.play(level, "dis_orbitend_" + element().id, position(), Vec3.ZERO, 1, getId());
        round = went = 0;
    }

    private void sends(ServerLevel level, LivingEntity who) {
        int t = tickCount - roundSince;
        while (about() > 0 && t >= Hazard.goes(element(), went)) {
            Vec3 from = Hazard.orbits(element(), position(), getBbHeight(), went, round, t), at = soon(who, from.distanceTo(who.position()) / Hazard.FLY_FAST * 0.7).add(0, who.getBbHeight() * 0.55, 0);
            went++;
            if (bites != null) sets(level, Hazard.Kind.FLY, from, at.subtract(from), bitesWide, bites);
        }
    }

    private void settle() {
        // (It has had its rest already, if all it did was move or talk.)
        boolean idle = act() == Act.GLIDE || act() == Act.TAUNT || act() == Act.LAUGH;
        rest = idle ? 2 + getRandom().nextInt(4) : switch (stage()) { case 1 -> 14; case 2 -> 8; default -> 5; } + getRandom().nextInt(10);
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
        wasAt = position();
        if (!(level() instanceof ServerLevel level)) return;
        for (Later l : List.copyOf(later)) if (l.at <= tickCount) {
            later.remove(l);
            if (!finished && !down()) l.what.run();
        }
        for (Hazard h : List.copyOf(hazards)) h.tick(level);
        hazards.removeIf(h -> h.over);
        if (pours != null) {
            Act a = act();
            if (!isAlive() || a != Act.PYRE && a != Act.CANNON && a != Act.PRESS) stops();
            else pours.tick();
        }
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
        if (bides() && !minds) {
            setDeltaMovement(Vec3.ZERO);
            Player p = level.getNearestPlayer(this, 48);
            if (p != null) turns(Mth.approachDegrees(getYRot(), Entrance.away(Entrance.yawTo(position(), p.position())), tickCount < 3 ? 360 : 2));
            return;
        }
        LivingEntity who = level.getNearestPlayer(getX(), getY(), getZ(), SEES, e -> e instanceof Player p && p.isAlive() && !p.isSpectator() && (!p.isCreative() || !minds || hurtBy == p));
        entityData.set(WATCHED, who == null ? 0 : who.getId());
        entityData.set(WHOLE, getHealth() / getMaxHealth());
        left--;
        did++;
        reelIn--;
        greatIn--;
        lastIn--;
        Act a = act();
        if (a == Act.DOWN) {
            if (left <= 0 && !finished) end(level);
        } else if (who == null) {
            if (a != Act.WATCH) set(Act.WATCH);
            if (left < 1) left = 20;
        } else {
            if (down()) loses(level);
            else sends(level, who);
            double far = who.position().subtract(position()).horizontalDistance();
            if (a == Act.ENTER || a == Act.ARRIVE) enters(who);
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
        boolean bided = bides(), first = false;
        if (act() == Act.ARRIVE) return;
        // (Everybody who is there for it sees it, and every one of them only once.)
        for (Player p : level().players()) {
            if (p.distanceTo(this) > SEES || !p.isAlive() || p.isSpectator() || seen(p, element())) continue;
            first = true;
            List<String> all = new ArrayList<>(p.getAttachedOrElse(ModAttachments.TAUNTED, List.of()));
            all.add("disaster/" + element().id);
            p.setAttached(ModAttachments.TAUNTED, List.copyOf(all));
            Statuses.apply(p, CombatStatus.TOYED, Act.ARRIVE.ticks);
            Statuses.apply(p, CombatStatus.DREAD, Act.ARRIVE.ticks);
        }
        if (first || bided) set(Act.ARRIVE);
        entityData.set(BIDES, false);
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
            turns(level, s);
            return;
        }
        if (!opened && w <= OPENS && JJKConfig.get().disasters.domains && DomainManager.ownedBy(this) == null && far < 18) {
            opened = true;
            set(Act.SIGN);
            return;
        }
        if (s == 3 && lastIn <= 0) {
            lastIn = 700;
            last(level, who, !lasted);
            lasted = true;
            return;
        }
        // (What it is called a disaster for; and in its own domain there is nothing to keep it from that.)
        DomainInstance open = DomainManager.ownedBy(this);
        if (open != null && open.phase() == DomainInstance.Phase.ACTIVE) greatIn = Math.min(greatIn, 110);
        if (greatIn <= 0 && far < 24 && greats(level, who, far)) {
            greatIn = s == 1 ? 420 : s == 2 ? 320 : 230;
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

    /** One of the great ones; whether there was one to be had. */
    protected boolean greats(ServerLevel level, LivingEntity who, double far) {
        return false;
    }

    // ---------------------------------------------------------------- all of it, one way

    /** From the first of such an act to the last of it: it follows {@code who} slowly, and until {@code ends} it pours. */
    protected void pours(ServerLevel level, LivingEntity who, int lands, int ends, java.util.function.Supplier<DisasterBeam> beam) {
        Vec3 mid = who.position().add(0, who.getBbHeight() * 0.5, 0), from = palms(position(), did < 4 ? flat(who.position().subtract(position())) : aim());
        // (It makes up its mind a moment before; and once it is out it is heavy.)
        if (did < lands - 7) aims(mid.subtract(from), did < 4 ? 180 : 3.4f);
        else if (did >= lands) aims(mid.subtract(from), 0.9f);
        if (did == 3) {
            stops();
            pours = beam.get();
            // (A clash asks how good each of them is as it begins.)
            dev.rick.jjk.core.domain.clash.ClashManager.setBotSkill(this, 0.40f + 0.12f * stage());
            dev.rick.jjk.core.clash.BeamClashManager.threaten(pours, level.getGameTime() + lands - did);
        }
        if (pours == null) return;
        if (did == lands) pours.fire();
        else if (did >= ends) stops();
    }

    private void stops() {
        if (pours != null) pours.stop();
        pours = null;
    }

    /** Somebody has answered it: it stands there and holds on. */
    void presses(Vec3 dir) {
        aims(dir, 180);
        set(Act.PRESS);
    }

    /** It had the better of that. */
    void pressed(int more) {
        if (act() == Act.PRESS) left = more;
    }

    /** And that, it did not: back it comes, all of it. */
    void beaten(@Nullable LivingEntity by) {
        pours = null;
        if (finished || !(level() instanceof ServerLevel level)) return;
        if (by != null) hurtServer(level, ModDamageTypes.source(level, ModDamageTypes.TECHNIQUE, by, by), getMaxHealth() * 0.07f);
        if (act() != Act.DOWN) spends(140);
    }

    /** It gets serious, and lets you know. */
    protected void turns(ServerLevel level, int stage) {
        set(Act.RAGE);
    }

    /** The one thing it has been saving. */
    protected void last(ServerLevel level, LivingEntity who, boolean first) {
        set(Act.RAISE, first ? "first" : "");
    }

    /** All of an act, and not only when it lands. */
    protected void works(ServerLevel level, LivingEntity who, Act a) {
        switch (a) {
            case SIGN -> {
                if (did == 1) dev.rick.jjk.core.domain.DomainCinematics.opening(this, domain(), a.lands);
                if (did == a.lands) {
                    sinceOpen = 0;
                    DomainManager.expand(this, domain());
                }
            }
            default -> {
                if (a != Act.GLIDE && a != Act.DIVE) for (int i = 0; i < a.beats.length; i++) if (did == a.beats[i] && act() == a) lands(level, who, i);
            }
        }
    }

    // ---------------------------------------------------------------- where it is

    private void moves(ServerLevel level, @Nullable LivingEntity who) {
        Act a = act();
        Vec3 v = Vec3.ZERO;
        double over = down() ? 0 : Math.max(hover(), lifts(a));
        if (a == Act.GLIDE) {
            if (did == a.lands) slips(level, to);
        } else if (a == Act.DIVE && who != null) {
            v = dives(level, who);
            if (act() == Act.DIVE && v != null) {
                setDeltaMovement(v);
                return;
            }
            v = Vec3.ZERO;
        } else if (a == Act.RIDE && did > a.lands && did < a.ticks - 12) {
            v = rides();
        } else if (a == Act.PYRE || a == Act.CANNON || a == Act.PRESS) {
            v = recoils(a);
        } else if (a == Act.COMBO && who != null && coming(a) > 0 && coming(a) <= 5) {
            Vec3 d = who.position().subtract(position()).multiply(1, 0, 1);
            if (d.length() > 2.0) v = d.normalize().scale(Math.min(0.55, (d.length() - 1.8) / coming(a)));
        } else if (did <= 4 && (a == Act.PALM || a == Act.SWAT) && who != null) {
            // (The last step into it.)
            Vec3 d = who.position().subtract(position()).multiply(1, 0, 1);
            if (d.length() > 1.9) v = d.normalize().scale(Math.min(0.9, (d.length() - 1.7) / (5 - did)));
        }
        if (a == Act.ARRIVE && who != null && Entrance.walks(did) && distanceTo(who) > 6) v = flat(who.position().subtract(position())).scale(Entrance.PACE);
        Vec3 from = position(), g = Hazard.ground(level, from, 0.6, 12);
        // (It never goes over an edge because it was after somebody.)
        if (v.lengthSqr() > 0 && g != from && drops(level, from.add(v.normalize().scale(1.2 + v.length() * 2)))) v = Vec3.ZERO;
        // (So high up that there is no ground to be found: down, and not ever further up.)
        double up = g == from ? -4 : g.y + over - getY();
        // (Over an edge it comes down like anybody.)
        double vy = Math.abs(up) < 0.02 ? 0 : Mth.clamp(up * 0.35, down() ? -0.7 : -0.45, 0.4);
        if (lifts(a) > 0) vy = Mth.clamp(up * 0.3, -0.45, 0.75);
        setDeltaMovement(v.x, vy, v.z);
        resetFallDistance();
    }

    /** Whether there is nothing there to stand on, or a long way down to it. */
    private static boolean drops(ServerLevel level, Vec3 at) {
        return Hazard.ground(level, at.add(0, 0.5, 0), 1, 13).equals(at.add(0, 0.5, 0));
    }

    /** How many ticks it is to the next of an act's blows; 0: there are no more. */
    private int coming(Act a) {
        for (int b : a.beats) if (b >= did) return b - did + 1;
        return 0;
    }

    /** How far off the ground it takes itself for that. */
    protected double lifts(Act a) {
        return 0;
    }

    /** Something that strong shoves back: off it slides with its heels in the ground, until it has hold of it; and then, a little at a time, it takes that back. */
    private Vec3 recoils(Act a) {
        if (beam() <= 0) return Vec3.ZERO;
        Vec3 back = flat(aim()).scale(-1);
        if (a == Act.PRESS) return Vec3.ZERO;
        int t = did - a.lands;
        return back.scale(t < 16 ? 0.17 * (1 - t / 16.0) : t > 26 ? -0.022 : 0);
    }

    protected Vec3 rides() {
        return Vec3.ZERO;
    }

    /**
     * It is there. Nobody sees it go, but it went round whatever is in the way ({@link Route}), and how is told to everybody, who see it that long for
     * a moment. Whether there was a way.
     */
    protected boolean slips(ServerLevel level, Vec3 where) {
        Vec3 from = position();
        for (double k = 1; k > 0.15; k -= 0.17) {
            Vec3 at = Hazard.ground(level, from.lerp(where, k), 2.2, 6);
            at = at.add(0, hover(), 0);
            if (at.distanceTo(from) < 0.8 || drops(level, at) || !level.noCollision(this, getType().getDimensions().makeBoundingBox(at.add(0, 0.05, 0)).deflate(0.1))) continue;
            Vec3 a = from.add(0, -hover(), 0), b = at.add(0, -hover(), 0);
            if (Route.find(level, Route.between(level, this, a, b), a, b) == null) continue;
            setPos(at);
            setOldPosAndRot();
            setDeltaMovement(Vec3.ZERO);
            needsSync = true;
            entityData.set(GONE, entityData.get(GONE) + 1);
            return true;
        }
        return false;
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
        if (a == Act.ARRIVE) {
            turns(Entrance.yaw(did, getYRot(), Entrance.yawTo(position(), who.position())));
            return;
        }
        int next = coming(a);
        boolean set = switch (a) {
            case VOLLEY, RAISE, STOMP, SWARM, WARD, PILLAR, GLIDE, EVOLVE, SPEW, ERUPT, FOREST, CRUSH, TIDE, SHOAL, DEEP -> false;
            case TOUCH -> did >= a.lands;
            case RIDE -> did > 6;
            case COMBO, SWIM -> next == 0 || next < 3;
            case CANNON, FLAME, PYRE, PRESS -> false;
            default -> a.lands > 0 && did > a.lands - 4;
        };
        if (set) return;
        Vec3 d = who.position().subtract(position());
        boolean aimed = a == Act.PRESS || (a == Act.CANNON || a == Act.PYRE) && did > 6 || a == Act.FLAME && did >= a.lands - 6;
        float yaw = aimed ? entityData.get(AIM_Y) : (float) (Mth.atan2(-d.x, d.z) * Mth.RAD_TO_DEG);
        setYRot(Mth.approachDegrees(getYRot(), yaw, a == Act.GLIDE || a == Act.SWIM ? 60 : aimed || a == Act.COMBO ? 24 : 14));
        setYBodyRot(getYRot());
        setYHeadRot(getYRot());
    }

    private void turns(float yaw) {
        setYRot(yaw);
        setYBodyRot(yaw);
        setYHeadRot(yaw);
    }

    // ---------------------------------------------------------------- what it has to do it with

    protected Vec3 facing() {
        return Vec3.directionFromRotation(0, getYRot());
    }

    static Vec3 flat(Vec3 v) {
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
        if (kind == Hazard.Kind.COLUMN || kind == Hazard.Kind.FALL || kind == Hazard.Kind.FIELD || kind == Hazard.Kind.VINE) at = Hazard.ground(level, at, 3, 8);
        else if (kind == Hazard.Kind.MOUNT || kind == Hazard.Kind.CAGE || kind == Hazard.Kind.LEAP || kind == Hazard.Kind.STORM) at = Hazard.rim(level, at, size);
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
        return hazards.size() + about();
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
        return clear(from, aim, REACH);
    }

    public double clear(Vec3 from, Vec3 aim, double most) {
        var hit = level().clip(new ClipContext(from, from.add(aim.scale(most)), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, this));
        return hit.getType() == net.minecraft.world.phys.HitResult.Type.MISS ? most : hit.getLocation().distanceTo(from);
    }

    /** It looks that way, or comes round to it by so many degrees at most. */
    protected void aims(Vec3 d, float by) {
        aims((float) (-Mth.atan2(d.y, d.horizontalDistance()) * Mth.RAD_TO_DEG), (float) (Mth.atan2(-d.x, d.z) * Mth.RAD_TO_DEG), by);
    }

    protected void aims(float x, float y, float by) {
        entityData.set(AIM_X, Mth.approachDegrees(entityData.get(AIM_X), x, by));
        entityData.set(AIM_Y, Mth.approachDegrees(entityData.get(AIM_Y), y, by));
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
        if (a == Act.DOWN || a == Act.ARRIVE || bides() || finished || by == this || by instanceof Disaster || source.is(DamageTypeTags.IS_FALL) || source.is(DamageTypeTags.IS_FIRE) || source.is(DamageTypeTags.IS_DROWNING)) return false;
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
            later.clear();
            stops();
            loses(level);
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
    public void remove(RemovalReason reason) {
        if (!level().isClientSide()) stops();
        super.remove(reason);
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
