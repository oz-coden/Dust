package com.oz_coden.dust.optimization;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.CancellationException;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;

/** Ordered results from Minecraft's 3 by 3 and 5 by 5 chunk requests. Null delegates to Minecraft. */
public final class RangeResults {
    private RangeResults() {}

    public static <T> CompletableFuture<List<T>> combine(List<? extends CompletableFuture<T>> requests) {
        if (requests == null || requests.getClass() != ArrayList.class) return null;
        int size = requests.size();
        if (size != 9 && size != 25) return null;
        boolean ready = true;
        for (int i = 0; i < size; i++) {
            var request = requests.get(i);
            if (request == null || request.getClass() != CompletableFuture.class
                    || request.isCompletedExceptionally()) return null;
            ready &= request.isDone();
        }
        if (!ready) {
            // Keep the full barrier and input order, including duplicate futures. Neither the caller's list
            // nor a mutable result is exposed to callbacks after this method returns.
            var snapshot = snapshot(requests);
            return CompletableFuture.allOf(snapshot).thenApply(ignored -> {
                var values = new ArrayList<T>(size);
                for (var request : snapshot) values.add(request.getNow(null));
                return Collections.unmodifiableList(values);
            });
        }

        try {
            var values = new ArrayList<T>(size);
            for (int i = 0; i < size; i++) values.add(requests.get(i).getNow(null));
            return CompletableFuture.completedFuture(Collections.unmodifiableList(values));
        } catch (CancellationException | CompletionException ex) {
            // A failure can race the two state checks. Preserve Minecraft's exceptional completion.
            return null;
        }
    }

    @SuppressWarnings("unchecked")
    private static <T> CompletableFuture<T>[] snapshot(List<? extends CompletableFuture<T>> requests) {
        // All entries are copied from a typed list into a fresh array, never written by this class.
        return requests.toArray((CompletableFuture<T>[]) new CompletableFuture<?>[requests.size()]);
    }
}
