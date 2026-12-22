package com.axeci.smoothplayer;

import java.util.*;
import java.util.function.*;
import java.util.stream.*;

public class BackportCollectors {
    public static <T> Collector<T, List<T>, List<T>> toUnmodifiableList() {
        return Collector.of(
            new Supplier<List<T>>() { public List<T> get() { return new ArrayList<T>(); } },
            new BiConsumer<List<T>, T>() { public void accept(List<T> l, T t) { l.add(t); } },
            new BinaryOperator<List<T>>() { public List<T> apply(List<T> a, List<T> b) { a.addAll(b); return a; } },
            new Function<List<T>, List<T>>() { public List<T> apply(List<T> l) { return Collections.unmodifiableList(l); } }
        );
    }
    public static <T> Collector<T, Set<T>, Set<T>> toUnmodifiableSet() {
        return Collector.of(
            new Supplier<Set<T>>() { public Set<T> get() { return new HashSet<T>(); } },
            new BiConsumer<Set<T>, T>() { public void accept(Set<T> s, T t) { s.add(t); } },
            new BinaryOperator<Set<T>>() { public Set<T> apply(Set<T> a, Set<T> b) { a.addAll(b); return a; } },
            new Function<Set<T>, Set<T>>() { public Set<T> apply(Set<T> s) { return Collections.unmodifiableSet(s); } }
        );
    }
    public static <T, K, U> Collector<T, Map<K, U>, Map<K, U>> toUnmodifiableMap(final Function<? super T, ? extends K> k, final Function<? super T, ? extends U> v) {
        return Collector.of(
            new Supplier<Map<K, U>>() { public Map<K, U> get() { return new HashMap<K, U>(); } },
            new BiConsumer<Map<K, U>, T>() { public void accept(Map<K, U> m, T t) { m.put(k.apply(t), v.apply(t)); } },
            new BinaryOperator<Map<K, U>>() { public Map<K, U> apply(Map<K, U> a, Map<K, U> b) { a.putAll(b); return a; } },
            new Function<Map<K, U>, Map<K, U>>() { public Map<K, U> apply(Map<K, U> m) { return Collections.unmodifiableMap(m); } }
        );
    }
    public static <T, K, U> Collector<T, Map<K, U>, Map<K, U>> toUnmodifiableMap(final Function<? super T, ? extends K> k, final Function<? super T, ? extends U> v, final BinaryOperator<U> mg) {
        return Collector.of(
            new Supplier<Map<K, U>>() { public Map<K, U> get() { return new HashMap<K, U>(); } },
            new BiConsumer<Map<K, U>, T>() { public void accept(Map<K, U> m, T t) { K key = k.apply(t); U val = v.apply(t); m.put(key, m.containsKey(key) ? mg.apply(m.get(key), val) : val); } },
            new BinaryOperator<Map<K, U>>() { public Map<K, U> apply(Map<K, U> a, Map<K, U> b) { for (Map.Entry<K, U> e : b.entrySet()) { K key = e.getKey(); a.put(key, a.containsKey(key) ? mg.apply(a.get(key), e.getValue()) : e.getValue()); } return a; } },
            new Function<Map<K, U>, Map<K, U>>() { public Map<K, U> apply(Map<K, U> m) { return Collections.unmodifiableMap(m); } }
        );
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
