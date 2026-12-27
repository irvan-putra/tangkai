package com.vanipy.tangkai;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;

import java.security.KeyPair;

/** Prefs against a real SharedPreferences, through Robolectric's Android runtime. */
@RunWith(RobolectricTestRunner.class)
public final class PrefsTest {

    private static Prefs prefs() {
        return new Prefs(RuntimeEnvironment.getApplication());
    }

    @Test public void anUnpairedAppHasNoKeysAndTheDefaultFeed() {
        Prefs prefs = prefs();

        assertEquals(FeedSync.DEFAULT_URL, prefs.feedUrl());
        assertNull(prefs.publicKey());
        assertNull(prefs.privateKey());
        assertFalse(prefs.isPaired());
        assertNull(prefs.cache());
        assertEquals("", prefs.status());
        assertEquals(0L, prefs.fetchedAt());
    }

    @Test public void aFeedAddressIsTrimmedAndAnEmptyOneFallsBackToTheDefault() {
        Prefs prefs = prefs();

        prefs.setFeedUrl("  https://example.invalid/feed.txt  ");
        assertEquals("https://example.invalid/feed.txt", prefs.feedUrl());

        prefs.setFeedUrl("   ");
        assertEquals(FeedSync.DEFAULT_URL, prefs.feedUrl());

        prefs.setFeedUrl(null);
        assertEquals(FeedSync.DEFAULT_URL, prefs.feedUrl());
    }

    @Test public void pairingStoresBothKeysAndSaysWhatToDoNext() throws Exception {
        Prefs prefs = prefs();
        prefs.setCache("{\"old\":true}");
        prefs.setFetchedAt(1234L);

        KeyPair keys = Crypto.generate();
        prefs.pair(keys);

        assertEquals(Crypto.encodePublic(keys.getPublic()), prefs.publicKey());
        assertEquals(Crypto.encodePrivate(keys.getPrivate()), prefs.privateKey());
        assertTrue(prefs.isPaired());
        assertEquals("Pairing pending: send the public key to your assistant.", prefs.status());
        assertNull("a new key drops the cached copy", prefs.cache());
        assertEquals("and the fetch time with it", 0L, prefs.fetchedAt());
    }

    @Test public void cacheStatusAndTimeAreKeptAcrossInstances() {
        Prefs prefs = prefs();
        prefs.setCache("{\"a\":1}");
        prefs.setStatus("Fetched.");
        prefs.setFetchedAt(987654321L);

        Prefs again = prefs();

        assertEquals("{\"a\":1}", again.cache());
        assertEquals("Fetched.", again.status());
        assertEquals(987654321L, again.fetchedAt());
    }
}
