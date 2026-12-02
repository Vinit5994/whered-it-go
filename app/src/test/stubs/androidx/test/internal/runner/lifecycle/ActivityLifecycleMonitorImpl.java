package androidx.test.internal.runner.lifecycle;
import androidx.test.runner.lifecycle.ActivityLifecycleMonitor;
import androidx.test.runner.lifecycle.Stage;
/** Test-only stand-in for androidx.test:monitor. */
public final class ActivityLifecycleMonitorImpl implements ActivityLifecycleMonitor {
    public void signalLifecycleChange(Stage stage, android.app.Activity activity) {}
}
