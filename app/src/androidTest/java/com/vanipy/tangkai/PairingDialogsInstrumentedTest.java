package com.vanipy.tangkai;

import static androidx.test.espresso.Espresso.onView;
import static androidx.test.espresso.action.ViewActions.click;
import static androidx.test.espresso.action.ViewActions.closeSoftKeyboard;
import static androidx.test.espresso.action.ViewActions.replaceText;
import static androidx.test.espresso.matcher.RootMatchers.isDialog;
import static androidx.test.espresso.matcher.ViewMatchers.isAssignableFrom;
import static androidx.test.espresso.matcher.ViewMatchers.withText;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;

import android.content.ClipboardManager;
import android.content.Context;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.TextView;

import androidx.test.core.app.ActivityScenario;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;

import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;

/**
 * The two dialogs the pairing screen opens, and the key it copies.
 *
 * Both dialogs are the app's own AlertDialogs, and what they do lives in their button listeners,
 * so a test that only opens them measures nothing: it has to press the button. Espresso drives
 * the dialog's own window, which is the part the activity's view tree cannot reach.
 */
@RunWith(AndroidJUnit4.class)
public final class PairingDialogsInstrumentedTest {
    private Context context() {
        return InstrumentationRegistry.getInstrumentation().getTargetContext();
    }

    private Prefs prefs() {
        return new Prefs(context());
    }

    @Before
    public void clearWhatTheLastTestKept() {
        context().getSharedPreferences("tangkai", Context.MODE_PRIVATE).edit().clear().commit();
    }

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

    /** Press a control on the screen the activity is showing. */
    private static void press(ActivityScenario<MainActivity> scenario, String label) {
        scenario.onActivity(activity -> {
            View found = find(activity.findViewById(android.R.id.content), label);
            assertNotNull("no view says " + label, found);
            found.performClick();
        });
    }

    @Test
    public void aNewKeyIsKeptWhenHeSaysKeep() throws Exception {
        try (ActivityScenario<MainActivity> scenario = ActivityScenario.launch(MainActivity.class)) {
            String before = prefs().publicKey();
            press(scenario, "New key");
            onView(withText("Keep")).inRoot(isDialog()).perform(click());
            assertEquals("Keep replaced the key anyway", before, prefs().publicKey());
        }
    }

    @Test
    public void aNewKeyReplacesTheOldOneAndClearsTheCopyOnThePhone() throws Exception {
        prefs().pair(Crypto.generate());
        prefs().setCache("{\"header\":{\"title\":\"tangkai\"}}");
        try (ActivityScenario<MainActivity> scenario = ActivityScenario.launch(MainActivity.class)) {
            String before = prefs().publicKey();
            // The button lives on the pairing screen, so open it from the header first.
            press(scenario, "Pairing");
            press(scenario, "New key");
            onView(withText("New key")).inRoot(isDialog()).perform(click());
            assertNotEquals("the key did not change", before, prefs().publicKey());
            assertNull("the old copy on the phone survived the new key", prefs().cache());
        }
    }

    @Test
    public void theAddressDialogRefusesSomethingThatIsNotAnAddress() throws Exception {
        try (ActivityScenario<MainActivity> scenario = ActivityScenario.launch(MainActivity.class)) {
            String before = prefs().feedUrl();
            press(scenario, "Change address");
            onView(isAssignableFrom(EditText.class)).inRoot(isDialog())
                    .perform(replaceText("not-an-address"), closeSoftKeyboard());
            onView(withText("Save")).inRoot(isDialog()).perform(click());
            assertEquals("an address that is not one was stored", before, prefs().feedUrl());
        }
    }

    @Test
    public void theAddressDialogStoresAValidAddress() throws Exception {
        try (ActivityScenario<MainActivity> scenario = ActivityScenario.launch(MainActivity.class)) {
            press(scenario, "Change address");
            onView(isAssignableFrom(EditText.class)).inRoot(isDialog())
                    .perform(replaceText("https://example.com/notes/feed.txt"), closeSoftKeyboard());
            onView(withText("Save")).inRoot(isDialog()).perform(click());
            assertEquals("the address was not stored", "https://example.com/notes/feed.txt",
                    prefs().feedUrl());
        }
    }

    @Test
    public void theKeyCanBeCopiedToTheClipboard() throws Exception {
        try (ActivityScenario<MainActivity> scenario = ActivityScenario.launch(MainActivity.class)) {
            String key = prefs().publicKey();
            assertNotNull("the app made no key to copy", key);
            press(scenario, "Copy key");
            ClipboardManager clipboard =
                    (ClipboardManager) context().getSystemService(Context.CLIPBOARD_SERVICE);
            assertNotNull("nothing reached the clipboard", clipboard.getPrimaryClip());
            assertEquals("the clipboard does not hold the public key", key,
                    clipboard.getPrimaryClip().getItemAt(0).coerceToText(context()).toString());
        }
    }
}
