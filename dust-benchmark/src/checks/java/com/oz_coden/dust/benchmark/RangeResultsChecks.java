package com.oz_coden.dust.benchmark;

import com.oz_coden.dust.optimization.RangeResults;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;

final class RangeResultsChecks {
    private RangeResultsChecks() {}

    static void run() {
        for (int mask = 0; mask < 512; mask++) ordered(9, mask);
        for (int i = 0; i <= 25; i++) ordered(25, (1 << i) - 1);
        for (int n : new int[]{9, 25}) {
            failure(n, true);
            failure(n, false);
            var repeated = new CompletableFuture<Integer>();
            var copies = new ArrayList<>(Collections.nCopies(n, repeated));
            var combined = RangeResults.combine(copies);
            copies.clear();
            repeated.complete(null);
            if (!combined.join().equals(Collections.nCopies(n, null))) throw new AssertionError("duplicate null");
            var children = requests(n);
            combined = RangeResults.combine(children);
            combined.cancel(false);
            if (children.stream().anyMatch(CompletableFuture::isDone)) throw new AssertionError("upstream cancellation");
            children.forEach(f -> f.complete(42));
            if (!combined.isCancelled()) throw new AssertionError("lost cancellation");
        }
        fallback();
    }

    private static ArrayList<CompletableFuture<Integer>> requests(int size) {
        var result = new ArrayList<CompletableFuture<Integer>>(size);
        for (int i = 0; i < size; i++) result.add(new CompletableFuture<>());
        return result;
    }

    private static void ordered(int n, int mask) {
        var items = requests(n);
        for (int i = 0; i < n; i++) if ((mask & (1 << i)) == 0) items.get(i).complete(i);
        var result = RangeResults.combine(items);
        if (result == null || result.isDone() != (mask == 0)) throw new AssertionError("initial state");
        for (int i = n - 1; i >= 0; i--) {
            if (items.get(i).isDone()) continue;
            if (result.isDone()) throw new AssertionError("early completion");
            items.get(i).complete(i);
        }
        if (!result.isDone()) throw new AssertionError("missing completion");
        var values = result.join();
        if (values.size() != n) throw new AssertionError("wrong length");
        for (int i = 0; i < n; i++) if (values.get(i) != i) throw new AssertionError("order");
        try {
            values.set(0, 42);
            throw new AssertionError("mutable range");
        } catch (UnsupportedOperationException expected) {
            // Minecraft exposes an unmodifiable result.
        }
    }

    private static void failure(int n, boolean cancel) {
        var input = requests(n);
        var combined = RangeResults.combine(input);
        var boom = new IllegalStateException("range");
        if (cancel) input.get(1).cancel(false);
        else input.get(1).completeExceptionally(boom);
        for (int i = 2; i < n; i++) input.get(i).complete(i);
        if (combined.isDone()) throw new AssertionError("failed before last input");
        input.getFirst().complete(0);
        if (!combined.isCompletedExceptionally() || combined.isCancelled()) throw new AssertionError("terminal state");
        try {
            combined.join();
            throw new AssertionError("lost failure");
        } catch (CompletionException ex) {
            if (cancel ? !(ex.getCause() instanceof java.util.concurrent.CancellationException) : ex.getCause() != boom) {
                throw new AssertionError("wrong cause", ex);
            }
        }
        if (RangeResults.combine(input) != null) throw new AssertionError("pre-existing failure");
    }

    private static void fallback() {
        for (int n : new int[]{0, 1, 8, 10, 24, 26}) {
            if (RangeResults.combine(requests(n)) != null) throw new AssertionError("unexpected size");
        }
        var items = requests(9);
        if (RangeResults.combine(List.copyOf(items)) != null) throw new AssertionError("foreign list");
        items.set(8, null);
        if (RangeResults.combine(items) != null) throw new AssertionError("missing future");
        items.set(8, new CompletableFuture<>() {
            @Override public boolean isDone() { throw new AssertionError("called unknown future"); }
        });
        if (RangeResults.combine(items) != null || items.getFirst().getNumberOfDependents() != 0) {
            throw new AssertionError("partially attached before fallback");
        }
    }
}
