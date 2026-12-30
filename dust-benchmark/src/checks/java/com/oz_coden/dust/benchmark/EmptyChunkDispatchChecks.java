package com.oz_coden.dust.benchmark;

import com.oz_coden.dust.optimization.EmptyChunkDispatch;
import java.io.IOException;
import java.util.ArrayDeque;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.atomic.AtomicInteger;

final class EmptyChunkDispatchChecks {
    private EmptyChunkDispatchChecks() {}

    static void run() {
        for (boolean enabled : new boolean[]{false, true}) {
            for (boolean early : new boolean[]{false, true}) {
                for (boolean poiFirst : new boolean[]{false, true}) {
                    pipeline(enabled, early, poiFirst, Optional.empty());
                    pipeline(enabled, early, poiFirst, Optional.of(7));
                }
            }
        }
        failures();
        fallback();
    }

    private static void pipeline(boolean enabled, boolean early, boolean poiFirst, Optional<Integer> value) {
        var upgrade = new EmptyChunkDispatch(enabled);
        var parse = new EmptyChunkDispatch(enabled);
        var background = new ArrayDeque<Runnable>();
        var main = new ArrayDeque<Runnable>();
        var read = new CompletableFuture<Optional<Integer>>();
        var poi = new CompletableFuture<Void>();
        var calls = new AtomicInteger();
        if (early) read.complete(value);
        if (poiFirst) poi.complete(null);

        var tag = read.thenApplyAsync(data -> {
            calls.incrementAndGet();
            return data.map(i -> i + 1);
        }, upgrade.route(read, background::add));
        var terrain = tag.thenApplyAsync(data -> {
            calls.incrementAndGet();
            return data.map(i -> i * 2);
        }, parse.route(tag, background::add));
        var full = terrain.thenCombine(poi, (result, ignored) -> result)
                .thenApplyAsync(data -> data.orElse(-1), main::add);
        if (!early) read.complete(value);

        boolean inline = enabled && value.isEmpty();
        if (!inline) {
            require(background.size() == 1 && calls.get() == 0, "upgrade ran early");
            background.remove().run();
            require(background.size() == 1 && calls.get() == 1, "parse ran early");
            background.remove().run();
        }
        require(calls.get() == 2 && background.isEmpty(), "lost or repeated mapping");
        require(!full.isDone(), "main-thread stage bypassed");
        if (!poiFirst) {
            require(main.isEmpty(), "POI dependency bypassed");
            poi.complete(null);
        }
        require(main.size() == 1, "expected one main-thread task");
        main.remove().run();
        require(full.join() == (value.isPresent() ? 16 : -1), "wrong final value");
        for (var stage : new EmptyChunkDispatch[]{upgrade, parse}) {
            require(stage.empty() == (value.isEmpty() ? 1 : 0), "wrong empty count");
            require(stage.inlined() == (inline ? 1 : 0) && stage.forwarded() == (inline ? 0 : 1), "wrong routing");
        }
    }

    private static void failures() {
        var stage = new EmptyChunkDispatch(true);
        var queue = new ArrayDeque<Runnable>();
        for (boolean cancel : new boolean[]{false, true}) {
            var read = new CompletableFuture<Optional<Integer>>();
            var output = read.thenApplyAsync(value -> value, stage.route(read, queue::add));
            if (cancel) read.cancel(false);
            else read.completeExceptionally(new IOException("read failed"));
            require(output.isCompletedExceptionally() && queue.isEmpty(), "unsuccessful read mapped to empty");
            try {
                output.join();
                throw new AssertionError("lost error");
            } catch (CompletionException ex) {
                require(cancel ? ex.getCause() instanceof java.util.concurrent.CancellationException
                        : ex.getCause() instanceof IOException, "changed read failure");
            }
        }
        var pending = new CompletableFuture<Optional<Integer>>();
        var cancelled = pending.thenApplyAsync(value -> value, stage.route(pending, queue::add));
        cancelled.cancel(false);
        pending.complete(Optional.empty());
        require(cancelled.isCancelled() && stage.empty() == 0 && stage.forwarded() == 0, "cancelled work ran");

        var empty = CompletableFuture.completedFuture(Optional.empty());
        var failed = empty.thenApplyAsync(value -> { throw new IllegalStateException("mapper"); },
                stage.route(empty, queue::add));
        require(failed.isCompletedExceptionally() && queue.isEmpty(), "lost mapper error");

        var present = new CompletableFuture<Optional<Integer>>();
        var rejected = present.thenApplyAsync(value -> value, stage.route(present, task -> {
            throw new RejectedExecutionException("closed");
        }));
        present.complete(Optional.of(11));
        require(rejected.isCompletedExceptionally(), "lost worker rejection");
    }

    private static void fallback() {
        var stage = new EmptyChunkDispatch(true);
        var queue = new ArrayDeque<Runnable>();
        var custom = new CompletableFuture<Optional<Integer>>() {};
        var output = custom.thenApplyAsync(value -> value, stage.route(custom, queue::add));
        custom.complete(Optional.empty());
        require(!output.isDone() && queue.size() == 1, "custom future inlined");
        queue.remove().run();
        require(output.join().isEmpty(), "custom future changed");
        var empty = CompletableFuture.completedFuture(Optional.empty());
        require(stage.route(empty, null) == null, "missing executor hidden by inline routing");
        var unknown = CompletableFuture.completedFuture(null);
        var task = unknown.thenApplyAsync(value -> value, stage.route(unknown, queue::add));
        require(!task.isDone() && queue.size() == 1, "null treated as an empty Optional");
        queue.remove().run();
        require(task.join() == null, "null result changed");
    }

    private static void require(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }
}
