package bf.noodo.auth.service;

import org.springframework.stereotype.Service;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.ByteBuffer;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.time.Instant;
import java.util.Arrays;
import java.util.Locale;

/**
 * Verificateur TOTP (RFC 6238) pour la double authentification administrateur.
 * Role : decode un secret Base32, calcule les codes HMAC-SHA1 par pas de 30 s et compare le code fourni
 * avec une tolerance de +/- 1 pas et une comparaison a temps constant.
 * Utilite : second facteur d'authentification des comptes ADMIN/SUPPORT.
 */
@Service
public class MfaTotpService {

    private static final String BASE32 = "ABCDEFGHIJKLMNOPQRSTUVWXYZ234567";
    private static final long STEP_SECONDS = 30;

    public boolean verifier(String secretBase32, String code, Instant maintenant) {
        if (secretBase32 == null || code == null || !code.matches("[0-9]{6}")) {
            return false;
        }
        byte[] secret;
        try {
            secret = decoderBase32(secretBase32);
        } catch (IllegalArgumentException e) {
            return false;
        }
        long compteur = maintenant.getEpochSecond() / STEP_SECONDS;
        byte[] fourni = code.getBytes(java.nio.charset.StandardCharsets.US_ASCII);
        // Tolerance de +/- 1 intervalle de 30 s pour absorber la derive d'horloge ; comparaison a temps constant.
        for (long decalage = -1; decalage <= 1; decalage++) {
            String attendu = code(secret, compteur + decalage);
            if (MessageDigest.isEqual(fourni, attendu.getBytes(java.nio.charset.StandardCharsets.US_ASCII))) {
                return true;
            }
        }
        return false;
    }

    private static String code(byte[] secret, long compteur) {
        try {
            Mac mac = Mac.getInstance("HmacSHA1");
            mac.init(new SecretKeySpec(secret, "HmacSHA1"));
            // RFC 4226 : HMAC-SHA1 du compteur sur 8 octets, puis troncature dynamique sur 31 bits modulo 1 000 000.
            byte[] hmac = mac.doFinal(ByteBuffer.allocate(Long.BYTES).putLong(compteur).array());
            int offset = hmac[hmac.length - 1] & 0x0f;
            int valeur = ((hmac[offset] & 0x7f) << 24)
                    | ((hmac[offset + 1] & 0xff) << 16)
                    | ((hmac[offset + 2] & 0xff) << 8)
                    | (hmac[offset + 3] & 0xff);
            return String.format(Locale.ROOT, "%06d", valeur % 1_000_000);
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("Le vérificateur MFA n’a pas pu être initialisé.", e);
        }
    }

    private static byte[] decoderBase32(String valeur) {
        String normalise = valeur.replace(" ", "").replace("=", "").toUpperCase(Locale.ROOT);
        ByteBuffer sortie = ByteBuffer.allocate((normalise.length() * 5) / 8);
        int buffer = 0;
        int bits = 0;
        for (int i = 0; i < normalise.length(); i++) {
            int index = BASE32.indexOf(normalise.charAt(i));
            if (index < 0) {
                throw new IllegalArgumentException("Secret Base32 invalide.");
            }
            buffer = (buffer << 5) | index;
            bits += 5;
            if (bits >= 8) {
                sortie.put((byte) (buffer >> (bits - 8)));
                bits -= 8;
            }
        }
        if (sortie.position() == 0) {
            throw new IllegalArgumentException("Secret Base32 vide.");
        }
        return Arrays.copyOf(sortie.array(), sortie.position());
    }
}
