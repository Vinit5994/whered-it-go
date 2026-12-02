package androidx.test.runner.lifecycle;
/** Test-only stand-in for androidx.test:monitor. */
public final class ApplicationLifecycleMonitorRegistry {
    private static ApplicationLifecycleMonitor instance;
    public static void registerInstance(ApplicationLifecycleMonitor m) { instance = m; }
}
