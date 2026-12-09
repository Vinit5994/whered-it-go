package com.selfcheck.pulse;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.TimePickerDialog;
import android.content.Context;
import android.content.DialogInterface;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.res.ColorStateList;
import android.net.Uri;
import android.os.Build;
import android.os.PowerManager;
import android.provider.Settings;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.widget.CompoundButton;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.TimePicker;

import java.util.ArrayList;
import java.util.List;

/** Pickers and settings groups used by first-time setup and the Settings tab. Every change saves at once. */
public final class SettingsUi {
    private final Activity a;
    private final Prefs p;
    private final Runnable onChange;

    public SettingsUi(Activity a, Runnable onChange) {
        this.a = a;
        this.p = new Prefs(a);
        this.onChange = onChange;
    }

    private void changed() {
        if (p.setupDone()) Alarms.reschedule(a);
        if (onChange != null) onChange.run();
    }

    static final int[] QUICK = {15, 30, 45, 60};

    // ---------------- Text used in several places ----------------

    static String intervalText(int m) { return m % 60 == 0 && m >= 60 ? (m / 60) + (m == 60 ? " hour" : " hours") : m + " min"; }

    static String hoursText(Context c, Prefs p) {
        return Fmt.minutes(c, p.startMin()) + " to " + Fmt.minutes(c, p.endMin());
    }

    static String daysText(int mask) {
        if ((mask & 0x7F) == 0x7F) return "Every day";
        if (mask == 0x3E) return "Weekdays";
        if (mask == 0x41) return "Weekends";
        if (mask == 0) return "No days";
        String[] n = {"Sun", "Mon", "Tue", "Wed", "Thu", "Fri", "Sat"};
        int[] order = {1, 2, 3, 4, 5, 6, 0};
        StringBuilder sb = new StringBuilder();
        for (int b : order) {
            if ((mask & (1 << b)) == 0) continue;
            if (sb.length() > 0) sb.append(", ");
            sb.append(n[b]);
        }
        return sb.toString();
    }

    static String buzzText(Prefs p) {
        String mode = p.alertMode() == Prefs.ALERT_VIBRATE ? "Vibrate" : p.alertMode() == Prefs.ALERT_SOUND ? "Sound" : "Sound + vibrate";
        return mode + ", " + (p.buzzMs() / 1000) + " s";
    }

    String summary() {
        int per = Schedule.slotsPerDay(p.startMin(), p.endMin(), p.interval());
        String days = daysText(p.daysMask());
        String when = days.equals("Every day") ? "" : days.equals("No days") ? ", but no days are picked" : ", " + days.toLowerCase(java.util.Locale.US);
        return "Every " + intervalText(p.interval()) + " you'll write what you did. About " + per + " a day" + when + ".";
    }

    // ---------------- Pickers ----------------

    /** Big number with − and +, then quick picks. */
    public View intervalPicker() {
        LinearLayout box = Ui.vbox(a);
        LinearLayout row = Ui.hbox(a);
        final TextView minus = roundButton("−", "Less time");
        final TextView plus = roundButton("+", "More time");
        LinearLayout mid = Ui.hbox(a);
        mid.setGravity(Gravity.CENTER);
        final TextView num = Ui.title(a, "", 80, Ui.INK);
        num.setLetterSpacing(-0.05f);
        final TextView unit = Ui.text(a, "min", 17, Ui.SUB, Ui.REGULAR);
        unit.setPadding(Ui.dp(a, 8), Ui.dp(a, 24), 0, 0);
        mid.addView(num);
        mid.addView(unit);
        row.addView(minus, new LinearLayout.LayoutParams(Ui.dp(a, 48), Ui.dp(a, 48)));
        row.addView(mid, Ui.weight(1));
        row.addView(plus, new LinearLayout.LayoutParams(Ui.dp(a, 48), Ui.dp(a, 48)));
        box.addView(row, Ui.lp(-1, -2));

        LinearLayout chips = Ui.hbox(a);
        chips.setPadding(0, Ui.dp(a, 16), 0, 0);
        final List<TextView> quick = new ArrayList<>();
        final Runnable[] sync = new Runnable[1];
        for (int i = 0; i < QUICK.length; i++) {
            final int m = QUICK[i];
            TextView ch = Ui.chip(a, String.valueOf(m), false);
            ch.setContentDescription(m + " minutes");
            ch.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) { p.setInterval(m); sync[0].run(); changed(); }
            });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, -2, 1);
            if (i > 0) lp.leftMargin = Ui.dp(a, 8);
            chips.addView(ch, lp);
            quick.add(ch);
        }
        box.addView(chips, Ui.lp(-1, -2));

        TextView custom = Ui.linkButton(a, "Type a number", Ui.SUB);
        custom.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { askCustomInterval(sync[0]); }
        });
        box.addView(custom);

        sync[0] = new Runnable() {
            @Override public void run() {
                int m = p.interval();
                num.setText(String.valueOf(m));
                for (int i = 0; i < quick.size(); i++) Ui.setChip(quick.get(i), QUICK[i] == m);
                minus.setAlpha(m <= 1 ? 0.3f : 1f);
                plus.setAlpha(m >= 240 ? 0.3f : 1f);
            }
        };
        minus.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                int m = p.interval();
                p.setInterval(m <= 5 ? m - 1 : m - 5);
                sync[0].run();
                changed();
            }
        });
        plus.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                int m = p.interval();
                p.setInterval(m < 5 ? m + 1 : m + 5);
                sync[0].run();
                changed();
            }
        });
        sync[0].run();
        return box;
    }

    private TextView roundButton(String label, String desc) {
        TextView t = Ui.text(a, label, 24, Ui.INK, Ui.REGULAR);
        t.setGravity(Gravity.CENTER);
        t.setContentDescription(desc);
        t.setBackground(Ui.ripple(Ui.roundStroke(0x00000000, Ui.dp(a, 24), Ui.dp(a, 1), Ui.STROKE), Ui.dp(a, 24)));
        t.setClickable(true);
        return t;
    }

    private void askCustomInterval(final Runnable sync) {
        final EditText in = new EditText(a);
        in.setInputType(InputType.TYPE_CLASS_NUMBER);
        in.setText(String.valueOf(p.interval()));
        in.setSelectAllOnFocus(true);
        FrameLayout box = new FrameLayout(a);
        int pd = Ui.dp(a, 22);
        box.setPadding(pd, Ui.dp(a, 8), pd, 0);
        box.addView(in);
        new AlertDialog.Builder(a, android.R.style.Theme_DeviceDefault_Light_Dialog_Alert)
                .setTitle("Minutes between check-ins")
                .setMessage("Any number from 1 to 240.")
                .setView(box)
                .setPositiveButton("Save", new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface d, int w) {
                        try {
                            p.setInterval(Integer.parseInt(in.getText().toString().trim()));
                            sync.run();
                            changed();
                        } catch (NumberFormatException ignored) {}
                    }
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    /** From / To boxes. */
    public View hoursPicker() {
        LinearLayout row = Ui.hbox(a);
        final TextView[] from = new TextView[1];
        final TextView[] to = new TextView[1];
        final Runnable sync = new Runnable() {
            @Override public void run() {
                from[0].setText(Fmt.minutes(a, p.startMin()));
                to[0].setText(Fmt.minutes(a, p.endMin()));
            }
        };
        row.addView(timeBox("From", true, from, sync), Ui.weight(1));
        row.addView(new View(a), new LinearLayout.LayoutParams(Ui.dp(a, 8), 1));
        row.addView(timeBox("To", false, to, sync), Ui.weight(1));
        sync.run();
        return row;
    }

    private View timeBox(String label, final boolean start, TextView[] holder, final Runnable sync) {
        LinearLayout b = Ui.vbox(a);
        b.setBackground(Ui.ripple(Ui.roundStroke(Ui.SURFACE, Ui.dp(a, 16), Ui.dp(a, 1), Ui.LINE_SOFT), Ui.dp(a, 16)));
        b.setPadding(Ui.dp(a, 16), Ui.dp(a, 14), Ui.dp(a, 16), Ui.dp(a, 14));
        b.addView(Ui.text(a, label, 13, Ui.MUTED, Ui.REGULAR));
        TextView t = Ui.title(a, "", 22, Ui.INK);
        t.setPadding(0, Ui.dp(a, 4), 0, 0);
        b.addView(t);
        holder[0] = t;
        b.setClickable(true);
        b.setContentDescription(label + " time");
        b.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                int cur = start ? p.startMin() : p.endMin();
                new TimePickerDialog(a, android.R.style.Theme_DeviceDefault_Light_Dialog_Alert, new TimePickerDialog.OnTimeSetListener() {
                    @Override public void onTimeSet(TimePicker tp, int h, int m) {
                        if (start) p.setStartMin(h * 60 + m); else p.setEndMin(h * 60 + m);
                        sync.run();
                        changed();
                    }
                }, cur / 60, cur % 60, Fmt.is24(a)).show();
            }
        });
        return b;
    }

    /** Seven round day buttons, Monday first. */
    public View daysPicker() {
        LinearLayout row = Ui.hbox(a);
        // bit index = Calendar.DAY_OF_WEEK - 1 (Sunday = 0)
        final int[] bits = {1, 2, 3, 4, 5, 6, 0};
        final String[] letters = {"M", "T", "W", "T", "F", "S", "S"};
        final String[] names = {"Monday", "Tuesday", "Wednesday", "Thursday", "Friday", "Saturday", "Sunday"};
        for (int i = 0; i < 7; i++) {
            final int bit = bits[i];
            final TextView ch = Ui.chip(a, letters[i], (p.daysMask() & (1 << bit)) != 0);
            ch.setPadding(0, 0, 0, 0);
            ch.setContentDescription(names[i]);
            ch.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    int mask = p.daysMask() ^ (1 << bit);
                    p.setDaysMask(mask);
                    Ui.setChip(ch, (mask & (1 << bit)) != 0);
                    changed();
                }
            });
            row.addView(ch, new LinearLayout.LayoutParams(Ui.dp(a, 44), Ui.dp(a, 44)));
            if (i < 6) row.addView(new View(a), new LinearLayout.LayoutParams(0, 1, 1));
        }
        return row;
    }

    /** Vibrate / sound and how long, plus a "feel it" link. */
    public View buzzPicker() {
        LinearLayout box = Ui.vbox(a);
        final String[] modes = {"Vibrate", "Sound + vibrate", "Sound"};
        final int[] ids = {Prefs.ALERT_VIBRATE, Prefs.ALERT_SOUND_VIBRATE, Prefs.ALERT_SOUND};
        FlowLayout row = new FlowLayout(a, Ui.dp(a, 8));
        final List<TextView> chips = new ArrayList<>();
        for (int i = 0; i < modes.length; i++) {
            final int id = ids[i];
            TextView ch = Ui.chip(a, modes[i], p.alertMode() == id);
            ch.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    p.setAlertMode(id);
                    for (int k = 0; k < chips.size(); k++) Ui.setChip(chips.get(k), ids[k] == id);
                    changed();
                }
            });
            chips.add(ch);
            row.addView(ch);
        }
        box.addView(row);
        TextView len = Ui.label(a, "How long", Ui.MUTED);
        len.setPadding(0, Ui.dp(a, 18), 0, Ui.dp(a, 8));
        box.addView(len);
        final int[] lens = {1000, 2000, 3000, 5000};
        FlowLayout lrow = new FlowLayout(a, Ui.dp(a, 8));
        final List<TextView> lchips = new ArrayList<>();
        for (final int ms : lens) {
            TextView ch = Ui.chip(a, (ms / 1000) + " sec", p.buzzMs() == ms);
            ch.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    p.setBuzzMs(ms);
                    for (int k = 0; k < lchips.size(); k++) Ui.setChip(lchips.get(k), lens[k] == ms);
                    changed();
                }
            });
            lchips.add(ch);
            lrow.addView(ch);
        }
        box.addView(lrow);
        return box;
    }

    // ---------------- Settings groups ----------------

    private void dialog(String title, View body, final Runnable afterClose) {
        FrameLayout wrap = new FrameLayout(a);
        int pd = Ui.dp(a, 20);
        wrap.setPadding(pd, Ui.dp(a, 8), pd, Ui.dp(a, 4));
        wrap.addView(body);
        AlertDialog d = new AlertDialog.Builder(a, android.R.style.Theme_DeviceDefault_Light_Dialog_Alert)
                .setTitle(title)
                .setView(wrap)
                .setPositiveButton("Done", null)
                .create();
        d.setOnDismissListener(new DialogInterface.OnDismissListener() {
            @Override public void onDismiss(DialogInterface di) { afterClose.run(); }
        });
        d.show();
    }

    public View scheduleGroup() {
        LinearLayout g = Ui.group(a);
        final TextView every = new TextView(a);
        final TextView hours = new TextView(a);
        final TextView days = new TextView(a);
        final Runnable sync = new Runnable() {
            @Override public void run() {
                every.setText(intervalText(p.interval()));
                hours.setText(hoursText(a, p));
                days.setText(daysText(p.daysMask()));
            }
        };
        LinearLayout r1 = Ui.valueRow(a, "Every", every);
        r1.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { dialog("Check in every", intervalPicker(), sync); }
        });
        LinearLayout r2 = Ui.valueRow(a, "Hours", hours);
        r2.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { dialog("Active hours", hoursPicker(), sync); }
        });
        LinearLayout r3 = Ui.valueRow(a, "Days", days);
        r3.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { dialog("Active days", daysPicker(), sync); }
        });
        g.addView(r1);
        g.addView(Ui.divider(a, Ui.LINE_SOFT));
        g.addView(r2);
        g.addView(Ui.divider(a, Ui.LINE_SOFT));
        g.addView(r3);
        sync.run();
        return g;
    }

    public View alertGroup() {
        LinearLayout g = Ui.group(a);
        final TextView buzz = new TextView(a);
        final Runnable sync = new Runnable() {
            @Override public void run() { buzz.setText(buzzText(p)); }
        };
        LinearLayout r1 = Ui.valueRow(a, "Buzz", buzz);
        r1.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { dialog("Buzz", buzzPicker(), sync); }
        });
        g.addView(r1);
        g.addView(Ui.divider(a, Ui.LINE_SOFT));
        g.addView(switchRow("Pop up over other apps", "Write it without opening the app", p.popup(),
                new CompoundButton.OnCheckedChangeListener() {
                    @Override public void onCheckedChanged(CompoundButton b, boolean on) { p.setPopup(on); changed(); }
                }));
        g.addView(Ui.divider(a, Ui.LINE_SOFT));
        TextView test = Ui.linkButton(a, "Try the buzz now", Ui.INK);
        test.setMinHeight(Ui.dp(a, 56));
        test.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { Alerter.buzz(a, p, null); }
        });
        g.addView(test);
        sync.run();
        return g;
    }

    public View switchRow(String title, String desc, boolean checked, CompoundButton.OnCheckedChangeListener l) {
        return switchRow(title, desc, checked, l, Ui.INK);
    }

    /** A switch row whose "on" track uses the given colour (black for Time, indigo for Scroll). */
    public View switchRow(String title, String desc, boolean checked, CompoundButton.OnCheckedChangeListener l, int onColor) {
        LinearLayout row = Ui.hbox(a);
        row.setMinimumHeight(Ui.dp(a, 64));
        row.setPadding(0, Ui.dp(a, 10), 0, Ui.dp(a, 10));
        LinearLayout texts = Ui.vbox(a);
        texts.addView(Ui.text(a, title, 16, Ui.INK, Ui.REGULAR));
        if (desc != null) {
            TextView d = Ui.text(a, desc, 13, Ui.MUTED, Ui.REGULAR);
            d.setPadding(0, Ui.dp(a, 2), Ui.dp(a, 10), 0);
            texts.addView(d);
        }
        row.addView(texts, Ui.weight(1));
        Switch sw = new Switch(a);
        sw.setChecked(checked);
        sw.setContentDescription(title);
        int[][] states = {{android.R.attr.state_checked}, {}};
        sw.setThumbTintList(new ColorStateList(states, new int[]{0xFFFFFFFF, 0xFFFFFFFF}));
        sw.setTrackTintList(new ColorStateList(states, new int[]{onColor, Ui.MID}));
        // SRC replaces the theme's see-through track, so "on" reads as solid black and "off" as grey.
        sw.setTrackTintMode(android.graphics.PorterDuff.Mode.SRC);
        sw.setOnCheckedChangeListener(l);
        row.addView(sw);
        return row;
    }

    // ---------------- Phone access ----------------

    public static final int REQ_NOTIF = 41;

    interface Check { boolean ok(); void fix(); }

    private static final class Perm {
        final String title, desc;
        final Check check;
        Perm(String title, String desc, Check check) { this.title = title; this.desc = desc; this.check = check; }
    }

    private final List<Runnable> permRefreshers = new ArrayList<>();

    public void refreshPermissions() { for (Runnable r : permRefreshers) r.run(); }

    private List<Perm> perms() {
        List<Perm> list = new ArrayList<>();
        list.add(new Perm("Notifications", "Shows the check-in.", new Check() {
            @Override public boolean ok() { return Notifier.canPost(a); }
            @Override public void fix() {
                if (Build.VERSION.SDK_INT >= 33 && a.checkSelfPermission("android.permission.POST_NOTIFICATIONS") != PackageManager.PERMISSION_GRANTED
                        && !a.getSharedPreferences("pulse_prefs", Context.MODE_PRIVATE).getBoolean("asked_notif", false)) {
                    a.getSharedPreferences("pulse_prefs", Context.MODE_PRIVATE).edit().putBoolean("asked_notif", true).apply();
                    a.requestPermissions(new String[]{"android.permission.POST_NOTIFICATIONS"}, REQ_NOTIF);
                } else {
                    open(new Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, a.getPackageName()));
                }
            }
        }));
        list.add(new Perm("Exact alarms", "Buzzes right on time.", new Check() {
            @Override public boolean ok() { return Alarms.canExact(a); }
            @Override public void fix() {
                if (Build.VERSION.SDK_INT >= 31) open(new Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, pkg()));
            }
        }));
        list.add(new Perm("Display over other apps", "Pops the check-in over any app.", new Check() {
            @Override public boolean ok() { return Settings.canDrawOverlays(a); }
            @Override public void fix() { open(new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, pkg())); }
        }));
        list.add(new Perm("No battery limits", "Stops the phone delaying it.", new Check() {
            @Override public boolean ok() {
                PowerManager pm = (PowerManager) a.getSystemService(Context.POWER_SERVICE);
                return pm.isIgnoringBatteryOptimizations(a.getPackageName());
            }
            @Override public void fix() {
                Intent i = new Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, pkg());
                if (!open(i)) open(new Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS));
            }
        }));
        if (Build.VERSION.SDK_INT >= 34) {
            list.add(new Perm("Full-screen alerts", "Opens it over the lock screen.", new Check() {
                @Override public boolean ok() { return Notifier.canFullScreen(a); }
                @Override public void fix() { open(new Intent(Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT, pkg())); }
            }));
        }
        return list;
    }

    private Uri pkg() { return Uri.parse("package:" + a.getPackageName()); }

    private boolean open(Intent i) {
        try {
            a.startActivity(i);
            return true;
        } catch (RuntimeException e) {
            try {
                a.startActivity(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, pkg()));
            } catch (RuntimeException ignored) {}
            return false;
        }
    }

    /** All permission rows in one white group (setup step 2). */
    public View permissionsList() {
        LinearLayout g = Ui.group(a);
        addPermRows(g, perms(), false);
        return g;
    }

    /** "All set / 4 of 4 allowed" that opens to the list (Settings tab). */
    public View accessGroup() {
        final LinearLayout g = Ui.group(a);
        final List<Perm> list = perms();
        LinearLayout head = Ui.hbox(a);
        head.setMinimumHeight(Ui.dp(a, 56));
        final View dot = new View(a);
        head.addView(dot, new LinearLayout.LayoutParams(Ui.dp(a, 8), Ui.dp(a, 8)));
        final TextView state = Ui.text(a, "", 16, Ui.INK, Ui.REGULAR);
        state.setPadding(Ui.dp(a, 12), 0, 0, 0);
        head.addView(state, Ui.weight(1));
        final TextView count = Ui.text(a, "", 14, Ui.SUB, Ui.REGULAR);
        head.addView(count);
        head.setClickable(true);
        g.addView(head);
        final LinearLayout body = Ui.vbox(a);
        g.addView(body);
        addPermRows(body, list, true);
        final Runnable sync = new Runnable() {
            @Override public void run() {
                int ok = 0;
                for (Perm x : list) if (x.check.ok()) ok++;
                boolean all = ok == list.size();
                dot.setBackground(Ui.round(all ? Ui.GREEN : Ui.ACCENT, Ui.dp(a, 4)));
                state.setText(all ? "All set" : "Needs " + (list.size() - ok) + " more");
                count.setText(ok + " of " + list.size() + " allowed");
            }
        };
        body.setVisibility(allOk(list) ? View.GONE : View.VISIBLE);
        head.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { body.setVisibility(body.getVisibility() == View.VISIBLE ? View.GONE : View.VISIBLE); }
        });
        permRefreshers.add(sync);
        sync.run();
        return g;
    }

    private static boolean allOk(List<Perm> list) {
        for (Perm x : list) if (!x.check.ok()) return false;
        return true;
    }

    private void addPermRows(LinearLayout parent, List<Perm> list, boolean leadingDivider) {
        for (int i = 0; i < list.size(); i++) {
            final Perm x = list.get(i);
            if (i > 0 || leadingDivider) parent.addView(Ui.divider(a, Ui.LINE_SOFT));
            LinearLayout row = Ui.hbox(a);
            row.setMinimumHeight(Ui.dp(a, 64));
            row.setPadding(0, Ui.dp(a, 10), 0, Ui.dp(a, 10));
            LinearLayout texts = Ui.vbox(a);
            texts.addView(Ui.text(a, x.title, 16, Ui.INK, Ui.REGULAR));
            texts.addView(Ui.text(a, x.desc, 13, Ui.MUTED, Ui.REGULAR));
            row.addView(texts, Ui.weight(1));
            final TextView status = Ui.text(a, "", 15, Ui.INK, Ui.MEDIUM);
            status.setGravity(Gravity.CENTER);
            status.setMinHeight(Ui.dp(a, 40));
            status.setPadding(Ui.dp(a, 16), 0, Ui.dp(a, 16), 0);
            row.addView(status);
            parent.addView(row);
            Runnable r = new Runnable() {
                @Override public void run() {
                    if (x.check.ok()) {
                        status.setText("Allowed");
                        status.setTextColor(Ui.GREEN);
                        status.setBackground(null);
                        status.setOnClickListener(null);
                        status.setClickable(false);
                    } else {
                        status.setText("Allow");
                        status.setTextColor(0xFFFFFFFF);
                        status.setBackground(Ui.ripple(Ui.round(Ui.INK, Ui.dp(a, 999)), Ui.dp(a, 999), 0x33FFFFFF));
                        status.setOnClickListener(new View.OnClickListener() {
                            @Override public void onClick(View v) { x.check.fix(); }
                        });
                    }
                }
            };
            r.run();
            permRefreshers.add(r);
        }
    }
}
