package bf.noodo.admin;

import bf.noodo.auth.depot.UtilisateurRepository;
import bf.noodo.auth.domaine.UtilisateurEntity;
import bf.noodo.auth.service.MfaSecretCryptor;
import bf.noodo.admin.service.PremiumLifecycleService;
import bf.noodo.config.BasePostgresIT;
import com.github.f4b6a3.uuid.UuidCreator;
import io.restassured.RestAssured;
import io.restassured.http.ContentType;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.ByteBuffer;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.notNullValue;
import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * Tests d'integration des workflows d'administration (suspension, reglages, referentiels, demandes de donnees, abonnements PREMIUM).
 */
class AdminWorkflowsIT extends BasePostgresIT {

    private static final String MFA_KEY = Base64.getEncoder().encodeToString(new byte[32]);
    private static final String MFA_SEED = "GEZDGNBVGY3TQOJQGEZDGNBVGY3TQOJQ";
    private static final String TEMP_ADMIN_PASSWORD = "Initial-Admin-Password-9481!";
    private static final String ADMIN_PASSWORD = "Personal-Admin-Password-9562!";

    @DynamicPropertySource
    static void mfaProperties(DynamicPropertyRegistry registry) {
        registry.add("noodo.mfa.encryption-key", () -> MFA_KEY);
    }

    @Autowired private UtilisateurRepository utilisateurs;
    @Autowired private PasswordEncoder passwordEncoder;
    @Autowired private MfaSecretCryptor secretCryptor;
    @Autowired private JdbcTemplate jdbc;
    @Autowired private PlatformTransactionManager transactionManager;
    @Autowired private PremiumLifecycleService premiumLifecycle;
    @LocalServerPort private int port;

    private String adminToken;
    private String adminTelephone;

    @BeforeEach
    void connecterAdministrateur() throws Exception {
        RestAssured.port = port;
        adminTelephone = telephoneAleatoire();
        utilisateurs.saveAndFlush(UtilisateurEntity.nouvelAdministrateur(
                UuidCreator.getTimeOrderedEpoch(), "Admin workflow test", adminTelephone,
                passwordEncoder.encode(TEMP_ADMIN_PASSWORD), secretCryptor.chiffrer(MFA_SEED), Instant.now()));
        adminToken = given().header("X-Forwarded-For", ipTest()).contentType(ContentType.JSON)
                .body(Map.of("telephone", adminTelephone, "motDePasse", TEMP_ADMIN_PASSWORD,
                        "codeMfa", totpCode()))
                .when().post("/api/v1/admin/auth/connexion")
                .then().statusCode(200)
                .cookie("noodo_refresh", notNullValue())
                .extract().path("accessToken");
        given().header("Authorization", bearer(adminToken))
                .contentType(ContentType.JSON)
                .body(Map.of("motDePasseActuel", TEMP_ADMIN_PASSWORD, "nouveauMotDePasse", ADMIN_PASSWORD))
                .when().put("/api/v1/admin/auth/mot-de-passe")
                .then().statusCode(204);
    }

    @Test
    void adminResetForcesOwnerPasswordChangeAndInvalidatesPreviousSessions() {
        Owner owner = creerProprietaire();
        String oldToken = owner.accessToken();
        String temporary = given().header("Authorization", bearer(adminToken))
                .contentType(ContentType.JSON)
                .body(Map.of("motif", "Identité vérifiée par téléphone"))
                .when().post("/api/v1/admin/comptes/" + owner.compteId() + "/reinitialisation-mot-de-passe")
                .then().statusCode(200)
                .header("Cache-Control", equalTo("no-store"))
                .extract().path("motDePasseTemporaire");

        given().header("Authorization", bearer(oldToken))
                .when().get("/api/v1/profil")
                .then().statusCode(401);

        String temporaryToken = given().header("X-Forwarded-For", ipTest()).contentType(ContentType.JSON)
                .body(Map.of("telephone", owner.telephone(), "motDePasse", temporary))
                .when().post("/api/v1/auth/connexion")
                .then().statusCode(200)
                .body("utilisateur.mdpProvisoire", equalTo(true))
                .extract().path("accessToken");

        given().header("Authorization", bearer(temporaryToken))
                .when().get("/api/v1/profil")
                .then().statusCode(403);

        String newToken = given().header("Authorization", bearer(temporaryToken))
                .contentType(ContentType.JSON)
                .body(Map.of("motDePasseActuel", temporary, "nouveauMotDePasse", "Owner-Personal-Password-4826"))
                .when().put("/api/v1/auth/mot-de-passe")
                .then().statusCode(200)
                .body("utilisateur.mdpProvisoire", equalTo(false))
                .extract().path("accessToken");

        given().header("Authorization", bearer(temporaryToken))
                .when().get("/api/v1/profil")
                .then().statusCode(401);
        given().header("Authorization", bearer(newToken))
                .when().get("/api/v1/profil")
                .then().statusCode(200);
    }

    @Test
    void dataRequestRefusesExportsAndAnonymizesTheAccountWithoutDeletingFinancialHistory() {
        Owner owner = creerProprietaire();
        String suppressionId = given().header("Authorization", bearer(owner.accessToken()))
                .when().post("/api/v1/compte/demandes-donnees/suppression")
                .then().statusCode(200)
                .body("type", equalTo("SUPPRESSION"))
                .extract().path("id");
        given().header("Authorization", bearer(owner.accessToken()))
                .when().post("/api/v1/compte/demandes-donnees/suppression")
                .then().statusCode(409);

        UUID exportId = UuidCreator.getTimeOrderedEpoch();
        UUID[] financeIds = creerHistoriqueFinancier(owner, exportId);
        given().header("Authorization", bearer(adminToken))
                .when().post("/api/v1/admin/demandes-donnees/" + exportId + "/traiter")
                .then().statusCode(200)
                .body("statut", equalTo("REFUSEE"))
                .body("motifTraitement", notNullValue());

        given().header("Authorization", bearer(adminToken))
                .when().post("/api/v1/admin/demandes-donnees/" + suppressionId + "/traiter")
                .then().statusCode(200)
                .body("statut", equalTo("TRAITEE"))
                .body("nomCompte", equalTo("Compte anonymisé"));

        assertEquals("ANONYMISE", jdbc.queryForObject(
                "SELECT statut FROM compte WHERE id=?", String.class, owner.compteId()));
        assertEquals("Compte anonymisé", jdbc.queryForObject(
                "SELECT nom_commerce FROM compte WHERE id=?", String.class, owner.compteId()));
        assertEquals(0, jdbc.queryForObject(
                "SELECT count(*) FROM utilisateur WHERE compte_id=? AND actif=true", Integer.class, owner.compteId()));
        new TransactionTemplate(transactionManager).executeWithoutResult(status -> {
            jdbc.queryForObject("SELECT set_config('noodo.role','ADMIN',true)", String.class);
            assertEquals("TRAITEE", jdbc.queryForObject(
                    "SELECT statut FROM demande_donnees WHERE id=?", String.class, UUID.fromString(suppressionId)));
            assertEquals("REFUSEE", jdbc.queryForObject(
                    "SELECT statut FROM demande_donnees WHERE id=?", String.class, exportId));
            definirContexteCompte(owner.compteId());
            assertEquals("Anonymisé", jdbc.queryForObject(
                    "SELECT nom FROM tiers WHERE id=?", String.class, financeIds[0]));
            assertEquals(1, jdbc.queryForObject(
                    "SELECT count(*) FROM operation WHERE id=?", Integer.class, financeIds[1]));
        });
        given().header("Authorization", bearer(owner.accessToken()))
                .when().get("/api/v1/profil")
                .then().statusCode(401);
    }

    @Test
    void premiumRequestIsUniqueAndExpiresAfterTheApprovedPeriod() {
        Owner owner = creerProprietaire();
        String subscriptionId = given().header("Authorization", bearer(owner.accessToken()))
                .when().post("/api/v1/compte/abonnements")
                .then().statusCode(200)
                .body("statut", equalTo("EN_ATTENTE"))
                .body("prix", equalTo(1000))
                .extract().path("id");
        given().header("Authorization", bearer(owner.accessToken()))
                .when().post("/api/v1/compte/abonnements")
                .then().statusCode(409);

        given().header("Authorization", bearer(adminToken))
                .contentType(ContentType.JSON)
                .body(Map.of("approuver", true))
                .when().post("/api/v1/admin/abonnements/" + subscriptionId + "/decision")
                .then().statusCode(200)
                .body("statut", equalTo("ACTIF"))
                .body("prix", equalTo(1000));
        given().header("Authorization", bearer(owner.accessToken()))
                .when().get("/api/v1/profil")
                .then().statusCode(200)
                .body("compte.offre", equalTo("PREMIUM"));

        new TransactionTemplate(transactionManager).executeWithoutResult(status -> {
            jdbc.queryForObject("SELECT set_config('noodo.role','ADMIN',true)", String.class);
            jdbc.update("UPDATE abonnement SET fin=? WHERE id=?",
                    java.sql.Timestamp.from(Instant.now().minusSeconds(60)), UUID.fromString(subscriptionId));
        });
        premiumLifecycle.expirerAbonnementsEchus();
        new TransactionTemplate(transactionManager).executeWithoutResult(status -> {
            jdbc.queryForObject("SELECT set_config('noodo.role','ADMIN',true)", String.class);
            assertEquals("EXPIRE", jdbc.queryForObject(
                    "SELECT statut FROM abonnement WHERE id=?", String.class, UUID.fromString(subscriptionId)));
        });
        assertEquals("GRATUIT", jdbc.queryForObject(
                "SELECT offre FROM compte WHERE id=?", String.class, owner.compteId()));
    }

    private Owner creerProprietaire() {
        String telephone = telephoneAleatoire();
        String token = given().header("X-Forwarded-For", ipTest()).contentType(ContentType.JSON)
                .body(Map.of(
                        "nom", "Awa Workflow",
                        "activite", "Commerce test",
                        "telephone", telephone,
                        "motDePasse", "Owner-Initial-Password-9384",
                        "consentements", List.of(Map.of(
                                "type", "TRAITEMENT", "accepte", true, "versionTexte", "v1"))))
                .when().post("/api/v1/auth/inscription")
                .then().statusCode(201)
                .extract().path("accessToken");
        UUID[] ids = jdbc.queryForObject(
                "SELECT id,compte_id FROM utilisateur WHERE telephone=?",
                (rs, row) -> new UUID[] {
                        rs.getObject("id", UUID.class), rs.getObject("compte_id", UUID.class)
                }, telephone);
        return new Owner(telephone, token, ids[0], ids[1]);
    }

    private UUID[] creerHistoriqueFinancier(Owner owner, UUID exportId) {
        UUID tiersId = UuidCreator.getTimeOrderedEpoch();
        UUID operationId = UuidCreator.getTimeOrderedEpoch();
        new TransactionTemplate(transactionManager).executeWithoutResult(status -> {
            definirContexteCompte(owner.compteId());
            UUID categorieId = jdbc.queryForObject(
                    "SELECT id FROM categorie WHERE compte_id=? LIMIT 1",
                    UUID.class, owner.compteId());
            jdbc.update("""
                    INSERT INTO tiers (id,compte_id,type,nom,telephone,adresse)
                    VALUES (?,?,'CLIENT','Client à anonymiser','+22670123456','Ouagadougou')
                    """, tiersId, owner.compteId());
            jdbc.update("""
                    INSERT INTO operation
                    (id,compte_id,type,montant,categorie_id,moyen,date_operation,libelle,tiers_id,saisi_par,origine)
                    VALUES (?,?,'RECETTE',2500,?,'ESPECES',?,'Vente',?,?,'WEB')
                    """, operationId, owner.compteId(), categorieId, LocalDate.now(), tiersId, owner.utilisateurId());
            jdbc.update("""
                    INSERT INTO demande_donnees (id,compte_id,type,statut,echeance)
                    VALUES (?,?,'EXPORT','RECUE',?)
                    """, exportId, owner.compteId(), LocalDate.now().plusDays(30));
        });
        return new UUID[] { tiersId, operationId };
    }

    private void definirContexteCompte(UUID compteId) {
        jdbc.queryForObject("SELECT set_config('noodo.compte_id', ?, true)",
                String.class, compteId.toString());
        jdbc.queryForObject("SELECT set_config('noodo.role','PROPRIETAIRE',true)", String.class);
    }

    private static String bearer(String token) {
        return "Bearer " + token;
    }

    private static String ipTest() {
        return "198.51.100." + ThreadLocalRandom.current().nextInt(1, 255);
    }

    private static String telephoneAleatoire() {
        String chiffres = UUID.randomUUID().toString().replaceAll("[^0-9]", "");
        return "+226" + chiffres.substring(0, 8);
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

    private record Owner(String telephone, String accessToken, UUID utilisateurId, UUID compteId) {}
}
