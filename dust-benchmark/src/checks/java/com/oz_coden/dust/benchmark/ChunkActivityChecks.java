package com.oz_coden.dust.benchmark;

import com.oz_coden.dust.monitor.ChunkActivity;
import java.util.concurrent.CompletableFuture;

final class ChunkActivityChecks {
    static void run() {
        ChunkActivity a = new ChunkActivity();
        ChunkActivity.Stats empty = a.snapshot();
        a.loaded(true);
        a.loaded(false);
        a.loaded(false);
        a.unloaded();
        a.read(false);
        a.read(true);
        a.read(true);
        a.written(Integer.MAX_VALUE);
        a.written(101);
        a.endSave(10, true);
        a.beginSave(20);
        a.endSave(100, true);
        a.beginSave(120);
        a.endSave(140, false);
        var expected = new ChunkActivity.Stats(1, 2, 1, 2, 1, 2, Integer.MAX_VALUE + 101L, 2, 1, 20, 80);
        if (!a.snapshot().equals(expected)) throw new AssertionError(a.snapshot());
        a.beginSave(200);
        a.clear();
        a.endSave(250, true);
        if (!a.snapshot().equals(empty)) throw new AssertionError("reset within save");

        // Background reads and writes race with each other and with command snapshots.
        Runnable worker = () -> {
            for (int i = 0; i < 10_000; i++) {
                a.written(17);
                a.read(true);
                if (i % 100 == 0) {
                    var s = a.snapshot();
                    if (s.writes() * 17 != s.recordBytes()) throw new AssertionError("partial write");
                }
            }
        };
        CompletableFuture.allOf(CompletableFuture.runAsync(worker), CompletableFuture.runAsync(worker)).join();
        var totals = a.snapshot();
        if (totals.writes() != 20_000 || totals.reads() != 20_000 || totals.recordBytes() != 340_000) {
            throw new AssertionError(totals);
        }
    }
}
