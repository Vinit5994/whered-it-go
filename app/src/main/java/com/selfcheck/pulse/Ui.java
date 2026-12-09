package com.selfcheck.pulse;

import android.content.Context;
import android.animation.ObjectAnimator;
import android.animation.ValueAnimator;
import android.content.res.ColorStateList;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.os.Build;
import android.view.MotionEvent;
import android.view.animation.DecelerateInterpolator;
import android.view.animation.PathInterpolator;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;

/** Colours, shapes and small view builders for the calm off-white look. */
public final class Ui {
    private Ui() {}

    // Light screens
    public static final int BG = 0xFFF4F3EF;
    public static final int SURFACE = 0xFFFFFFFF;
    public static final int INK = 0xFF111111;
    public static final int SUB = 0xFF4A4945;
    public static final int MUTED = 0xFF6B6A66;
    public static final int LINE = 0xFFDAD8D1;
    public static final int LINE_SOFT = 0xFFECEAE4;
    public static final int STROKE = 0xFFCFCDC6;
    public static final int MID = 0xFFB9B7B0;
    public static final int TRACK = 0xFFE8E6E0;
    public static final int ACCENT = 0xFFFF5B2E;
    public static final int GREEN = 0xFF1F9D6B;
    public static final int RED = 0xFFC4361B;
    /** The Scroll part's colour, so it never looks like the Time part (orange). */
    public static final int SCROLL = 0xFF4F46E5;
    public static final int SCROLL_SOFT = 0xFFE8E7FB;

    // The dark check-in screen
    public static final int DARK = 0xFF111111;
    public static final int DARK_FIELD = 0xFF1C1C1B;
    public static final int DARK_LINE = 0xFF3A3936;
    public static final int DARK_SUB = 0xFFA3A29E;
    public static final int DARK_SOFT = 0xFFD6D5D0;

    public static final String APP_NAME = "Where'd It Go?";

    public static final Typeface MEDIUM = Typeface.create("sans-serif-medium", Typeface.NORMAL);
    public static final Typeface REGULAR = Typeface.create("sans-serif", Typeface.NORMAL);
    public static final Typeface BOLD = Typeface.create("sans-serif", Typeface.BOLD);

    public static int dp(Context c, float v) {
        return (int) TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v, c.getResources().getDisplayMetrics());
    }

    public static GradientDrawable round(int color, float radiusPx) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(color);
        g.setCornerRadius(radiusPx);
        return g;
    }

    public static GradientDrawable roundStroke(int color, float radiusPx, int strokePx, int strokeColor) {
        GradientDrawable g = round(color, radiusPx);
        g.setStroke(strokePx, strokeColor);
        return g;
    }

    public static Drawable ripple(Drawable content, float radiusPx, int rippleColor) {
        return new RippleDrawable(ColorStateList.valueOf(rippleColor), content, round(0xFFFFFFFF, radiusPx));
    }

    public static Drawable ripple(Drawable content, float radiusPx) { return ripple(content, radiusPx, 0x22000000); }

    public static TextView text(Context c, CharSequence s, float sp, int color, Typeface tf) {
        TextView t = new TextView(c);
        t.setText(s);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp);
        t.setTextColor(color);
        t.setTypeface(tf);
        return t;
    }

    /** Big headline with tight letter spacing. */
    public static TextView title(Context c, CharSequence s, float sp, int color) {
        TextView t = text(c, s, sp, color, MEDIUM);
        t.setLetterSpacing(-0.03f);
        t.setLineSpacing(0, 1.02f);
        return t;
    }

    /** Small uppercase label above a section. */
    public static TextView label(Context c, String s, int color) {
        TextView t = text(c, s, 13, color, MEDIUM);
        t.setAllCaps(true);
        t.setLetterSpacing(0.06f);
        return t;
    }

    public static LinearLayout vbox(Context c) {
        LinearLayout l = new LinearLayout(c);
        l.setOrientation(LinearLayout.VERTICAL);
        return l;
    }

    public static LinearLayout hbox(Context c) {
        LinearLayout l = new LinearLayout(c);
        l.setOrientation(LinearLayout.HORIZONTAL);
        l.setGravity(Gravity.CENTER_VERTICAL);
        return l;
    }

    public static LinearLayout.LayoutParams lp(int w, int h) { return new LinearLayout.LayoutParams(w, h); }

    public static LinearLayout.LayoutParams lpm(Context c, int w, int h, float l, float t, float r, float b) {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(w, h);
        p.setMargins(dp(c, l), dp(c, t), dp(c, r), dp(c, b));
        return p;
    }

    public static LinearLayout.LayoutParams weight(float w) {
        return new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, w);
    }

    public static View space(Context c, int hDp) {
        View v = new View(c);
        v.setLayoutParams(new LinearLayout.LayoutParams(1, dp(c, hDp)));
        return v;
    }

    public static View grow(Context c) {
        View v = new View(c);
        v.setLayoutParams(new LinearLayout.LayoutParams(1, 0, 1));
        return v;
    }

    private static TextView pill(Context c, String label, int bg, int fg, int stroke, float heightDp, float sp) {
        TextView b = text(c, label, sp, fg, MEDIUM);
        b.setGravity(Gravity.CENTER);
        b.setMinHeight(dp(c, heightDp));
        b.setPadding(dp(c, 20), 0, dp(c, 20), 0);
        GradientDrawable shape = stroke == 0 ? round(bg, dp(c, 999)) : roundStroke(bg, dp(c, 999), dp(c, 1), stroke);
        b.setBackground(ripple(shape, dp(c, 999), fg == INK ? 0x22000000 : 0x33FFFFFF));
        b.setClickable(true);
        b.setFocusable(true);
        pressable(b);
        return b;
    }

    /** Solid black pill, the one main action on a light screen. */
    public static TextView primaryButton(Context c, String label) { return pill(c, label, INK, 0xFFFFFFFF, 0, 56, 17); }

    /** Solid pill in a part's colour (indigo for Scroll). */
    public static TextView colorButton(Context c, String label, int color) { return pill(c, label, color, 0xFFFFFFFF, 0, 56, 17); }

    /** Orange pill used on the dark check-in screen. */
    public static TextView accentButton(Context c, String label) { return pill(c, label, ACCENT, INK, 0, 56, 17); }

    /** Thin black outline pill. */
    public static TextView outlineButton(Context c, String label) { return pill(c, label, 0x00000000, INK, INK, 52, 16); }

    /** Quiet outline pill. */
    public static TextView softButton(Context c, String label) { return pill(c, label, 0x00000000, INK, STROKE, 52, 16); }

    /** Underlined text link that acts as a button. */
    public static TextView linkButton(Context c, String label, int color) {
        TextView t = text(c, label, 15, color, MEDIUM);
        t.setPaintFlags(t.getPaintFlags() | Paint.UNDERLINE_TEXT_FLAG);
        t.setMinHeight(dp(c, 44));
        t.setGravity(Gravity.CENTER_VERTICAL);
        t.setClickable(true);
        t.setFocusable(true);
        return t;
    }

    /** Selectable pill: black when chosen, outlined when not. */
    public static TextView chip(Context c, String label, boolean selected) {
        TextView t = text(c, label, 15, INK, MEDIUM);
        t.setGravity(Gravity.CENTER);
        t.setMinHeight(dp(c, 44));
        t.setPadding(dp(c, 16), 0, dp(c, 16), 0);
        t.setClickable(true);
        t.setFocusable(true);
        setChip(t, selected);
        return t;
    }

    public static void setChip(TextView t, boolean selected) {
        Context c = t.getContext();
        t.setSelected(selected);
        if (selected) {
            t.setBackground(ripple(round(INK, dp(c, 999)), dp(c, 999), 0x33FFFFFF));
            t.setTextColor(0xFFFFFFFF);
        } else {
            t.setBackground(ripple(roundStroke(0x00000000, dp(c, 999), dp(c, 1), STROKE), dp(c, 999)));
            t.setTextColor(INK);
        }
    }

    /** Pill for the dark screen's quick answers. */
    public static TextView darkChip(Context c, String label) {
        TextView t = text(c, label, 14, DARK_SOFT, REGULAR);
        t.setGravity(Gravity.CENTER);
        t.setMinHeight(dp(c, 40));
        t.setPadding(dp(c, 14), 0, dp(c, 14), 0);
        t.setBackground(ripple(roundStroke(0x00000000, dp(c, 999), dp(c, 1), DARK_LINE), dp(c, 999), 0x33FFFFFF));
        t.setClickable(true);
        t.setFocusable(true);
        return t;
    }

    /** White rounded group that holds settings rows. */
    public static LinearLayout group(Context c) {
        LinearLayout l = vbox(c);
        l.setBackground(round(SURFACE, dp(c, 20)));
        l.setPadding(dp(c, 16), 0, dp(c, 16), 0);
        return l;
    }

    public static View divider(Context c, int color) {
        View v = new View(c);
        v.setBackgroundColor(color);
        v.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Math.max(1, dp(c, 1))));
        return v;
    }

    /** A settings row: label on the left, value and a chevron on the right. */
    public static LinearLayout valueRow(Context c, String label, TextView value) {
        LinearLayout row = hbox(c);
        row.setMinimumHeight(dp(c, 56));
        row.addView(text(c, label, 16, INK, REGULAR), weight(1));
        value.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16);
        value.setTextColor(SUB);
        value.setGravity(Gravity.END);
        row.addView(value, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        TextView chev = text(c, "›", 22, MUTED, REGULAR);
        chev.setPadding(dp(c, 10), 0, 0, dp(c, 2));
        row.addView(chev);
        row.setClickable(true);
        row.setFocusable(true);
        row.setBackground(ripple(round(0x00000000, dp(c, 8)), dp(c, 8)));
        return row;
    }

    public static String stars(int r) {
        StringBuilder sb = new StringBuilder();
        for (int i = 1; i <= 5; i++) sb.append(i <= r ? '★' : '☆');
        return sb.toString();
    }

    /** Minutes in a block, for "the last 15 minutes". */
    public static String minutesWord(int m) { return m == 1 ? "minute" : "minutes"; }

    // ---------------- Motion ----------------

    /** Ease used for everything that moves: quick start, soft landing. */
    public static final PathInterpolator EASE = new PathInterpolator(0.2f, 0f, 0f, 1f);

    /** Off when the phone's animations are turned off (accessibility) and in tests. */
    public static boolean motion() {
        if ("robolectric".equals(Build.FINGERPRINT)) return false;
        return ValueAnimator.areAnimatorsEnabled();
    }

    /** Fades a view in while it rises a little. */
    public static void enter(View v, long delayMs, float riseDp) {
        if (!motion()) return;
        v.setAlpha(0f);
        v.setTranslationY(dp(v.getContext(), riseDp));
        v.animate().alpha(1f).translationY(0).setStartDelay(delayMs).setDuration(420).setInterpolator(EASE).start();
    }

    /** Slides a whole page in from the side (dir 1 = forward, -1 = back) or up (dir 0). */
    public static void pageIn(View v, int dir) {
        if (!motion()) return;
        Context c = v.getContext();
        v.setAlpha(0f);
        v.setTranslationX(dir * dp(c, 36));
        v.setTranslationY(dir == 0 ? dp(c, 10) : 0);
        v.animate().alpha(1f).translationX(0).translationY(0).setDuration(dir == 0 ? 240 : 360).setInterpolator(EASE).start();
    }

    /** Pops a view in with a small overshoot. */
    public static void pop(View v, long delayMs) {
        if (!motion()) return;
        v.setScaleX(0.3f);
        v.setScaleY(0.3f);
        v.setAlpha(0f);
        v.animate().scaleX(1f).scaleY(1f).alpha(1f).setStartDelay(delayMs).setDuration(520)
                .setInterpolator(new android.view.animation.OvershootInterpolator(2.2f)).start();
    }

    /** A slow breathing glow for "waiting" dots. */
    public static void breathe(View v) {
        if (!motion()) return;
        ObjectAnimator a = ObjectAnimator.ofFloat(v, View.ALPHA, 1f, 0.25f);
        a.setDuration(900);
        a.setRepeatMode(ValueAnimator.REVERSE);
        a.setRepeatCount(ValueAnimator.INFINITE);
        a.setInterpolator(new DecelerateInterpolator());
        a.start();
    }

    /** Shrinks a button slightly while a finger is on it. */
    public static void pressable(final View v) {
        v.setOnTouchListener(new View.OnTouchListener() {
            @Override public boolean onTouch(View view, MotionEvent e) {
                if (!motion() || !view.isEnabled()) return false;
                if (e.getActionMasked() == MotionEvent.ACTION_DOWN) {
                    view.animate().scaleX(0.97f).scaleY(0.97f).setDuration(90).setInterpolator(EASE).start();
                } else if (e.getActionMasked() == MotionEvent.ACTION_UP || e.getActionMasked() == MotionEvent.ACTION_CANCEL) {
                    view.animate().scaleX(1f).scaleY(1f).setDuration(160).setInterpolator(EASE).start();
                }
                return false;
            }
        });
    }

    /** Big number that shrinks to fit the width of any phone instead of being cut off. */
    public static TextView fitTitle(Context c, CharSequence s, int maxSp, int minSp, int color) {
        TextView t = title(c, s, maxSp, color);
        t.setMaxLines(1);
        t.setIncludeFontPadding(false);
        t.setAutoSizeTextTypeUniformWithConfiguration(minSp, maxSp, 2, TypedValue.COMPLEX_UNIT_SP);
        return t;
    }

    /** Width of the screen in dp, for picking sizes on small phones. */
    public static int screenWidthDp(Context c) {
        return c.getResources().getConfiguration().screenWidthDp;
    }
}
