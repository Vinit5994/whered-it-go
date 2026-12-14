package com.selfcheck.pulse;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/**
 * The Pro offer. Prices, periods and trials come from Google Play. Following Play's rules for
 * subscriptions, it shows the price after any trial, how often it renews, the date a trial ends,
 * how to cancel, and a close button that always works.
 */
public class PaywallActivity extends Activity implements Store.Listener {
    static final String EXTRA_FROM = "from";
    static final String FROM_STORY = "story", FROM_HISTORY = "history", FROM_EXPORT = "export", FROM_SETTINGS = "settings", FROM_LIMIT = "limit";
    static final String FROM_APP = "app:";

    private final List<Store.Plan> plans = new ArrayList<>();
    private Store.Plan chosen;
    private boolean loaded, buying;
    private LinearLayout planBox;
    private TextView buy, fine, status;
    private Store store;
    private FrameLayout root;

    static Intent intent(Context c, String from) {
        return new Intent(c, PaywallActivity.class).putExtra(EXTRA_FROM, from);
    }

    static void open(Activity a, String from) {
        a.startActivity(intent(a, from));
    }

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        Ui.init(this);
        store = Pro.store(this);
        build();
        if (Pro.active(this)) return;
        store.start(this);
    }

    @Override protected void onDestroy() {
        if (store != null) store.stop();
        super.onDestroy();
    }

    private String from() {
        String f = getIntent().getStringExtra(EXTRA_FROM);
        return f == null ? FROM_SETTINGS : f;
    }

    private void build() {
        root = new FrameLayout(this);
        root.setBackgroundColor(Ui.BG);
        root.addView(new GlowView(this, GlowView.orb(0.9f, 0.05f, 0.85f, Ui.SCROLL, 0.30f), GlowView.orb(0.05f, 0.5f, 0.7f, Ui.ACCENT, 0.18f)),
                new FrameLayout.LayoutParams(-1, -1));
        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        scroll.setVerticalScrollBarEnabled(false);
        LinearLayout col = Ui.vbox(this);
        int pad = Ui.dp(this, 24);
        col.setPadding(pad, Ui.dp(this, 8), pad, Ui.dp(this, 24));

        TextView close = Ui.text(this, "✕", 22, Ui.INK, Ui.REGULAR);
        close.setGravity(Gravity.CENTER);
        close.setContentDescription("Close");
        close.setClickable(true);
        close.setFocusable(true);
        close.setBackground(Ui.ripple(Ui.round(0x00000000, Ui.dp(this, 22)), Ui.dp(this, 22)));
        close.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { finish(); }
        });
        col.addView(close, new LinearLayout.LayoutParams(Ui.dp(this, 48), Ui.dp(this, 48)));

        if (Pro.active(this)) { owned(col); finishLayout(scroll, col); return; }

        col.addView(Ui.space(this, 8));
        col.addView(Ui.label(this, Ui.APP_NAME + " Pro", Ui.SCROLL));
        col.addView(Ui.space(this, 8));
        col.addView(Ui.title(this, "See *all* of it.", 44, Ui.INK));
        TextView lead = Ui.text(this, leadText(), 16, Ui.SUB, Ui.REGULAR);
        lead.setLineSpacing(0, 1.15f);
        lead.setPadding(0, Ui.dp(this, 10), 0, Ui.dp(this, 20));
        col.addView(lead);

        LinearLayout perks = Ui.group(this);
        perks.addView(perk("Count everything", "Posts and stories, YouTube, Snapchat, Pinterest and X, not just Reels"));
        perks.addView(Ui.divider(this, Ui.LINE_SOFT));
        perks.addView(perk("Hard lock", "Close the feeds when you hit your daily limit"));
        perks.addView(Ui.divider(this, Ui.LINE_SOFT));
        perks.addView(perk("All your history", "Every day since you started. Free shows the last 7"));
        perks.addView(Ui.divider(this, Ui.LINE_SOFT));
        perks.addView(perk("Export your check-ins", "Every block, rating and note as a spreadsheet"));
        col.addView(perks, Ui.lp(-1, -2));
        col.addView(Ui.space(this, 20));

        planBox = Ui.vbox(this);
        col.addView(planBox, Ui.lp(-1, -2));
        status = Ui.text(this, "", 14, Ui.SUB, Ui.REGULAR);
        status.setGravity(Gravity.CENTER);
        status.setPadding(0, Ui.dp(this, 10), 0, 0);
        col.addView(status, Ui.lp(-1, -2));
        col.addView(Ui.grow(this));
        col.addView(Ui.space(this, 16));

        buy = Ui.colorButton(this, "Loading prices…", Ui.SCROLL);
        buy.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { buy(); }
        });
        col.addView(buy, Ui.lp(-1, -2));
        fine = Ui.text(this, "", 12, Ui.MUTED, Ui.REGULAR);
        fine.setGravity(Gravity.CENTER);
        fine.setLineSpacing(0, 1.15f);
        fine.setPadding(Ui.dp(this, 6), Ui.dp(this, 12), Ui.dp(this, 6), Ui.dp(this, 4));
        col.addView(fine, Ui.lp(-1, -2));

        LinearLayout links = Ui.hbox(this);
        links.setGravity(Gravity.CENTER);
        TextView restore = Ui.linkButton(this, "Restore purchase", Ui.SUB);
        restore.setTextSize(13);
        restore.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                if (!store.available()) { status.setText(unavailable()); return; }
                status.setText("Checking Google Play…");
                store.restore();
            }
        });
        links.addView(restore);
        links.addView(Ui.text(this, "   ·   ", 13, Ui.MUTED, Ui.REGULAR));
        TextView privacy = Ui.linkButton(this, "Privacy", Ui.SUB);
        privacy.setTextSize(13);
        privacy.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { view(Ui.PRIVACY_URL); }
        });
        links.addView(privacy);
        col.addView(links, Ui.lp(-1, -2));

        showPlans();
        finishLayout(scroll, col);
    }

    private void finishLayout(ScrollView scroll, LinearLayout col) {
        scroll.addView(col, new FrameLayout.LayoutParams(-1, -1));
        root.addView(scroll, new FrameLayout.LayoutParams(-1, -1));
        Ui.fitBars(root);
        setContentView(root);
    }

    /** What brought them here, said plainly. */
    private String leadText() {
        String f = from();
        if (f.startsWith(FROM_APP)) {
            String name = Story.appName(f.substring(FROM_APP.length()));
            return "Free counts Instagram Reels. Counting " + (name == null ? "more" : name) + " is part of Pro.";
        }
        if (FROM_HISTORY.equals(f)) return "Free shows your last 7 days. Pro shows every day since you started. Nothing is ever deleted.";
        if (FROM_LIMIT.equals(f)) return "With Pro, the feeds close when you reach your daily limit, and stay closed until midnight.";
        if (FROM_EXPORT.equals(f)) return "Exporting your check-ins is part of Pro.";
        int guess = ScrollCount.guessReels(this);
        if (guess > 0) return "You said about " + Story.num(guess) + " a day. Pro counts every one, in every app, so nothing slips past.";
        return "Free counts Instagram Reels. Pro counts everything you scroll, in all five apps, so nothing slips past.";
    }

    private View perk(String title, String desc) {
        LinearLayout row = Ui.hbox(this);
        row.setGravity(Gravity.TOP);
        row.setPadding(0, Ui.dp(this, 12), 0, Ui.dp(this, 12));
        TextView tick = Ui.text(this, "✓", 13, 0xFFFFFFFF, Ui.BOLD);
        tick.setGravity(Gravity.CENTER);
        tick.setBackground(Ui.gradient(Ui.SCROLL, Ui.SCROLL_2, Ui.dp(this, 11)));
        LinearLayout.LayoutParams tl = new LinearLayout.LayoutParams(Ui.dp(this, 22), Ui.dp(this, 22));
        tl.rightMargin = Ui.dp(this, 14);
        tl.topMargin = Ui.dp(this, 1);
        row.addView(tick, tl);
        LinearLayout texts = Ui.vbox(this);
        texts.addView(Ui.text(this, title, 16, Ui.INK, Ui.MEDIUM));
        TextView d = Ui.text(this, desc, 13, Ui.MUTED, Ui.REGULAR);
        d.setPadding(0, Ui.dp(this, 2), 0, 0);
        texts.addView(d);
        row.addView(texts, Ui.weight(1));
        row.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_YES);
        row.setContentDescription(title + ". " + desc);
        return row;
    }

    // ---------------- Plans ----------------

    @Override public void onPlans(List<Store.Plan> list) {
        if (isFinishing() || planBox == null) return;
        loaded = true;
        plans.clear();
        plans.addAll(list);
        chosen = null;
        for (Store.Plan p : plans) if (p.yearly()) chosen = p;
        if (chosen == null && !plans.isEmpty()) chosen = plans.get(0);
        showPlans();
    }

    private void showPlans() {
        planBox.removeAllViews();
        if (plans.isEmpty()) {
            buy.setEnabled(false);
            buy.setAlpha(0.5f);
            buy.setText(loaded || !store.available() ? "Pro isn't available yet" : "Loading prices…");
            fine.setText(loaded || !store.available() ? unavailable() : "");
            return;
        }
        String day = cheapestPerDay();
        if (day != null) {
            TextView d = Ui.text(this, (anyOffer() ? "Launch offer: Pro is about " : "Pro is about ") + day + " a day.", 13, Ui.SUB, Ui.MEDIUM);
            d.setGravity(Gravity.CENTER);
            d.setPadding(0, 0, 0, Ui.dp(this, 10));
            planBox.addView(d, Ui.lp(-1, -2));
        }
        for (int i = 0; i < plans.size(); i++) {
            if (i > 0) planBox.addView(Ui.space(this, 10));
            planBox.addView(planCard(plans.get(i)), Ui.lp(-1, -2));
        }
        buy.setEnabled(true);
        buy.setAlpha(1f);
        buy.setText(chosen.trialDays > 0 ? "Start my " + chosen.trialDays + "-day free trial" : "Get Pro for " + chosen.firstPrice() + " a " + chosen.firstUnit());
        fine.setText(fineText(chosen, System.currentTimeMillis()));
    }

    /** The lowest per-day figure across the plans, or null. Small print only: the billed price stays the headline. */
    private String cheapestPerDay() {
        Store.Plan best = null;
        double low = Double.MAX_VALUE;
        for (Store.Plan p : plans) {
            double v = p.firstPerDayMicros();
            if (v <= 0 || p.perDay() == null) continue;
            if (v < low) { low = v; best = p; }
        }
        return best == null ? null : best.perDay();
    }

    private boolean anyOffer() {
        for (Store.Plan p : plans) if (p.hasOffer()) return true;
        return false;
    }

    private String unavailable() {
        return store.available() ? "Prices couldn't load from Google Play. Check your connection and open this again."
                : "This copy of the app can't sell Pro. Get " + Ui.APP_NAME + " from Google Play to buy it.";
    }

    /**
     * One plan: the price billed first is the headline; the per-day figure ("₹1 a day") stays small under it.
     * With a launch offer, the full price it renews at is shown struck through above it, and the fine print
     * says when the full price starts. Both come from Google Play, so the struck price is the real renewal price.
     */
    private View planCard(final Store.Plan p) {
        boolean on = p == chosen;
        LinearLayout card = Ui.hbox(this);
        card.setGravity(Gravity.CENTER_VERTICAL);
        card.setPadding(Ui.dp(this, 18), Ui.dp(this, 16), Ui.dp(this, 18), Ui.dp(this, 16));
        card.setBackground(Ui.ripple(Ui.roundStroke(on ? Ui.SCROLL_SOFT : Ui.SURFACE, Ui.dp(this, 20), Ui.dp(this, on ? 2 : 1), on ? Ui.SCROLL : Ui.LINE), Ui.dp(this, 20)));
        LinearLayout texts = Ui.vbox(this);
        LinearLayout head = Ui.hbox(this);
        head.setGravity(Gravity.CENTER_VERTICAL);
        head.addView(Ui.text(this, p.yearly() ? "Yearly" : "Monthly", 16, Ui.INK, Ui.MEDIUM));
        texts.addView(head);
        // Tags sit on their own line so a narrow card never squeezes them
        LinearLayout tags = Ui.hbox(this);
        if (p.hasOffer()) tags.addView(tag("Launch offer", Ui.SCROLL, tags.getChildCount() > 0));
        if (p.trialDays > 0) tags.addView(tag(p.trialDays + " days free", Ui.GREEN, tags.getChildCount() > 0));
        if (tags.getChildCount() > 0) {
            tags.setPadding(0, Ui.dp(this, 4), 0, Ui.dp(this, 2));
            texts.addView(tags);
        }
        String small = p.hasOffer() && p.perDay() != null ? p.perDay() + " a day for " + p.offerSpan()
                : p.perDay() != null ? "Works out to " + p.perDay() + " a day"
                : p.perMonth() != null ? "Works out to " + p.perMonth() + " a month" : "Renews every " + p.unit();
        TextView s = Ui.text(this, small, 13, Ui.MUTED, Ui.REGULAR);
        s.setPadding(0, Ui.dp(this, 2), 0, 0);
        texts.addView(s);
        card.addView(texts, Ui.weight(1));
        LinearLayout price = Ui.vbox(this);
        price.setGravity(Gravity.END);
        if (p.hasOffer()) {
            TextView was = Ui.text(this, p.price, 13, Ui.MUTED, Ui.REGULAR);
            was.setPaintFlags(was.getPaintFlags() | android.graphics.Paint.STRIKE_THRU_TEXT_FLAG);
            was.setGravity(Gravity.END);
            price.addView(was);
        }
        TextView big = Ui.text(this, p.firstPrice(), 20, Ui.INK, Ui.BOLD);
        big.setGravity(Gravity.END);
        price.addView(big);
        TextView per = Ui.text(this, "a " + p.firstUnit(), 13, Ui.SUB, Ui.REGULAR);
        per.setGravity(Gravity.END);
        price.addView(per);
        card.addView(price);
        card.setClickable(true);
        card.setFocusable(true);
        card.setSelected(on);
        card.setContentDescription((p.yearly() ? "Yearly, " : "Monthly, ")
                + (p.hasOffer() ? "launch offer, " + p.offerTerms() + ", then " + p.price + " a " + p.unit() : p.price + " a " + p.unit())
                + (p.trialDays > 0 ? ", " + p.trialDays + " days free" : "") + (on ? ", selected" : ""));
        card.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { chosen = p; showPlans(); }
        });
        return card;
    }

    /** Play's required terms, in plain words: what it costs after the trial and any launch price, when it renews, how to cancel. */
    static String fineText(Store.Plan p, long now) {
        String cancel = "Renews automatically until you cancel. Cancel any time in Google Play, under Payments and subscriptions.";
        String paid = p.hasOffer() ? p.offerTerms() + ", then " + p.price + " a " + p.unit() : p.price + " a " + p.unit();
        if (p.trialDays > 0) {
            String end = new SimpleDateFormat(android.text.format.DateFormat.getBestDateTimePattern(Locale.getDefault(), "MMMd"), Locale.getDefault())
                    .format(new Date(now + p.trialDays * 86_400_000L));
            return "Free for " + p.trialDays + " days, then " + paid + ". The trial ends " + end
                    + ". Cancel before then and you pay nothing. " + cancel;
        }
        return p.hasOffer() ? paid + ". The first " + p.firstPrice() + " is charged today. " + cancel
                : paid + ", charged today. " + cancel;
    }

    private TextView tag(String text, int color, boolean gap) {
        TextView tag = Ui.text(this, text, 12, 0xFFFFFFFF, Ui.MEDIUM);
        tag.setPadding(Ui.dp(this, 8), Ui.dp(this, 2), Ui.dp(this, 8), Ui.dp(this, 3));
        tag.setBackground(Ui.round(color, Ui.dp(this, 999)));
        LinearLayout.LayoutParams tl = Ui.lp(-2, -2);
        tl.leftMargin = gap ? Ui.dp(this, 6) : 0;
        tag.setLayoutParams(tl);
        return tag;
    }

    private void buy() {
        if (chosen == null || buying) return;
        status.setText("");
        store.buy(this, chosen);
    }

    // ---------------- Results ----------------

    @Override public void onPro(boolean pro) {
        if (isFinishing()) return;
        if (pro) {
            Pro.setActive(this, true);
            celebrate();
        } else if (status != null && status.getText().length() > 0) {
            status.setText("No Pro subscription found on this Google account.");
        }
    }

    @Override public void onMessage(String text) {
        if (status != null && !isFinishing()) status.setText(text);
    }

    private void celebrate() {
        root.removeAllViews();
        LinearLayout col = Ui.vbox(this);
        col.setGravity(Gravity.CENTER);
        col.setPadding(Ui.dp(this, 32), 0, Ui.dp(this, 32), 0);
        col.addView(Ui.title(this, "Pro is *on.*", 48, Ui.INK));
        TextView t = Ui.text(this, "Everything is counted from now on.", 16, Ui.SUB, Ui.REGULAR);
        t.setGravity(Gravity.CENTER);
        t.setPadding(0, Ui.dp(this, 10), 0, 0);
        col.addView(t);
        root.addView(col, new FrameLayout.LayoutParams(-1, -1, Gravity.CENTER));
        Burst burst = new Burst(this);
        root.addView(burst, new FrameLayout.LayoutParams(-1, -1));
        burst.play();
        new Handler().postDelayed(new Runnable() {
            @Override public void run() { if (!isFinishing()) finish(); }
        }, 1600);
    }

    /** Already Pro: say so, and where to manage it. */
    private void owned(LinearLayout col) {
        col.addView(Ui.space(this, 24));
        col.addView(Ui.label(this, Ui.APP_NAME + " Pro", Ui.SCROLL));
        col.addView(Ui.space(this, 8));
        col.addView(Ui.title(this, "You have *Pro.*", 44, Ui.INK));
        TextView t = Ui.text(this, "Everything in all five apps is counted, with all your history, the hard lock and export. Change or cancel your plan in Google Play.", 16, Ui.SUB, Ui.REGULAR);
        t.setLineSpacing(0, 1.15f);
        t.setPadding(0, Ui.dp(this, 10), 0, Ui.dp(this, 24));
        col.addView(t);
        col.addView(Ui.grow(this));
        TextView manage = Ui.primaryButton(this, "Manage subscription");
        manage.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { view(Pro.MANAGE_URL); }
        });
        col.addView(manage, Ui.lp(-1, -2));
    }

    private void view(String url) {
        try {
            startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(url)));
        } catch (RuntimeException ignored) {}
    }
}
