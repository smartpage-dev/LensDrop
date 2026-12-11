package app.lensdrop.transfer;

import java.io.IOException;

/** Shared scheduling checkpoint. A local yield is not a network or protocol failure. */
@FunctionalInterface
public interface MediaWorkGuard {
    void check() throws IOException;

    /** Retain job identity and retry state; the next permitted media window may resume. */
    final class Deferred extends IOException {
        public Deferred() { super("Local media work deferred"); }
    }
}
