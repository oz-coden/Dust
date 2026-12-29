package com.ozcoden.dust.benchmark;

import com.ozcoden.dust.monitor.TickWindow;

final class WindowChecks {
    static void run() {
        TickWindow w = new TickWindow(3);
        w.end(20, 50);
        if (w.size() != 0) throw new AssertionError("unmatched end");
        for (long t : new long[]{60, 20, 50}) {
            w.begin(100);
            w.end(100 + t, 50);
        }
        if (!w.snapshot().equals(new TickWindow.Stats(3, 1, 50, 60, 60, 60, 50, 0))) {
            throw new AssertionError("window ranks or equality boundary");
        }
        w.begin(200);
        w.end(210, 20);
        if (!w.snapshot().equals(new TickWindow.Stats(3, 0, 20, 50, 50, 50, 20, 8))) {
            throw new AssertionError("eviction or retroactive rate change");
        }
        w.begin(0);
        w.clear();
        w.end(222, 50);
        if (w.snapshot().samples() != 0) throw new AssertionError("partial reset");
        w.begin(20);
        w.end(10, 50);
        w.begin(25);
        w.end(35, 0);
        if (w.size() != 0) throw new AssertionError("invalid sample");
        w.begin(Long.MAX_VALUE);
        w.end(Long.MIN_VALUE + 2, 50);
        if (w.snapshot().max() != 3) throw new AssertionError("clock wrap");
    }
}
