package dev.rick.jjk.mahito;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import java.util.ArrayList;
import java.util.List;

/**
 * What Mahito can turn someone into, and what he has picked. The first four are always there; the other four are creatures he
 * has transfigured himself and kept (R twice right after). {@code last}: the last one he transfigured, waiting to be kept.
 *
 * @param kills whether a player he finishes dies of it, instead of living on as the creature
 * @param saved entity type ids, or "" for a place that is still free
 */
public record SoulWheel(int chosen, List<String> saved, String last, boolean kills) {
    public static final String BEAST = "jjk:soul_beast";
    public static final List<String> ALWAYS = List.of(BEAST, "minecraft:cow", "minecraft:chicken", "minecraft:frog");
    public static final int SAVED = 4, SIZE = ALWAYS.size() + SAVED;
    public static final SoulWheel NEW = new SoulWheel(0, List.of("", "", "", ""), "", false);

    public static final Codec<SoulWheel> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.INT.fieldOf("chosen").forGetter(SoulWheel::chosen),
            Codec.STRING.listOf().fieldOf("saved").forGetter(SoulWheel::saved),
            Codec.STRING.fieldOf("last").forGetter(SoulWheel::last),
            Codec.BOOL.optionalFieldOf("kills", false).forGetter(SoulWheel::kills)).apply(i, SoulWheel::new));

    public SoulWheel {
        List<String> s = new ArrayList<>(saved);
        while (s.size() < SAVED) s.add("");
        saved = List.copyOf(s.subList(0, SAVED));
        if (chosen < 0 || chosen >= SIZE) chosen = 0;
    }

    /** What is at a place on the wheel ("" where nothing is kept yet). */
    public String at(int i) {
        return i < 0 || i >= SIZE ? "" : i < ALWAYS.size() ? ALWAYS.get(i) : saved.get(i - ALWAYS.size());
    }

    public String form() {
        return at(chosen);
    }

    public SoulWheel pick(int i) {
        return at(i).isEmpty() ? this : new SoulWheel(i, saved, last, kills);
    }

    /** The other way with players. */
    public SoulWheel turn() {
        return new SoulWheel(chosen, saved, last, !kills);
    }

    public SoulWheel met(String type) {
        return new SoulWheel(chosen, saved, type, kills);
    }

    /** Whether there is something new to keep. */
    public boolean canKeep() {
        return !last.isEmpty() && !ALWAYS.contains(last) && !saved.contains(last);
    }

    /** Keeps the last one at a free place, and picks it. */
    public SoulWheel keep(int i) {
        int k = i - ALWAYS.size();
        if (!canKeep() || k < 0 || k >= SAVED || !saved.get(k).isEmpty()) return this;
        List<String> s = new ArrayList<>(saved);
        s.set(k, last);
        return new SoulWheel(i, s, last, kills);
    }

    /** The first free place, where the last one waits to be kept, or -1. */
    public int free() {
        int k = saved.indexOf("");
        return k < 0 ? -1 : ALWAYS.size() + k;
    }

    public SoulWheel forget(int i) {
        int k = i - ALWAYS.size();
        if (k < 0 || k >= SAVED || saved.get(k).isEmpty()) return this;
        List<String> s = new ArrayList<>(saved);
        s.set(k, "");
        return new SoulWheel(chosen == i ? 0 : chosen, s, last, kills);
    }
}
