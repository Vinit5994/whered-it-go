package com.selfcheck.pulse;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

/**
 * Hard lock. Shown over the home screen when a feed moves after today's limit is reached. The feeds
 * stay locked until midnight; messages and search in those apps still work.
 */
public class LockActivity extends Activity {
    static final String EXTRA_APP = "app";

    static Intent intent(Context c, String pkg) {
        return new Intent(c, LockActivity.class).putExtra(EXTRA_APP, pkg)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP);
    }

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        Ui.init(this);
        build();
    }

    @Override protected void onNewIntent(Intent i) {
        super.onNewIntent(i);
        setIntent(i);
        build();
    }

    /** "Instagram", or "Your feeds" when the app isn't known. */
    private String appName() {
        String name = Story.appName(getIntent().getStringExtra(EXTRA_APP));
        return name == null ? "Your feeds" : name;
    }

    private void build() {
        long now = System.currentTimeMillis();
        int limit = ScrollCount.limit(this);
        int total = ScrollCount.total(this, now);

        FrameLayout root = new FrameLayout(this);
        root.setBackgroundColor(Ui.BG);
        root.addView(new GlowView(this, GlowView.orb(0.85f, 0.1f, 0.9f, Ui.SCROLL, 0.30f), GlowView.orb(0.1f, 0.85f, 0.7f, Ui.RED, 0.14f)),
                new FrameLayout.LayoutParams(-1, -1));
        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        scroll.setVerticalScrollBarEnabled(false);
        LinearLayout col = Ui.vbox(this);
        int pad = Ui.dp(this, 24);
        col.setPadding(pad, Ui.dp(this, 40), pad, Ui.dp(this, 24));

        col.addView(Ui.label(this, "Hard lock", Ui.SCROLL));
        col.addView(Ui.space(this, 10));
        col.addView(Ui.title(this, limit > 0 ? "That's *" + limit + "* for today." : "That's *enough* for today.", 46, Ui.INK));
        String app = appName();
        TextView lead = Ui.text(this, app + (app.equals("Your feeds") ? " are" : "'s feeds are")
                + " locked until midnight. Messages and search still open, but reels, posts and stories bring you back here.", 16, Ui.SUB, Ui.REGULAR);
        lead.setLineSpacing(0, 1.15f);
        lead.setPadding(0, Ui.dp(this, 12), 0, Ui.dp(this, 22));
        col.addView(lead);

        LinearLayout card = Ui.group(this);
        card.setPadding(Ui.dp(this, 18), Ui.dp(this, 16), Ui.dp(this, 18), Ui.dp(this, 16));
        TextView fig = Ui.figure(this, String.valueOf(total), 64, Ui.INK);
        card.addView(fig);
        card.addView(Ui.text(this, "scrolled today", 15, Ui.SUB, Ui.REGULAR));
        String parts = ScrollWatch.topParts(this, now, 3);
        if (parts.length() > 0) {
            TextView p = Ui.text(this, parts, 14, Ui.MUTED, Ui.REGULAR);
            p.setPadding(0, Ui.dp(this, 6), 0, 0);
            card.addView(p);
        }
        card.setContentDescription(total + " scrolled today. " + parts);
        col.addView(card, Ui.lp(-1, -2));

        col.addView(Ui.grow(this));
        col.addView(Ui.space(this, 24));
        TextView open = Ui.colorButton(this, "Open " + Ui.APP_NAME, Ui.SCROLL);
        open.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                startActivity(new Intent(LockActivity.this, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
                finish();
            }
        });
        col.addView(open, Ui.lp(-1, -2));
        TextView close = Ui.softButton(this, "Close");
        close.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { finish(); }
        });
        col.addView(close, Ui.lpm(this, -1, -2, 0, 10, 0, 0));
        TextView note = Ui.text(this, "You can lower the limit in Settings today, and raise it or turn it off tomorrow.", 12, Ui.MUTED, Ui.REGULAR);
        note.setGravity(Gravity.CENTER);
        note.setPadding(Ui.dp(this, 6), Ui.dp(this, 14), Ui.dp(this, 6), 0);
        col.addView(note, Ui.lp(-1, -2));

        scroll.addView(col, new FrameLayout.LayoutParams(-1, -1));
        root.addView(scroll, new FrameLayout.LayoutParams(-1, -1));
        Ui.fitBars(root);
        setContentView(root);
    }
}
