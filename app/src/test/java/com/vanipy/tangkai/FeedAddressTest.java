package com.vanipy.tangkai;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public final class FeedAddressTest {

    @Test public void acceptsTheAddressesTheReaderCanFetch() {
        assertTrue(MainActivity.isFeedAddress("https://vanipy.com/tangkai/feed/index.txt"));
        assertTrue(MainActivity.isFeedAddress("https://example.com/feed/index.txt"));
        assertTrue(MainActivity.isFeedAddress("https://example.com"));
        assertTrue(MainActivity.isFeedAddress("  https://example.com/feed/index.txt  "));
    }

    @Test public void refusesWhatTheReaderWouldRefuseLater() {
        assertFalse(MainActivity.isFeedAddress(null));
        assertFalse(MainActivity.isFeedAddress(""));
        assertFalse(MainActivity.isFeedAddress("http://example.com/feed/index.txt"));
        assertFalse(MainActivity.isFeedAddress("file:///sdcard/feed.txt"));
        assertFalse(MainActivity.isFeedAddress("example.com/feed/index.txt"));
        assertFalse(MainActivity.isFeedAddress("https:///feed/index.txt"));
        assertFalse(MainActivity.isFeedAddress("https://localhost/feed"));
        assertFalse("a host that starts with a dot names no site",
                MainActivity.isFeedAddress("https://.example.com/feed"));
    }
}
