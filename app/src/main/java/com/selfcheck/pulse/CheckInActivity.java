package com.selfcheck.pulse;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.os.Build;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.view.WindowManager;
import android.view.animation.OvershootInterpolator;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.TimeZone;

/** Full-screen check-in, shown from the notification and over the lock screen. */
public class CheckInActivity extends Activity {
    static final String EXTRA_ID = "id";

    private Db.Entry entry;
    private FrameLayout root;

    public static Intent intent(Context c, long id) {
        return new Intent(c, CheckInActivity.class).putExtra(EXTRA_ID, id)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
    }

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        Ui.init(this);
        if (Build.VERSION.SDK_INT >= 27) {
            setShowWhenLocked(true);
            setTurnScreenOn(true);
        } else {
            getWindow().addFlags(WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED | WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON);
        }
        getWindow().setStatusBarColor(Ui.DARK);
        getWindow().setNavigationBarColor(Ui.DARK);
        load(getIntent());
    }

    @Override protected void onNewIntent(Intent i) {
        super.onNewIntent(i);
        setIntent(i);
        load(i);
    }

    private void load(Intent i) {
        Prefs p = new Prefs(this);
        Db db = Db.get(this);
        long id = i.getLongExtra(EXTRA_ID, -1);
        entry = id > 0 ? db.find(id) : null;
        if (entry == null) entry = db.latestPending();
        if (entry == null) {
            // Manual check-in for the block running now; saved only on Submit.
            long now = System.currentTimeMillis();
            entry = new Db.Entry();
            entry.slot = now;
            entry.blockStart = Schedule.currentBlockStart(now, p.startMin(), p.endMin(), p.interval(), p.daysMask(), TimeZone.getDefault());
            if (now - entry.blockStart < 60000L) entry.blockStart = now - p.interval() * 60000L;
            entry.status = Db.PENDING;
        }
        build();
    }

    private void build() {
        root = new FrameLayout(this);
        root.setBackgroundColor(Ui.DARK);

        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        scroll.setVerticalScrollBarEnabled(false);
        LinearLayout col = Ui.vbox(this);
        int pad = Ui.dp(this, 24);
        col.setPadding(pad, Ui.dp(this, 40), pad, Ui.dp(this, 24));

        LinearLayout card = CheckInCard.build(this, entry, true, false, new CheckInCard.Callback() {
            @Override public void onSubmit(int rating, String remark) { submit(rating, remark); }
            @Override public void onSkip() {
                if (entry.id > 0 && entry.status != Db.DONE) Db.get(CheckInActivity.this).setStatus(entry.id, Db.SKIPPED);
                Notifier.cancel(CheckInActivity.this);
                Overlay.dismiss();
                finish();
            }
            @Override public void onLater() { finish(); }
        });
        col.addView(card, new LinearLayout.LayoutParams(-1, 0, 1));

        TextView foot = Ui.text(this, todaySummary(), 13, Ui.DARK_SUB, Ui.REGULAR);
        foot.setGravity(Gravity.CENTER);
        foot.setPadding(0, Ui.dp(this, 8), 0, 0);
        col.addView(foot, Ui.lp(-1, -2));

        scroll.addView(col, new FrameLayout.LayoutParams(-1, -1));
        root.addView(scroll, new FrameLayout.LayoutParams(-1, -1));
        setContentView(root);

        card.setAlpha(0f);
        card.setTranslationY(Ui.dp(this, 24));
        card.animate().alpha(1f).translationY(0).setDuration(320).start();
    }

    private String todaySummary() {
        long sod = Fmt.startOfDay(System.currentTimeMillis());
        Stats.Day d = Stats.day(Db.get(this).range(sod, Fmt.addDays(sod, 1)));
        String s = d.done == 0 ? "First one today." : d.done + " written today" + (d.missed > 0 ? ", " + d.missed + " missed" : "");
        Prefs p = new Prefs(this);
        if (p.paused()) s += " Reminders are paused.";
        return s;
    }

    private void submit(int rating, String remark) {
        Db db = Db.get(this);
        if (entry.id <= 0) {
            // Writing for a block that already has a missed or waiting row fills that row in.
            Db.Entry ex = db.byBlock(entry.blockStart);
            entry.id = ex != null && ex.status != Db.DONE ? ex.id : db.insertPending(entry.slot, entry.blockStart);
        }
        db.answer(entry.id, rating, remark);
        Notifier.cancel(this);
        Overlay.dismiss();
        showDone(rating);
    }

    private void showDone(int rating) {
        LinearLayout done = Ui.vbox(this);
        done.setGravity(Gravity.CENTER);
        View dot = new View(this);
        dot.setBackground(Ui.gradient(Ui.ACCENT, Ui.ACCENT_2, Ui.dp(this, 36)));
        FrameLayout stage = new FrameLayout(this);
        final Burst burst = new Burst(this);
        stage.addView(burst, new FrameLayout.LayoutParams(Ui.dp(this, 300), Ui.dp(this, 260), Gravity.CENTER));
        stage.addView(dot, new FrameLayout.LayoutParams(Ui.dp(this, 72), Ui.dp(this, 72), Gravity.CENTER));
        done.addView(stage, new LinearLayout.LayoutParams(Ui.dp(this, 300), Ui.dp(this, 200)));
        TextView t = Ui.title(this, "*Saved.*", 40, Ui.INK);
        t.setPadding(0, Ui.dp(this, 24), 0, Ui.dp(this, 6));
        done.addView(t);
        TextView s = Ui.text(this, rating > 0 ? Ui.stars(rating) : "Back to it.", 18, rating > 0 ? Ui.ACCENT : Ui.DARK_SUB, Ui.MEDIUM);
        done.addView(s);
        root.removeAllViews();
        root.addView(done, new FrameLayout.LayoutParams(-1, -1));
        dot.setScaleX(0.2f);
        dot.setScaleY(0.2f);
        dot.animate().scaleX(1f).scaleY(1f).setDuration(420).setInterpolator(new OvershootInterpolator(2.5f)).start();
        burst.play();
        root.postDelayed(new Runnable() {
            @Override public void run() { finish(); }
        }, 1300);
    }
}
