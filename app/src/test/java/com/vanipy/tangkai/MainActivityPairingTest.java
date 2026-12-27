package com.vanipy.tangkai;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import android.app.AlertDialog;
import android.app.Dialog;
import android.os.Looper;
import android.content.ClipboardManager;
import android.content.Context;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.Shadows;
import org.robolectric.shadows.ShadowDialog;
import org.robolectric.shadows.ShadowToast;

import java.util.ArrayList;
import java.util.List;

/** The pairing screen: what an unpaired app shows, and the two things it lets you do there. */
@RunWith(RobolectricTestRunner.class)
public final class MainActivityPairingTest {

    /**
     * Presses a dialog button and lets the press run. AlertDialog dispatches a
     * button press through a Handler message, so on a paused looper the listener
     * has not run yet when performClick returns.
     */
    private static void press(Dialog dialog, int which) {
        ((AlertDialog) dialog).getButton(which).performClick();
        Shadows.shadowOf(Looper.getMainLooper()).idle();
    }

    private static MainActivity launch() {
        return Robolectric.buildActivity(MainActivity.class).setup().get();
    }

    private static List<String> texts(View root) {
        List<String> out = new ArrayList<>();
        collect(root, out);
        return out;
    }

    private static void collect(View view, List<String> out) {
        if (view instanceof TextView) out.add(((TextView) view).getText().toString());
        if (view instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) view;
            for (int i = 0; i < group.getChildCount(); i++) collect(group.getChildAt(i), out);
        }
    }

    private static TextView button(View root, String label) {
        for (TextView text : buttons(root)) if (label.contentEquals(text.getText())) return text;
        throw new AssertionError("no button labelled " + label + " in " + texts(root));
    }

    private static List<TextView> buttons(View root) {
        List<TextView> out = new ArrayList<>();
        walk(root, out);
        return out;
    }

    private static void walk(View view, List<TextView> out) {
        if (view instanceof TextView) out.add((TextView) view);
        if (view instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) view;
            for (int i = 0; i < group.getChildCount(); i++) walk(group.getChildAt(i), out);
        }
    }

    @Test public void anUnpairedAppMakesAKeyAndShowsItWithTheFeedAddress() {
        MainActivity activity = launch();
        Prefs prefs = new Prefs(activity);
        List<String> shown = texts(activity.findViewById(android.R.id.content));

        assertTrue("the app paired itself on first launch", prefs.isPaired());
        assertNotNull("no public key was made", prefs.publicKey());
        assertTrue("the public key is not on screen", shown.contains(prefs.publicKey()));
        assertTrue("the feed address is not on screen", shown.contains(prefs.feedUrl()));
        assertTrue("the status is not on screen", shown.contains(prefs.status()));
        assertTrue("no copy button", shown.contains("Copy key"));
        assertTrue("no address button", shown.contains("Change address"));
    }

    @Test public void copyingTheKeyPutsItOnTheClipboardAndSaysSo() {
        MainActivity activity = launch();
        String key = new Prefs(activity).publicKey();

        button(activity.findViewById(android.R.id.content), "Copy key").performClick();

        ClipboardManager clipboard = (ClipboardManager) activity.getSystemService(Context.CLIPBOARD_SERVICE);
        assertNotNull("nothing reached the clipboard", clipboard.getPrimaryClip());
        assertEquals(key, clipboard.getPrimaryClip().getItemAt(0).getText().toString());
        assertEquals("Public key copied", String.valueOf(ShadowToast.getTextOfLatestToast()));
    }

    @Test public void aNewKeyIsOnlyMadeAfterTheDialogSaysYes() {
        MainActivity activity = launch();
        Prefs prefs = new Prefs(activity);
        String before = prefs.publicKey();

        button(activity.findViewById(android.R.id.content), "New key").performClick();
        Dialog dialog = ShadowDialog.getLatestDialog();
        assertNotNull("no confirmation dialog", dialog);
        press(dialog, AlertDialog.BUTTON_POSITIVE);

        String after = new Prefs(activity).publicKey();
        assertNotEquals("the key was not replaced", before, after);
        assertNull("the cached copy survived a new key", new Prefs(activity).cache());
        assertTrue("the new key is not on screen",
                texts(activity.findViewById(android.R.id.content)).contains(after));
    }

    @Test public void keepingTheOldKeyLeavesEverythingAsItWas() {
        MainActivity activity = launch();
        String before = new Prefs(activity).publicKey();

        button(activity.findViewById(android.R.id.content), "New key").performClick();
        Dialog dialog = ShadowDialog.getLatestDialog();
        assertNotNull(dialog);
        press(dialog, AlertDialog.BUTTON_NEGATIVE);

        assertEquals(before, new Prefs(activity).publicKey());
    }
}
