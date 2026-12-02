package androidx.test.internal.runner.intent;
import androidx.test.runner.intent.IntentMonitor;
/** Test-only stand-in for androidx.test:monitor. */
public final class IntentMonitorImpl implements IntentMonitor {
    public void signalIntent(android.content.Intent intent) {}
}
