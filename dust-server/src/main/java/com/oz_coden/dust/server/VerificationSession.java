package com.oz_coden.dust.server;

import com.oz_coden.dust.server.ServerFeature.Mode;
import java.util.concurrent.atomic.LongAdder;

/** One verification run. In-flight work can only stop the session that started it. */
public class VerificationSession {
    private final Mode requested;
    private final LongAdder mismatches = new LongAdder();
    private volatile boolean failed;

    protected VerificationSession(Mode mode) {
        if (mode != Mode.OFF && mode != Mode.VERIFY && mode != Mode.ON) {
            throw new IllegalArgumentException("Unsupported verification mode: " + mode);
        }
        requested = mode;
    }

    public final boolean verifying() { return requested == Mode.VERIFY; }
    public final boolean failed() { return failed; }
    public final long mismatches() { return mismatches.sum(); }
    public final Mode effectiveMode() { return failed ? Mode.OFF : requested; }
    public final String stateName() { return failed ? "failed" : requested.label(); }

    public final void mismatch() {
        mismatches.increment();
        failed = true;
    }
}
