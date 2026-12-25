package com.carorpati.smp;

import com.carorpati.smp.security.InputValidator;
import com.carorpati.smp.security.PinHasher;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class EconomySecurityTest {

    @Test
    void rejectsNegativeAndMalformedAmounts() {
        assertTrue(InputValidator.parsePositiveAmount("-50", 1_000_000).isEmpty());
        assertTrue(InputValidator.parsePositiveAmount("0", 1_000_000).isEmpty());
        assertTrue(InputValidator.parsePositiveAmount("NaN", 1_000_000).isEmpty());
        assertTrue(InputValidator.parsePositiveAmount("Infinity", 1_000_000).isEmpty());
        assertTrue(InputValidator.parsePositiveAmount("1500000", 1_000_000).isEmpty());
        assertEquals(1234.56, InputValidator.parsePositiveAmount("1,234.56", 1_000_000).orElse(-1));
    }

    @Test
    void validatesPinFormatAndPbkdf2Hashing() {
        assertTrue(InputValidator.isValidPin("4829"));
        assertTrue(InputValidator.isValidPin("123456"));
        assertFalse(InputValidator.isValidPin("12"));
        assertFalse(InputValidator.isValidPin("abcd"));

        var hashed = PinHasher.hashPin("9042");
        assertTrue(PinHasher.verifyPin("9042", hashed.hash(), hashed.salt()));
        assertFalse(PinHasher.verifyPin("9041", hashed.hash(), hashed.salt()));
    }

    @Test
    void rejectsUnsafeNames() {
        assertTrue(InputValidator.isValidName("CarorPati Traders"));
        assertFalse(InputValidator.isValidName("a"));
        assertFalse(InputValidator.isValidName("DROP TABLE cp_accounts;"));
    }
}
