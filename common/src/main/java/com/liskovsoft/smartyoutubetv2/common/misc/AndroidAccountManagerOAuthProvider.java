package com.liskovsoft.smartyoutubetv2.common.misc;

import android.accounts.Account;
import android.accounts.AccountManager;
import android.app.Activity;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.ActivityNotFoundException;
import android.os.Bundle;
import android.text.TextUtils;

import com.liskovsoft.mediaserviceinterfaces.oauth.ExternalOAuthAccount;
import com.liskovsoft.mediaserviceinterfaces.oauth.ExternalOAuthToken;
import com.liskovsoft.mediaserviceinterfaces.oauth.ExternalOAuthTokenProvider;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;

import io.reactivex.Single;
import io.reactivex.schedulers.Schedulers;

/**
 * Google account bridge backed by Android AccountManager (GmsCore/microG).
 *
 * Account selection and consent are delegated to the system authenticator. Access tokens
 * remain in AccountManager's cache; this class never persists them in app preferences.
 */
public final class AndroidAccountManagerOAuthProvider implements ExternalOAuthTokenProvider {
    private static final String GOOGLE_ACCOUNT_TYPE = "com.google";
    private static final int REQUEST_CHOOSE_ACCOUNT = 0x4A71;
    private static final String ACCOUNT_ID_PREFIX = "google:";
    private final ActivityLookup mActivityLookup;
    private final AccountManager mAccountManager;
    private final SharedPreferences mAccountPrefs;
    private final Map<String, Account> mKnownAccounts = new ConcurrentHashMap<>();

    public interface ActivityLookup {
        Activity get();
    }

    public AndroidAccountManagerOAuthProvider(android.content.Context context, ActivityLookup activityLookup) {
        android.content.Context appContext = context.getApplicationContext();
        mAccountManager = AccountManager.get(appContext);
        mAccountPrefs = appContext.getSharedPreferences("haytube_google_accounts", android.content.Context.MODE_PRIVATE);
        mActivityLookup = activityLookup;
    }

    @Override
    public Single<ExternalOAuthAccount> selectAccount(List<String> scopes) {
        return Single.create(emitter -> {
            try {
                tokenType(scopes); // Validate scopes before opening system UI.
            } catch (IllegalArgumentException error) {
                emitter.onError(error);
                return;
            }
            Activity activity = mActivityLookup.get();
            if (activity == null) {
                emitter.onError(new IllegalStateException("Google hesabı seçmek için açık bir ekran gerekli."));
                return;
            }
            if (!(activity instanceof MotherActivity)) {
                emitter.onError(new IllegalStateException("Bu ekran Google hesap seçimini başlatamıyor."));
                return;
            }

            Intent picker = AccountManager.newChooseAccountIntent(
                    null, null, new String[]{GOOGLE_ACCOUNT_TYPE}, true,
                    "HayTube için Google hesabını seçin", null, null, null);

            MotherActivity hostActivity = (MotherActivity) activity;
            final MotherActivity.OnResult[] resultCallback = new MotherActivity.OnResult[1];
            resultCallback[0] = (requestCode, resultCode, data) -> {
                if (emitter.isDisposed()) {
                    return;
                }
                if (requestCode != REQUEST_CHOOSE_ACCOUNT) {
                    // MotherActivity dispatches a shared callback snapshot for every activity
                    // result. Re-register when another component's request code arrives.
                    hostActivity.addOnResult(resultCallback[0]);
                    return;
                }
                if (resultCode != Activity.RESULT_OK || data == null) {
                    emitter.onError(new IllegalStateException("Google hesap seçimi iptal edildi."));
                    return;
                }

                String accountName = data.getStringExtra(AccountManager.KEY_ACCOUNT_NAME);
                String accountType = data.getStringExtra(AccountManager.KEY_ACCOUNT_TYPE);
                if (TextUtils.isEmpty(accountName) || !GOOGLE_ACCOUNT_TYPE.equals(accountType)) {
                    emitter.onError(new IllegalStateException("Geçerli bir Google hesabı seçilmedi."));
                    return;
                }

                Account account = new Account(accountName, accountType);
                String accountId = accountIdFor(account);
                try {
                    // Persist the account handle only after the authenticator has granted
                    // the requested YouTube scope. Canceled/failed consent must not leave
                    // a stale selectable account in HayTube.
                    requestInteractiveToken(activity, account, accountId, scopes, emitter);
                } catch (Exception error) {
                    if (!emitter.isDisposed()) {
                        emitter.onError(new IllegalStateException(
                                "Google YouTube izni başlatılamadı: " + safeMessage(error), error));
                    }
                }
            };
            hostActivity.addOnResult(resultCallback[0]);
            emitter.setCancellable(() -> hostActivity.removeOnResult(resultCallback[0]));
            activity.runOnUiThread(() -> {
                if (emitter.isDisposed()) {
                    return;
                }
                try {
                    hostActivity.startActivityForResult(picker, REQUEST_CHOOSE_ACCOUNT);
                } catch (ActivityNotFoundException | SecurityException error) {
                    hostActivity.removeOnResult(resultCallback[0]);
                    if (!emitter.isDisposed()) {
                        emitter.onError(new IllegalStateException(
                                "Bu cihazda Android Google hesap seçicisi bulunamadı. GmsCore/microG kurulumunu kontrol edin.",
                                error));
                    }
                }
            });
        });
    }

    private void requestInteractiveToken(Activity activity, Account account, String accountId,
                                         List<String> scopes,
                                         io.reactivex.SingleEmitter<ExternalOAuthAccount> emitter) {
        String tokenType = tokenType(scopes);
        android.accounts.AccountManagerFuture<Bundle> tokenFuture =
                mAccountManager.getAuthToken(account, tokenType, null, activity, future -> {
            try {
                Bundle result = future.getResult();
                if (emitter.isDisposed()) {
                    return;
                }
                String token = result != null ? result.getString(AccountManager.KEY_AUTHTOKEN) : null;
                if (TextUtils.isEmpty(token)) {
                    forgetAccount(accountId);
                    emitter.onError(new IllegalStateException(
                            "Google YouTube izni vermedi. Hesap izinlerini kontrol edip tekrar deneyin."));
                    return;
                }
                mKnownAccounts.put(accountId, account);
                mAccountPrefs.edit().putString(accountId, account.name).apply();
                emitter.onSuccess(new ExternalOAuthAccount(accountId, account.name, account.name, null));
            } catch (Exception error) {
                forgetAccount(accountId);
                if (!emitter.isDisposed()) {
                    emitter.onError(new IllegalStateException(
                            "Google hesabı yetkilendirilemedi: " + safeMessage(error), error));
                }
            }
        }, null);
        emitter.setCancellable(() -> tokenFuture.cancel(true));
    }

    @Override
    public Single<List<ExternalOAuthAccount>> getAccounts() {
        return Single.fromCallable(() -> {
            List<ExternalOAuthAccount> result = new ArrayList<>();
            Map<String, Account> accounts = new ConcurrentHashMap<>(mKnownAccounts);
            for (Map.Entry<String, ?> entry : mAccountPrefs.getAll().entrySet()) {
                if (entry.getValue() instanceof String) {
                    accounts.put(entry.getKey(), new Account((String) entry.getValue(), GOOGLE_ACCOUNT_TYPE));
                }
            }
            for (Map.Entry<String, Account> entry : accounts.entrySet()) {
                Account account = entry.getValue();
                result.add(new ExternalOAuthAccount(entry.getKey(), account.name, account.name, null));
            }
            return result;
        });
    }

    @Override
    public Single<ExternalOAuthToken> requestToken(String accountId, List<String> scopes) {
        return Single.fromCallable(() -> {
            if (accountId == null || !accountId.startsWith(ACCOUNT_ID_PREFIX)
                    || accountId.length() <= ACCOUNT_ID_PREFIX.length()) {
                throw new IllegalArgumentException("Google hesap kimliği geçersiz.");
            }
            Account account = mKnownAccounts.get(accountId);
            if (account == null) {
                // Restore the non-secret account handle after process restart. OAuth tokens
                // remain exclusively in the system authenticator's cache.
                String accountName = mAccountPrefs.getString(accountId, null);
                if (!TextUtils.isEmpty(accountName)) {
                    account = new Account(accountName, GOOGLE_ACCOUNT_TYPE);
                    mKnownAccounts.put(accountId, account);
                }
            }
            if (account == null) {
                throw new IllegalStateException("Google hesabı bulunamadı. Hesabı yeniden seçin.");
            }
            // Non-interactive refresh: consent was completed during selectAccount().
            // AccountManager/GmsCore owns token caching and refresh; never persist the token here.
            Bundle result = mAccountManager.getAuthToken(
                    account, tokenType(scopes), null, false, null, null).getResult();
            String token = result != null ? result.getString(AccountManager.KEY_AUTHTOKEN) : null;
            if (TextUtils.isEmpty(token)) {
                throw new IllegalStateException("Google erişim izni sona erdi. Hesabı yeniden bağlayın.");
            }
            // Prefer the authenticator-provided expiry. Some authenticators omit it;
            // in that case refresh conservatively before the usual one-hour OAuth lifetime.
            return new ExternalOAuthToken(token, "Bearer", tokenExpiry(result));
        }).subscribeOn(Schedulers.io());
    }


    private static long tokenExpiry(Bundle result) {
        long now = System.currentTimeMillis();
        long expiry = result.getLong("android.accounts.expiry", 0L);
        if (expiry > now + 60_000L) {
            return expiry;
        }
        // A missing expiry must not be treated as an immortal access token.
        return now + 50L * 60L * 1_000L;
    }

    @Override
    public void forgetAccount(String accountId) {
        if (accountId == null) {
            return;
        }
        mKnownAccounts.remove(accountId);
        mAccountPrefs.edit().remove(accountId).apply();
    }

    private static String accountIdFor(Account account) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256")
                    .digest(account.name.getBytes(java.nio.charset.StandardCharsets.UTF_8));
            StringBuilder value = new StringBuilder(ACCOUNT_ID_PREFIX);
            for (byte part : digest) {
                value.append(String.format(java.util.Locale.US, "%02x", part & 0xff));
            }
            return value.toString();
        } catch (NoSuchAlgorithmException impossible) {
            throw new IllegalStateException("SHA-256 is unavailable.", impossible);
        }
    }

    private static String tokenType(List<String> scopes) {
        if (scopes == null || scopes.isEmpty()) {
            throw new IllegalArgumentException("En az bir Google OAuth kapsamı gerekli.");
        }
        return "oauth2:" + TextUtils.join(" ", scopes);
    }

    private static String safeMessage(Exception error) {
        String message = error.getLocalizedMessage();
        return TextUtils.isEmpty(message) ? error.getClass().getSimpleName() : message;
    }
}
