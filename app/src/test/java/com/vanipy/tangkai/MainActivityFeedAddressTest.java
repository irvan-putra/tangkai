package com.vanipy.tangkai;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import android.app.AlertDialog;
import android.app.Dialog;
import android.os.Looper;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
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

/** The feed address field: what it opens with, what it refuses, and what it stores. */
@RunWith(RobolectricTestRunner.class)
public final class MainActivityFeedAddressTest {

    private static MainActivity launch() {
        return Robolectric.buildActivity(MainActivity.class).setup().get();
    }

    private static List<TextView> texts(View view, List<TextView> out) {
        if (view instanceof TextView) out.add((TextView) view);
        if (view instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) view;
            for (int i = 0; i < group.getChildCount(); i++) texts(group.getChildAt(i), out);
        }
        return out;
    }

    private static List<String> shown(View root) {
        List<String> out = new ArrayList<>();
        for (TextView text : texts(root, new ArrayList<>())) out.add(text.getText().toString());
        return out;
    }

    private static TextView button(View root, String label) {
        for (TextView text : texts(root, new ArrayList<>())) {
            if (label.contentEquals(text.getText())) return text;
        }
        throw new AssertionError("no button labelled " + label + " in " + shown(root));
    }

    private static EditText field(Dialog dialog) {
        List<EditText> found = new ArrayList<>();
        collectFields(dialog.getWindow().getDecorView(), found);
        assertFalse("the dialog has no field", found.isEmpty());
        return found.get(0);
    }

    private static void collectFields(View view, List<EditText> out) {
        if (view instanceof EditText) out.add((EditText) view);
        if (view instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) view;
            for (int i = 0; i < group.getChildCount(); i++) collectFields(group.getChildAt(i), out);
        }
    }

    /** Presses a dialog button and lets the press run: AlertDialog posts it to a Handler. */
    private static void press(Dialog dialog, int which) {
        ((AlertDialog) dialog).getButton(which).performClick();
        Shadows.shadowOf(Looper.getMainLooper()).idle();
    }

    private static Dialog openAddressDialog(MainActivity activity) {
        button(activity.findViewById(android.R.id.content), "Change address").performClick();
        Dialog dialog = ShadowDialog.getLatestDialog();
        assertNotNull("no address dialog", dialog);
        return dialog;
    }

    @Test public void theFieldOpensWithTheAddressAlreadyInUse() {
        MainActivity activity = launch();
        String current = new Prefs(activity).feedUrl();

        assertEquals(current, field(openAddressDialog(activity)).getText().toString());
    }

    @Test public void anAddressThatIsNotHttpsIsRefusedAndNothingIsStored() {
        MainActivity activity = launch();
        String before = new Prefs(activity).feedUrl();
        Dialog dialog = openAddressDialog(activity);

        field(dialog).setText("http://example.com/feed/index.txt");
        press(dialog, AlertDialog.BUTTON_POSITIVE);

        assertEquals("a refused address was stored anyway", before, new Prefs(activity).feedUrl());
        assertEquals("An address starts with https:// and names a host.",
                String.valueOf(ShadowToast.getTextOfLatestToast()));
    }

    @Test public void anHttpsAddressIsTrimmedStoredAndShown() {
        MainActivity activity = launch();
        Dialog dialog = openAddressDialog(activity);

        field(dialog).setText("  https://example.com/feed/index.txt  ");
        press(dialog, AlertDialog.BUTTON_POSITIVE);

        assertEquals("https://example.com/feed/index.txt", new Prefs(activity).feedUrl());
        assertTrue("the new address is not on screen",
                shown(activity.findViewById(android.R.id.content))
                        .contains("https://example.com/feed/index.txt"));
    }

    @Test public void cancelLeavesTheAddressAlone() {
        MainActivity activity = launch();
        String before = new Prefs(activity).feedUrl();
        Dialog dialog = openAddressDialog(activity);

        field(dialog).setText("https://example.com/other.txt");
        press(dialog, AlertDialog.BUTTON_NEGATIVE);

        assertEquals(before, new Prefs(activity).feedUrl());
    }
}
