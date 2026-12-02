package androidx.test.runner.intent;
/** Test-only stand-in for androidx.test:monitor. */
public interface IntentStubber {
    android.app.Instrumentation.ActivityResult getActivityResultForIntent(android.content.Intent intent);
}
