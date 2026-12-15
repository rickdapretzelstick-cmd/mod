package dev.rick.jjk.compat.net;

import java.util.function.BiConsumer;
import java.util.function.BiFunction;
import java.util.function.Function;

/** The slice of 1.20.5+'s StreamCodec the mod uses: of, composite (one or two fields) and unit. */
public interface StreamCodec<B, V> {
    V decode(B buf);

    void encode(B buf, V value);

    static <B, V> StreamCodec<B, V> of(BiConsumer<B, V> encoder, Function<B, V> decoder) {
        return new StreamCodec<>() {
            public V decode(B buf) { return decoder.apply(buf); }
            public void encode(B buf, V value) { encoder.accept(buf, value); }
        };
    }

    static <B, V> StreamCodec<B, V> unit(V value) {
        return of((b, v) -> {}, b -> value);
    }

    static <B, V, T1> StreamCodec<B, V> composite(StreamCodec<? super B, T1> c1, Function<V, T1> g1, Function<T1, V> make) {
        return of((b, v) -> c1.encode(b, g1.apply(v)), b -> make.apply(c1.decode(b)));
    }

    static <B, V, T1, T2> StreamCodec<B, V> composite(StreamCodec<? super B, T1> c1, Function<V, T1> g1,
                                                     StreamCodec<? super B, T2> c2, Function<V, T2> g2, BiFunction<T1, T2, V> make) {
        return of((b, v) -> { c1.encode(b, g1.apply(v)); c2.encode(b, g2.apply(v)); }, b -> {
            T1 a = c1.decode(b);
            return make.apply(a, c2.decode(b));
        });
    }
}
