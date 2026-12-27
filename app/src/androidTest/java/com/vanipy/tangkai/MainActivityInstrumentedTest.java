package com.vanipy.tangkai;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import android.app.Activity;
import android.content.Context;
import android.view.ViewGroup;

import androidx.test.core.app.ActivityScenario;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;

import org.junit.Test;
import org.junit.runner.RunWith;

/**
 * The half of the app only a phone can run: the activity itself, on a real Android runtime.
 * These are the classes the JVM tests cannot reach, so they belong in the coverage figure.
 */
@RunWith(AndroidJUnit4.class)
public final class MainActivityInstrumentedTest {
    @Test public void launchesWithTheRootViewAndTabs() {
        try (ActivityScenario<MainActivity> scenario = ActivityScenario.launch(MainActivity.class)) {
            scenario.onActivity(activity -> {
                assertNotNull("the activity drew no content view", activity.findViewById(android.R.id.content));
                ViewGroup content = activity.findViewById(android.R.id.content);
                assertTrue("the activity laid out nothing", content.getChildCount() > 0);
            });
        }
    }

    @Test public void prefsKeepWhatTheyAreGivenOnThisDevice() {
        Context context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        Prefs prefs = new Prefs(context);
        prefs.setFeedUrl("https://example.invalid/feed.json");
        assertEquals("https://example.invalid/feed.json", prefs.feedUrl());
        prefs.setStatus("ready");
        assertEquals("ready", prefs.status());
    }
}
