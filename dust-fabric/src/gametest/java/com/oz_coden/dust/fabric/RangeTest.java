package com.oz_coden.dust.fabric;

import com.oz_coden.dust.optimization.RangeResults;
import java.util.ArrayList;
import java.util.Collections;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.function.Function;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.util.Util;

final class RangeTest {
    private RangeTest() {}

    static void check(GameTestHelper test, Function<String, String> command) {
        for (int width : new int[]{3, 5}) {
            int n = width * width;
            for (int pending = 0; pending <= n; pending++) {
                var inputs = new ArrayList<CompletableFuture<Integer>>(n);
                for (int i = 0; i < n; i++) {
                    inputs.add(i < pending ? new CompletableFuture<>() : CompletableFuture.completedFuture(i));
                }
                var reference = Util.sequence(inputs);
                var trial = RangeResults.combine(inputs);
                test.assertTrue(trial != null && trial.isDone() == reference.isDone(), "Initial range readiness");
                for (int i = pending - 1; i >= 0; i--) {
                    inputs.get(i).complete(i);
                    test.assertTrue(trial.isDone() == reference.isDone(), "Premature completion");
                }
                test.assertTrue(trial.isDone() && trial.join().equals(reference.join()), "Range order");
            }
            for (boolean cancel : new boolean[]{false, true}) {
                var inputs = new ArrayList<CompletableFuture<Integer>>(n);
                for (int i = 0; i < n; i++) inputs.add(new CompletableFuture<>());
                var reference = Util.sequence(inputs);
                var trial = RangeResults.combine(inputs);
                inputs.getLast().completeExceptionally(new IllegalArgumentException("last"));
                if (cancel) inputs.get(1).cancel(false);
                else inputs.get(1).completeExceptionally(new IllegalStateException("first"));
                for (int i = 2; i < n - 1; i++) inputs.get(i).complete(i);
                test.assertTrue(!trial.isDone() && !reference.isDone(), "Truncated failed group");
                inputs.getFirst().complete(0);
                test.assertTrue(trial.isCompletedExceptionally() && reference.isCompletedExceptionally()
                        && trial.isCancelled() == reference.isCancelled()
                        && cause(trial) == cause(reference), "Different range failure");
            }
        }

        command.apply("ranges on");
        var input = new ArrayList<>(Collections.nCopies(8, CompletableFuture.completedFuture(1)));
        var original = Util.sequence(input);
        var actual = ChunkRanges.collect(input, args -> original);
        test.assertTrue(actual == original && command.apply("ranges").endsWith("fallback=1"), "Original fallback");
        command.apply("reset");
        test.assertTrue(command.apply("ranges").contains("ranges on | grid3=0 grid5=0 fallback=0"), "Reset mode");
        command.apply("ranges off");
    }

    private static Throwable cause(CompletableFuture<?> result) {
        try {
            result.join();
            throw new AssertionError("Expected range failure");
        } catch (CompletionException ex) {
            return ex.getCause();
        }
    }
}
