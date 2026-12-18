package com.warkop.api.service;

import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.util.Base64;
import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.PBEKeySpec;
import org.springframework.stereotype.Component;

/** Verifies password hashes in the existing PBKDF2 storage format. */
@Component
public class Pbkdf2PasswordVerifier {

    public static final int MAX_PASSWORD_LENGTH = 1024;

    private static final String ALGORITHM = "PBKDF2WithHmacSHA256";
    private static final String FORMAT_PREFIX = "pbkdf2";
    private static final int ITERATIONS = 210000;
    private static final int SALT_LENGTH_BYTES = 16;
    private static final int DERIVED_KEY_LENGTH_BYTES = 32;
    private static final int DERIVED_KEY_LENGTH_BITS = DERIVED_KEY_LENGTH_BYTES * 8;

    /**
     * Returns false for invalid passwords or malformed/unsupported stored hashes.
     * Cryptographic provider failures are surfaced as an IllegalStateException.
     */
    public boolean verify(String password, String storedHash) {
        if (password == null || password.length() > MAX_PASSWORD_LENGTH
                || storedHash == null) {
            return false;
        }

        ParsedHash parsed = parse(storedHash);
        if (parsed == null) {
            return false;
        }

        byte[] derived = derive(password, parsed.salt());
        return MessageDigest.isEqual(parsed.hash(), derived);
    }

    private ParsedHash parse(String storedHash) {
        String[] parts = storedHash.split("\\$", -1);
        if (parts.length != 4
                || !FORMAT_PREFIX.equals(parts[0])
                || !Integer.toString(ITERATIONS).equals(parts[1])) {
            return null;
        }

        try {
            byte[] salt = Base64.getDecoder().decode(parts[2]);
            byte[] hash = Base64.getDecoder().decode(parts[3]);
            if (salt.length != SALT_LENGTH_BYTES
                    || hash.length != DERIVED_KEY_LENGTH_BYTES) {
                return null;
            }
            return new ParsedHash(salt, hash);
        } catch (IllegalArgumentException ex) {
            return null;
        }
    }

    private byte[] derive(String password, byte[] salt) {
        PBEKeySpec spec = new PBEKeySpec(
                password.toCharArray(), salt, ITERATIONS, DERIVED_KEY_LENGTH_BITS);
        try {
            SecretKeyFactory factory = SecretKeyFactory.getInstance(ALGORITHM);
            return factory.generateSecret(spec).getEncoded();
        } catch (GeneralSecurityException ex) {
            throw new IllegalStateException("Gagal memverifikasi password.", ex);
        } finally {
            spec.clearPassword();
        }
    }

    private record ParsedHash(byte[] salt, byte[] hash) {
    }
}
