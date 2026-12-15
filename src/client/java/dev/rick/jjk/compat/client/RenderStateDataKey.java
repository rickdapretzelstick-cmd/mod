package dev.rick.jjk.compat.client;

import java.util.function.Supplier;

/** Fabric 1.21.2+'s typed key for extra data on a render state. */
public final class RenderStateDataKey<T> {
    private final Supplier<String> name;

    private RenderStateDataKey(Supplier<String> name) {
        this.name = name;
    }

    public static <T> RenderStateDataKey<T> create(Supplier<String> name) {
        return new RenderStateDataKey<>(name);
    }

    @Override
    public String toString() {
        return name.get();
    }
}
