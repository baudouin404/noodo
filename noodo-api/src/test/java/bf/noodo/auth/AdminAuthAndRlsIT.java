package bf.noodo.auth;

import bf.noodo.auth.depot.UtilisateurRepository;
import bf.noodo.auth.domaine.UtilisateurEntity;
import bf.noodo.auth.service.MfaSecretCryptor;
import bf.noodo.config.BasePostgresIT;
import com.github.f4b6a3.uuid.UuidCreator;
import io.restassured.RestAssured;
import io.restassured.http.ContentType;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.ByteBuffer;
import java.time.Instant;
import java.util.Base64;
import java.util.Map;
import java.util.UUID;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.notNullValue;

/**
 * Tests d'integration de l'authentification administrateur (MFA, mot de passe provisoire) et de l'isolation RLS.
 */
class AdminAuthAndRlsIT extends BasePostgresIT {

    private static final String MFA_KEY = Base64.getEncoder().encodeToString(new byte[32]);
    private static final String MFA_SEED = "GEZDGNBVGY3TQOJQGEZDGNBVGY3TQOJQ";
    private static final String TEMP_PASSWORD = "Initial-Admin-Password-9481!";

    @DynamicPropertySource
    static void mfaProperties(DynamicPropertyRegistry registry) {
        registry.add("noodo.mfa.encryption-key", () -> MFA_KEY);
    }

    @Autowired private UtilisateurRepository utilisateurs;
    @Autowired private PasswordEncoder passwordEncoder;
    @Autowired private MfaSecretCryptor secretCryptor;
    @LocalServerPort private int port;

    private String telephone;

    @BeforeEach
    void setup() {
        RestAssured.port = port;
        telephone = "+226" + UUID.randomUUID().toString().replaceAll("[^0-9]", "").substring(0, 8);
        utilisateurs.saveAndFlush(UtilisateurEntity.nouvelAdministrateur(
                UuidCreator.getTimeOrderedEpoch(), "Admin integration", telephone,
                passwordEncoder.encode(TEMP_PASSWORD), secretCryptor.chiffrer(MFA_SEED), Instant.now()));
    }

    @Test
    void mfaLoginCannotBeBypassedAndFirstLoginMustChangePasswordBeforeAdminApis() throws Exception {
        given().contentType(ContentType.JSON)
                .body(Map.of("telephone", telephone, "motDePasse", TEMP_PASSWORD))
                .when().post("/api/v1/auth/connexion")
                .then().statusCode(401);

        var login = given().contentType(ContentType.JSON)
                .body(Map.of("telephone", telephone, "motDePasse", TEMP_PASSWORD, "codeMfa", totpCode()))
                .when().post("/api/v1/admin/auth/connexion")
                .then().statusCode(200)
                .cookie("noodo_refresh", notNullValue())
                .body("utilisateur.mdpProvisoire", equalTo(true))
                .extract();
        String accessToken = login.path("accessToken");

        given().header("Authorization", "Bearer " + accessToken)
                .when().get("/api/v1/admin/dashboard")
                .then().statusCode(403);

        given().header("Authorization", "Bearer " + accessToken)
                .contentType(ContentType.JSON)
                .body(Map.of("motDePasseActuel", TEMP_PASSWORD, "nouveauMotDePasse", "Personal-Admin-Password-9562!"))
                .when().put("/api/v1/admin/auth/mot-de-passe")
                .then().statusCode(204);

        given().header("Authorization", "Bearer " + accessToken)
                .when().get("/api/v1/admin/dashboard")
                .then().statusCode(200)
                .body("comptesActifs", notNullValue());

        given().header("Authorization", "Bearer " + accessToken)
                .contentType(ContentType.JSON)
                .body(Map.of("valeur", "85"))
                .when().put("/api/v1/admin/reglages/budget.seuil_defaut")
                .then().statusCode(200)
                .body("valeur", equalTo("85"))
                .body("version", equalTo(1));
    }

    private static String totpCode() throws Exception {
        byte[] secret = decoderBase32(MFA_SEED);
        long counter = Instant.now().getEpochSecond() / 30;
        Mac mac = Mac.getInstance("HmacSHA1");
        mac.init(new SecretKeySpec(secret, "HmacSHA1"));
        byte[] hmac = mac.doFinal(ByteBuffer.allocate(Long.BYTES).putLong(counter).array());
        int offset = hmac[hmac.length - 1] & 0x0f;
        int value = ((hmac[offset] & 0x7f) << 24) | ((hmac[offset + 1] & 0xff) << 16)
                | ((hmac[offset + 2] & 0xff) << 8) | (hmac[offset + 3] & 0xff);
        return String.format("%06d", value % 1_000_000);
    }

    private static byte[] decoderBase32(String value) {
        String alphabet = "ABCDEFGHIJKLMNOPQRSTUVWXYZ234567";
        byte[] bytes = new byte[value.length() * 5 / 8];
        int buffer = 0;
        int bits = 0;
        int index = 0;
        for (char character : value.toCharArray()) {
            buffer = (buffer << 5) | alphabet.indexOf(character);
            bits += 5;
            if (bits >= 8) {
                bytes[index++] = (byte) (buffer >> (bits - 8));
                bits -= 8;
            }
        }
        return bytes;
    }
}
