package com.liskovsoft.smartyoutubetv2.common.misc;

import android.annotation.SuppressLint;
import android.content.Context;
import android.provider.Settings;

import com.liskovsoft.sharedutils.mylogger.Log;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedInputStream;
import java.io.ByteArrayOutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.security.MessageDigest;

/**
 * License gate: the app stays locked until a valid license code (bound to
 * this device) is entered.
 *
 * Codes are issued per device with tools/gen_license.py, which prints the
 * entry to add to the published license list (docs/licenses.json, served by
 * GitHub Pages). A code is valid when its hash exists in the list AND the
 * entry is bound to this device's hash. Removing an entry from the published
 * list revokes the installation on its next successful check.
 *
 * The last fetched list is cached in preferences, so an installed app keeps
 * working offline; revocation propagates on the next successful fetch.
 */
public class LicenseManager {
    private static final String TAG = LicenseManager.class.getSimpleName();
    private static final String LICENSES_URL =
            "https://evertahumanics.github.io/evertube/licenses.json";
    private static final String PREFS = "evertube_license";
    private static final String KEY_ACTIVATED = "activated_hash";
    private static final String KEY_CACHE = "licenses_cache";

    @SuppressLint("StaticFieldLeak")
    private static LicenseManager sInstance;

    private final Context mAppContext;

    private LicenseManager(Context appContext) {
        mAppContext = appContext;
    }

    public static LicenseManager instance(Context context) {
        if (sInstance == null) {
            sInstance = new LicenseManager(context.getApplicationContext());
        }
        return sInstance;
    }

    public interface Callback {
        void onActivated();
        void onDenied(String reason);
        void onError(String reason);
    }

    /** Permanently-stable device identifier used for the code binding. */
    public String getDeviceId() {
        return Settings.Secure.getString(
                mAppContext.getContentResolver(), Settings.Secure.ANDROID_ID);
    }

    /** True when a code hash is stored AND (if a cached list exists) still listed. */
    public boolean isActivated() {
        String hash = prefs().getString(KEY_ACTIVATED, null);
        if (hash == null) {
            return false;
        }
        String cached = prefs().getString(KEY_CACHE, null);
        if (cached == null) {
            return true; // activated before the first cache was ever written
        }
        return cached.contains(hash);
    }

    /**
     * Validates the code online and binds it to this device on success.
     * Network is required for the check; the result is remembered locally.
     */
    public void activate(String rawCode, Callback callback) {
        final String code = normalize(rawCode);
        final String codeHash = sha256Hex(code);
        final String deviceHash = sha256Hex(getDeviceId());

        if (code.isEmpty()) {
            callback.onDenied("Enter a license code");
            return;
        }

        new Thread(() -> {
            String list = fetch(LICENSES_URL);
            if (list == null) {
                postUi(() -> callback.onError("Can't reach the license server. Check the internet connection."));
                return;
            }
            prefs().edit().putString(KEY_CACHE, list).apply();

            String verdict = findVerdict(list, codeHash, deviceHash);
            if (verdict == null) {
                postUi(() -> callback.onDenied("Invalid license code"));
                return;
            }
            if (!verdict.isEmpty()) {
                postUi(() -> callback.onDenied(verdict));
                return;
            }

            prefs().edit().putString(KEY_ACTIVATED, codeHash).apply();
            postUi(callback::onActivated);
        }, "license-activate").start();
    }

    /**
     * Background re-check (called at app start): if the published list no
     * longer contains the activated code, the installation is locked again.
     * A failed fetch keeps the app working (offline grace).
     */
    public void verifyOnLaunch(RevokedListener listener) {
        String hash = prefs().getString(KEY_ACTIVATED, null);
        if (hash == null) {
            return; // not activated; the splash gate handles it
        }

        new Thread(() -> {
            String list = fetch(LICENSES_URL);
            if (list == null) {
                return; // offline grace: keep the cached verdict
            }
            prefs().edit().putString(KEY_CACHE, list).apply();
            if (!list.contains(hash)) {
                prefs().edit().remove(KEY_ACTIVATED).apply();
                if (listener != null) {
                    postUi(() -> listener.onRevoked());
                }
            }
        }, "license-verify").start();
    }

    public interface RevokedListener {
        void onRevoked();
    }

    /**
     * Returns null when the code+device pair is valid; otherwise the denial
     * reason ("License bound to another device" / "Invalid license code").
     */
    private static String findVerdict(String listJson, String codeHash, String deviceHash) {
        try {
            JSONArray entries = new JSONArray(listJson);
            for (int i = 0; i < entries.length(); i++) {
                JSONObject entry = entries.getJSONObject(i);
                if (codeHash.equals(entry.optString("c"))) {
                    if (deviceHash.equals(entry.optString("d"))) {
                        return null; // valid
                    }
                    return "This license is bound to another device";
                }
            }
        } catch (Exception e) {
            Log.e(TAG, "Failed to parse license list: " + e);
            return "License server returned invalid data";
        }
        return "Invalid license code";
    }

    private static String fetch(String urlStr) {
        HttpURLConnection conn = null;
        try {
            conn = (HttpURLConnection) new URL(urlStr).openConnection();
            conn.setConnectTimeout(8000);
            conn.setReadTimeout(8000);
            conn.setInstanceFollowRedirects(true);

            ByteArrayOutputStream buffer = new ByteArrayOutputStream();
            try (BufferedInputStream in = new BufferedInputStream(conn.getInputStream())) {
                byte[] chunk = new byte[8192];
                int read;
                while ((read = in.read(chunk)) != -1) {
                    buffer.write(chunk, 0, read);
                }
            }
            return new String(buffer.toByteArray(), "UTF-8");
        } catch (Exception e) {
            Log.e(TAG, "License list fetch failed: " + e);
            return null;
        } finally {
            if (conn != null) {
                conn.disconnect();
            }
        }
    }

    private android.os.Handler mMainHandler;

    private void postUi(Runnable r) {
        synchronized (this) {
            if (mMainHandler == null) {
                mMainHandler = new android.os.Handler(android.os.Looper.getMainLooper());
            }
        }
        mMainHandler.post(r);
    }

    private android.content.SharedPreferences prefs() {
        return mAppContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    /** Codes are canonicalized before hashing: trimmed, upper-cased, no dashes. */
    public static String normalize(String code) {
        return code == null ? "" : code.replace("-", "").replace(" ", "").trim().toUpperCase();
    }

    public static String sha256Hex(String value) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] hash = digest.digest(value.getBytes("UTF-8"));
            StringBuilder sb = new StringBuilder();
            for (byte b : hash) {
                sb.append(String.format("%02x", b));
            }
            return sb.toString();
        } catch (Exception e) {
            throw new RuntimeException(e);
        }
    }
}
