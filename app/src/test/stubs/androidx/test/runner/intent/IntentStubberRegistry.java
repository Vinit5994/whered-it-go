package androidx.test.runner.intent;
/** Test-only stand-in for androidx.test:monitor. */
public final class IntentStubberRegistry {
    public static boolean isLoaded() { return false; }
    public static IntentStubber getInstance() { return null; }
}
