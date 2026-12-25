package dev.rick.jjk.client.fx;

import java.util.function.LongSupplier;

/** The clock short cinematics and impact frames run on: real time, unless a frame-stepped recording pins it to the film's own. */
public final class FxClock {
    private static volatile LongSupplier source = System::nanoTime;

    private FxClock() {}

    public static long nanos() {
        return source.getAsLong();
    }

    /** Recordings only; null gives real time back. */
    public static void pin(LongSupplier clock) {
        source = clock == null ? System::nanoTime : clock;
    }
}
