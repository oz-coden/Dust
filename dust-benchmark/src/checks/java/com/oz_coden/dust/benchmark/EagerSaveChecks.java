package com.oz_coden.dust.benchmark;

import com.oz_coden.dust.core.EagerSaveBudget;

final class EagerSaveChecks {
    private EagerSaveChecks() {}

    private static void check(boolean ok, String label) {
        if (!ok) throw new AssertionError(label);
    }

    static void run() {
        for (long period = 1; period <= 200; period++) {
            for (long elapsed = 0; elapsed <= period + 1; elapsed++) {
                var b = new EagerSaveBudget();
                b.begin(-100, period);
                int cap = elapsed * 10 >= period * 9 ? 5 : elapsed * 4 >= period * 3 ? 10 : 20;
                check(b.limit(elapsed - 100) == cap, "fractional thresholds");
                check(b.end(elapsed - 100) && b.target() == cap, "end sample");
                check(b.limit(0) == 20 && !b.end(0), "outside tick");
            }
        }
        var b = new EagerSaveBudget();
        b.begin(0, 50);
        check(b.limit(37) == 20 && b.limit(38) == 10 && b.limit(45) == 5, "live pressure");
        b.end(80);
        int[] elapsed = {29, 29, 29, 30, 29, 29, 29, 29, 29, 29, 29, 29};
        int[] caps = {5, 5, 5, 5, 5, 5, 5, 10, 10, 10, 10, 20};
        for (int i = 0; i < elapsed.length; i++) {
            b.begin(0, 50);
            int previous = b.target();
            for (int j = 0; j < 10; j++) check(b.limit(j) == previous, "pass cannot restore");
            check(b.end(elapsed[i]) && b.target() == caps[i], "gradual recovery");
        }
        b.begin(0, 50);
        b.end(47);
        check(b.target() == 5, "late work after saves");
        b.begin(0, 100);
        check(b.limit(45) == 20, "changed tick rate");
        b.begin(0, 0);
        check(b.limit(99) == 20 && !b.end(100), "invalid period");
        b.begin(0, 50);
        check(b.limit(49) == 5 && b.limit(-1) == 20 && !b.end(1), "invalid time");
        b.begin(0, 50);
        check(b.limit(49) == 5 && !b.end(15) && b.target() == 20, "backward mid-tick clock");
        b.begin(Long.MAX_VALUE - 24, 50);
        check(b.limit(Long.MIN_VALUE + 20) == 5, "clock wrap");
        b.begin(0, 50);
        check(b.limit(1) == 20, "unfinished tick");
    }
}
