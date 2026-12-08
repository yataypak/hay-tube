package com.liskovsoft.smartyoutubetv2.common.misc;

import android.app.Activity;
import android.app.Application;
import android.os.Bundle;

import java.lang.ref.WeakReference;

/**
 * Exposes the currently resumed app Activity to external authentication providers.
 *
 * Credential Manager and Google AuthorizationClient may need a foreground Activity
 * to display account selection or consent UI. The tracker deliberately keeps only a
 * WeakReference and clears it when that Activity pauses or is destroyed.
 */
public final class ExternalOAuthActivityHost {
    private static final Object LOCK = new Object();
    private static WeakReference<Activity> sResumedActivity = new WeakReference<>(null);
    private static boolean sRegistered;

    private ExternalOAuthActivityHost() {
    }

    /** Register once from the app's Application.onCreate(). */
    public static void register(Application application) {
        synchronized (LOCK) {
            if (sRegistered) {
                return;
            }

            application.registerActivityLifecycleCallbacks(new Application.ActivityLifecycleCallbacks() {
                @Override
                public void onActivityResumed(Activity activity) {
                    synchronized (LOCK) {
                        sResumedActivity = new WeakReference<>(activity);
                    }
                }

                @Override
                public void onActivityPaused(Activity activity) {
                    clearIfCurrent(activity);
                }

                @Override
                public void onActivityDestroyed(Activity activity) {
                    clearIfCurrent(activity);
                }

                @Override public void onActivityCreated(Activity activity, Bundle state) {}
                @Override public void onActivityStarted(Activity activity) {}
                @Override public void onActivityStopped(Activity activity) {}
                @Override public void onActivitySaveInstanceState(Activity activity, Bundle state) {}
            });
            sRegistered = true;
        }
    }

    /**
     * Returns the foreground Activity, or null if no usable Activity is resumed.
     * Callers must use it immediately and must not retain it beyond the auth operation.
     */
    public static Activity getResumedActivity() {
        synchronized (LOCK) {
            Activity activity = sResumedActivity.get();
            if (activity == null || activity.isFinishing() || activity.isDestroyed()) {
                return null;
            }
            return activity;
        }
    }

    private static void clearIfCurrent(Activity activity) {
        synchronized (LOCK) {
            if (sResumedActivity.get() == activity) {
                sResumedActivity.clear();
                sResumedActivity = new WeakReference<>(null);
            }
        }
    }
}
