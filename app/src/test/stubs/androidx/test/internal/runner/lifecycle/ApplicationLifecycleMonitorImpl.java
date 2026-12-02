package androidx.test.internal.runner.lifecycle;
import androidx.test.runner.lifecycle.ApplicationLifecycleMonitor;
import androidx.test.runner.lifecycle.ApplicationStage;
/** Test-only stand-in for androidx.test:monitor. */
public final class ApplicationLifecycleMonitorImpl implements ApplicationLifecycleMonitor {
    public void signalLifecycleChange(android.app.Application app, ApplicationStage stage) {}
}
