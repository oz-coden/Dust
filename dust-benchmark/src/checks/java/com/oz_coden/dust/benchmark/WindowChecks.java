package com.oz_coden.dust.benchmark;

import com.oz_coden.dust.monitor.TickPhases;
import com.oz_coden.dust.monitor.TickWindow;

final class WindowChecks {
    private static void phases() {
        var p = new TickPhases();
        p.beginSubmit(6);
        p.end(10, 10, 1);
        p.begin(100, 100, 7);
        p.beginHolders(3, 105);
        p.beginHolders(1, 110);
        p.endHolders(114);
        p.endHolders(120);
        p.end(180, 106, 79);
        p.begin(183, 108, 79);
        p.end(190, 114, 80);
        p.beginSubmit(194);
        p.endSubmit(218);
        p.beginSubmit(221);
        p.endSubmit(224);
        p.begin(240, 116, 81);
        p.beginHolders(2, 260);
        p.end(280, 148, 81);
        p.endHolders(283);
        p.begin(325, 149, 82);
        if (p.ticks() != 3 || p.cycles() != 3
                || !p.longestWork().equals(new TickPhases.Span(1, 80, 6, 72, new TickPhases.Work(2, 4, 15, 0, 0)))
                || !p.longestGap().equals(new TickPhases.Span(2, 50, 2, 1, new TickPhases.Work(0, 0, 0, 2, 27)))
                || p.longestCycle().gap().chunks().holderNanos() != 0
                || p.longestCycle().work().chunks().holders() != 2
                || p.longestCycle().nanos() != 85 || p.longestCycle().work().tick() != 3) {
            throw new AssertionError("mixed unrelated peaks or attributed gap to the wrong tick");
        }
        if (!p.totals().equals(new TickPhases.Work(3, 6, 15, 3, 27))) {
            throw new AssertionError("lost partial work or double-counted nested time");
        }
        p.clear();
        if (!p.totals().equals(new TickPhases.Work(0, 0, 0, 0, 0))) throw new AssertionError("stale work");
        p.end(333, 155, 83);
        if (p.ticks() != 0 || p.cycles() != 0 || p.longestCycle() != null
                || p.longestGap() != null || p.longestWork() != null) throw new AssertionError("phase reset");
        p.begin(20, 15, 10);
        p.end(10, 16, 11);
        p.begin(Long.MAX_VALUE, -1, 9);
        p.end(Long.MIN_VALUE + 2, 1, 4);
        if (p.cycles() != 0 || !p.longestWork().equals(new TickPhases.Span(1, 3, -1, -1, new TickPhases.Work(0, 0, 0, 0, 0)))) {
            throw new AssertionError("invalid clock or missing counter");
        }
    }

    static void run() {
        phases();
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
