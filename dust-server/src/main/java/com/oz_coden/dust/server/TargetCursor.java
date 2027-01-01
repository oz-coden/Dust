package com.oz_coden.dust.server;

import java.util.Iterator;
import java.util.List;
import java.util.NoSuchElementException;

/** One sequential scan at a time. A caller must not retain the iterator across resets. */
public final class TargetCursor<T> implements Iterator<T> {
    private static final Class<?> SINGLE = List.of(0).getClass();
    private static final Class<?> PAIR = List.of(0, 1).getClass();
    private static final Class<?> MANY = List.of(0, 1, 2).getClass();

    private final List<T> values;
    private int index;

    private TargetCursor(List<T> values) { this.values = values; }

    /** Custom collections may have observable iterator behavior. Leave those untouched. */
    public static <T> TargetCursor<T> create(List<T> values) {
        Class<?> type = values.getClass();
        if (type != SINGLE && type != PAIR && type != MANY) return null;
        return new TargetCursor<>(values);
    }

    public boolean matches(List<?> other) { return values == other; }

    public TargetCursor<T> rewind() {
        index = 0;
        return this;
    }

    @Override public boolean hasNext() { return index < values.size(); }

    @Override public T next() {
        if (!hasNext()) throw new NoSuchElementException();
        return values.get(index++);
    }

    public boolean sameOrder(Iterator<T> other) {
        rewind();
        while (other.hasNext()) {
            if (!hasNext() || next() != other.next()) return false;
        }
        return !hasNext();
    }
}
