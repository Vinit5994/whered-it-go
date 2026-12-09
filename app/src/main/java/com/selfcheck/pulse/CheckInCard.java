package com.selfcheck.pulse;

import android.content.Context;
import android.text.Editable;
import android.text.InputFilter;
import android.text.InputType;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.List;

/**
 * The check-in: "What did you do in the last N minutes?" with a note box, three quick answers,
 * optional stars, Save and Skip. Shared by the full screen and the pop-up over other apps.
 */
public final class CheckInCard {
    private CheckInCard() {}

    public interface Callback {
        void onSubmit(int rating, String remark);
        void onSkip();
        void onLater();
    }

    static final String BREAK = "Break";
    static final String WASTED = "Wasted it";

    /** Minutes covered by this check-in, at least 1. */
    static int minutes(Db.Entry e) {
        if (e == null) return 15;
        return Math.max(1, Math.round((e.slot - e.blockStart) / 60000f));
    }

    static String question(Db.Entry e) {
        int m = minutes(e);
        return "What did you do in the last " + m + " " + Ui.minutesWord(m) + "?";
    }

    /** The most recent note written before this check-in, or null. */
    static String previousNote(Context c, Db.Entry e) {
        long until = e == null ? System.currentTimeMillis() : e.slot;
        List<Db.Entry> list = Db.get(c).range(until - 3L * 24 * 3600 * 1000, until + 1);
        for (Db.Entry x : list) {
            if (e != null && x.id == e.id) continue;
            if (x.status == Db.DONE && !TextUtils.isEmpty(x.remark)) return x.remark;
        }
        return null;
    }

    /**
     * @param showLater adds a "Later" link at the top (used by the pop-up)
     * @param framed    draws the card as a rounded dark panel (pop-up) instead of a bare column (full screen)
     */
    public static LinearLayout build(final Context c, final Db.Entry e, boolean showLater, boolean framed, final Callback cb) {
        final LinearLayout card = Ui.vbox(c);
        if (framed) {
            card.setBackground(Ui.roundStroke(Ui.SHEET, Ui.dp(c, 28), Ui.dp(c, 1), Ui.STROKE));
            int pad = Ui.dp(c, 22);
            card.setPadding(pad, pad, pad, Ui.dp(c, 12));
            card.setElevation(Ui.dp(c, 16));
        }

        // Top line: orange dot + the time block, "Later" on the right for the pop-up.
        LinearLayout head = Ui.hbox(c);
        View dot = new View(c);
        dot.setBackground(Ui.gradient(Ui.ACCENT, Ui.ACCENT_2, Ui.dp(c, 5)));
        head.addView(dot, new LinearLayout.LayoutParams(Ui.dp(c, 10), Ui.dp(c, 10)));
        String when = e == null ? "Right now" : Fmt.range(c, e.blockStart, e.slot);
        if (e != null && !Fmt.sameDayMs(e.slot, System.currentTimeMillis())) when = Fmt.day(e.slot) + ", " + when;
        TextView range = Ui.text(c, when, 15, Ui.INK, Ui.MEDIUM);
        range.setPadding(Ui.dp(c, 10), 0, 0, 0);
        head.addView(range, Ui.weight(1));
        if (showLater) {
            TextView later = Ui.text(c, "Later", 15, Ui.DARK_SUB, Ui.MEDIUM);
            later.setMinHeight(Ui.dp(c, 44));
            later.setGravity(Gravity.CENTER_VERTICAL);
            later.setPadding(Ui.dp(c, 12), 0, Ui.dp(c, 4), 0);
            later.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) { cb.onLater(); }
            });
            head.addView(later);
        }
        card.addView(head, Ui.lp(-1, Ui.dp(c, 44)));

        int qm = minutes(e);
        TextView title = Ui.title(c, "What did you do in the last *" + qm + " " + Ui.minutesWord(qm) + "?*",
                framed ? 32 : 40, Ui.INK);
        title.setPadding(0, Ui.dp(c, framed ? 12 : 20), 0, Ui.dp(c, 16));
        card.addView(title);

        final EditText note = new EditText(c);
        note.setHint("Be honest, one line is enough");
        note.setHintTextColor(Ui.MUTED);
        note.setTextColor(Ui.INK);
        note.setTextSize(18);
        note.setTypeface(Ui.REGULAR);
        note.setLineSpacing(0, 1.15f);
        note.setMinLines(framed ? 3 : 4);
        note.setMaxLines(8);
        note.setGravity(Gravity.TOP | Gravity.START);
        note.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        note.setFilters(new InputFilter[]{new InputFilter.LengthFilter(500)});
        note.setBackground(Ui.roundStroke(Ui.DARK_FIELD, Ui.dp(c, 16), Ui.dp(c, 1), Ui.DARK_LINE));
        int np = Ui.dp(c, 16);
        note.setPadding(np, np, np, np);
        note.setContentDescription("What you did");
        card.addView(note, Ui.lp(-1, -2));

        final StarRatingView stars = new StarRatingView(c, 36);

        // Quick answers fill the note box.
        FlowLayout quick = new FlowLayout(c, Ui.dp(c, 8));
        quick.setPadding(0, Ui.dp(c, 12), 0, 0);
        final String prev = previousNote(c, e);
        if (prev != null) quick.addView(quickChip(c, "Same as before", prev, note, stars, 0));
        quick.addView(quickChip(c, BREAK, BREAK, note, stars, 0));
        quick.addView(quickChip(c, WASTED, WASTED, note, stars, 1));
        card.addView(quick, Ui.lp(-1, -2));

        TextView how = Ui.label(c, "How well did it go?  ·  optional", Ui.DARK_SUB);
        how.setPadding(0, Ui.dp(c, 22), 0, Ui.dp(c, 2));
        card.addView(how);
        // The stars, and the plant this block will grow: more stars, a bigger plant.
        LinearLayout starRow = Ui.hbox(c);
        starRow.setGravity(Gravity.CENTER_VERTICAL);
        starRow.addView(stars, new LinearLayout.LayoutParams(Ui.dp(c, 36 * 5 + 8 * 4 + 16), ViewGroup.LayoutParams.WRAP_CONTENT));
        starRow.addView(Ui.grow(c));
        final Plant.PlantView grows = new Plant.PlantView(c, Plant.SPROUT, true);
        starRow.addView(grows, new LinearLayout.LayoutParams(Ui.dp(c, 78), Ui.dp(c, 78)));
        stars.setWatcher(new StarRatingView.Listener() {
            @Override public void onRating(int r) { grows.setKind(r <= 0 ? Plant.SPROUT : Math.min(Plant.BLOOM, r), grows.isAttachedToWindow()); }
        });
        card.addView(starRow, Ui.lp(-1, -2));

        View flex = new View(c);
        card.addView(flex, new LinearLayout.LayoutParams(1, framed ? Ui.dp(c, 24) : 0, framed ? 0 : 1));
        if (!framed) card.addView(Ui.space(c, 24));

        final TextView save = Ui.accentButton(c, "Save");
        card.addView(save, Ui.lp(-1, -2));
        TextView skip = Ui.text(c, "Skip this one", 15, Ui.DARK_SUB, Ui.MEDIUM);
        skip.setGravity(Gravity.CENTER);
        skip.setMinHeight(Ui.dp(c, 48));
        skip.setClickable(true);
        skip.setBackground(Ui.ripple(Ui.round(0x00000000, Ui.dp(c, 24)), Ui.dp(c, 24), 0x14000000));
        card.addView(skip, Ui.lpm(c, -1, -2, 0, 4, 0, 0));

        final Runnable refresh = new Runnable() {
            @Override public void run() {
                boolean ok = note.getText().toString().trim().length() > 0;
                save.setEnabled(ok);
                save.setAlpha(ok ? 1f : 0.35f);
            }
        };
        note.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int a, int b, int d) {}
            @Override public void onTextChanged(CharSequence s, int a, int b, int d) {}
            @Override public void afterTextChanged(Editable s) { refresh.run(); }
        });
        if (e != null && e.status == Db.DONE) {
            note.setText(e.remark);
            note.setSelection(note.getText().length());
            stars.setRating(e.rating);
        }
        refresh.run();

        skip.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { cb.onSkip(); }
        });
        save.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                String text = note.getText().toString().trim();
                if (text.isEmpty()) return;
                cb.onSubmit(stars.getRating(), text);
            }
        });
        return card;
    }

    private static TextView quickChip(Context c, String label, final String fill, final EditText note,
                                      final StarRatingView stars, final int ratingIfUnset) {
        TextView chip = Ui.darkChip(c, label);
        chip.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                String cur = note.getText().toString().trim();
                if (cur.isEmpty() || cur.equals(BREAK) || cur.equals(WASTED)) note.setText(fill);
                else if (!cur.contains(fill)) note.setText(cur + ". " + fill);
                note.setSelection(note.getText().length());
                if (ratingIfUnset > 0 && stars.getRating() == 0) stars.setRating(ratingIfUnset);
            }
        });
        return chip;
    }
}
