package com.selfcheck.pulse;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.view.WindowManager;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.io.InputStream;
import java.io.OutputStream;

/**
 * Back up to a file, or restore one on a new phone. No account and no server: the file goes wherever
 * they choose, locked with their 12-word phrase.
 */
public class BackupActivity extends Activity {
    static final String EXTRA_MODE = "mode";
    static final String MODE_BACKUP = "backup", MODE_RESTORE = "restore";
    static final int REQ_SAVE = 41, REQ_OPEN = 42;
    /** Tests run the locking and unlocking on the main thread. */
    static boolean inline;

    private FrameLayout root;
    private byte[] picked;
    private String pickedName;
    private Backup.Contents unlocked;
    private String unlockedPhrase;

    static Intent intent(Context c, String mode) { return new Intent(c, BackupActivity.class).putExtra(EXTRA_MODE, mode); }

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        Ui.init(this);
        root = new FrameLayout(this);
        root.setBackgroundColor(Ui.BG);
        Ui.fitBars(root);
        setContentView(root);
        if (MODE_RESTORE.equals(getIntent().getStringExtra(EXTRA_MODE))) restoreStart(); else backupStart();
    }

    // ---------------- Shared layout ----------------

    private LinearLayout page(String label, int color, String title, String lead) {
        root.removeAllViews();
        root.addView(new GlowView(this, GlowView.orb(0.88f, 0.08f, 0.85f, color, 0.26f)), new FrameLayout.LayoutParams(-1, -1));
        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        scroll.setVerticalScrollBarEnabled(false);
        LinearLayout col = Ui.vbox(this);
        int pad = Ui.dp(this, 24);
        col.setPadding(pad, Ui.dp(this, 8), pad, Ui.dp(this, 24));
        TextView close = Ui.text(this, "✕", 20, Ui.INK, Ui.REGULAR);
        close.setGravity(Gravity.CENTER);
        close.setContentDescription("Close");
        close.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) { finish(); } });
        col.addView(close, new LinearLayout.LayoutParams(Ui.dp(this, 48), Ui.dp(this, 48)));
        col.addView(Ui.space(this, 8));
        col.addView(Ui.label(this, label, color));
        col.addView(Ui.space(this, 8));
        col.addView(Ui.title(this, title, 42, Ui.INK));
        if (lead != null) {
            TextView l = Ui.text(this, lead, 16, Ui.SUB, Ui.REGULAR);
            l.setLineSpacing(0, 1.15f);
            l.setPadding(0, Ui.dp(this, 10), 0, Ui.dp(this, 20));
            col.addView(l);
        }
        scroll.addView(col, new FrameLayout.LayoutParams(-1, -1));
        root.addView(scroll, new FrameLayout.LayoutParams(-1, -1));
        return col;
    }

    private TextView note(String s) {
        TextView t = Ui.text(this, s, 13, Ui.MUTED, Ui.REGULAR);
        t.setGravity(Gravity.CENTER);
        t.setLineSpacing(0, 1.15f);
        t.setPadding(Ui.dp(this, 6), Ui.dp(this, 12), Ui.dp(this, 6), 0);
        return t;
    }

    private void work(final Runnable bg, final Runnable done) {
        if (inline) { bg.run(); done.run(); return; }
        final Handler h = new Handler(Looper.getMainLooper());
        new Thread(new Runnable() {
            @Override public void run() {
                bg.run();
                h.post(new Runnable() { @Override public void run() { if (!isFinishing()) done.run(); } });
            }
        }).start();
    }

    // ---------------- Back up ----------------

    private void backupStart() {
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
        final String phrase = Backup.phrase(this);
        LinearLayout col = page("Backup", Ui.INK, "Your *12 words.*",
                "Write them on paper, in this order. On a new phone, your backup file opens only with these words. There's no account and no server, so nobody can reset them for you.");
        col.addView(wordGrid(phrase), Ui.lp(-1, -2));
        long last = Backup.lastSaved(this);
        if (last > 0) col.addView(note("Last backup saved " + when(last) + ". Each new file has everything up to now."), Ui.lp(-1, -2));
        col.addView(Ui.grow(this));
        col.addView(Ui.space(this, 24));
        TextView save = Ui.primaryButton(this, "I wrote them down, save the file");
        save.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                Intent i = new Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE)
                        .setType(Backup.MIME).putExtra(Intent.EXTRA_TITLE, Backup.fileName(System.currentTimeMillis()));
                try { startActivityForResult(i, REQ_SAVE); } catch (RuntimeException e) { toast("This phone has no place to save files."); }
            }
        });
        col.addView(save, Ui.lp(-1, -2));
        col.addView(note("Keep the file somewhere safe, like Google Drive, email to yourself, or a laptop. It's locked, so nobody can read it without your 12 words."), Ui.lp(-1, -2));
    }

    /** Twelve numbered words in two columns. */
    private View wordGrid(String phrase) {
        String[] w = phrase.split(" ");
        LinearLayout g = Ui.group(this);
        g.setPadding(Ui.dp(this, 16), Ui.dp(this, 10), Ui.dp(this, 16), Ui.dp(this, 10));
        StringBuilder said = new StringBuilder("Your 12 words: ");
        for (int r = 0; r < 6; r++) {
            LinearLayout row = Ui.hbox(this);
            for (int k = 0; k < 2; k++) {
                int i = r + k * 6;
                LinearLayout cell = Ui.hbox(this);
                cell.setGravity(Gravity.CENTER_VERTICAL);
                cell.setPadding(0, Ui.dp(this, 9), 0, Ui.dp(this, 9));
                TextView n = Ui.text(this, String.valueOf(i + 1), 13, Ui.MUTED, Ui.REGULAR);
                n.setMinWidth(Ui.dp(this, 24));
                cell.addView(n);
                cell.addView(Ui.text(this, w[i], 17, Ui.INK, Ui.MEDIUM));
                row.addView(cell, Ui.weight(1));
            }
            g.addView(row);
            if (r < 5) g.addView(Ui.divider(this, Ui.LINE_SOFT));
        }
        for (int i = 0; i < w.length; i++) said.append(i + 1).append(' ').append(w[i]).append(i < w.length - 1 ? ", " : ".");
        g.setContentDescription(said.toString());
        return g;
    }

    private void writeTo(final Uri uri) {
        final String phrase = Backup.phrase(this);
        final long now = System.currentTimeMillis();
        final String[] err = new String[1];
        LinearLayout col = page("Backup", Ui.INK, "Locking your *backup…*", null);
        col.addView(Ui.text(this, "This takes a few seconds.", 15, Ui.SUB, Ui.REGULAR));
        work(new Runnable() {
            @Override public void run() {
                try {
                    byte[] bytes = Backup.make(BackupActivity.this, phrase, now);
                    OutputStream out = getContentResolver().openOutputStream(uri, "w");
                    if (out == null) throw new java.io.IOException("no stream");
                    try { out.write(bytes); } finally { out.close(); }
                } catch (Exception e) {
                    err[0] = "The backup couldn't be saved there. Try another place.";
                }
            }
        }, new Runnable() {
            @Override public void run() {
                if (err[0] != null) { backupStart(); toast(err[0]); return; }
                Backup.setLastSaved(BackupActivity.this, now);
                getWindow().clearFlags(WindowManager.LayoutParams.FLAG_SECURE);
                backupDone();
            }
        });
    }

    void backupDone() {
        LinearLayout col = page("Backup", Ui.GREEN, "Backup *saved.*",
                "To move to a new phone: install " + Ui.APP_NAME + ", tap Restore from a backup, pick this file and type your 12 words.");
        LinearLayout g = Ui.group(this);
        g.setPadding(Ui.dp(this, 16), Ui.dp(this, 6), Ui.dp(this, 16), Ui.dp(this, 6));
        String[][] pts = {
                {"In the file", "Every check-in and note, your scroll counts, limits and settings."},
                {"Not in the file", "Pro. It comes back from Google Play when you tap Restore purchase."},
                {"Where it went", "Only where you saved it. Nothing was sent anywhere else."},
        };
        for (int i = 0; i < pts.length; i++) {
            if (i > 0) g.addView(Ui.divider(this, Ui.LINE_SOFT));
            LinearLayout r = Ui.vbox(this);
            r.setPadding(0, Ui.dp(this, 12), 0, Ui.dp(this, 12));
            r.addView(Ui.text(this, pts[i][0], 15, Ui.INK, Ui.MEDIUM));
            TextView t = Ui.text(this, pts[i][1], 14, Ui.SUB, Ui.REGULAR);
            t.setPadding(0, Ui.dp(this, 3), 0, 0);
            r.addView(t);
            g.addView(r);
        }
        col.addView(g, Ui.lp(-1, -2));
        col.addView(Ui.grow(this));
        col.addView(Ui.space(this, 24));
        TextView done = Ui.primaryButton(this, "Done");
        done.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) { finish(); } });
        col.addView(done, Ui.lp(-1, -2));
    }

    // ---------------- Restore ----------------

    private void restoreStart() {
        LinearLayout col = page("Restore", Ui.SCROLL, "Bring your *history* back.",
                "Pick the backup file you saved, then type your 12 words. Everything comes back onto this phone, and stays here.");
        col.addView(Ui.grow(this));
        col.addView(Ui.space(this, 24));
        TextView pick = Ui.colorButton(this, "Choose backup file", Ui.SCROLL);
        pick.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*");
                try { startActivityForResult(i, REQ_OPEN); } catch (RuntimeException e) { toast("This phone has no way to pick files."); }
            }
        });
        col.addView(pick, Ui.lp(-1, -2));
        col.addView(note("The file is named like " + Backup.fileName(System.currentTimeMillis()) + "."), Ui.lp(-1, -2));
    }

    private void readFrom(Uri uri) {
        try {
            InputStream in = getContentResolver().openInputStream(uri);
            if (in == null) throw new java.io.IOException("no stream");
            try { picked = Backup.readAll(in); } finally { in.close(); }
            pickedName = uri.getLastPathSegment();
            phraseStep(null);
        } catch (Exception e) {
            toast("That file couldn't be opened. Try picking it again.");
        }
    }

    void phraseStep(String error) {
        LinearLayout col = page("Restore", Ui.SCROLL, "Type your *12 words.*", "In order, with spaces between them.");
        final EditText in = new EditText(this);
        in.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS | InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD);
        in.setHint("word word word …");
        in.setHintTextColor(Ui.MUTED);
        in.setTextColor(Ui.INK);
        in.setTextSize(18);
        in.setTypeface(Ui.REGULAR);
        in.setMinLines(4);
        in.setGravity(Gravity.TOP | Gravity.START);
        in.setContentDescription("Your 12 words");
        int p = Ui.dp(this, 16);
        in.setPadding(p, p, p, p);
        in.setBackground(Ui.roundStroke(Ui.SURFACE, Ui.dp(this, 18), Ui.dp(this, 1), Ui.LINE));
        col.addView(in, Ui.lp(-1, -2));
        final TextView err = Ui.text(this, error == null ? "" : error, 14, Ui.RED, Ui.REGULAR);
        err.setPadding(0, Ui.dp(this, 10), 0, 0);
        col.addView(err, Ui.lp(-1, -2));
        col.addView(Ui.grow(this));
        col.addView(Ui.space(this, 24));
        TextView go = Ui.colorButton(this, "Unlock backup", Ui.SCROLL);
        go.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { unlock(in.getText().toString(), err); }
        });
        col.addView(go, Ui.lp(-1, -2));
    }

    void unlock(String typed, final TextView err) {
        final String phrase;
        try {
            phrase = Backup.normalize(this, typed);
        } catch (Backup.BadPhrase e) {
            err.setText(e.getMessage());
            return;
        }
        err.setTextColor(Ui.SUB);
        err.setText("Unlocking…");
        final String[] msg = new String[1];
        final Backup.Contents[] got = new Backup.Contents[1];
        work(new Runnable() {
            @Override public void run() {
                try { got[0] = Backup.open(picked, phrase); }
                catch (Backup.BadPhrase e) { msg[0] = e.getMessage(); }
                catch (Backup.BadFile e) { msg[0] = e.getMessage(); }
            }
        }, new Runnable() {
            @Override public void run() {
                if (got[0] == null) { phraseStep(msg[0]); return; }
                unlocked = got[0];
                unlockedPhrase = phrase;
                confirmStep();
            }
        });
    }

    private void confirmStep() {
        int n = unlocked.checkIns;
        LinearLayout col = page("Restore", Ui.SCROLL, "Use this *backup?*",
                "It replaces the check-ins, counts and settings on this phone now.");
        LinearLayout g = Ui.group(this);
        g.setPadding(Ui.dp(this, 18), Ui.dp(this, 16), Ui.dp(this, 18), Ui.dp(this, 16));
        g.addView(Ui.text(this, unlocked.made > 0 ? "Saved " + when(unlocked.made) : "Backup", 16, Ui.INK, Ui.MEDIUM));
        TextView c = Ui.text(this, n + (n == 1 ? " check-in" : " check-ins") + ", with scroll counts and settings", 14, Ui.SUB, Ui.REGULAR);
        c.setPadding(0, Ui.dp(this, 3), 0, 0);
        g.addView(c);
        col.addView(g, Ui.lp(-1, -2));
        col.addView(Ui.grow(this));
        col.addView(Ui.space(this, 24));
        TextView go = Ui.colorButton(this, "Restore this backup", Ui.SCROLL);
        go.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                try {
                    Backup.apply(BackupActivity.this, unlocked, unlockedPhrase);
                    restoreDone();
                } catch (Exception e) {
                    toast("The backup couldn't be restored. Try again.");
                }
            }
        });
        col.addView(go, Ui.lp(-1, -2));
        TextView cancel = Ui.linkButton(this, "Cancel", Ui.SUB);
        cancel.setGravity(Gravity.CENTER);
        cancel.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) { finish(); } });
        col.addView(cancel, Ui.lp(-1, -2));
    }

    private void restoreDone() {
        LinearLayout col = page("Restore", Ui.GREEN, "You're *back.*",
                "Every check-in, count and setting is on this phone now.");
        LinearLayout g = Ui.group(this);
        g.setPadding(Ui.dp(this, 16), Ui.dp(this, 6), Ui.dp(this, 16), Ui.dp(this, 6));
        String[][] pts = {
                {"Pro", "Tap Restore purchase under Pro in Settings. Google Play brings it back on the same Google account."},
                {"The counter", "Turn it on again from the Scroll tab. Android asks on every new phone."},
        };
        for (int i = 0; i < pts.length; i++) {
            if (i > 0) g.addView(Ui.divider(this, Ui.LINE_SOFT));
            LinearLayout r = Ui.vbox(this);
            r.setPadding(0, Ui.dp(this, 12), 0, Ui.dp(this, 12));
            r.addView(Ui.text(this, pts[i][0], 15, Ui.INK, Ui.MEDIUM));
            TextView t = Ui.text(this, pts[i][1], 14, Ui.SUB, Ui.REGULAR);
            t.setPadding(0, Ui.dp(this, 3), 0, 0);
            r.addView(t);
            g.addView(r);
        }
        col.addView(g, Ui.lp(-1, -2));
        col.addView(Ui.grow(this));
        col.addView(Ui.space(this, 24));
        TextView open = Ui.primaryButton(this, "Open " + Ui.APP_NAME);
        open.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                startActivity(new Intent(BackupActivity.this, MainActivity.class)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK));
                finish();
            }
        });
        col.addView(open, Ui.lp(-1, -2));
    }

    // ---------------- Results ----------------

    @Override protected void onActivityResult(int req, int res, Intent data) {
        super.onActivityResult(req, res, data);
        if (res != RESULT_OK || data == null || data.getData() == null) return;
        if (req == REQ_SAVE) writeTo(data.getData());
        else if (req == REQ_OPEN) readFrom(data.getData());
    }

    /** "today", "yesterday" or the date, to sit mid-sentence. */
    static String when(long t) {
        String d = Fmt.day(t);
        return d.equals("Today") || d.equals("Yesterday") ? d.toLowerCase(java.util.Locale.US) : d;
    }

    private void toast(String s) { android.widget.Toast.makeText(this, s, android.widget.Toast.LENGTH_LONG).show(); }

    /** For tests and screenshots: act as if a file was picked. */
    void pickedForTest(byte[] file) { picked = file; pickedName = "backup.wig"; phraseStep(null); }
}
