package com.careflow;

import com.careflow.util.PasswordHasher;

public class PasswordHasherTest implements TestCase {

    @Override
    public String name() {
        return "PasswordHasher";
    }

    @Override
    public void run() {

        String salt = PasswordHasher.newSalt();
        String hash = PasswordHasher.hash("secret123", salt);

        Check.equalTo(hash, PasswordHasher.hash("secret123", salt),
                "Same password and salt must give the same hash");

        Check.isTrue(PasswordHasher.matches("secret123", salt, hash),
                "Correct password must match");
        Check.isFalse(PasswordHasher.matches("Secret123", salt, hash),
                "Wrong password must not match");

        String otherSalt = PasswordHasher.newSalt();
        Check.isFalse(salt.equals(otherSalt),
                "Two salts must be different");
        Check.isFalse(hash.equals(PasswordHasher.hash("secret123", otherSalt)),
                "Another salt must give another hash");

        // Boundary: stored data that is not valid must simply not match.
        Check.isFalse(PasswordHasher.matches("secret123", "S", "H"),
                "A placeholder salt must not match and must not crash");
    }
}
