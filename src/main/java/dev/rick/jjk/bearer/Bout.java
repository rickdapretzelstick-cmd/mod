package dev.rick.jjk.bearer;

import dev.rick.jjk.JJK;
import dev.rick.jjk.core.combat.Combat;
import dev.rick.jjk.core.combat.CombatStatus;
import dev.rick.jjk.core.world.WorldRestoration;
import dev.rick.jjk.registry.ModEntities;
import dev.rick.jjk.util.Motion;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/**
 * One player, the Finger Bearer, and a hall that can't be there (docs/FINGER_BEARER.md): the detention centre's inside ({@link Chamber}), far
 * under the ground for each who fights in it, and whole again for the next ({@code tools/gen_sanctums.py}, {@code detention}). Nobody dies of it. Whoever calls one up
 * ({@code hush/StarCall}) asks it every tick how it goes.
 */
public final class Bout {
    public enum How { ON, WON, LOST }

    private static final String HALL = "detention_hall";
    /** Its heart in its template; how far down it is; how far out the floor goes, and the whole of it. */
    private static final int HEART_X = 23, HEART_Y = 4, UNDER = 46, FLOOR = 18, SLOTS = 16, GRID = 64, WHOLE = 23, HIGH = 20;
    /** You are in there a moment before it is; and, beaten, a moment longer. */
    private static final int COMES = 40, BEATEN = 45;
    /** How long there is nothing but what is left of it. */
    private static final int GONE = 60;

    /** The first time anybody sees it ({@code client/bearer/ChamberClient} has the pictures): there is a finger hanging in the air at the far end, and all
     * there is of spite in the place comes down and goes round it; round that it puts itself together; it is awake, and screams; it is down on
     * the floor. Then they have their own eyes back, and there it is. */
    public static final int LIT = 12, GATHERS = 52, WAKES = 113, LANDS = 158, GIVEN = 176;
    /** How high up that is, and where (from the middle of the floor). */
    public static final double HANGS = 1.9, AT = 4;

    private static final List<Bout> ALL = new ArrayList<>();

    private final ServerPlayer hero;
    private final ServerLevel level;
    private final BlockPos floor;
    @Nullable private FingerBearer curse;
    private final boolean rises, met;
    private int age, over, fell;
    private How how = How.ON;

    private Bout(ServerPlayer hero, ServerLevel level, BlockPos floor, boolean rises, boolean met) {
        this.rises = rises;
        this.met = met;
        this.hero = hero;
        this.level = level;
        this.floor = floor;
    }

    public static void init() {
        // (What would have killed them has beaten them; and what has beaten them leaves it at that.)
        ServerLivingEntityEvents.ALLOW_DEATH.register((e, source, amount) -> {
            Bout b = of(e);
            if (b == null || source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)) return true;
            e.setHealth(Math.max(1, e.getMaxHealth() / 2));
            b.lose();
            return false;
        });
        ServerLivingEntityEvents.ALLOW_DAMAGE.register((e, source, amount) -> {
            Bout b = of(e);
            return b == null || b.over == 0 && b.fell == 0 && b.how == How.ON && !b.enters() || source.is(DamageTypeTags.BYPASSES_INVULNERABILITY);
        });
        ServerLifecycleEvents.SERVER_STOPPING.register(s -> List.copyOf(ALL).forEach(Bout::close));
    }

    /** The one {@code e} is fighting in, or null. */
    @Nullable
    public static Bout of(Entity e) {
        for (Bout b : ALL) if (b.hero == e) return b;
        return null;
    }

    /** The middle of its floor, for a corridor with its heart there. */
    public static BlockPos under(ServerLevel level, BlockPos heart) {
        return heart.atY(Math.max(level.getMinY() + HEART_Y + 2, heart.getY() - UNDER));
    }

    /** Somewhere nobody is fighting, under the detention centre whose heart is at {@code chamber}: there are as many of its hall as are needed. Null: all of those are taken. */
    @Nullable
    public static BlockPos free(ServerLevel level, BlockPos chamber) {
        for (int i = 0; i < SLOTS; i++) {
            BlockPos at = chamber.offset((i % 4) * GRID - GRID, 0, (i / 4) * GRID - GRID).atY(level.getMinY() + HEART_Y + 2);
            if (!busy(level, at)) return at;
        }
        return null;
    }

    public static boolean busy(ServerLevel level, BlockPos floor) {
        return ALL.stream().anyMatch(b -> b.level == level && b.floor.equals(floor));
    }

    /** What all of it stands in: everything there has to be loaded before {@link #open}. */
    public static List<Vec3> corners(BlockPos floor) {
        List<Vec3> out = new ArrayList<>();
        for (int x = -1; x <= 1; x += 2) for (int z = -1; z <= 1; z += 2) out.add(Vec3.atBottomCenterOf(floor.offset(x * 14, 0, z * 14)));
        return out;
    }

    private AABB hall() {
        return new AABB(floor).inflate(FLOOR + 5, 0, FLOOR + 5).setMinY(floor.getY() - 3).setMaxY(floor.getY() + HIGH);
    }

    /** Puts the hall there, as if nobody ever had been in it; null if there is none to put. The player is still to be taken to {@link #start}.
     * {@code rises}: beaten, it gets up again (for the one scene it is in); otherwise that is the end of it. */
    @Nullable
    public static Bout open(ServerPlayer hero, ServerLevel level, BlockPos floor, boolean rises) {
        return open(hero, level, floor, rises, true);
    }

    /** {@code met}: they know what it looks like; otherwise it makes an entrance first. */
    @Nullable
    public static Bout open(ServerPlayer hero, ServerLevel level, BlockPos floor, boolean rises, boolean met) {
        var template = level.getServer().getStructureTemplateManager().get(JJK.id(HALL)).orElse(null);
        if (template == null) return null;
        Bout b = new Bout(hero, level, floor, rises, met);
        AABB all = new AABB(floor).inflate(WHOLE + 1, HIGH + 2, WHOLE + 1);
        WorldRestoration.forget(level, all);
        for (FingerBearer old : level.getEntitiesOfClass(FingerBearer.class, all)) old.discard();
        BlockPos corner = floor.offset(-HEART_X, -HEART_Y, -HEART_X);
        template.placeInWorld(level, corner, corner, new StructurePlaceSettings().setKnownShape(true).setIgnoreEntities(true), level.getRandom(), Block.UPDATE_CLIENTS);
        ALL.add(b);
        return b;
    }

    /** Where they come in, and which way they look (at where it will be). */
    public Vec3 start() {
        return Vec3.atBottomCenterOf(floor.offset(0, 0, -7));
    }

    public float yaw() {
        return 0;
    }

    @Nullable
    public FingerBearer curse() {
        return curse;
    }

    /** Whether it is still making its entrance: nobody does anything to anybody. */
    public boolean enters() {
        return !met && age < GIVEN;
    }

    /** Where it is meanwhile, and what it is up to. */
    private void entrance() {
        Combat.state(hero).set(CombatStatus.REACHING, 4);
        if (curse == null) return;
        switch (age) {
            case 1 -> curse.setMinds(false);
            case GIVEN - 1 -> {
                stand(0);
                curse.setNoGravity(false);
                curse.set(FingerBearer.Mood.TAUNT, FingerBearer.Mood.TAUNT.ticks);
                curse.setMinds(true);
                return;
            }
            default -> {}
        }
        if (age >= GIVEN) return;
        if (curse.mood() != FingerBearer.Mood.ARRIVE) curse.set(FingerBearer.Mood.ARRIVE, GIVEN);
        double k = Mth.clamp((LANDS - age) / 7.0, 0, 1);
        stand(HANGS * k * (2 - k));
    }

    /** How much of it there is, {@code t} ticks in. */
    public static float built(float t) {
        return Mth.clamp((t - GATHERS) / 56, 0, 1);
    }

    private void stand(double up) {
        Vec3 at = Vec3.atBottomCenterOf(floor).add(0, up, AT);
        curse.setNoGravity(up > 0);
        curse.setDeltaMovement(Vec3.ZERO);
        curse.setPos(at);
        curse.setYRot(180);
        curse.setYHeadRot(180);
        curse.setYBodyRot(180);
    }

    private void lose() {
        if (over > 0 || fell > 0 || how != How.ON) return;
        over = age;
        Combat.state(hero).clearAll();
        if (curse != null) {
            curse.setMinds(false);
            curse.set(FingerBearer.Mood.TAUNT, BEATEN);
        }
    }

    /** Once a tick. When it is over, one way or the other, there is no more of it ({@link #close}). */
    public How step() {
        if (how != How.ON) return how;
        age++;
        if (hero.isRemoved() || !hero.isAlive() || hero.level() != level) return end(How.LOST);
        if (over > 0) return age - over > BEATEN ? end(How.LOST) : How.ON;
        // (There is no outside to it.)
        if (!hall().contains(hero.position())) {
            hero.teleportTo(level, start().x, start().y, start().z, Set.of(), hero.getYRot(), hero.getXRot(), true);
            Motion.set(hero, Vec3.ZERO);
        }
        if (fell > 0) return age - fell > GONE ? end(How.WON) : How.ON;
        if (curse == null) {
            if (met && age < COMES) return How.ON;
            curse = ModEntities.FINGER_BEARER.create(level, EntitySpawnReason.EVENT);
            if (curse == null) return end(How.LOST);
            Vec3 at = Vec3.atBottomCenterOf(floor).add(0, met ? 0 : HANGS, AT);
            curse.snapTo(at.x, at.y, at.z, 180, 0);
            curse.setOnly(hero);
            curse.setPersistenceRequired();
            curse.setBeaten(() -> {
                if (rises) end(How.WON);
                else fell = age;
            }, rises);
            if (!met) {
                curse.setMinds(false);
                curse.setNoGravity(true);
                curse.set(FingerBearer.Mood.ARRIVE, GIVEN);
            }
            level.addFreshEntity(curse);
        } else if (curse.isRemoved()) return end(How.LOST);
        else if (!hall().contains(curse.position())) curse.setPos(Vec3.atBottomCenterOf(floor));
        if (enters()) entrance();
        return how;
    }

    private How end(How h) {
        how = h;
        close();
        return h;
    }

    public void close() {
        ALL.remove(this);
        if (curse != null) curse.discard();
        curse = null;
    }
}
