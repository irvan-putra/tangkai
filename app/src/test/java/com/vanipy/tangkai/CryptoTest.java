package com.vanipy.tangkai;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import org.junit.Test;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.math.BigInteger;
import java.nio.charset.StandardCharsets;
import java.security.KeyFactory;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.PublicKey;
import java.security.SecureRandom;
import java.security.spec.ECGenParameterSpec;
import java.security.spec.ECPoint;
import java.security.spec.ECPublicKeySpec;
import java.security.spec.X509EncodedKeySpec;
import java.util.Base64;

import javax.crypto.Cipher;
import javax.crypto.KeyAgreement;
import javax.crypto.Mac;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;

/** The app must open exactly what tools/encrypt_feed.py produces. */
public final class CryptoTest {

    @Test public void decryptsAPayloadFromThePublisher() throws Exception {
        String[] lines = knownAnswer();
        String json = Crypto.decrypt(lines[1], Crypto.decodePrivate(lines[0]));
        Payload parsed = Payload.parse(json);
        assertEquals("A map", parsed.title);
        assertEquals(10, parsed.cardCount());
        assertEquals("Nothing here is published.", parsed.notesClosing);
    }

    @Test public void aDifferentKeyDoesNotOpenIt() throws Exception {
        String payload = knownAnswer()[1];
        try {
            Crypto.decrypt(payload, Crypto.generate().getPrivate());
            fail("a wrong key must not decrypt the payload");
        } catch (Exception expected) {
            assertNotNull(expected.getMessage());
        }
    }

    @Test public void roundTripWithTheSamePrimitives() throws Exception {
        KeyPair keys = Crypto.generate();
        String json = "{\"v\":1,\"header\":{\"title\":\"round trip\"}}";
        assertEquals(json, Crypto.decrypt(encryptToPublic(keys, json), keys.getPrivate()));
    }

    @Test public void publicKeyIsSpkiBase64Url() throws Exception {
        KeyPair keys = Crypto.generate();
        String encoded = Crypto.encodePublic(keys.getPublic());
        assertTrue(encoded.length() > 80);
        assertTrue(encoded.matches("[A-Za-z0-9_-]+"));
        byte[] der = Base64.getUrlDecoder().decode(encoded);
        assertNotNull(KeyFactory.getInstance("EC").generatePublic(new X509EncodedKeySpec(der)));
    }

    private static String[] knownAnswer() throws Exception {
        try (InputStream in = CryptoTest.class.getClassLoader().getResourceAsStream("known-answer.txt")) {
            assertNotNull("known-answer.txt is missing", in);
            BufferedReader reader = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8));
            return new String[]{reader.readLine().trim(), reader.readLine().trim()};
        }
    }

    /** The publisher side, written the way tools/encrypt_feed.py writes it. */
    private static String encryptToPublic(KeyPair recipient, String plaintext) throws Exception {
        KeyPairGenerator generator = KeyPairGenerator.getInstance("EC");
        generator.initialize(new ECGenParameterSpec("secp256r1"), new SecureRandom());
        KeyPair ephemeral = generator.generateKeyPair();
        KeyAgreement agreement = KeyAgreement.getInstance("ECDH");
        agreement.init(ephemeral.getPrivate());
        agreement.doPhase(recipient.getPublic(), true);
        byte[] key = hkdf(agreement.generateSecret(), "instinct-widget-feed-v1".getBytes(StandardCharsets.UTF_8), 32);

        byte[] nonce = new byte[12];
        new SecureRandom().nextBytes(nonce);
        Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
        cipher.init(Cipher.ENCRYPT_MODE, new SecretKeySpec(key, "AES"), new GCMParameterSpec(128, nonce));
        byte[] sealed = cipher.doFinal(plaintext.getBytes(StandardCharsets.UTF_8));

        ECPoint point = KeyFactory.getInstance("EC").getKeySpec(ephemeral.getPublic(), ECPublicKeySpec.class).getW();
        byte[] out = new byte[65 + 12 + sealed.length];
        out[0] = 4;
        writeFixed(point.getAffineX(), out, 1);
        writeFixed(point.getAffineY(), out, 33);
        System.arraycopy(nonce, 0, out, 65, 12);
        System.arraycopy(sealed, 0, out, 77, sealed.length);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(out);
    }

    private static void writeFixed(BigInteger value, byte[] out, int at) {
        byte[] raw = value.toByteArray();
        int start = Math.max(0, raw.length - 32);
        int count = Math.min(raw.length, 32);
        System.arraycopy(raw, start, out, at + (32 - count), count);
    }

    @Test public void aPayloadTooShortToHoldAPointIsRefused() throws Exception {
        KeyPair pair = Crypto.generate();
        String payload = java.util.Base64.getUrlEncoder().withoutPadding()
                .encodeToString(new byte[65 + 12 + 15]);
        try {
            Crypto.decrypt(payload, pair.getPrivate());
            fail("a payload with no room for a tag was decrypted");
        } catch (IllegalArgumentException expected) {
            assertTrue("the refusal should say it is short: " + expected.getMessage(),
                    expected.getMessage().contains("short"));
        }
    }

    @Test public void aPayloadWhoseFirstPointByteIsNotFourIsRefused() throws Exception {
        KeyPair pair = Crypto.generate();
        byte[] blob = new byte[65 + 12 + 16];
        blob[0] = 2; // a compressed point where an uncompressed one is required
        String payload = java.util.Base64.getUrlEncoder().withoutPadding().encodeToString(blob);
        try {
            Crypto.decrypt(payload, pair.getPrivate());
            fail("a payload with no uncompressed point was decrypted");
        } catch (IllegalArgumentException expected) {
            assertTrue("the refusal should name the point: " + expected.getMessage(),
                    expected.getMessage().contains("point"));
        }
    }

    /**
     * The class is a plain public helper: nothing needs an instance of it, but nothing stops one
     * being made either, and the statics work from an instance exactly as they do from the class.
     */
    @Test public void anInstanceOfTheHelperBehavesLikeTheClassItself() throws Exception {
        Crypto instance = new Crypto();
        assertNotNull(instance);
        assertNotNull("an instance can still generate a key", instance.generate().getPublic());
    }

    private static byte[] hkdf(byte[] input, byte[] info, int length) throws Exception {
        Mac mac = Mac.getInstance("HmacSHA256");
        mac.init(new SecretKeySpec(new byte[32], "HmacSHA256"));
        byte[] prk = mac.doFinal(input);
        mac.init(new SecretKeySpec(prk, "HmacSHA256"));
        byte[] block = new byte[info.length + 1];
        System.arraycopy(info, 0, block, 0, info.length);
        block[info.length] = 1;
        return java.util.Arrays.copyOf(mac.doFinal(block), length);
    }
}
