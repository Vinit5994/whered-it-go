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
        // A launch offer set in Play Console: a lower price for the first few billing periods, then the full price above.
        final String offerPrice;   // e.g. "₹365.00"; null when there is no offer
        final long offerMicros;
        final String offerPeriod;  // how often the offer price is billed, e.g. "P1M"
        final int offerCycles;     // how many times it is billed before the full price starts

        Plan(String basePlan, String price, long micros, String currency, String period, int trialDays, String offerToken, Object details) {
            this(basePlan, price, micros, currency, period, trialDays, offerToken, details, null, 0, null, 0);
        }

        private Plan(String basePlan, String price, long micros, String currency, String period, int trialDays, String offerToken, Object details,
                     String offerPrice, long offerMicros, String offerPeriod, int offerCycles) {
            this.basePlan = basePlan; this.price = price; this.micros = micros; this.currency = currency;
            this.period = period; this.trialDays = trialDays; this.offerToken = offerToken; this.details = details;
            this.offerPrice = offerPrice; this.offerMicros = offerMicros; this.offerPeriod = offerPeriod; this.offerCycles = offerCycles;
        }

        /** The same plan with a launch offer: {@code price} billed every {@code period}, {@code cycles} times, then the full price. */
        Plan withOffer(String price, long micros, String period, int cycles) {
            return new Plan(basePlan, this.price, this.micros, currency, this.period, trialDays, offerToken, details,
                    price, micros, period, Math.max(1, cycles));
        }

        /** True when a launch offer makes the first periods cheaper than the full price. */
        boolean hasOffer() { return offerPrice != null && offerMicros > 0 && offerMicros < micros && days(offerPeriod) > 0; }

        /** What is billed first: the offer price when there is one, else the full price. */
        String firstPrice() { return hasOffer() ? offerPrice : price; }

        /** "year" or "month" for the offer price, as in "₹30 a month". */
        String firstUnit() { return hasOffer() ? unitOf(offerPeriod) : unit(); }

        /** The launch price in words: "₹365.00 for your first year", "₹30.00 a month for your first 3 months". */
        String offerTerms() {
            if (!hasOffer()) return null;
            return offerCycles == 1 ? offerPrice + " for " + offerSpan() : offerPrice + " a " + firstUnit() + " for " + offerSpan();
        }

        /** How long the offer lasts: "your first year", "your first 3 months". Null without an offer. */
        String offerSpan() {
            if (!hasOffer()) return null;
            int m = months(offerPeriod) * offerCycles;
            if (offerPeriod.endsWith("D") || offerPeriod.endsWith("W")) {
                int d = days(offerPeriod) * offerCycles;
                return d == 1 ? "your first day" : "your first " + d + " days";
            }
            if (m % 12 == 0) return m == 12 ? "your first year" : "your first " + (m / 12) + " years";
            return m == 1 ? "your first month" : "your first " + m + " months";
        }

        boolean yearly() { return period != null && period.endsWith("Y"); }

        /** "year" or "month", for "₹999 a year". */
        String unit() { return unitOf(period); }

        static String unitOf(String period) {
            if (period != null && period.endsWith("Y")) return num(period) > 1 ? num(period) + " years" : "year";
            return months(period) > 1 ? months(period) + " months" : "month";
        }

        /** Micros per day of what is billed first, for comparing plans. 0 when unknown. */
        double firstPerDayMicros() {
            int d = days(hasOffer() ? offerPeriod : period);
            return d <= 0 ? 0 : (double) (hasOffer() ? offerMicros : micros) / d;
        }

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

        /** The first price spread over each day: "₹1" for ₹365 a year or ₹30 a month. Null when it can't be worked out. */
        String perDay() {
            int d = days(hasOffer() ? offerPeriod : period);
            long m = hasOffer() ? offerMicros : micros;
            if (m <= 0 || currency == null || d <= 0) return null;
            try {
                double v = m / 1_000_000.0 / d;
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
