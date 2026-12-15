package dev.rick.jjk.compat;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;

/** 1.21.5+'s defaulting NBT getters (getIntOr, getLongOr, getListOrEmpty...), for the 1.20.1 port. */
public final class Nbt {
    private Nbt() {}

    public static int intOr(CompoundTag t, String k, int d) { return t.contains(k, Tag.TAG_ANY_NUMERIC) ? t.getInt(k) : d; }
    public static long longOr(CompoundTag t, String k, long d) { return t.contains(k, Tag.TAG_ANY_NUMERIC) ? t.getLong(k) : d; }
    public static float floatOr(CompoundTag t, String k, float d) { return t.contains(k, Tag.TAG_ANY_NUMERIC) ? t.getFloat(k) : d; }
    public static double doubleOr(CompoundTag t, String k, double d) { return t.contains(k, Tag.TAG_ANY_NUMERIC) ? t.getDouble(k) : d; }
    public static boolean booleanOr(CompoundTag t, String k, boolean d) { return t.contains(k, Tag.TAG_ANY_NUMERIC) ? t.getBoolean(k) : d; }
    public static String stringOr(CompoundTag t, String k, String d) { return t.contains(k, Tag.TAG_STRING) ? t.getString(k) : d; }

    /** A list of compounds (the mod only stores compound lists), empty if missing. */
    public static ListTag listOrEmpty(CompoundTag t, String k) { return t.getList(k, Tag.TAG_COMPOUND); }
}
