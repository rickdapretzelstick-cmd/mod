package dev.rick.jjk.progression.level;

import dev.rick.jjk.config.JJKConfig;
import dev.rick.jjk.core.ability.AbilityCaster;
import dev.rick.jjk.core.ability.AbilitySlot;
import dev.rick.jjk.core.ability.Casters;
import dev.rick.jjk.core.combat.CombatEvents;
import dev.rick.jjk.core.combat.HitResult;
import dev.rick.jjk.registry.ModAttachments;
import dev.rick.jjk.registry.ModDamageTypes;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.monster.Enemy;
import org.jetbrains.annotations.Nullable;

import java.util.HashMap;
import java.util.Map;

/**
 * Levels: whoever came by their fighter in survival (a first death) starts with the first move, and fighting with it opens
 * the rest, one key a level; the ultimate also takes one big fight won. Each fighter has its own progress, and nothing
 * takes it away. A fighter given by command or picked in creative was never levelled, and comes whole.
 */
public final class Levels {
    public static final int TOP = 6;
    /** Beside a fighter's progress in the saved map: the big fight is won. */
    private static final String PROVEN = "!";

    private Levels() {}

    private static JJKConfig.Levels cfg() {
        return JJKConfig.get().levels;
    }

    public static void init() {
        CombatEvents.HIT_RESOLVED.add(Levels::onHit);
        ServerLivingEntityEvents.AFTER_DEATH.register((dead, source) -> {
            if (ModDamageTypes.isOurs(source) && source.getEntity() instanceof ServerPlayer p && p != dead) onKill(p, dead);
        });
    }

    // --- Who it is for ---

    /** The fighter this player is levelling right now, or null: everything is open to them. */
    @Nullable
    private static String fighter(LivingEntity e) {
        if (!cfg().enabled || !(e instanceof ServerPlayer p) || !p.gameMode.isSurvival()) return null;
        AbilityCaster c = Casters.getOrNull(p);
        String id = c == null || c.character() == null ? null : c.character().id;
        return id != null && saved(p).containsKey(id) ? id : null;
    }

    private static Map<String, Float> saved(ServerPlayer p) {
        Map<String, Float> m = p.getAttached(ModAttachments.LEVELS);
        return m == null ? Map.of() : m;
    }

    private static void save(ServerPlayer p, String key, float value) {
        Map<String, Float> m = new HashMap<>(saved(p));
        m.put(key, value);
        p.setAttached(ModAttachments.LEVELS, Map.copyOf(m));
    }

    /** They came by this fighter themselves: levelled from here on (someone they have been before goes on where they were). */
    public static void begin(ServerPlayer p, String id) {
        if (!saved(p).containsKey(id)) save(p, id, 0);
        sync(p);
    }

    // --- What is open ---

    /** The level that opens a key (0: always open). */
    public static int needed(AbilitySlot slot) {
        return switch (slot) {
            case SKILL_1 -> 1;
            case SKILL_2 -> 2;
            case SKILL_3 -> 3;
            case SKILL_4 -> 4;
            case SKILL_5 -> 5;
            case ULTIMATE -> TOP;
            default -> 0;
        };
    }

    /** This player's level as who they are now; 0 when levels aren't for them. */
    public static int level(LivingEntity e) {
        String id = fighter(e);
        return id == null ? 0 : levelAt(saved((ServerPlayer) e).get(id));
    }

    private static int levelAt(float xp) {
        int[] at = cfg().at;
        int level = 1;
        while (level < TOP && level - 1 < at.length && xp >= at[level - 1]) level++;
        return level;
    }

    public static boolean proven(LivingEntity e) {
        String id = fighter(e);
        return id == null || !cfg().ultimateNeedsBigFight || saved((ServerPlayer) e).containsKey(id + PROVEN);
    }

    public static boolean locked(LivingEntity e, AbilitySlot slot) {
        int need = needed(slot);
        if (need == 0) return false;
        int level = level(e);
        return level > 0 && (level < need || need == TOP && !proven(e));
    }

    // --- Earning it ---

    /** What a point of its health is worth: things that fight back, more the tougher they are; farm animals next to nothing. */
    private static float worth(LivingEntity target) {
        if (target instanceof ServerPlayer) return cfg().player;
        if (target.getMaxHealth() >= cfg().bigFightHealth) return cfg().boss;
        if (!(target instanceof Enemy)) return cfg().harmless;
        return target.getMaxHealth() >= cfg().toughHealth ? cfg().tough : 1;
    }

    private static void onHit(HitResult r) {
        if (!r.connected() || !(r.hit().attacker instanceof ServerPlayer p) || r.target() == p || fighter(p) == null) return;
        // (A blow far bigger than its target is still only worth the target.)
        gain(p, Math.min(r.damageDealt(), r.target().getMaxHealth()) * worth(r.target()));
    }

    private static void onKill(ServerPlayer p, LivingEntity dead) {
        String id = fighter(p);
        if (id == null) return;
        gain(p, dead.getMaxHealth() * worth(dead) * cfg().killShare);
        AbilityCaster theirs = dead instanceof ServerPlayer ? Casters.getOrNull(dead) : null;
        boolean big = dead.getMaxHealth() >= cfg().bigFightHealth || theirs != null && theirs.character() != null;
        if (big && !saved(p).containsKey(id + PROVEN)) {
            save(p, id + PROVEN, 1);
            sync(p);
        }
    }

    public static void gain(ServerPlayer p, float amount) {
        String id = fighter(p);
        if (id == null || amount <= 0) return;
        float before = saved(p).get(id), top = cfg().at[Math.min(TOP - 1, cfg().at.length) - 1];
        if (before >= top) return;
        save(p, id, Math.min(top, before + amount));
        sync(p);
    }

    /** An operator's word: this level exactly (the top one with its big fight won). */
    public static boolean set(ServerPlayer p, int level) {
        AbilityCaster c = Casters.getOrNull(p);
        if (c == null || c.character() == null) return false;
        String id = c.character().id;
        level = Mth.clamp(level, 1, TOP);
        Map<String, Float> m = new HashMap<>(saved(p));
        m.put(id, level == 1 ? 0f : (float) cfg().at[Math.min(level - 1, cfg().at.length) - 1]);
        if (level == TOP) m.put(id + PROVEN, 1f);
        else m.remove(id + PROVEN);
        p.setAttached(ModAttachments.LEVELS, Map.copyOf(m));
        sync(p);
        return true;
    }

    // --- Their screen ---

    public static void sync(ServerPlayer p) {
        String id = fighter(p);
        if (id == null) {
            ServerPlayNetworking.send(p, new LevelPayload("", 0, 0, true));
            return;
        }
        float xp = saved(p).get(id);
        int level = levelAt(xp);
        float from = level == 1 ? 0 : cfg().at[level - 2], to = level >= TOP ? from : cfg().at[level - 1];
        ServerPlayNetworking.send(p, new LevelPayload(id, level, to <= from ? 1 : Mth.clamp((xp - from) / (to - from), 0, 1), proven(p)));
    }
}
