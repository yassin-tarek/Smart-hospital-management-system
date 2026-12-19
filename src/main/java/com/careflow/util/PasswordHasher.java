package com.careflow.util;

import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.PBEKeySpec;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.Arrays;
import java.util.Base64;

/**
 * Hashes passwords with PBKDF2 (part of the standard JDK).
 *
 * A password is never stored. We store a random salt and the hash of
 * (password + salt). Two users with the same password get different hashes.
 */
public final class PasswordHasher {

    private static final String ALGORITHM = "PBKDF2WithHmacSHA256";
    private static final int ITERATIONS = 600_000;   // makes guessing slow
    private static final int KEY_BITS = 256;
    private static final int SALT_BYTES = 16;
    private static final SecureRandom RANDOM = new SecureRandom();

    private PasswordHasher() {
        // Prevent creating objects from this class.
    }

    /** Creates a new random salt, encoded as text. */
    public static String newSalt() {
        byte[] salt = new byte[SALT_BYTES];
        RANDOM.nextBytes(salt);
        return Base64.getEncoder().encodeToString(salt);
    }

    /** Returns the hash of the password with the given salt, as text. */
    public static String hash(String password, String salt) {
        byte[] saltBytes = Base64.getDecoder().decode(salt);
        char[] chars = password.toCharArray();
        PBEKeySpec spec = new PBEKeySpec(chars, saltBytes, ITERATIONS, KEY_BITS);

        try {
            SecretKeyFactory factory = SecretKeyFactory.getInstance(ALGORITHM);
            byte[] hash = factory.generateSecret(spec).getEncoded();
            return Base64.getEncoder().encodeToString(hash);
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("Password hashing is not available.", e);
        } finally {
            spec.clearPassword();
            Arrays.fill(chars, '\0');
        }
    }

    /** True when the password gives the expected hash. Never throws for bad stored data. */
    public static boolean matches(String password, String salt, String expectedHash) {
        try {
            String actual = hash(password, salt);
            // isEqual takes the same time however many characters match.
            return MessageDigest.isEqual(
                    actual.getBytes(java.nio.charset.StandardCharsets.UTF_8),
                    expectedHash.getBytes(java.nio.charset.StandardCharsets.UTF_8));
        } catch (IllegalArgumentException e) {
            // The stored salt is not valid Base64, so it cannot match.
            return false;
        }
    }
}
