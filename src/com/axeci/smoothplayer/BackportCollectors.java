package com.axeci.smoothplayer;

import java.util.*;
import java.util.function.*;
import java.util.stream.*;

public class BackportCollectors {
    public static <T> Collector<T, ?, List<T>> toUnmodifiableList() {
        return Collectors.collectingAndThen(Collectors.toList(), Collections::unmodifiableList);
    }
    public static <T> Collector<T, ?, Set<T>> toUnmodifiableSet() {
        return Collectors.collectingAndThen(Collectors.toSet(), Collections::unmodifiableSet);
    }
    public static <T, K, U> Collector<T, ?, Map<K, U>> toUnmodifiableMap(Function<? super T, ? extends K> k, Function<? super T, ? extends U> v) {
        return Collectors.collectingAndThen(Collectors.toMap(k, v), Collections::unmodifiableMap);
    }
    public static <T, K, U> Collector<T, ?, Map<K, U>> toUnmodifiableMap(Function<? super T, ? extends K> k, Function<? super T, ? extends U> v, BinaryOperator<U> m) {
        return Collectors.collectingAndThen(Collectors.toMap(k, v, m), Collections::unmodifiableMap);
    }
    public static <T> Collector<T, ?, List<T>> toList() { return Collectors.toList(); }
    public static <T> Collector<T, ?, Set<T>> toSet() { return Collectors.toSet(); }
    public static <T, C extends Collection<T>> Collector<T, ?, C> toCollection(Supplier<C> s) { return Collectors.toCollection(s); }
    public static <T, K, U> Collector<T, ?, Map<K, U>> toMap(Function<? super T, ? extends K> k, Function<? super T, ? extends U> v) { return Collectors.toMap(k, v); }
    public static <T, K, U> Collector<T, ?, Map<K, U>> toMap(Function<? super T, ? extends K> k, Function<? super T, ? extends U> v, BinaryOperator<U> m) { return Collectors.toMap(k, v, m); }
    public static <T, K, U, M extends Map<K, U>> Collector<T, ?, M> toMap(Function<? super T, ? extends K> k, Function<? super T, ? extends U> v, BinaryOperator<U> m, Supplier<M> s) { return Collectors.toMap(k, v, m, s); }
    public static Collector<CharSequence, ?, String> joining() { return Collectors.joining(); }
    public static Collector<CharSequence, ?, String> joining(CharSequence d) { return Collectors.joining(d); }
    public static Collector<CharSequence, ?, String> joining(CharSequence d, CharSequence p, CharSequence s) { return Collectors.joining(d, p, s); }
    public static <T, A, R, RR> Collector<T, A, RR> collectingAndThen(Collector<T, A, R> d, Function<R, RR> f) { return Collectors.collectingAndThen(d, f); }
    public static <T, U, A, R> Collector<T, ?, R> mapping(Function<? super T, ? extends U> m, Collector<? super U, A, R> d) { return Collectors.mapping(m, d); }
    public static <T, K> Collector<T, ?, Map<K, List<T>>> groupingBy(Function<? super T, ? extends K> c) { return Collectors.groupingBy(c); }
    public static <T, K, A, D> Collector<T, ?, Map<K, D>> groupingBy(Function<? super T, ? extends K> c, Collector<? super T, A, D> d) { return Collectors.groupingBy(c, d); }
    public static <T> Collector<T, ?, Long> counting() { return Collectors.counting(); }
    public static <T> Collector<T, ?, Integer> summingInt(ToIntFunction<? super T> m) { return Collectors.summingInt(m); }
    public static <T> Collector<T, ?, Optional<T>> reducing(BinaryOperator<T> op) { return Collectors.reducing(op); }
    public static <T> Collector<T, ?, T> reducing(T id, BinaryOperator<T> op) { return Collectors.reducing(id, op); }
    public static <T, U> Collector<T, ?, U> reducing(U id, Function<? super T, ? extends U> m, BinaryOperator<U> op) { return Collectors.reducing(id, m, op); }
    public static <T> Collector<T, ?, Map<Boolean, List<T>>> partitioningBy(Predicate<? super T> p) { return Collectors.partitioningBy(p); }
}
