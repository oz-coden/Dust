package com.oz_coden.dust.benchmark;

import com.oz_coden.dust.monitor.ChunkTimings;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.atomic.AtomicLong;
import static com.oz_coden.dust.monitor.ChunkTimings.Stage.*;

final class TimingChecks {
    static void run() {
        var now = new AtomicLong();
        var timings = new ChunkTimings(now::get);
        if (timings.begin() != null || !timings.start() || timings.start()) throw new AssertionError("start");
        var work = new CompletableFuture<String>();
        var mark = timings.begin();
        now.set(2);
        timings.follow(mark, TERRAIN, work);
        if (timings.snapshot().pending() != 1 || !timings.snapshot().rows().isEmpty()) {
            throw new AssertionError("measured submission instead of completion");
        }
        now.set(27);
        CompletableFuture.runAsync(() -> work.complete("result")).join();
        if (!"result".equals(work.join()) || timings.snapshot().pending() != 0
                || !timings.snapshot().rows().getFirst().equals(new ChunkTimings.Row(TERRAIN, 1, 27, 27, 27))) {
            throw new AssertionError(timings.snapshot());
        }
        var canceled = new CompletableFuture<Void>();
        timings.follow(timings.begin(), FULL, canceled);
        canceled.cancel(false);
        var failure = CompletableFuture.failedFuture(new IllegalStateException());
        timings.follow(timings.begin(), FULL, failure);
        if (!failure.isCompletedExceptionally() || !canceled.isCancelled() || timings.snapshot().failed() != 2
                || timings.snapshot().rows().size() != 1) throw new AssertionError("failed completions");
        var custom = new CompletableFuture<Void>() {};
        timings.follow(timings.begin(), FULL, custom);
        if (custom.getNumberOfDependents() != 0 || timings.snapshot().skipped() != 1) {
            throw new AssertionError("unexpected custom future handling");
        }

        var late = new CompletableFuture<Void>();
        timings.follow(timings.begin(), INITIAL_LOAD, late);
        for (int i = 1; i < ChunkTimings.MAX_TICKS; i++) timings.tick();
        if (!timings.snapshot().active()) throw new AssertionError("early expiry");
        timings.tick();
        var frozen = timings.snapshot();
        late.complete(null);
        timings.tick();
        if (frozen.active() || timings.begin() != null || frozen.pending() != 1
                || !frozen.equals(timings.snapshot())) throw new AssertionError("frozen result changed");

        timings.start();
        var carry = new CompletableFuture<Void>();
        for (int i = 0; i < ChunkTimings.MAX_PENDING; i++) timings.follow(timings.begin(), FULL, carry);
        timings.clear();
        timings.start();
        timings.follow(timings.begin(), FULL, new CompletableFuture<>());
        if (timings.snapshot().skipped() != 1) throw new AssertionError("cap bypass through reset");
        carry.complete(null);
        timings.finish(mark, FULL);
        if (timings.snapshot().pending() != 0 || !timings.snapshot().rows().isEmpty()) {
            throw new AssertionError("old samples in new session");
        }
        var next = new CompletableFuture<Void>();
        timings.follow(timings.begin(), REGION_WRITE, next);
        now.addAndGet(900);
        next.complete(null);
        for (int i = 1; i <= ChunkTimings.WINDOW; i++) {
            var writing = timings.begin();
            now.addAndGet(i);
            timings.finish(writing, REGION_WRITE);
        }
        var row = timings.snapshot().rows().getFirst();
        // The first, longest sample rolls out of p95 but remains in the overall total and max.
        if (!row.equals(new ChunkTimings.Row(REGION_WRITE, 513, 132228, 487, 900))) {
            throw new AssertionError(row);
        }
    }
}
