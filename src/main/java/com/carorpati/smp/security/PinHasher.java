package com.carorpati.smp.security;

import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.PBEKeySpec;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.security.spec.InvalidKeySpecException;
import java.util.Base64;

public final class PinHasher {
    private static final SecureRandom RANDOM = new SecureRandom();
    private static final int ITERATIONS = 120_000;
    private static final int KEY_LENGTH = 256;

    private PinHasher() {}

    public record HashedPin(String hash, String salt) {}

    public static HashedPin hashPin(String pin) {
        byte[] saltBytes = new byte[16];
        RANDOM.nextBytes(saltBytes);
        String salt = Base64.getEncoder().encodeToString(saltBytes);
        String hash = derive(pin, saltBytes);
        return new HashedPin(hash, salt);
    }

    public static boolean verifyPin(String pin, String expectedHash, String saltBase64) {
        if (pin == null || expectedHash == null || saltBase64 == null) {
            return false;
        }
        byte[] saltBytes = Base64.getDecoder().decode(saltBase64);
        String computed = derive(pin, saltBytes);
        return MessageDigest.isEqual(
            computed.getBytes(java.nio.charset.StandardCharsets.UTF_8),
            expectedHash.getBytes(java.nio.charset.StandardCharsets.UTF_8)
        );
    }

    private static String derive(String pin, byte[] salt) {
        try {
            PBEKeySpec spec = new PBEKeySpec(pin.toCharArray(), salt, ITERATIONS, KEY_LENGTH);
            SecretKeyFactory factory = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256");
            byte[] encoded = factory.generateSecret(spec).getEncoded();
            return Base64.getEncoder().encodeToString(encoded);
        } catch (NoSuchAlgorithmException | InvalidKeySpecException ex) {
            throw new IllegalStateException("Failed to hash bank PIN", ex);
        }
    }
}
