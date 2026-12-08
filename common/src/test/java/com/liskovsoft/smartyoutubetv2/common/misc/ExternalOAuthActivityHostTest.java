package com.liskovsoft.smartyoutubetv2.common.misc;

import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertSame;

import android.app.Activity;
import android.app.Application;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.android.controller.ActivityController;
import org.robolectric.RuntimeEnvironment;

@RunWith(RobolectricTestRunner.class)
public class ExternalOAuthActivityHostTest {
    @Test
    public void exposesOnlyTheResumedActivityAndClearsItOnPause() {
        Application application = RuntimeEnvironment.getApplication();
        ExternalOAuthActivityHost.register(application);

        ActivityController<Activity> controller = Robolectric.buildActivity(Activity.class)
                .create()
                .start()
                .resume();

        Activity activity = controller.get();
        assertSame(activity, ExternalOAuthActivityHost.getResumedActivity());

        controller.pause();
        assertNull(ExternalOAuthActivityHost.getResumedActivity());

        controller.destroy();
    }
}
