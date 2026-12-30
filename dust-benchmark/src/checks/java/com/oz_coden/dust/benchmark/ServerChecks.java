package com.oz_coden.dust.benchmark;

import com.oz_coden.dust.core.EagerSavePolicy;
import com.oz_coden.dust.core.EagerSavePolicy.Mode;
import com.oz_coden.dust.monitor.ServerMonitor;

final class ServerChecks {
    private ServerChecks() {}

    static void run() {
        var monitor = new ServerMonitor();
        monitor.begin(0);
        monitor.end(51_000_000, 50_000_000);
        monitor.activity().loaded(true);
        monitor.activity().loaded(false);
        monitor.activity().unloaded();
        check(monitor.stats().contains("p99=51.00") && monitor.stats().contains("over-period=1"));
        check(monitor.chunks().equals("Dust | since reset | generated=1 existing=1 unloaded=1"));
        check(monitor.chunksWithStorage().startsWith(monitor.chunks() + " | region reads="));
        monitor.begin(100);
        monitor.reset();
        monitor.end(200, 100);
        check(monitor.status().endsWith("samples=0/1200") && monitor.chunks().endsWith("unloaded=0"));

        var a = new EagerSavePolicy.Window();
        var b = new EagerSavePolicy.Window();
        for (Mode mode : Mode.values()) {
            var policy = new EagerSavePolicy(mode, () -> 80);
            policy.begin(0, 100);
            int cap = switch (mode) {
                case ON -> 5;
                case ADAPTIVE -> 10;
                default -> 20;
            };
            for (int i = 0; i < 3; i++) check(policy.limit(a, 12, 20) == cap);
            check(policy.limit(b, 12, 20) == cap);
            check(policy.limit(a, 12, 20) == 20);
            check(policy.limit(b, 21, 20) == 20 && policy.limit(a, 12, 16) == 16);
            policy.end(90);
            var s = policy.stats();
            check(s.limited() == (cap < 20 ? 4 : 0));
            check(s.recovery() == (mode == Mode.OFF ? 0 : 1));
            check(s.plan10() == (mode == Mode.OBSERVE || mode == Mode.ADAPTIVE ? 4 : 0));
        }
    }

    private static void check(boolean value) {
        if (!value) throw new AssertionError("Server monitoring or save policy");
    }
}
