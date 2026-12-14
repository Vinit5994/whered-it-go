package com.selfcheck.pulse;

import android.app.Activity;

import java.text.NumberFormat;
import java.util.Currency;
import java.util.List;
import java.util.Locale;

/**
 * Where Pro is bought. The Play Store build uses {@code PlayStore} (Google Play Billing, in src/billing);
 * builds without the billing library fall back to {@link None}, which sells nothing.
 */
interface Store {

    interface Listener {
        /** Plans with prices from the store; an empty list means they couldn't be loaded. */
        void onPlans(List<Plan> plans);
        /** Whether a Pro subscription is active right now, after a purchase or a check. */
        void onPro(boolean pro);
        /** Something the person should know, like a cancelled or pending purchase. */
        void onMessage(String text);
    }

    /** True when this build can sell Pro at all. */
    boolean available();
    /** Connects, loads the plans and checks for an active subscription. */
    void start(Listener l);
    void buy(Activity a, Plan p);
    /** Checks Google Play again for a subscription bought on this account. */
    void restore();
    void stop();

    /** One way to pay for Pro: a base plan of the "pro" subscription, as Google Play prices it. */
    final class Plan {
        final String basePlan;     // "yearly" or "monthly"
        final String price;        // formatted by Google Play, e.g. "₹999.00"
        final long micros;
        final String currency;
        final String period;       // ISO 8601, e.g. "P1Y"
        final int trialDays;       // 0 when this plan has no free trial for this person
        final String offerToken;
        final Object details;      // the store's own product object

        Plan(String basePlan, String price, long micros, String currency, String period, int trialDays, String offerToken, Object details) {
            this.basePlan = basePlan; this.price = price; this.micros = micros; this.currency = currency;
            this.period = period; this.trialDays = trialDays; this.offerToken = offerToken; this.details = details;
        }

        boolean yearly() { return period != null && period.endsWith("Y"); }

        /** "year" or "month", for "₹999 a year". */
        String unit() { return yearly() ? "year" : months(period) > 1 ? months(period) + " months" : "month"; }

        /** A yearly price spread over 12 months, in the same currency: "₹83.25". Shown small, never as the headline. */
        String perMonth() {
            if (!yearly() || micros <= 0 || currency == null) return null;
            try {
                NumberFormat f = NumberFormat.getCurrencyInstance(Locale.getDefault());
                f.setCurrency(Currency.getInstance(currency));
                return f.format(micros / 12_000_000.0);
            } catch (RuntimeException e) {
                return null;
            }
        }

        /** The price spread over each day: "₹1" for ₹365 a year or ₹30 a month. Null when it can't be worked out. */
        String perDay() {
            int d = days(period);
            if (micros <= 0 || currency == null || d <= 0) return null;
            try {
                double v = micros / 1_000_000.0 / d;
                NumberFormat f = NumberFormat.getCurrencyInstance(Locale.getDefault());
                f.setCurrency(Currency.getInstance(currency));
                boolean whole = Math.abs(v - Math.round(v)) < 0.005;
                f.setMinimumFractionDigits(whole ? 0 : 2);
                f.setMaximumFractionDigits(whole ? 0 : 2);
                return f.format(whole ? Math.round(v) : v);
            } catch (RuntimeException e) {
                return null;
            }
        }

        static int months(String period) {
            if (period == null) return 1;
            if (period.endsWith("Y")) return 12 * num(period);
            if (period.endsWith("M")) return num(period);
            return 1;
        }

        /** Days in an ISO period such as "P7D", "P1W" or "P1M" (a month counted as 30 days). */
        static int days(String period) {
            if (period == null || period.length() < 3) return 0;
            int n = num(period);
            char u = period.charAt(period.length() - 1);
            if (u == 'D') return n;
            if (u == 'W') return 7 * n;
            if (u == 'M') return 30 * n;
            if (u == 'Y') return 365 * n;
            return 0;
        }

        private static int num(String period) {
            try { return Integer.parseInt(period.substring(1, period.length() - 1)); } catch (RuntimeException e) { return 1; }
        }
    }

    /** A build without Google Play Billing: no plans, no Pro to buy. */
    final class None implements Store {
        @Override public boolean available() { return false; }
        @Override public void start(Listener l) { l.onPlans(java.util.Collections.<Plan>emptyList()); }
        @Override public void buy(Activity a, Plan p) {}
        @Override public void restore() {}
        @Override public void stop() {}
    }
}
