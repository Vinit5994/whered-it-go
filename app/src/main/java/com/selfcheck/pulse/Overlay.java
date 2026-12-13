package com.selfcheck.pulse;

import android.content.Context;
import android.graphics.PixelFormat;
import android.os.Handler;
import android.os.Looper;
import android.view.ContextThemeWrapper;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.WindowManager;
import android.view.animation.DecelerateInterpolator;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Toast;

/** Pops the check-in card on top of whatever app is open (needs "Display over other apps"). */
public final class Overlay {
    private Overlay() {}

    private static View current;
    private static WindowManager currentWm;

    static void show(Context ctx, final long id) {
        dismiss();
        final Context c = new ContextThemeWrapper(ctx.getApplicationContext(), R.style.AppTheme_CheckIn);
        Ui.init(c);
        final Db.Entry e = Db.get(c).find(id);
        if (e == null) return;
        final WindowManager wm = (WindowManager) c.getSystemService(Context.WINDOW_SERVICE);

        FrameLayout root = new FrameLayout(c) {
            @Override public boolean dispatchKeyEvent(KeyEvent ev) {
                if (ev.getKeyCode() == KeyEvent.KEYCODE_BACK && ev.getAction() == KeyEvent.ACTION_UP) {
                    dismiss();
                    return true;
                }
                return super.dispatchKeyEvent(ev);
            }
        };
        root.setBackgroundColor(0xB3000000);

        ScrollView scroll = new ScrollView(c);
        scroll.setFillViewport(true);
        FrameLayout center = new FrameLayout(c);
        final LinearLayout card = CheckInCard.build(c, e, true, true, new CheckInCard.Callback() {
            @Override public void onSubmit(int rating, String remark) {
                Db.get(c).answer(id, rating, remark);
                Notifier.cancel(c);
                dismiss();
                Toast.makeText(c, rating > 0 ? "Saved " + Ui.stars(rating) : "Saved", Toast.LENGTH_SHORT).show();
            }
            @Override public void onSkip() {
                Db.get(c).setStatus(id, Db.SKIPPED);
                Notifier.cancel(c);
                dismiss();
            }
            @Override public void onLater() { dismiss(); }
        });
        FrameLayout.LayoutParams clp = new FrameLayout.LayoutParams(-1, -2, Gravity.CENTER);
        int m = Ui.dp(c, 16);
        clp.setMargins(m, m * 2, m, m * 2);
        center.addView(card, clp);
        scroll.addView(center, new FrameLayout.LayoutParams(-1, -1));
        root.addView(scroll, new FrameLayout.LayoutParams(-1, -1));

        WindowManager.LayoutParams lp = new WindowManager.LayoutParams(
                WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN | WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED,
                PixelFormat.TRANSLUCENT);
        lp.softInputMode = WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE;
        lp.windowAnimations = android.R.style.Animation_Dialog;
        try {
            wm.addView(root, lp);
            current = root;
            currentWm = wm;
            listenForBack(root);
            card.setAlpha(0f);
            card.setTranslationY(Ui.dp(c, 60));
            card.animate().alpha(1f).translationY(0).setDuration(380).setInterpolator(new DecelerateInterpolator(2f)).start();
        } catch (RuntimeException ex) {
            current = null;
        }
    }

    /** Android 16 sends Back to this callback rather than as a key press, so Back closes the card either way. */
    private static void listenForBack(final View root) {
        if (android.os.Build.VERSION.SDK_INT < 33) return;
        root.post(new Runnable() {
            @Override public void run() {
                android.window.OnBackInvokedDispatcher d = root.findOnBackInvokedDispatcher();
                if (d == null) return;
                d.registerOnBackInvokedCallback(android.window.OnBackInvokedDispatcher.PRIORITY_DEFAULT,
                        new android.window.OnBackInvokedCallback() {
                            @Override public void onBackInvoked() { dismiss(); }
                        });
            }
        });
    }

    static void dismiss() {
        if (Looper.myLooper() != Looper.getMainLooper()) {
            new Handler(Looper.getMainLooper()).post(new Runnable() {
                @Override public void run() { dismiss(); }
            });
            return;
        }
        if (current != null && currentWm != null) {
            try { currentWm.removeViewImmediate(current); } catch (RuntimeException ignored) {}
        }
        current = null;
        currentWm = null;
    }

    static boolean isShowing() { return current != null; }
}
