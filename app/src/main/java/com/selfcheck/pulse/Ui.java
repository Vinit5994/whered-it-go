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

/**
 * The look: a soft meadow. Pale sage page, white cards, deep pine type, a round friendly face (Nunito)
 * for everything, and one colour per part: leaf green for Time (your day grows a garden) and autumn
 * amber for Scroll (each scroll is a leaf that falls).
 */
public final class Ui {
    private Ui() {}

    // Page and surfaces: warm paper, white cards, near-black type
    public static final int BG = 0xFFEFF5EA;
    public static final int SURFACE = 0xFFFFFFFF;
    public static final int SURFACE_2 = 0xFFE6EFE0;
    /** Bottom sheets are plain white over the paper. */
    public static final int SHEET = 0xFFFFFFFF;
    public static final int INK = 0xFF1E3A2F;
    /** Text on an INK (near-black) fill. */
    public static final int ON_INK = 0xFFFFFFFF;
    public static final int SUB = 0xFF4F6A5D;
    public static final int MUTED = 0xFF889B90;
    public static final int LINE = 0xFFE0EADB;
    public static final int LINE_SOFT = 0xFFEAF1E6;
    public static final int STROKE = 0xFFD4E1CE;
    public static final int MID = 0xFFBFD0B8;
    public static final int TRACK = 0xFFE3ECDD;
    /** Time: ember, glowing into rose. */
    public static final int ACCENT = 0xFF36A56A;
    public static final int ACCENT_2 = 0xFF1C8A5A;
    /** A whisper of ember for tinted cards. */
    public static final int ACCENT_SOFT = 0xFFE3F4E8;
    public static final int GREEN = 0xFF2E9F68;
    public static final int RED = 0xFFDE5A48;
    /** Scroll: violet, glowing into blue, so it never looks like the Time part. */
    public static final int SCROLL = 0xFFEE8A3C;
    public static final int SCROLL_2 = 0xFFE0613A;
    public static final int SCROLL_SOFT = 0xFFFDF0E3;

    // The check-in screen and pop-ups use the same paper look.
    public static final int DARK = 0xFFEFF5EA;
    public static final int DARK_FIELD = 0xFFFFFFFF;
    public static final int DARK_LINE = 0xFFD4E1CE;
    public static final int DARK_SUB = 0xFF5F7869;
    public static final int DARK_SOFT = 0xFF2F4A3D;

    public static final String APP_NAME = "Where'd It Go?";

    public static Typeface REGULAR = Typeface.create("sans-serif", Typeface.NORMAL);
    public static Typeface MEDIUM = Typeface.create("sans-serif-medium", Typeface.NORMAL);
    public static Typeface BOLD = Typeface.create("sans-serif", Typeface.BOLD);
    /** Heavy round face for headlines and big numbers (named SERIF from an older look). */
    public static Typeface SERIF = Typeface.create("sans-serif", Typeface.BOLD);
    public static Typeface SERIF_ITALIC = SERIF;
    private static boolean fontsLoaded;

    /** Loads the bundled font (Nunito) once; falls back to the phone's own if they can't be read. */
    public static void init(Context c) {
        if (fontsLoaded) return;
        fontsLoaded = true;
        try {
            android.content.res.AssetManager am = c.getApplicationContext().getAssets();
            REGULAR = Typeface.createFromAsset(am, "fonts/Nunito-600.ttf");
            MEDIUM = Typeface.createFromAsset(am, "fonts/Nunito-700.ttf");
            BOLD = Typeface.createFromAsset(am, "fonts/Nunito-800.ttf");
            SERIF = Typeface.createFromAsset(am, "fonts/Nunito-900.ttf");
            SERIF_ITALIC = SERIF;
        } catch (RuntimeException e) {
            // Keep the system fonts.
        }
    }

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

    public static Drawable ripple(Drawable content, float radiusPx) { return ripple(content, radiusPx, 0x14000000); }

    /** Left-to-right gradient fill, for a part's glowing buttons and bars. */
    public static GradientDrawable gradient(int from, int to, float radiusPx) {
        GradientDrawable g = new GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT, new int[]{from, to});
        g.setCornerRadius(radiusPx);
        return g;
    }

    /** A surface card: dark fill with a hairline edge. */
    public static GradientDrawable card(Context c, float radiusDp) {
        return roundStroke(SURFACE, dp(c, radiusDp), Math.max(1, dp(c, 1)), LINE);
    }

    public static TextView text(Context c, CharSequence s, float sp, int color, Typeface tf) {
        TextView t = new TextView(c);
        t.setText(s);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp);
        t.setTextColor(color);
        t.setTypeface(tf);
        return t;
    }

    /** Headline in the heavy round face. Words wrapped in *stars* are set in leaf green, e.g. "See where your day *goes*". */
    public static TextView title(Context c, CharSequence s, float sp, int color) {
        TextView t = text(c, italics(s), sp * 0.8f, color, SERIF);
        t.setLetterSpacing(-0.02f);
        t.setLineSpacing(0, 1.0f);
        return t;
    }

    /** Small heading in the sans, for card and row titles. */
    public static TextView heading(Context c, CharSequence s, float sp, int color) {
        TextView t = text(c, s, sp, color, BOLD);
        t.setLetterSpacing(-0.01f);
        return t;
    }

    /** Big figure in the heavy round face (a countdown, a count). */
    public static TextView figure(Context c, CharSequence s, float sp, int color) {
        TextView t = text(c, s, sp, color, SERIF);
        styleFigure(t, sp, color);
        return t;
    }

    /** The big-number look on any text view (used for the rolling countdown too). */
    public static void styleFigure(TextView t, float sp, int color) {
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp * 0.84f);
        t.setTextColor(color);
        t.setTypeface(SERIF);
        t.setLetterSpacing(-0.03f);
        t.setIncludeFontPadding(false);
        t.setMaxLines(1);
    }

    /** Sets *word* in leaf green. */
    public static CharSequence italics(CharSequence s) {
        String str = String.valueOf(s);
        if (str.indexOf('*') < 0) return s;
        android.text.SpannableStringBuilder b = new android.text.SpannableStringBuilder();
        boolean on = false;
        int start = 0;
        for (int i = 0; i < str.length(); i++) {
            char ch = str.charAt(i);
            if (ch == '*') {
                if (on) b.setSpan(new android.text.style.ForegroundColorSpan(ACCENT), start, b.length(), android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                else start = b.length();
                on = !on;
            } else b.append(ch);
        }
        return b;
    }

    /** Sets a typeface on part of a text (TypefaceSpan(Typeface) needs Android 9). */
    public static final class FaceSpan extends android.text.style.MetricAffectingSpan {
        private final Typeface tf;
        public FaceSpan(Typeface tf) { this.tf = tf; }
        @Override public void updateDrawState(android.text.TextPaint p) { p.setTypeface(tf); }
        @Override public void updateMeasureState(android.text.TextPaint p) { p.setTypeface(tf); }
    }

    /** Small uppercase label above a section. */
    public static TextView label(Context c, String s, int color) {
        TextView t = text(c, s, 11.5f, color, MEDIUM);
        t.setAllCaps(true);
        t.setLetterSpacing(0.14f);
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
        b.setBackground(ripple(shape, dp(c, 999), (bg & 0xFF000000) == 0 ? 0x14000000 : 0x33FFFFFF));
        b.setClickable(true);
        b.setFocusable(true);
        pressable(b);
        return b;
    }

    /** Near-black pill, the one main action on a screen. */
    public static TextView primaryButton(Context c, String label) {
        TextView b = pill(c, label, INK, ON_INK, 0, 58, 16);
        chunky(b, round(INK, dp(c, 999)), 0xFF0E2219, null);
        return b;
    }

    /**
     * A chunky, pressable button: the face sits on a darker lip, and sinks onto it when pressed,
     * like a real key. Used for the main actions.
     */
    static void chunky(TextView b, Drawable face, int lip, Drawable pressedFace) {
        Context c = b.getContext();
        int depth = dp(c, 5);
        float r = dp(c, 999);
        android.graphics.drawable.LayerDrawable up = new android.graphics.drawable.LayerDrawable(new Drawable[]{round(lip, r), face});
        up.setLayerInset(1, 0, 0, 0, depth);
        Drawable f2 = pressedFace != null ? pressedFace : face.getConstantState().newDrawable().mutate();
        android.graphics.drawable.LayerDrawable down = new android.graphics.drawable.LayerDrawable(new Drawable[]{round(lip, r), f2});
        down.setLayerInset(0, 0, depth, 0, 0);
        down.setLayerInset(1, 0, depth, 0, 0);
        android.graphics.drawable.StateListDrawable st = new android.graphics.drawable.StateListDrawable();
        st.addState(new int[]{android.R.attr.state_pressed}, down);
        st.addState(new int[]{}, up);
        st.setExitFadeDuration(90);
        b.setBackground(st);
        b.setMinHeight(b.getMinHeight() + depth);
        b.setPadding(b.getPaddingLeft(), 0, b.getPaddingRight(), depth);
    }

    /** Glowing gradient pill in a part's colours (violet for Scroll, ember for Time). */
    public static TextView colorButton(Context c, String label, int color) {
        TextView b = pill(c, label, color, 0xFFFFFFFF, 0, 58, 16);
        int to = color == SCROLL ? SCROLL_2 : color == ACCENT ? ACCENT_2 : color;
        chunky(b, gradient(color, to, dp(c, 999)), darker(to, 0.78f), null);
        return b;
    }

    /** Ember pill used on the check-in screen. */
    public static TextView accentButton(Context c, String label) { return colorButton(c, label, ACCENT); }

    /** Thin black outline pill. */
    public static TextView outlineButton(Context c, String label) {
        TextView b = pill(c, label, SURFACE, INK, STROKE, 52, 16);
        chunky(b, roundStroke(SURFACE, dp(c, 999), Math.max(1, dp(c, 1.5f)), STROKE), STROKE, null);
        return b;
    }

    /** The colour, darkened (f below 1). */
    static int darker(int color, float f) {
        int r = Math.round(((color >> 16) & 255) * f), g = Math.round(((color >> 8) & 255) * f), bl = Math.round((color & 255) * f);
        return 0xFF000000 | (r << 16) | (g << 8) | bl;
    }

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
            t.setTextColor(ON_INK);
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
        t.setBackground(ripple(roundStroke(0x00000000, dp(c, 999), dp(c, 1), DARK_LINE), dp(c, 999), 0x14000000));
        t.setClickable(true);
        t.setFocusable(true);
        return t;
    }

    /** Dark rounded group with a hairline edge that holds settings rows. */
    public static LinearLayout group(Context c) {
        LinearLayout l = vbox(c);
        l.setBackground(card(c, 22));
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

    /** Counts a big number up from zero to its value, fast at first and settling softly. */
    public static void countUp(final TextView t, final int to, long delayMs) {
        if (!motion() || to <= 0) return;
        final CharSequence end = t.getText();
        t.setText("0");
        ValueAnimator a = ValueAnimator.ofInt(0, to);
        a.setDuration(Math.min(1400, 600 + to * 6L));
        a.setStartDelay(delayMs);
        a.setInterpolator(new DecelerateInterpolator(2.2f));
        a.addUpdateListener(new ValueAnimator.AnimatorUpdateListener() {
            @Override public void onAnimationUpdate(ValueAnimator v) {
                int n = (Integer) v.getAnimatedValue();
                t.setText(n >= to ? end : String.valueOf(n));
            }
        });
        a.start();
    }

    /** One word of a headline, rising into place and fading in after the word before it. */
    public static final class RevealSpan extends android.text.style.CharacterStyle implements android.text.style.UpdateAppearance {
        final int index;
        final float rise;
        float at = 1f;
        RevealSpan(int index, float rise) { this.index = index; this.rise = rise; }
        @Override public void updateDrawState(android.text.TextPaint tp) {
            float p = Math.max(0f, Math.min(1f, at - index * 0.14f));
            p = 1f - (1f - p) * (1f - p) * (1f - p);
            tp.setAlpha(Math.round(tp.getAlpha() * p));
            tp.baselineShift += Math.round((1f - p) * rise);
        }
    }

    /** Headline words rise in one after another, with the italic word last to land. */
    public static void reveal(final TextView t, long delayMs) {
        if (!motion()) return;
        setReveal(t, 0f);
        ValueAnimator a = ValueAnimator.ofFloat(0f, 1f);
        final RevealSpan[] spans = ((android.text.Spanned) t.getText()).getSpans(0, t.length(), RevealSpan.class);
        a.setDuration(700 + 140L * spans.length);
        a.setStartDelay(delayMs);
        a.addUpdateListener(new ValueAnimator.AnimatorUpdateListener() {
            @Override public void onAnimationUpdate(ValueAnimator v) {
                float f = (Float) v.getAnimatedValue();
                setReveal(t, f * (1f + 0.14f * spans.length));
            }
        });
        a.start();
    }

    /** Sets how far a headline's words have risen in: 0 = none, 1 + 0.14 per word = all. For pictures of the motion too. */
    public static void setReveal(TextView t, float at) {
        CharSequence cs = t.getText();
        android.text.Spannable sp;
        if (cs instanceof android.text.Spannable && ((android.text.Spanned) cs).getSpans(0, cs.length(), RevealSpan.class).length > 0) {
            sp = (android.text.Spannable) cs;
        } else {
            sp = new android.text.SpannableString(cs);
            float rise = t.getTextSize() * 0.5f;
            int word = 0, i = 0;
            String s = cs.toString();
            while (i < s.length()) {
                while (i < s.length() && Character.isWhitespace(s.charAt(i))) i++;
                int st = i;
                while (i < s.length() && !Character.isWhitespace(s.charAt(i))) i++;
                if (i > st) sp.setSpan(new RevealSpan(word++, rise), st, i, android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            }
            t.setText(sp, TextView.BufferType.SPANNABLE);
            sp = (android.text.Spannable) t.getText();
        }
        for (RevealSpan r : sp.getSpans(0, sp.length(), RevealSpan.class)) r.at = at;
        t.invalidate();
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
        TextView t = figure(c, s, maxSp, color);
        t.setAutoSizeTextTypeUniformWithConfiguration(minSp, maxSp, 2, TypedValue.COMPLEX_UNIT_SP);
        return t;
    }

    /** Width of the screen in dp, for picking sizes on small phones. */
    public static int screenWidthDp(Context c) {
        return c.getResources().getConfiguration().screenWidthDp;
    }
}
