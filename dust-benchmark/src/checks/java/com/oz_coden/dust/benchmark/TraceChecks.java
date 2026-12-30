package com.oz_coden.dust.benchmark;

import com.oz_coden.dust.monitor.TickTrace;
import com.oz_coden.dust.monitor.TickTrace.Stage;
import static com.oz_coden.dust.monitor.TickTrace.Stage.*;

final class TraceChecks {
    private static void check(boolean ok) {
        if (!ok) throw new AssertionError("Tick trace");
    }

    static void run() {
        var trace = new TickTrace();
        trace.begin(1, 0, 0);
        check(!trace.recording() && trace.start() && !trace.start());
        trace.end(1, 1);
        check(trace.size() == 0 && trace.dropped() == 0);
        trace.begin(42, 100, 15);
        trace.enter(LEVEL, 105);
        trace.enter(CHUNKS, 110);
        trace.enter(EAGER_SAVE, 115);
        trace.observeSaveQueue(7);
        trace.observeSaveQueue(3);
        trace.enter(EAGER_SAVE, 120);
        trace.leave(EAGER_SAVE, 125);
        trace.leave(EAGER_SAVE, 130);
        trace.leave(CHUNKS, 133);
        trace.leave(LEVEL, 140);
        trace.observeSendQueue(0);
        trace.end(144, 52);
        var one = trace.sample(0);
        check(one.nanos(LEVEL) == 12 && one.nanos(CHUNKS) == 8 && one.nanos(EAGER_SAVE) == 15
                && one.nanos(OTHER) == 9 && one.serverTick() == 42 && one.cpuNanos() == 37);
        check(one.saveQueue() == 7 && one.sendQueue() == 0 && one.nanos() == 44);
        long sum = 0;
        for (Stage part : Stage.values()) sum += one.nanos(part);
        check(sum == one.nanos());
        trace.begin(43, 200, 40);
        trace.end(300, 39);
        check(trace.slowestIndex() == 1 && trace.sample(1).cpuNanos() == -1
                && trace.sample(1).saveQueue() == -1 && trace.sample(1).nanos(OTHER) == 100);
        var frozen = trace.snapshot();
        trace.begin(44, 400, 0);
        trace.enter(LEVEL, 410);
        trace.leave(CHUNKS, 412);
        trace.end(413, 0);
        trace.begin(45, 420, 0);
        trace.enter(LEVEL, 421);
        trace.end(422, 0);
        trace.begin(46, 500, 0);
        trace.end(490, 0);
        trace.begin(47, 510, 0);
        for (int i = 0; i < 40; i++) trace.enter(LEVEL, 511);
        trace.end(520, 0);
        check(trace.dropped() == 4 && frozen.equals(trace.snapshot()));
        trace.begin(48, 600, 0);
        trace.stop();
        trace.end(610, 0);
        check(frozen.equals(trace.snapshot()) && !trace.recording());
        check(trace.start() && trace.size() == 0 && trace.dropped() == 0);
        trace.begin(1, 1, -1);
        for (int i = 0; i < TickTrace.LIMIT - 1; i++) {
            trace.begin(i + 2, 10, -1);
            trace.end(20, 1);
        }
        check(!trace.active() && trace.dropped() == 1 && trace.size() == TickTrace.LIMIT - 1
                && trace.sample(0).cpuNanos() == -1 && frozen.getFirst() == one);
        trace.clear();
        check(trace.size() == 0 && trace.dropped() == 0);
    }
}
