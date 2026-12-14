package com.selfcheck.pulse;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.ByteBuffer;
import java.nio.charset.Charset;
import java.security.GeneralSecurityException;
import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

import javax.crypto.Cipher;
import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.PBEKeySpec;
import javax.crypto.spec.SecretKeySpec;

/**
 * Backups with no account and no server. Everything (check-ins, scroll counts, settings, the setup
 * answers) goes into one file, locked with a 12-word recovery phrase. They keep the file wherever they
 * like (Drive, WhatsApp, a laptop), and on a new phone they open it with the same 12 words.
 *
 * File: "WIG1" magic, version 1, PBKDF2-HMAC-SHA256 iterations (int), 16-byte salt, 12-byte IV, then
 * AES-256-GCM of the JSON. A wrong word fails GCM's check, so nothing half-opens.
 *
 * Pro is not in the backup: Google Play brings it back with Restore purchase on the same Google account.
 */
final class Backup {
    private Backup() {}

    static final int WORDS = 12;
    static final String MIME = "application/octet-stream";
    private static final byte[] MAGIC = {'W', 'I', 'G', '1'};
    private static final int VERSION = 1;
    static int iterations = 210_000;   // lowered by tests
    private static final Charset UTF8 = Charset.forName("UTF-8");

    /** The settings files that travel. Pro and the phrase itself stay behind. */
    private static final String[] PREFS = {"pulse_prefs", "scroll_counts", "story"};
    /** Keys that belong to this phone: the next alarm, a pause, and the counter's consent (asked again on the new phone). */
    private static final Set<String> SKIP = new HashSet<>(Arrays.asList("next_at", "paused_until", "a11y_consent", "asked_notif"));

    static final class BadPhrase extends Exception { BadPhrase(String m) { super(m); } }
    static final class BadFile extends Exception { BadFile(String m) { super(m); } }

    /** What a backup holds, for the confirm step before it replaces anything. */
    static final class Contents {
        long made;
        int checkIns;
        JSONObject json;
    }

    // ---------------- Phrase ----------------

    private static List<String> words;

    static synchronized List<String> wordList(Context c) {
        if (words != null) return words;
        List<String> out = new ArrayList<>(2048);
        try (BufferedReader r = new BufferedReader(new InputStreamReader(c.getAssets().open("bip39_english.txt"), UTF8))) {
            String line;
            while ((line = r.readLine()) != null) { line = line.trim(); if (line.length() > 0) out.add(line); }
        } catch (IOException e) {
            throw new IllegalStateException("word list missing", e);
        }
        if (out.size() != 2048) throw new IllegalStateException("word list has " + out.size() + " words");
        words = out;
        return out;
    }

    private static SharedPreferences sp(Context c) { return c.getApplicationContext().getSharedPreferences("backup", Context.MODE_PRIVATE); }

    /** This phone's recovery phrase, made once from the standard 2048-word list (132 bits). */
    static String phrase(Context c) {
        String p = sp(c).getString("phrase", null);
        if (p != null) return p;
        List<String> list = wordList(c);
        SecureRandom r = new SecureRandom();
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < WORDS; i++) { if (i > 0) sb.append(' '); sb.append(list.get(r.nextInt(list.size()))); }
        p = sb.toString();
        sp(c).edit().putString("phrase", p).apply();
        return p;
    }

    static boolean hasPhrase(Context c) { return sp(c).getString("phrase", null) != null; }

    /** When the last backup file was saved, or 0. */
    static long lastSaved(Context c) { return sp(c).getLong("last_saved", 0); }
    static void setLastSaved(Context c, long t) { sp(c).edit().putLong("last_saved", t).apply(); }

    /** Lower case, single spaces; checks there are 12 words and each is on the list. */
    static String normalize(Context c, String typed) throws BadPhrase {
        String[] parts = typed == null ? new String[0] : typed.trim().toLowerCase(Locale.US).split("[\\s,.]+");
        List<String> got = new ArrayList<>();
        for (String s : parts) if (s.length() > 0) got.add(s);
        if (got.size() != WORDS) throw new BadPhrase("That's " + got.size() + (got.size() == 1 ? " word" : " words") + ". The phrase has 12.");
        List<String> list = wordList(c);
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < got.size(); i++) {
            String w = got.get(i);
            if (!list.contains(w)) throw new BadPhrase("Word " + (i + 1) + ", \"" + w + "\", isn't one of the phrase words. Check the spelling.");
            if (i > 0) sb.append(' ');
            sb.append(w);
        }
        return sb.toString();
    }

    // ---------------- Make a backup ----------------

    static JSONObject collect(Context c, long now) throws JSONException {
        JSONObject root = new JSONObject();
        root.put("app", "whered-it-go");
        root.put("v", VERSION);
        root.put("made", now);
        JSONArray entries = new JSONArray();
        for (Db.Entry e : Db.get(c).all()) {
            JSONObject o = new JSONObject();
            o.put("slot", e.slot);
            o.put("block", e.blockStart);
            o.put("answered", e.answeredAt);
            o.put("rating", e.rating);
            o.put("remark", e.remark == null ? "" : e.remark);
            o.put("status", e.status);
            entries.put(o);
        }
        root.put("entries", entries);
        JSONObject prefs = new JSONObject();
        for (String name : PREFS) {
            JSONObject one = new JSONObject();
            for (Map.Entry<String, ?> kv : c.getApplicationContext().getSharedPreferences(name, Context.MODE_PRIVATE).getAll().entrySet()) {
                if (SKIP.contains(kv.getKey()) || kv.getValue() == null) continue;
                Object v = kv.getValue();
                JSONObject t = new JSONObject();
                if (v instanceof Boolean) t.put("b", v);
                else if (v instanceof Integer) t.put("i", v);
                else if (v instanceof Long) t.put("l", v);
                else if (v instanceof Float) t.put("f", ((Float) v).doubleValue());
                else if (v instanceof String) t.put("s", v);
                else if (v instanceof Set) t.put("set", new JSONArray((Set<?>) v));
                else continue;
                one.put(kv.getKey(), t);
            }
            prefs.put(name, one);
        }
        root.put("prefs", prefs);
        return root;
    }

    /** The whole backup file, locked with the phrase. */
    static byte[] make(Context c, String phrase, long now) throws GeneralSecurityException, JSONException {
        byte[] plain = collect(c, now).toString().getBytes(UTF8);
        SecureRandom r = new SecureRandom();
        byte[] salt = new byte[16], iv = new byte[12];
        r.nextBytes(salt);
        r.nextBytes(iv);
        int iters = iterations;
        Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
        cipher.init(Cipher.ENCRYPT_MODE, key(phrase, salt, iters), new GCMParameterSpec(128, iv));
        cipher.updateAAD(MAGIC);
        byte[] body = cipher.doFinal(plain);
        ByteBuffer out = ByteBuffer.allocate(4 + 1 + 4 + 16 + 12 + body.length);
        out.put(MAGIC).put((byte) VERSION).putInt(iters).put(salt).put(iv).put(body);
        return out.array();
    }

    private static SecretKeySpec key(String phrase, byte[] salt, int iters) throws GeneralSecurityException {
        PBEKeySpec spec = new PBEKeySpec(phrase.toCharArray(), salt, iters, 256);
        try {
            return new SecretKeySpec(SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).getEncoded(), "AES");
        } finally {
            spec.clearPassword();
        }
    }

    static String fileName(long now) {
        return "WheredItGo-backup-" + new java.text.SimpleDateFormat("yyyy-MM-dd", Locale.US).format(new java.util.Date(now)) + ".wig";
    }

    // ---------------- Open a backup ----------------

    static byte[] readAll(InputStream in) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] buf = new byte[8192];
        int n;
        long total = 0;
        while ((n = in.read(buf)) > 0) {
            total += n;
            if (total > 64L * 1024 * 1024) throw new IOException("too big");
            out.write(buf, 0, n);
        }
        return out.toByteArray();
    }

    /** Unlocks a backup file with the phrase. Says plainly whether the file or the words are the problem. */
    static Contents open(byte[] file, String phrase) throws BadFile, BadPhrase {
        if (file == null || file.length < 4 + 1 + 4 + 16 + 12 + 16) throw new BadFile("That file isn't a " + Ui.APP_NAME + " backup.");
        ByteBuffer in = ByteBuffer.wrap(file);
        byte[] magic = new byte[4];
        in.get(magic);
        if (!Arrays.equals(magic, MAGIC)) throw new BadFile("That file isn't a " + Ui.APP_NAME + " backup.");
        int v = in.get();
        if (v != VERSION) throw new BadFile("This backup was made by a newer version. Update the app, then try again.");
        int iters = in.getInt();
        if (iters < 1000 || iters > 5_000_000) throw new BadFile("That backup file is damaged.");
        byte[] salt = new byte[16], iv = new byte[12];
        in.get(salt);
        in.get(iv);
        byte[] body = new byte[in.remaining()];
        in.get(body);
        byte[] plain;
        try {
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.DECRYPT_MODE, key(phrase, salt, iters), new GCMParameterSpec(128, iv));
            cipher.updateAAD(MAGIC);
            plain = cipher.doFinal(body);
        } catch (javax.crypto.AEADBadTagException e) {
            throw new BadPhrase("Those 12 words don't open this backup. Check each word and its order.");
        } catch (GeneralSecurityException e) {
            throw new BadPhrase("Those 12 words don't open this backup. Check each word and its order.");
        }
        try {
            JSONObject json = new JSONObject(new String(plain, UTF8));
            if (!"whered-it-go".equals(json.optString("app"))) throw new BadFile("That file isn't a " + Ui.APP_NAME + " backup.");
            Contents c = new Contents();
            c.json = json;
            c.made = json.optLong("made");
            c.checkIns = json.optJSONArray("entries") == null ? 0 : json.getJSONArray("entries").length();
            return c;
        } catch (JSONException e) {
            throw new BadFile("That backup file is damaged.");
        }
    }

    /**
     * Replaces what's on this phone with the backup: every check-in, the scroll counts and settings.
     * The phrase that opened it becomes this phone's phrase, so the next backup uses the same 12 words.
     */
    static void apply(Context c, Contents b, String phrase) throws JSONException {
        JSONArray entries = b.json.optJSONArray("entries");
        List<Db.Entry> list = new ArrayList<>();
        if (entries != null) {
            for (int i = 0; i < entries.length(); i++) {
                JSONObject o = entries.getJSONObject(i);
                Db.Entry e = new Db.Entry();
                e.slot = o.getLong("slot");
                e.blockStart = o.getLong("block");
                e.answeredAt = o.optLong("answered");
                e.rating = Math.max(0, Math.min(5, o.optInt("rating")));
                e.remark = o.optString("remark", "");
                e.status = o.optInt("status");
                if (e.status == Db.PENDING) e.status = Db.MISSED;   // an old open prompt isn't waiting on the new phone
                list.add(e);
            }
        }
        Db.get(c).replaceAll(list);
        JSONObject prefs = b.json.optJSONObject("prefs");
        for (String name : PREFS) {
            SharedPreferences.Editor ed = c.getApplicationContext().getSharedPreferences(name, Context.MODE_PRIVATE).edit();
            // Keep this phone's own keys (consent, next alarm); replace the rest.
            for (String k : c.getApplicationContext().getSharedPreferences(name, Context.MODE_PRIVATE).getAll().keySet())
                if (!SKIP.contains(k)) ed.remove(k);
            JSONObject one = prefs == null ? null : prefs.optJSONObject(name);
            if (one != null) {
                java.util.Iterator<String> it = one.keys();
                while (it.hasNext()) {
                    String k = it.next();
                    if (SKIP.contains(k)) continue;
                    JSONObject t = one.getJSONObject(k);
                    if (t.has("b")) ed.putBoolean(k, t.getBoolean("b"));
                    else if (t.has("i")) ed.putInt(k, t.getInt("i"));
                    else if (t.has("l")) ed.putLong(k, t.getLong("l"));
                    else if (t.has("f")) ed.putFloat(k, (float) t.getDouble("f"));
                    else if (t.has("s")) ed.putString(k, t.getString("s"));
                    else if (t.has("set")) {
                        JSONArray a = t.getJSONArray("set");
                        Set<String> s = new HashSet<>();
                        for (int i = 0; i < a.length(); i++) s.add(a.getString(i));
                        ed.putStringSet(k, s);
                    }
                }
            }
            ed.commit();
        }
        sp(c).edit().putString("phrase", phrase).commit();
        Alarms.reschedule(c);
    }
}
