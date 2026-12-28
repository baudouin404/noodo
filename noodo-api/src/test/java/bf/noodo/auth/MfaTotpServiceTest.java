package bf.noodo.auth;

import bf.noodo.auth.service.MfaSecretCryptor;
import bf.noodo.auth.service.MfaTotpService;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.Base64;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Tests unitaires de la verification TOTP (codes valides, fenetre de tolerance, secret invalide).
 */
class MfaTotpServiceTest {

    private final MfaTotpService totp = new MfaTotpService();

    @Test
    void verifiesRfc6238SixDigitCodeAndRejectsMalformedInput() {
        assertTrue(totp.verifier("GEZDGNBVGY3TQOJQGEZDGNBVGY3TQOJQ", "287082", Instant.ofEpochSecond(59)));
        assertFalse(totp.verifier("GEZDGNBVGY3TQOJQGEZDGNBVGY3TQOJQ", "94287082", Instant.ofEpochSecond(59)));
        assertFalse(totp.verifier("invalid", "287082", Instant.ofEpochSecond(59)));
    }

    @Test
    void encryptsTotpSeedAtRestAndDetectsTampering() {
        String secret = "GEZDGNBVGY3TQOJQGEZDGNBVGY3TQOJQ";
        String key = Base64.getEncoder().encodeToString(new byte[32]);
        MfaSecretCryptor cryptor = new MfaSecretCryptor(key);

        String encrypted = cryptor.chiffrer(secret);

        assertFalse(encrypted.contains(secret));
        assertEquals(secret, cryptor.dechiffrer(encrypted));
        assertThrows(IllegalStateException.class, () -> cryptor.dechiffrer(encrypted.substring(0, encrypted.length() - 2) + "AA"));
    }
}
