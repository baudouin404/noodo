package bf.noodo.auth.service;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import javax.crypto.Cipher;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import java.security.GeneralSecurityException;
import java.security.SecureRandom;
import java.util.Base64;

/**
 * Service de chiffrement/dechiffrement des secrets TOTP.
 * Role : utilise AES-GCM (IV aleatoire de 12 octets, tag 128 bits) avec une cle Base64 de 32 octets
 * fournie par noodo.mfa.encryption-key; le resultat est prefixe par v1: et encode en Base64 URL.
 * Utilite : evite de stocker le secret MFA en clair en base de donnees.
 * Proprietes utilisees :
 * - keyBase64 (String)
 */
@Service
public class MfaSecretCryptor {

    private static final SecureRandom RANDOM = new SecureRandom();
    private final String keyBase64;

    public MfaSecretCryptor(@Value("${noodo.mfa.encryption-key:}") String keyBase64) {
        this.keyBase64 = keyBase64;
    }

    public String chiffrer(String secret) {
        // IV aleatoire unique de 12 octets par chiffrement ; le tag d'authentification GCM (128 bits) est inclus dans le resultat.
        byte[] iv = new byte[12];
        RANDOM.nextBytes(iv);
        try {
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.ENCRYPT_MODE, cle(), new GCMParameterSpec(128, iv));
            byte[] chiffre = cipher.doFinal(secret.getBytes(java.nio.charset.StandardCharsets.UTF_8));
            byte[] contenu = new byte[iv.length + chiffre.length];
            System.arraycopy(iv, 0, contenu, 0, iv.length);
            System.arraycopy(chiffre, 0, contenu, iv.length, chiffre.length);
            return "v1:" + Base64.getUrlEncoder().withoutPadding().encodeToString(contenu);
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("Le secret MFA n’a pas pu être chiffré.", e);
        }
    }

    public String dechiffrer(String valeur) {
        if (valeur == null || !valeur.startsWith("v1:")) {
            throw new IllegalStateException("Le secret MFA enregistré n’utilise pas un format chiffré pris en charge.");
        }
        try {
            byte[] contenu = Base64.getUrlDecoder().decode(valeur.substring(3));
            if (contenu.length <= 12) {
                throw new IllegalStateException("Le secret MFA chiffré est incomplet.");
            }
            byte[] iv = java.util.Arrays.copyOfRange(contenu, 0, 12);
            byte[] chiffre = java.util.Arrays.copyOfRange(contenu, 12, contenu.length);
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.DECRYPT_MODE, cle(), new GCMParameterSpec(128, iv));
            return new String(cipher.doFinal(chiffre), java.nio.charset.StandardCharsets.UTF_8);
        } catch (GeneralSecurityException | IllegalArgumentException e) {
            throw new IllegalStateException("Le secret MFA n’a pas pu être déchiffré; vérifiez la clé MFA configurée.", e);
        }
    }

    private SecretKeySpec cle() {
        try {
            byte[] bytes = Base64.getDecoder().decode(keyBase64);
            // AES-256 exige une cle de 32 octets fournie en Base64 par noodo.mfa.encryption-key.
            if (bytes.length != 32) {
                throw new IllegalStateException("La clé MFA doit être une clé Base64 de 32 octets.");
            }
            return new SecretKeySpec(bytes, "AES");
        } catch (IllegalArgumentException e) {
            throw new IllegalStateException("La clé MFA doit être une clé Base64 de 32 octets.", e);
        }
    }
}
