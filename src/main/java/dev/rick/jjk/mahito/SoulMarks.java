package dev.rick.jjk.mahito;

import dev.rick.jjk.config.JJKConfig;
import dev.rick.jjk.core.fx.Fx;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

import java.util.Iterator;
import java.util.Map;
import java.util.WeakHashMap;

/** His bare hands leave the shape of the soul loosened: up to three marks on somebody, gone a while after the last one. */
public final class SoulMarks {
    private record Mark(java.util.UUID by, int count, long at) {}

    private static final Map<LivingEntity, Mark> MARKS = new WeakHashMap<>();

    private SoulMarks() {}

    public static int on(LivingEntity target, LivingEntity by) {
        Mark m = MARKS.get(target);
        long now = target.level().getGameTime();
        return m == null || !m.by.equals(by.getUUID()) || now - m.at > JJKConfig.get().mahito.markTicks || now < m.at ? 0 : m.count;
    }

    public static void add(LivingEntity target, LivingEntity by) {
        int n = Math.min(JJKConfig.get().mahito.marks, on(target, by) + 1);
        MARKS.put(target, new Mark(by.getUUID(), n, target.level().getGameTime()));
        if (target.level() instanceof ServerLevel level) {
            Fx.play(level, "mahito_mark", target.getBoundingBox().getCenter(), Vec3.ZERO, n, target.getId());
        }
    }

    public static void clear(LivingEntity target) {
        MARKS.remove(target);
    }

    /** Every mark of his, wherever it is (he reached out and touched nobody). */
    public static void clearAll(LivingEntity by) {
        for (Iterator<Mark> i = MARKS.values().iterator(); i.hasNext(); ) if (i.next().by.equals(by.getUUID())) i.remove();
    }
}
