package com.selfcheck.pulse;

import android.app.Activity;
import android.content.Context;
import android.os.Handler;
import android.os.Looper;

import com.android.billingclient.api.AcknowledgePurchaseParams;
import com.android.billingclient.api.AcknowledgePurchaseResponseListener;
import com.android.billingclient.api.BillingClient;
import com.android.billingclient.api.BillingClientStateListener;
import com.android.billingclient.api.BillingFlowParams;
import com.android.billingclient.api.BillingResult;
import com.android.billingclient.api.PendingPurchasesParams;
import com.android.billingclient.api.ProductDetails;
import com.android.billingclient.api.ProductDetailsResponseListener;
import com.android.billingclient.api.Purchase;
import com.android.billingclient.api.PurchasesResponseListener;
import com.android.billingclient.api.PurchasesUpdatedListener;
import com.android.billingclient.api.QueryProductDetailsParams;
import com.android.billingclient.api.QueryProductDetailsResult;
import com.android.billingclient.api.QueryPurchasesParams;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Google Play Billing for the "pro" subscription (base plans "yearly" and "monthly"; a free-trial
 * offer on a base plan shows as a trial). Only compiled into the Gradle build, which has the library.
 * Pro is unlocked only for purchases Google Play reports as PURCHASED and signed with this app's Play
 * key (see {@link Verify}), and each is acknowledged so Google doesn't refund it after three days.
 */
public final class PlayStore implements Store, PurchasesUpdatedListener {
    private final BillingClient client;
    private final String packageName;
    private final Handler main = new Handler(Looper.getMainLooper());
    private Listener listener;
    private boolean ready;

    public PlayStore(Context c) {
        packageName = c.getPackageName();
        client = BillingClient.newBuilder(c)
                .setListener(this)
                .enablePendingPurchases(PendingPurchasesParams.newBuilder().enableOneTimeProducts().build())
                .enableAutoServiceReconnection()
                .build();
    }

    @Override public boolean available() { return true; }

    @Override public void start(Listener l) {
        listener = l;
        if (ready) { loadPlans(); checkPurchases(); return; }
        client.startConnection(new BillingClientStateListener() {
            @Override public void onBillingSetupFinished(BillingResult r) {
                if (r.getResponseCode() == BillingClient.BillingResponseCode.OK) {
                    ready = true;
                    loadPlans();
                    checkPurchases();
                } else {
                    plans(Collections.<Plan>emptyList());
                }
            }
            @Override public void onBillingServiceDisconnected() { ready = false; }
        });
    }

    private void loadPlans() {
        List<QueryProductDetailsParams.Product> products = new ArrayList<>();
        products.add(QueryProductDetailsParams.Product.newBuilder()
                .setProductId(Pro.PRODUCT).setProductType(BillingClient.ProductType.SUBS).build());
        client.queryProductDetailsAsync(QueryProductDetailsParams.newBuilder().setProductList(products).build(),
                new ProductDetailsResponseListener() {
                    @Override public void onProductDetailsResponse(BillingResult r, QueryProductDetailsResult result) {
                        List<Plan> out = new ArrayList<>();
                        if (r.getResponseCode() == BillingClient.BillingResponseCode.OK && result != null) {
                            for (ProductDetails d : result.getProductDetailsList()) out.addAll(plans(d));
                        }
                        plans(out);
                    }
                });
    }

    /**
     * One plan per base plan, using the best offer Google Play says this person can get: a launch price
     * (a cheaper first phase), else a free trial, else the base plan. Play only lists offers they qualify for.
     */
    static List<Plan> plans(ProductDetails d) {
        List<Plan> out = new ArrayList<>();
        List<ProductDetails.SubscriptionOfferDetails> offers = d.getSubscriptionOfferDetails();
        if (offers == null) return out;
        for (String base : new String[]{Pro.YEARLY, Pro.MONTHLY}) {
            ProductDetails.SubscriptionOfferDetails basePlan = null, trial = null, launch = null;
            for (ProductDetails.SubscriptionOfferDetails o : offers) {
                if (!base.equals(o.getBasePlanId())) continue;
                if (o.getOfferId() == null) basePlan = o;
                else if (discount(o) != null && launch == null) launch = o;
                else if (trialDays(o) > 0 && trial == null) trial = o;
            }
            ProductDetails.SubscriptionOfferDetails use = launch != null ? launch : trial != null ? trial : basePlan;
            if (use == null) continue;
            ProductDetails.PricingPhase full = lastPhase(use);
            if (full == null) continue;
            Plan plan = new Plan(base, full.getFormattedPrice(), full.getPriceAmountMicros(), full.getPriceCurrencyCode(),
                    full.getBillingPeriod(), trialDays(use), use.getOfferToken(), d);
            ProductDetails.PricingPhase cut = discount(use);
            if (cut != null) plan = plan.withOffer(cut.getFormattedPrice(), cut.getPriceAmountMicros(),
                    cut.getBillingPeriod(), cut.getBillingCycleCount());
            out.add(plan);
        }
        return out;
    }

    /** A paid phase before the last one that costs less than the full price: the launch price. */
    private static ProductDetails.PricingPhase discount(ProductDetails.SubscriptionOfferDetails o) {
        List<ProductDetails.PricingPhase> list = o.getPricingPhases().getPricingPhaseList();
        if (list.size() < 2) return null;
        long full = list.get(list.size() - 1).getPriceAmountMicros();
        for (int i = 0; i < list.size() - 1; i++) {
            ProductDetails.PricingPhase p = list.get(i);
            if (p.getPriceAmountMicros() > 0 && p.getPriceAmountMicros() < full) return p;
        }
        return null;
    }

    private static int trialDays(ProductDetails.SubscriptionOfferDetails o) {
        for (ProductDetails.PricingPhase p : o.getPricingPhases().getPricingPhaseList()) {
            if (p.getPriceAmountMicros() == 0) return Plan.days(p.getBillingPeriod()) * Math.max(1, p.getBillingCycleCount());
        }
        return 0;
    }

    /** The phase that repeats forever: the price they pay after any trial. */
    private static ProductDetails.PricingPhase lastPhase(ProductDetails.SubscriptionOfferDetails o) {
        List<ProductDetails.PricingPhase> list = o.getPricingPhases().getPricingPhaseList();
        return list.isEmpty() ? null : list.get(list.size() - 1);
    }

    @Override public void buy(Activity a, Plan p) {
        if (!ready || !(p.details instanceof ProductDetails)) {
            message("Google Play isn't ready yet. Try again in a moment.");
            return;
        }
        List<BillingFlowParams.ProductDetailsParams> list = new ArrayList<>();
        list.add(BillingFlowParams.ProductDetailsParams.newBuilder()
                .setProductDetails((ProductDetails) p.details).setOfferToken(p.offerToken).build());
        client.launchBillingFlow(a, BillingFlowParams.newBuilder().setProductDetailsParamsList(list).build());
    }

    @Override public void onPurchasesUpdated(BillingResult r, List<Purchase> purchases) {
        int code = r.getResponseCode();
        if (code == BillingClient.BillingResponseCode.OK && purchases != null) handle(purchases, true);
        else if (code == BillingClient.BillingResponseCode.ITEM_ALREADY_OWNED) checkPurchases();
        else if (code != BillingClient.BillingResponseCode.USER_CANCELED) message("The purchase didn't go through. Nothing was charged.");
    }

    @Override public void restore() {
        if (ready) checkPurchases();
        else message("Couldn't reach Google Play. Check your connection and try again.");
    }

    private void checkPurchases() {
        client.queryPurchasesAsync(QueryPurchasesParams.newBuilder().setProductType(BillingClient.ProductType.SUBS).build(),
                new PurchasesResponseListener() {
                    @Override public void onQueryPurchasesResponse(BillingResult r, List<Purchase> purchases) {
                        // Only a clear answer changes Pro; a failed check keeps what was known.
                        if (r.getResponseCode() == BillingClient.BillingResponseCode.OK) handle(purchases, false);
                    }
                });
    }

    private void handle(List<Purchase> purchases, boolean justBought) {
        boolean pro = false, pending = false;
        if (purchases != null) {
            for (Purchase p : purchases) {
                // Only purchases Google signed, for this app's "pro" subscription; fake billing tools are refused.
                if (!Verify.purchase(Verify.PLAY_KEY, p.getOriginalJson(), p.getSignature(), packageName)) continue;
                if (p.getPurchaseState() == Purchase.PurchaseState.PURCHASED) {
                    pro = true;
                    if (!p.isAcknowledged()) acknowledge(p);
                } else if (p.getPurchaseState() == Purchase.PurchaseState.PENDING) {
                    pending = true;
                }
            }
        }
        final boolean result = pro;
        main.post(new Runnable() { @Override public void run() { if (listener != null) listener.onPro(result); } });
        if (justBought && !pro && pending) message("Your payment is pending. Pro turns on once Google Play confirms it.");
    }

    private void acknowledge(Purchase p) {
        client.acknowledgePurchase(AcknowledgePurchaseParams.newBuilder().setPurchaseToken(p.getPurchaseToken()).build(),
                new AcknowledgePurchaseResponseListener() {
                    @Override public void onAcknowledgePurchaseResponse(BillingResult r) {}
                });
    }

    private void plans(final List<Plan> plans) {
        main.post(new Runnable() { @Override public void run() { if (listener != null) listener.onPlans(plans); } });
    }

    private void message(final String text) {
        main.post(new Runnable() { @Override public void run() { if (listener != null) listener.onMessage(text); } });
    }

    @Override public void stop() { listener = null; }
}
