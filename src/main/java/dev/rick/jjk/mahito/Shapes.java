package dev.rick.jjk.mahito;

import dev.rick.jjk.config.JJKConfig;
import dev.rick.jjk.core.ability.AbilityCaster;
import dev.rick.jjk.core.ability.AbilitySlot;
import dev.rick.jjk.core.ability.Casters;
import dev.rick.jjk.core.combat.AttackTag;
import dev.rick.jjk.core.combat.CombatEvents;
import dev.rick.jjk.core.combat.HitResult;
import dev.rick.jjk.core.fx.Fx;
import dev.rick.jjk.registry.ModAttachments;
import dev.rick.jjk.registry.ModEntities;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.ChatFormatting;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;
import java.util.function.Supplier;

/** Bodies made out of other bodies: the change itself, the wheel of what they can become, and those that fight for him after. */
public final class Shapes {
    /** Still changing: held where they are until the game tick given. */
    private static final Map<Mob, Long> CHANGING = new IdentityHashMap<>();
    private static final Set<Mob> SERVANTS = Collections.newSetFromMap(new IdentityHashMap<>());
    /** Whom he last struck: his servants go for them. */
    private static final Map<LivingEntity, LivingEntity> PREY = new WeakHashMap<>();
    /** Whose hand is out right now: only the touch reaches his own servants. */
    @Nullable private static LivingEntity hand;

    private Shapes() {}

    private static JJKConfig.Mahito cfg() {
        return JJKConfig.get().mahito;
    }

    public static void init() {
        CombatEvents.HIT_RESOLVED.add(r -> {
            AbilityCaster c = Casters.getOrNull(r.hit().attacker);
            if (c == null || !(c.character() instanceof MahitoCharacter) || c.usingTool() || !r.connected() || r.target() == c.owner) return;
            PREY.put(c.owner, r.target());
            if (r.outcome() == HitResult.Outcome.HIT && r.hit().has(AttackTag.MELEE) && !r.hit().source.equals(IdleTransfigurationAbility.ID)
                    && !r.target().isDeadOrDying()) SoulMarks.add(r.target(), c.owner);
        });
        ServerLivingEntityEvents.ALLOW_DEATH.register((entity, source, amount) -> {
            if (!(entity instanceof ServerPlayer p) || !takes(p) || source.getEntity() != hand) return true;
            p.setHealth(1);
            taken = p;
            return false;
        });
        // What he made doesn't hurt him, nor each other.
        ServerLivingEntityEvents.ALLOW_DAMAGE.register((entity, source, amount) -> {
            if (entity instanceof Mob m && CHANGING.containsKey(m)) return source.is(net.minecraft.tags.DamageTypeTags.BYPASSES_INVULNERABILITY);
            if (!(source.getEntity() instanceof LivingEntity from) || from == entity) return true;
            Shaped a = from.getAttached(ModAttachments.SHAPED), b = entity.getAttached(ModAttachments.SHAPED);
            if (a != null && (a.by().equals(entity.getUUID()) || b != null && b.serves() && b.by().equals(a.by()))) return false;
            return b == null || !b.serves() || !b.by().equals(from.getUUID()) || hand == from;
        });
        ServerEntityEvents.ENTITY_LOAD.register((e, level) -> {
            Shaped s = e.getAttached(ModAttachments.SHAPED);
            if (s == null || !(e instanceof Mob m)) return;
            if (!CHANGING.containsKey(m)) m.setNoAi(false);
            if (s.serves()) {
                ((dev.rick.jjk.mixin.MobAccessor) m).jjk$targets().removeAllGoals(g -> true);
                SERVANTS.add(m);
            }
        });
        ServerEntityEvents.ENTITY_UNLOAD.register((e, level) -> {
            if (!(e instanceof Mob m)) return;
            SERVANTS.remove(m);
            CHANGING.remove(m);
        });
        ServerTickEvents.END_LEVEL_TICK.register(Shapes::tick);
        ServerLifecycleEvents.SERVER_STOPPED.register(s -> {
            CHANGING.clear();
            SERVANTS.clear();
            PREY.clear();
        });
    }

    // ---------------------------------------------------------------- the wheel

    public static SoulWheel wheel(LivingEntity e) {
        SoulWheel w = e.getAttached(ModAttachments.SOUL_WHEEL);
        return w == null ? SoulWheel.NEW : w;
    }

    public static void setWheel(LivingEntity e, SoulWheel w) {
        e.setAttached(ModAttachments.SOUL_WHEEL, w);
    }

    /** What the wheel screen asks for. */
    public static void handle(ServerPlayer p, SoulWheelPayload ask) {
        if (ask.what() == SoulWheelPayload.POWER) {
            Powers.use(p);
            return;
        }
        AbilityCaster c = Casters.getOrNull(p);
        if (c == null || !(c.character() instanceof MahitoCharacter)) return;
        SoulWheel w = wheel(p);
        switch (ask.what()) {
            case SoulWheelPayload.PICK -> setWheel(p, w.pick(ask.place()));
            case SoulWheelPayload.FORGET -> setWheel(p, w.forget(ask.place()));
            case SoulWheelPayload.MERCY -> setWheel(p, w.turn());
            case SoulWheelPayload.KEEP -> keep(p, ask.place());
            default -> { }
        }
    }

    /** Keeps the last creature he transfigured at a free place on the wheel. */
    public static void keep(LivingEntity user, int place) {
        SoulWheel w = wheel(user);
        SoulWheel kept = w.keep(place);
        if (kept.equals(w)) return;
        setWheel(user, kept);
        if (user.level() instanceof ServerLevel level) Fx.play(level, "mahito_keep", user.position().add(0, 1.1, 0), Vec3.ZERO, 1f, user.getId());
        if (user instanceof ServerPlayer p) {
            EntityType<?> type = type(w.last());
            if (type != null) p.sendOverlayMessage(Component.translatable(type.getDescriptionId()).append(" kept").withStyle(ChatFormatting.GRAY));
        }
    }

    @Nullable
    public static EntityType<?> type(String id) {
        Identifier key = Identifier.tryParse(id);
        return key == null || id.isEmpty() ? null : BuiltInRegistries.ENTITY_TYPE.getOptional(key).orElse(null);
    }

    /** Whether a creature can be kept on the wheel (none of the bosses, nor a warden). */
    public static boolean keepable(LivingEntity e) {
        EntityType<?> t = e.getType();
        return e instanceof Mob && t.canSummon() && t != EntityTypes.WITHER && t != EntityTypes.WARDEN && t != EntityTypes.ENDER_DRAGON
                && t != ModEntities.SOUL_BEAST && t != ModEntities.FINGER_BEARER && t != ModEntities.KO_GUY && t != ModEntities.SHAGGY && t != ModEntities.SHAGGY_ARM && t != ModEntities.FLY_HEAD && t != ModEntities.MANNEQUIN && t != ModEntities.JOGO && t != ModEntities.HANAMI && t != ModEntities.DAGON && t != ModEntities.TRAINING_DUMMY;
    }

    // ---------------------------------------------------------------- the change

    /** Whether {@code e} is a servant of {@code user}'s. */
    public static boolean servant(LivingEntity user, Entity e) {
        Shaped s = e.getAttached(ModAttachments.SHAPED);
        return s != null && s.serves() && s.by().equals(user.getUUID());
    }

    /** Whether {@code user}'s blows pass his own servant by (all but the touch). */
    public static boolean spares(LivingEntity user, Entity e) {
        return hand != user && servant(user, e);
    }

    static <T> T touching(LivingEntity user, Supplier<T> what) {
        LivingEntity was = hand;
        hand = user;
        try {
            return what.get();
        } finally {
            hand = was;
        }
    }

    /**
     * Makes {@code victim}, just killed, into what {@code by} has picked. It has already died as anything does (its drops, its
     * experience, a player's respawn): this is what is left standing there.
     */
    @Nullable
    public static Mob transfigure(LivingEntity by, LivingEntity victim) {
        if (!(victim.level() instanceof ServerLevel level) || victim.getType() == EntityTypes.ENDER_DRAGON) return null;
        SoulWheel w = wheel(by);
        EntityType<?> type = type(w.form());
        Entity made = type == null ? null : type.create(level, EntitySpawnReason.MOB_SUMMONED);
        // (In a peaceful world there are no monsters to be made.)
        if (made == null) made = EntityTypes.COW.create(level, EntitySpawnReason.MOB_SUMMONED);
        if (!(made instanceof Mob m)) return null;
        place(level, m, by, victim);
        boolean serves = m instanceof Enemy || m instanceof SoulBeast || m.getType() == EntityTypes.IRON_GOLEM;
        m.setAttached(ModAttachments.SHAPED, new Shaped(by.getUUID(), serves));
        m.setPersistenceRequired();
        if (m instanceof SoulBeast b) grow(b, victim);
        arm(m);
        if (serves) {
            m.skipDropExperience();
            for (EquipmentSlot s : EquipmentSlot.values()) m.setDropChance(s, 0);
        }
        // Somebody with a name keeps it.
        if (victim instanceof Player || victim.hasCustomName()) {
            m.setCustomName(victim instanceof Player ? Component.literal(victim.getName().getString()) : victim.getCustomName());
            m.setCustomNameVisible(victim instanceof Player);
        }
        m.setNoAi(true);
        CHANGING.put(m, level.getGameTime() + cfg().changeTicks);
        if (serves) dismissOver(level, by, cfg().maxServants - 1);
        level.addFreshEntity(m);
        if (keepable(victim)) {
            SoulWheel met = w.met(BuiltInRegistries.ENTITY_TYPE.getKey(victim.getType()).toString());
            setWheel(by, met);
            if (by instanceof ServerPlayer p && met.canKeep()) p.sendOverlayMessage(Component.translatable(victim.getType().getDescriptionId()).append(" can go on your wheel").withStyle(ChatFormatting.GRAY));
        }
        send(level, victim, m, cfg().changeTicks);
        if (!(victim instanceof Player)) {
            victim.ejectPassengers();
            victim.discard();
        }
        return m;
    }

    /** Tells everyone near that one body becomes another. */
    static void send(ServerLevel level, LivingEntity from, LivingEntity to, int ticks) {
        TransfigurePayload p = new TransfigurePayload(from.getId(), to.getId(), from.position(), from.yBodyRot, ticks);
        for (ServerPlayer near : level.players()) if (near.distanceToSqr(from) < 96 * 96) ServerPlayNetworking.send(near, p);
    }

    static boolean is(EntityType<?> t, String id) {
        return BuiltInRegistries.ENTITY_TYPE.getKey(t).toString().equals(id);
    }

    /** Whether the hand on {@code p} now is one that lets players live, as something else. */
    public static boolean takes(ServerPlayer p) {
        return hand != null && hand != p && !wheel(hand).kills() && type(wheel(hand).form()) != null;
    }

    /** Whom the last touch would have killed (and didn't). */
    @Nullable private static ServerPlayer taken;

    /** After a touch: if it would have killed a player who is to live, they are what he picked now. */
    static boolean remade(LivingEntity by, LivingEntity hit) {
        if (taken != hit || !(hit instanceof ServerPlayer p)) return false;
        taken = null;
        Worn.wear(p, wheel(by).form(), by);
        return true;
    }

    /** Where it stands: where they stood, or as near as it fits. */
    private static void place(ServerLevel level, Mob m, LivingEntity by, LivingEntity victim) {
        Vec3 at = victim.position(), back = by.position().subtract(at).multiply(1, 0, 1);
        back = back.lengthSqr() < 1e-4 ? Vec3.ZERO : back.normalize();
        float yaw = victim.yBodyRot;
        for (int i = 0; i < 5; i++) {
            Vec3 p = at.add(back.scale(0.35 * i)).add(0, i > 2 ? 0.5 : 0.01, 0);
            m.snapTo(p.x, p.y, p.z, yaw, 0);
            if (level.noCollision(m)) break;
            if (i == 4) m.snapTo(at.x, at.y, at.z, yaw, 0);
        }
        m.setYHeadRot(yaw);
        m.setYBodyRot(yaw);
    }

    /** A big body makes a big beast. */
    private static void grow(SoulBeast b, LivingEntity victim) {
        double s = Math.clamp(Math.cbrt(victim.getBbWidth() * victim.getBbWidth() * victim.getBbHeight() / 0.7), 0.7, 1.5);
        b.getAttribute(Attributes.SCALE).setBaseValue(s);
        b.getAttribute(Attributes.MAX_HEALTH).setBaseValue(cfg().beastHealth * s);
        b.getAttribute(Attributes.ATTACK_DAMAGE).setBaseValue(cfg().beastDamage * s);
        b.setHealth(b.getMaxHealth());
    }

    /** What some of them can't fight without. */
    public static void arm(Mob m) {
        EntityType<?> t = m.getType();
        Item held = t == EntityTypes.SKELETON || t == EntityTypes.STRAY || t == EntityTypes.BOGGED || t == EntityTypes.ILLUSIONER ? Items.BOW
                : t == EntityTypes.WITHER_SKELETON ? Items.STONE_SWORD : t == EntityTypes.PILLAGER ? Items.CROSSBOW
                : t == EntityTypes.VINDICATOR ? Items.IRON_AXE : t == EntityTypes.VEX ? Items.IRON_SWORD : null;
        if (held != null) m.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(held));
    }

    /** Lets the oldest go until he has at most {@code most}. */
    private static void dismissOver(ServerLevel level, LivingEntity by, int most) {
        List<Mob> his = new ArrayList<>();
        for (Mob m : SERVANTS) if (m.isAlive() && servant(by, m)) his.add(m);
        his.sort(java.util.Comparator.comparingInt((Mob m) -> -m.tickCount));
        for (int i = 0; i < his.size() - most; i++) {
            Mob m = his.get(i);
            Fx.play((ServerLevel) m.level(), "mahito_burst", m.getBoundingBox().getCenter(), Vec3.ZERO, m.getBbHeight(), m.getId());
            m.discard();
        }
    }

    /** Done changing: it lives. */
    public static void settle(Mob m) {
        CHANGING.remove(m);
        m.setNoAi(false);
    }

    // ---------------------------------------------------------------- those that fight for him

    private static void tick(ServerLevel level) {
        if (!CHANGING.isEmpty()) for (Mob m : List.copyOf(CHANGING.keySet())) {
            if (m.level() != level || level.getGameTime() < CHANGING.get(m)) continue;
            settle(m);
        }
        for (Mob m : List.copyOf(SERVANTS)) {
            if (m.level() != level || !m.isAlive() || CHANGING.containsKey(m)) continue;
            // The sun is nothing to them any more.
            if (m.getRemainingFireTicks() > 0 && !m.isInLava()) m.clearFire();
            if ((m.tickCount + m.getId()) % 5 != 0) continue;
            Shaped s = m.getAttached(ModAttachments.SHAPED);
            if (s == null || !(level.getEntity(s.by()) instanceof LivingEntity owner)) {
                if (m.getTarget() != null) m.setTarget(null);
                continue;
            }
            LivingEntity t = m.getTarget();
            if (!prey(owner, m, t, 32)) t = null;
            LivingEntity struck = PREY.get(owner);
            if (prey(owner, m, struck, 24)) t = struck;
            if (t == null && prey(owner, m, owner.getLastHurtByMob(), 24)) t = owner.getLastHurtByMob();
            if (t == null) {
                double best = 14 * 14;
                for (Mob o : level.getEntitiesOfClass(Mob.class, owner.getBoundingBox().inflate(14), o -> o instanceof Enemy)) {
                    double d = o.distanceToSqr(m);
                    if (d < best && prey(owner, m, o, 24) && m.hasLineOfSight(o)) {
                        best = d;
                        t = o;
                    }
                }
            }
            if (m.getTarget() != t) m.setTarget(t);
            if (t != null) continue;
            double far = m.distanceToSqr(owner);
            if (far > 28 * 28 && owner.onGround()) m.teleportTo(owner.getX(), owner.getY(), owner.getZ());
            else if (far > 6 * 6) m.getNavigation().moveTo(owner, 1.1);
        }
    }

    private static boolean prey(LivingEntity owner, Mob m, @Nullable LivingEntity t, double range) {
        if (t == null || t == owner || t == m || !t.isAlive() || t.level() != m.level() || t.distanceToSqr(m) > range * range) return false;
        Shaped s = t.getAttached(ModAttachments.SHAPED);
        if (s != null && s.serves() && s.by().equals(owner.getUUID())) return false;
        return dev.rick.jjk.core.combat.Targeting.canTarget(owner, t);
    }

    /** For tests: how many fight for {@code by}. */
    public static int servants(LivingEntity by) {
        int n = 0;
        for (Mob m : SERVANTS) if (m.isAlive() && servant(by, m)) n++;
        return n;
    }
}
