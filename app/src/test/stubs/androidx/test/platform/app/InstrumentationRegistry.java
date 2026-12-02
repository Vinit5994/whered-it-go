package androidx.test.platform.app;

import android.app.Instrumentation;
import android.os.Bundle;

/** Minimal stand-in for androidx.test:monitor (not reachable from this build machine). Test-only. */
public final class InstrumentationRegistry {
    private static Instrumentation instrumentation;
    private static Bundle arguments = new Bundle();

    private InstrumentationRegistry() {}

    public static void registerInstance(Instrumentation i, Bundle args) {
        instrumentation = i;
        arguments = args == null ? new Bundle() : new Bundle(args);
    }

    public static Instrumentation getInstrumentation() { return instrumentation; }

    public static Bundle getArguments() { return new Bundle(arguments); }
}
