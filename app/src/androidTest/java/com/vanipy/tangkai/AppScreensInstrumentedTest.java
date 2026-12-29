package com.vanipy.tangkai;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import android.content.Context;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.test.core.app.ActivityScenario;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;

import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;

/**
 * The screens the app actually opens on, on a real Android runtime: pairing on a fresh install,
 * then the map, the text and the notes once a document is on the phone.
 *
 * These are the paths the JVM tests cannot reach - the activity builds its own views, so nothing
 * outside a device ever lays them out - and they are the ones the instrumented figure is about.
 */
@RunWith(AndroidJUnit4.class)
public final class AppScreensInstrumentedTest {
    private static final String DOCUMENT = "{"
            + "\"generated\":\"29 Dec 2026 12:00 WIB\","
            + "\"header\":{\"title\":\"tangkai\",\"fact\":\"one sealed file, read on the phone\","
            + "\"intro\":\"What follows is the map, where things stand, and the notes.\"},"
            + "\"caption\":\"a map of the work\","
            + "\"closing\":\"That is all of it for now.\","
            + "\"map\":{\"key\":\"root\",\"name\":\"everything\",\"status\":\"\",\"emoji\":\"\","
            + "\"children\":[{\"key\":\"a1\",\"name\":\"the reader\",\"status\":\"the list reads in order\","
            + "\"emoji\":\"\\u25CF\",\"children\":[{\"key\":\"t1\",\"name\":\"the pairing screen\","
            + "\"status\":\"one key, sent once\",\"emoji\":\"\",\"children\":[{\"key\":\"p1\","
            + "\"name\":\"the public key\",\"status\":\"copied by hand\",\"emoji\":\"\",\"children\":[]}]}]}]},"
            + "\"stand\":[{\"number\":1,\"name\":\"the feed\",\"detail\":\"sealed and signed\",\"value\":\"done\"}],"
            + "\"traits\":[{\"name\":\"patient\",\"detail\":\"reads one file at a time\"}],"
            + "\"callout\":{\"title\":\"Read this first\",\"body\":\"Nothing leaves the phone.\"},"
            + "\"notes\":{\"title\":\"the notes\",\"intro\":\"How the work is going.\","
            + "\"closing\":\"Written by hand.\",\"sections\":[{\"title\":\"this week\",\"blocks\":"
            + "[{\"type\":\"paragraph\",\"text\":\"The reader opens on the map.\",\"items\":[]},"
            + "{\"type\":\"list\",\"text\":\"\",\"items\":[\"one\",\"two\"]}]}]}}";

    private Context context() {
        return InstrumentationRegistry.getInstrumentation().getTargetContext();
    }

    private Prefs prefs() {
        return new Prefs(context());
    }

    /** A fresh install for every test: what the last one kept would change which screen opens. */
    @Before
    public void clearWhatTheLastTestKept() {
        context().getSharedPreferences("tangkai", Context.MODE_PRIVATE).edit().clear().commit();
    }

    /** The first view whose text contains this, or null. The screens are built in code, so there
     * are no ids to look up. */
    private static View find(View root, String text) {
        if (root instanceof TextView) {
            CharSequence said = ((TextView) root).getText();
            if (said != null && said.toString().contains(text)) return root;
        }
        if (root instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) root;
            for (int i = 0; i < group.getChildCount(); i++) {
                View found = find(group.getChildAt(i), text);
                if (found != null) return found;
            }
        }
        return null;
    }

    private static boolean holds(View root, Class<?> type) {
        if (type.isInstance(root)) return true;
        if (root instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) root;
            for (int i = 0; i < group.getChildCount(); i++) {
                if (holds(group.getChildAt(i), type)) return true;
            }
        }
        return false;
    }

    private static void click(ActivityScenario<MainActivity> scenario, String label) {
        scenario.onActivity(activity -> {
            View found = find(activity.findViewById(android.R.id.content), label);
            assertNotNull("no view says " + label, found);
            found.performClick();
        });
    }

    @Test
    public void aFreshInstallOpensOnPairingAndMakesItsKey() {
        try (ActivityScenario<MainActivity> scenario = ActivityScenario.launch(MainActivity.class)) {
            scenario.onActivity(activity -> {
                View root = activity.findViewById(android.R.id.content);
                assertNotNull("the pairing screen has no public key heading", find(root, "PUBLIC KEY"));
                assertNotNull("the pairing screen has no copy button", find(root, "Copy key"));
                assertNotNull("the pairing screen has no check button", find(root, "Check now"));
            });
            assertTrue("a fresh install did not pair itself", prefs().isPaired());
            assertNotNull("a fresh install made no public key", prefs().publicKey());
        }
    }

    @Test
    public void theContentScreenRendersTheDocumentItHas() throws Exception {
        prefs().pair(Crypto.generate());
        prefs().setCache(DOCUMENT);
        try (ActivityScenario<MainActivity> scenario = ActivityScenario.launch(MainActivity.class)) {
            scenario.onActivity(activity -> {
                View root = activity.findViewById(android.R.id.content);
                assertNotNull("the header lost its refresh control", find(root, "Refresh"));
                assertNotNull("the header lost its pairing control", find(root, "Pairing"));
                assertNotNull("the tab row lost a tab", find(root, "Text"));
                assertNotNull("the count line does not say how many cards", find(root, "cards"));
                assertTrue("the map tab drew no map", holds(root, MapView.class));
            });
        }
    }

    @Test
    public void theTextTabListsTheAreasAndTheirThreads() throws Exception {
        prefs().pair(Crypto.generate());
        prefs().setCache(DOCUMENT);
        try (ActivityScenario<MainActivity> scenario = ActivityScenario.launch(MainActivity.class)) {
            click(scenario, "Text");
            scenario.onActivity(activity -> {
                View root = activity.findViewById(android.R.id.content);
                assertNotNull("the text tab lost its index heading", find(root, Outline.INDEX_LABEL));
                assertNotNull("the text tab lost the area", find(root, "the reader"));
                assertNotNull("the text tab lost the thread", find(root, "the pairing screen"));
                assertNotNull("the text tab lost the piece", find(root, "the public key"));
                assertFalse("the map is still drawn under the text", holds(root, MapView.class));
            });
        }
    }

    @Test
    public void theNotesTabShowsTheNotesTheDocumentCarries() throws Exception {
        prefs().pair(Crypto.generate());
        prefs().setCache(DOCUMENT);
        try (ActivityScenario<MainActivity> scenario = ActivityScenario.launch(MainActivity.class)) {
            click(scenario, "Notes");
            scenario.onActivity(activity -> {
                View root = activity.findViewById(android.R.id.content);
                assertNotNull("the notes tab lost its title", find(root, "the notes"));
                assertNotNull("the notes tab lost a section", find(root, "this week"));
                assertNotNull("the notes tab lost a line", find(root, "The reader opens on the map."));
            });
        }
    }

    @Test
    public void pairingOpensFromTheContentScreenAndBackReturnsToIt() throws Exception {
        prefs().pair(Crypto.generate());
        prefs().setCache(DOCUMENT);
        try (ActivityScenario<MainActivity> scenario = ActivityScenario.launch(MainActivity.class)) {
            click(scenario, "Pairing");
            scenario.onActivity(activity ->
                    assertNotNull("the pairing screen did not open from the header",
                            find(activity.findViewById(android.R.id.content), "PUBLIC KEY")));
            scenario.onActivity(MainActivity::onBackPressed);
            scenario.onActivity(activity ->
                    assertNotNull("back from pairing did not return to the content",
                            find(activity.findViewById(android.R.id.content), "Text")));
        }
    }

    @Test
    public void aRefreshWithNoReachableFeedReportsItRatherThanCrashing() throws Exception {
        prefs().pair(Crypto.generate());
        prefs().setFeedUrl("https://127.0.0.1:1/nothing.txt");
        try (ActivityScenario<MainActivity> scenario = ActivityScenario.launch(MainActivity.class)) {
            click(scenario, "Refresh");
            String status = "";
            for (int attempt = 0; attempt < 60; attempt++) {
                status = prefs().status();
                if (!status.isEmpty() && !status.startsWith("Fetching")) break;
                try {
                    Thread.sleep(250);
                } catch (InterruptedException interrupted) {
                    Thread.currentThread().interrupt();
                    break;
                }
            }
            assertFalse("the refresh never reported back", status.isEmpty());
            assertFalse("the refresh is still fetching", status.startsWith("Fetching"));
            scenario.onActivity(activity -> assertNotNull("the activity went away during the refresh",
                    activity.findViewById(android.R.id.content)));
        }
    }
}
