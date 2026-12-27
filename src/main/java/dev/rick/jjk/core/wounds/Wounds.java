package dev.rick.jjk.core.wounds;

import dev.rick.jjk.JJK;
import dev.rick.jjk.core.combat.AttackTag;
import dev.rick.jjk.core.combat.Combat;
import dev.rick.jjk.core.combat.CombatStatus;
import dev.rick.jjk.core.combat.Hit;
import dev.rick.jjk.core.wounds.Wound.Hue;
import dev.rick.jjk.core.wounds.Wound.Kind;
import dev.rick.jjk.entity.TrainingDummy;
import dev.rick.jjk.registry.ModAttachments;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.tags.ItemTags;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.Avatar;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Random;
import java.util.Set;
import java.util.WeakHashMap;

/**
 * What a fight leaves on a body, for everyone to see: each blow that hurts marks the place it landed with what it was
 * (a cut, a burn, a bruise...), as big as what it cost. The marks answer to health: they only ever close as far as it has
 * come back, and take their time about it, so that a meal does not wipe someone clean. A Jackpot closes them as they
 * open. Looks only; nothing reads them.
 */
public final class Wounds {
    /** The most one body carries: past it, the faintest goes. */
    public static final int MOST = 18;
    /** Seconds from half dead to unmarked, once the health is back. */
    private static final float SLOW = 28;
    /** Ticks a Jackpot leaves one open before it starts on it, and takes to close it. */
    private static final int SEEN = 5, SHUT = 22;

    private static final Random R = new Random();
    /** Whoever has any, so that nobody else has to be looked at. */
    private static final Set<LivingEntity> HURT = Collections.newSetFromMap(new WeakHashMap<>());
    /** Our own blow that is landing right now, which says more than its damage type does. */
    @Nullable private static Hit landing;

    private Wounds() {}

    /** A blow of ours is about to land ({@code null}: it has). */
    public static void landing(@Nullable Hit hit) {
        landing = hit;
    }

    public static boolean shows(Entity e) {
        return e instanceof Avatar || e instanceof TrainingDummy;
    }

    public static Wound.Body of(Entity e) {
        return e.getAttachedOrElse(ModAttachments.WOUNDS, Wound.Body.NONE);
    }

    public static void init() {
        ServerLivingEntityEvents.AFTER_DAMAGE.register((e, source, base, taken, blocked) -> hurt(e, source, taken));
        // (The one that kills is not told of by the event above.)
        ServerLivingEntityEvents.AFTER_DEATH.register((e, source) -> hurt(e, source, e.getMaxHealth() * 0.3f));
        ServerTickEvents.END_LEVEL_TICK.register(Wounds::tick);
        // Saved with them, so still theirs when they come back.
        net.fabricmc.fabric.api.event.lifecycle.v1.ServerEntityEvents.ENTITY_LOAD.register((e, level) -> {
            if (e instanceof LivingEntity le && shows(e) && !of(e).wounds().isEmpty()) HURT.add(le);
        });
    }

    // ---------------------------------------------------------------- opening

    /** What does a mark like that. {@code spread}: it takes in the whole side of them, not one place. */
    private record Look(Kind kind, Hue hue, boolean spread) {}

    private static void hurt(LivingEntity e, DamageSource source, float taken) {
        if (taken <= 0 || !shows(e) || !(e.level() instanceof ServerLevel level)) return;
        Hit hit = landing != null && (source.getEntity() == null || source.getEntity() == landing.attacker) ? landing : null;
        Look look = hit != null ? look(hit) : look(source);
        if (look == null) return;
        try {
            float size = Mth.clamp(taken / e.getMaxHealth(), 0.02f, 0.6f);
            open(level, e, look, size, source, hit);
        } catch (RuntimeException x) {
            // Never a blow lost over how it looks.
            JJK.LOGGER.warn("Could not mark {} for {}", e, source, x);
        }
    }

    private static final String[] BLADES = {"slash", "cleave", "dismantle", "blade", "steel", "sever", "miwa", "crosscut", "katana", "thorn", "sd_", "cl_", "cb_", "rising_cut",
            "malevolent", "tool_sever", "tool_flurry"};

    /** By what the move is: its name and its impact say so. Null: it leaves nothing. */
    @Nullable
    private static Look look(Hit hit) {
        String s = hit.source + " " + hit.impactFx;
        if (s.contains("unlimited_void") || s.contains("speech")) return null;
        if (s.contains("open")) return new Look(Kind.BURN, Hue.FIRE, true);
        if (s.contains("purple")) return new Look(Kind.BURN, Hue.PURPLE, true);
        if (s.contains("true_love")) return new Look(Kind.BURN, Hue.PINK, true);
        if (s.contains("every_last") || s.contains("eld_") || s.contains("granite") || s.contains("ryu_ray")) return new Look(Kind.BURN, Hue.BLUE, true);
        if (s.contains("ladder")) return new Look(Kind.BURN, Hue.FIRE, true);
        if (s.contains("beam")) return new Look(Kind.BURN, hit.attacker == null || s.contains("rifle") ? Hue.FIRE : Hue.BLUE, true);
        if (s.contains("red")) return new Look(Kind.BURN, Hue.RED, true);
        if (s.contains("bite") || s.contains("rifle_shot")) return new Look(Kind.HOLE, Hue.FIRE, false);
        if (s.contains("rough")) return new Look(Kind.SCRAPE, Hue.FIRE, true);
        if (s.contains("haft")) return new Look(Kind.BRUISE, Hue.FIRE, false);
        for (String b : BLADES) if (s.contains(b)) return new Look(Kind.CUT, Hue.FIRE, false);
        if (hit.has(AttackTag.EXPLOSION)) return new Look(Kind.SCRAPE, Hue.FIRE, true);
        return new Look(Kind.BRUISE, Hue.FIRE, false);
    }

    @Nullable
    private static Look look(DamageSource s) {
        if (s.is(DamageTypeTags.IS_DROWNING) || s.is(DamageTypeTags.IS_FREEZING) || s.is(DamageTypes.STARVE) || s.is(DamageTypes.MAGIC) || s.is(DamageTypes.INDIRECT_MAGIC)
                || s.is(DamageTypes.WITHER) || s.is(DamageTypes.FELL_OUT_OF_WORLD) || s.is(DamageTypes.GENERIC_KILL) || s.is(DamageTypes.OUTSIDE_BORDER)
                || s.is(DamageTypes.IN_WALL) || s.is(DamageTypes.DRAGON_BREATH)) return null;
        if (s.is(DamageTypeTags.IS_FIRE) || s.is(DamageTypeTags.IS_LIGHTNING)) return new Look(Kind.BURN, Hue.FIRE, false);
        if (s.is(DamageTypeTags.IS_EXPLOSION)) return new Look(Kind.BURN, Hue.FIRE, true);
        if (s.is(DamageTypeTags.IS_FALL) || s.is(DamageTypes.FLY_INTO_WALL)) return new Look(Kind.SCRAPE, Hue.FIRE, false);
        if (s.is(DamageTypeTags.IS_PROJECTILE) || s.is(DamageTypes.THORNS) || s.is(DamageTypes.CACTUS) || s.is(DamageTypes.SWEET_BERRY_BUSH) || s.is(DamageTypes.STING)
                || s.is(DamageTypes.STALAGMITE)) return new Look(Kind.HOLE, Hue.FIRE, false);
        ItemStack held = s.getWeaponItem();
        if (held != null && (held.is(ItemTags.SWORDS) || held.is(ItemTags.AXES))) return new Look(Kind.CUT, Hue.FIRE, false);
        // Claws and teeth, or a fist.
        if (s.is(DamageTypes.MOB_ATTACK) && held != null && held.isEmpty()) return new Look(Kind.SCRAPE, Hue.FIRE, false);
        return new Look(Kind.BRUISE, Hue.FIRE, false);
    }

    private static void open(ServerLevel level, LivingEntity e, Look look, float size, DamageSource source, @Nullable Hit hit) {
        double[] at = struck(e, source, hit);
        int n = !look.spread ? 1 : size > 0.3f ? 5 : size > 0.12f ? 3 : 2;
        List<Wound> all = new ArrayList<>(of(e).wounds());
        for (int i = 0; i < n; i++) {
            double x = at[0], y = at[1], z = at[2];
            int from = (int) at[3];
            if (look.spread) {
                // All over the side it came from.
                y = Mth.clamp((i == 0 ? Math.max(y, 3) : 7 + R.nextGaussian() * 8), -5, 21);
                if (from < 2) x = i == 0 ? x : Mth.clamp(R.nextGaussian() * 4.5, -7, 7);
                else z = R.nextGaussian();
            }
            double[] on = onto(x, y, z, from);
            int angle = R.nextInt(4) == 0 ? R.nextInt(32) : (R.nextBoolean() ? 4 : 23) + R.nextInt(6);
            float s = size / n;
            all.add(new Wound(look.kind, look.hue, (float) on[0], (float) on[1], (float) on[2], from, angle, s, s, R.nextInt(128), level.getGameTime()));
        }
        while (all.size() > MOST) {
            Wound least = Collections.min(all, java.util.Comparator.comparingDouble(Wound::amount));
            all.remove(least);
        }
        HURT.add(e);
        set(e, all, closing(e));
    }

    /** Where on them it landed, and from which side: x, y, z in the model's pixels, and {@link Wound#from}. */
    private static double[] struck(LivingEntity e, DamageSource source, @Nullable Hit hit) {
        if (source.is(DamageTypeTags.IS_FALL)) return new double[] {R.nextBoolean() ? -2 : 2, 14 + 8 * R.nextDouble(), -2, 0};
        if (hit == null && source.is(DamageTypeTags.IS_FIRE) && !source.is(DamageTypeTags.IS_PROJECTILE)) {
            // It takes them from the feet up, on every side.
            double up = R.nextDouble();
            return new double[] {R.nextInt(3) * 5 - 5, 22 - 24 * up * up, 0, R.nextInt(4)};
        }
        AABB box = e.getBoundingBox();
        Entity direct = source.getDirectEntity(), by = source.getEntity();
        Vec3 start = null, way = null;
        double loose = 1, lower = 0;
        boolean own = direct != null && direct != by;
        if (own) {
            way = direct.getDeltaMovement();
            start = direct.position();
            if (way.lengthSqr() > 1e-3) {
                way = way.normalize();
                start = start.subtract(way.scale(2));
            } else way = null;
            loose = 0.3;
        } else if (by instanceof LivingEntity a) {
            start = a.getEyePosition();
            way = a.getLookAngle();
            // (A fist does not go where the eyes are to the inch, and a flurry goes everywhere.)
            loose = 2.2;
            // Everyone looks at a face; most of what they throw lands under it.
            lower = 6;
        }
        if (start == null) start = hit != null ? hit.origin : source.getSourcePosition();
        if (start == null) start = e.position().add(R.nextGaussian(), 1, R.nextGaussian());
        Vec3 p = way == null ? null : box.inflate(0.15).clip(start, start.add(way.scale(48))).orElse(null);
        Vec3 mid = box.getCenter();
        if (p == null) {
            // Off to the side of where they look, or a blast: the part of them nearest to it, about the chest.
            p = new Vec3(Mth.clamp(start.x, box.minX, box.maxX), Mth.clamp(start.y, box.minY + 0.25 * box.getYsize(), box.maxY - 0.1), Mth.clamp(start.z, box.minZ, box.maxZ));
            loose = 3;
            way = null;
        }
        Vec3 in = (way != null ? way : mid.subtract(start)).multiply(1, way != null ? 1 : 0.4, 1);
        if (in.lengthSqr() < 1e-6) in = new Vec3(0, 0, 1);
        double yaw = Math.toRadians(e.yBodyRot), fx = -Math.sin(yaw), fz = Math.cos(yaw);
        Vec3 rel = p.subtract(e.position());
        // Forward is -z on the model, and their left is +x.
        double ahead = rel.x * fx + rel.z * fz, left = rel.x * fz - rel.z * fx, toAhead = in.x * fx + in.z * fz, toLeft = in.x * fz - in.z * fx;
        int from = in.normalize().y < -0.85 ? 4 : Math.abs(toAhead) >= Math.abs(toLeft) * 0.8 ? (toAhead < 0 ? 0 : 1) : toLeft > 0 ? 2 : 3;
        double k = 16 * 0.6 / e.getBbWidth();
        return new double[] {left * k * 1.4 + R.nextGaussian() * loose, 24 - 32 * rel.y / e.getBbHeight() + lower + R.nextGaussian() * (loose + lower * 0.3) * 1.3, -ahead * k, from};
    }

    /** The place on the skin that is, on whatever part of them is there. */
    private static double[] onto(double x, double y, double z, int from) {
        y = Mth.clamp(y, -7, 22);
        boolean head = y < 0, legs = y >= 12;
        double wide = head || legs ? 4 : 8, deep = head ? 4 : 2;
        x = Mth.clamp(x, 0.8 - wide, wide - 0.8);
        z = Mth.clamp(z, 0.6 - deep, deep - 0.6);
        return switch (from) {
            case 0 -> new double[] {x, y, -deep};
            case 1 -> new double[] {x, y, deep};
            case 2 -> new double[] {-wide, y, z};
            case 3 -> new double[] {wide, y, z};
            default -> new double[] {x, Math.abs(x) > 4 ? 0 : -8, z};
        };
    }

    // ---------------------------------------------------------------- closing

    private static boolean closing(LivingEntity e) {
        return Combat.has(e, CombatStatus.JACKPOT);
    }

    private static void set(LivingEntity e, List<Wound> all, boolean closing) {
        if (all.isEmpty()) e.removeAttached(ModAttachments.WOUNDS);
        else e.setAttached(ModAttachments.WOUNDS, new Wound.Body(List.copyOf(all), closing));
    }

    private static void tick(ServerLevel level) {
        if (HURT.isEmpty()) return;
        long now = level.getGameTime();
        for (LivingEntity e : List.copyOf(HURT)) {
            if (e.isRemoved()) HURT.remove(e);
            if (e.isRemoved() || e.level() != level || !e.isAlive()) continue;
            Wound.Body body = of(e);
            if (body.wounds().isEmpty()) {
                HURT.remove(e);
                continue;
            }
            boolean closing = closing(e);
            if (now % (closing ? 2 : 20) != 0 && closing == body.closing()) continue;
            List<Wound> next = heal(body.wounds(), 1 - e.getHealth() / e.getMaxHealth(), closing, closing ? 2 : 20, now);
            if (!next.equals(body.wounds()) || closing != body.closing()) set(e, next, closing);
        }
    }

    /** {@code ticks} later, on someone who is short of {@code missing} of their health (0..1). */
    static List<Wound> heal(List<Wound> wounds, float missing, boolean closing, int ticks, long now) {
        float all = 0;
        for (Wound w : wounds) all += w.amount();
        float over = all - Math.max(0, missing);
        if (over <= 0.001f) return wounds;
        List<Wound> next = new ArrayList<>();
        // As far as their health has come back, and no further.
        float share = closing ? 1 : Math.min(1, 0.5f / SLOW * ticks / 20f / over);
        for (Wound w : wounds) {
            float less = closing ? (now - w.born() < SEEN ? 0 : w.size() * ticks / SHUT) : w.amount() / all * over * share;
            float left = w.amount() - Math.min(less, w.amount() / all * over);
            if (left > Math.max(0.002f, w.size() * 0.04f)) next.add(w.with(left));
        }
        return next;
    }
}
