package com.selfcheck.pulse;

import android.util.Base64;

import org.json.JSONArray;
import org.json.JSONObject;

import java.nio.charset.Charset;
import java.security.KeyFactory;
import java.security.PublicKey;
import java.security.Signature;
import java.security.spec.X509EncodedKeySpec;

/**
 * Checks that a purchase really came from Google Play before Pro turns on. Google signs each purchase
 * with the app's private key; the matching public key (Play Console, Monetization setup, Licensing) is in
 * {@link #PLAY_KEY}. Fake billing tools can't make that signature, so their made-up purchases are refused.
 * The key is public by design: it can only check signatures, not make them.
 */
final class Verify {
    private Verify() {}

    /**
     * Paste the base64 "Licensing" public key from Play Console here before release.
     * Empty means unchecked (test builds only); README says so.
     */
    static final String PLAY_KEY = "";

    /** Whether Pro may turn on for this purchase: signed by Google, for this app, and for the "pro" subscription. */
    static boolean purchase(String key, String json, String signature, String packageName) {
        if (json == null) return false;
        if (key != null && key.length() > 0 && !signed(key, json, signature)) return false;
        try {
            JSONObject o = new JSONObject(json);
            if (!packageName.equals(o.optString("packageName"))) return false;
            JSONArray ids = o.optJSONArray("productIds");
            if (ids != null) {
                for (int i = 0; i < ids.length(); i++) if (Pro.PRODUCT.equals(ids.optString(i))) return true;
                return false;
            }
            return Pro.PRODUCT.equals(o.optString("productId"));
        } catch (Exception e) {
            return false;
        }
    }

    /** RSA (SHA1withRSA, as Google Play signs purchases) over the purchase's original JSON. */
    static boolean signed(String base64Key, String json, String base64Sig) {
        if (base64Sig == null || base64Sig.length() == 0) return false;
        try {
            PublicKey pk = KeyFactory.getInstance("RSA").generatePublic(new X509EncodedKeySpec(Base64.decode(base64Key, Base64.DEFAULT)));
            Signature s = Signature.getInstance("SHA1withRSA");
            s.initVerify(pk);
            s.update(json.getBytes(Charset.forName("UTF-8")));
            return s.verify(Base64.decode(base64Sig, Base64.DEFAULT));
        } catch (Exception e) {
            return false;
        }
    }
}
