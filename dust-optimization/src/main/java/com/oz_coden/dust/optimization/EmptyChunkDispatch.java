package com.oz_coden.dust.optimization;

import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;
import java.util.concurrent.Future;
import java.util.concurrent.atomic.LongAdder;

/**
 * Routes the original thenApplyAsync task at submission time. Only use for a
 * stage that maps an empty Optional to empty without touching game state.
 */
public final class EmptyChunkDispatch {
    private final boolean inline;
    private final LongAdder empty = new LongAdder();
    private final LongAdder forwarded = new LongAdder();

    public EmptyChunkDispatch(boolean inline) {
        this.inline = inline;
    }

    public Executor route(CompletableFuture<?> source, Executor background) {
        // Subclasses can have different completion and execution semantics.
        if (background == null || source.getClass() != CompletableFuture.class) return background;
        return task -> {
            // CompletableFuture submits this stage after successful completion.
            // Inspect the result without blocking, including for already completed reads.
            if (source.state() == Future.State.SUCCESS
                    && source.resultNow() instanceof Optional<?> data && data.isEmpty()) {
                empty.increment();
                if (inline) {
                    task.run();
                    return;
                }
            }
            forwarded.increment();
            background.execute(task);
        };
    }

    public long empty() {
        return empty.sum();
    }

    public long forwarded() {
        return forwarded.sum();
    }

    public long inlined() {
        return inline ? empty() : 0;
    }
}
