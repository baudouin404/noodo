package bf.noodo.compte;

import bf.noodo.config.BasePostgresIT;
import com.github.f4b6a3.uuid.UuidCreator;
import io.restassured.RestAssured;
import io.restassured.http.ContentType;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.LocalDate;
import java.util.Map;
import java.util.UUID;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.notNullValue;

/**
 * Tests d'integration des droits d'acces du compte (proprietaire, employe, isolation).
 */
class CompteAccessIT extends BasePostgresIT {

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private PlatformTransactionManager transactionManager;

    @LocalServerPort
    private int port;

    @BeforeEach
    void setup() {
        RestAssured.port = port;
    }

    @Test
    void profilReglagesEtEmployesRespectentLesDroitsEtLIsolationDuCompte() {
        String ownerPhone = telephone();
        String employeePhone = telephone();
        String ownerToken = inscrire(ownerPhone, "Responsable Test", "Password123");
        String accountId = given().header("Authorization", "Bearer " + ownerToken)
                .when().get("/api/v1/profil")
                .then().statusCode(200)
                .body("utilisateur.nom", equalTo("Responsable Test"))
                .body("compte.fuseau", equalTo("Africa/Ouagadougou"))
                .extract().path("compte.id");

        given().header("Authorization", "Bearer " + ownerToken)
                .when().get("/api/v1/profil/consentements")
                .then().statusCode(200).body("", hasSize(1))
                .body("[0].type", equalTo("TRAITEMENT"))
                .body("[0].accepte", equalTo(true));

        given().header("Authorization", "Bearer " + ownerToken)
                .when().get("/api/v1/compte/reglages")
                .then().statusCode(200).body("heureRapport", equalTo("19:00"));

        given().header("Authorization", "Bearer " + ownerToken)
                .contentType(ContentType.JSON)
                .body(Map.of("heureRapport", "20:15", "rapportActif", true,
                        "seuilBudgetDefaut", 75, "alertesRetardActives", false))
                .when().put("/api/v1/compte/reglages")
                .then().statusCode(200).body("seuilBudgetDefaut", equalTo(75))
                .body("alertesRetardActives", equalTo(false));

        given().header("Authorization", "Bearer " + ownerToken)
                .contentType(ContentType.JSON)
                .body(Map.of("nom", "Responsable modifiée", "telephone", ownerPhone))
                .when().put("/api/v1/profil")
                .then().statusCode(200).body("utilisateur.nom", equalTo("Responsable modifiée"));
        String nouveauTelephoneOwner = telephone();
        given().header("Authorization", "Bearer " + ownerToken)
                .contentType(ContentType.JSON)
                .body(Map.of("nom", "Responsable modifiée", "telephone", nouveauTelephoneOwner))
                .when().put("/api/v1/profil")
                .then().statusCode(422).body("code", equalTo("MDP_ACTUEL_INCORRECT"));
        given().header("Authorization", "Bearer " + ownerToken)
                .contentType(ContentType.JSON)
                .body(Map.of("nom", "Responsable modifiée", "telephone", nouveauTelephoneOwner,
                        "motDePasseActuel", "Password123"))
                .when().put("/api/v1/profil")
                .then().statusCode(200).body("utilisateur.telephone", equalTo(nouveauTelephoneOwner));

        given().header("Authorization", "Bearer " + ownerToken)
                .contentType(ContentType.JSON)
                .body(Map.of("nomCommerce", "Commerce Test", "activite", "Vente", "fuseau", "Africa/Ouagadougou"))
                .when().put("/api/v1/compte")
                .then().statusCode(200).body("nomCommerce", equalTo("Commerce Test"));

        given().header("Authorization", "Bearer " + ownerToken)
                .contentType(ContentType.JSON)
                .body(Map.of("nom", "Employée Test", "telephone", employeePhone, "motDePasse", "Employe123"))
                .when().post("/api/v1/employes")
                .then().statusCode(403).body("code", equalTo("PREMIUM_REQUIS"));

        passerPremium(accountId);
        String employeeId = given().header("Authorization", "Bearer " + ownerToken)
                .contentType(ContentType.JSON)
                .body(Map.of("nom", "Employée Test", "telephone", employeePhone, "motDePasse", "Employe123"))
                .when().post("/api/v1/employes")
                .then().statusCode(201).body("actif", equalTo(true))
                .body("telephone", equalTo(employeePhone))
                .extract().path("id");
        given().header("Authorization", "Bearer " + ownerToken)
                .contentType(ContentType.JSON)
                .body(Map.of("nom", "Doublon", "telephone", employeePhone, "motDePasse", "Employe456"))
                .when().post("/api/v1/employes")
                .then().statusCode(409).body("code", equalTo("TEL_DEJA_UTILISE"));
        for (int i = 0; i < 4; i++) {
            given().header("Authorization", "Bearer " + ownerToken)
                    .contentType(ContentType.JSON)
                    .body(Map.of("nom", "Employée " + i, "telephone", telephone(), "motDePasse", "Employe123"))
                    .when().post("/api/v1/employes")
                    .then().statusCode(201);
        }

        given().header("Authorization", "Bearer " + ownerToken)
                .when().get("/api/v1/employes")
                .then().statusCode(200).body("", hasSize(5))
                .body("id", hasItem(employeeId));
        given().header("Authorization", "Bearer " + ownerToken)
                .contentType(ContentType.JSON)
                .body(Map.of("nom", "Sixième employée", "telephone", telephone(), "motDePasse", "Employe123"))
                .when().post("/api/v1/employes")
                .then().statusCode(402).body("code", equalTo("LIMITE_OFFRE_ATTEINTE"));

        String employeeToken = connecter(employeePhone, "Employe123");
        given().header("Authorization", "Bearer " + employeeToken)
                .when().get("/api/v1/profil")
                .then().statusCode(200).body("utilisateur.role", equalTo("EMPLOYE"));
        given().header("Authorization", "Bearer " + employeeToken)
                .when().get("/api/v1/employes")
                .then().statusCode(403);
        given().header("Authorization", "Bearer " + employeeToken)
                .contentType(ContentType.JSON)
                .body(Map.of("heureRapport", "20:15", "rapportActif", true,
                        "seuilBudgetDefaut", 75, "alertesRetardActives", false))
                .when().put("/api/v1/compte/reglages")
                .then().statusCode(403);
        given().header("Authorization", "Bearer " + employeeToken)
                .contentType(ContentType.JSON)
                .body(Map.of("montant", 1000, "categorieId", UuidCreator.getTimeOrderedEpoch().toString(),
                        "moyen", "ESPECES", "dateReglement", LocalDate.now().toString()))
                .when().post("/api/v1/factures/" + UuidCreator.getTimeOrderedEpoch() + "/reglements")
                .then().statusCode(403);

        String otherOwnerToken = inscrire(telephone(), "Autre Responsable", "Password123");
        given().header("Authorization", "Bearer " + otherOwnerToken)
                .contentType(ContentType.JSON)
                .body(Map.of("actif", false))
                .when().put("/api/v1/employes/" + employeeId + "/activation")
                .then().statusCode(404);

        given().header("Authorization", "Bearer " + ownerToken)
                .contentType(ContentType.JSON)
                .body(Map.of("actif", false))
                .when().put("/api/v1/employes/" + employeeId + "/activation")
                .then().statusCode(200).body("actif", equalTo(false));
        given().header("Authorization", "Bearer " + ownerToken)
                .contentType(ContentType.JSON)
                .body(Map.of("nom", "Nouvelle employée", "telephone", telephone(), "motDePasse", "Employe123"))
                .when().post("/api/v1/employes")
                .then().statusCode(201);
        given().header("Authorization", "Bearer " + ownerToken)
                .contentType(ContentType.JSON)
                .body(Map.of("actif", true))
                .when().put("/api/v1/employes/" + employeeId + "/activation")
                .then().statusCode(402).body("code", equalTo("LIMITE_OFFRE_ATTEINTE"));
        given().contentType(ContentType.JSON)
                .body(Map.of("telephone", employeePhone, "motDePasse", "Employe123"))
                .when().post("/api/v1/auth/connexion")
                .then().statusCode(403).body("code", equalTo("COMPTE_SUSPENDU"));
    }

    private String inscrire(String telephone, String nom, String motDePasse) {
        return given().contentType(ContentType.JSON)
                .body(Map.of("nom", nom, "telephone", telephone, "motDePasse", motDePasse,
                        "activite", "Commerce", "consentements",
                        java.util.List.of(Map.of("type", "TRAITEMENT", "accepte", true, "versionTexte", "v1"))))
                .when().post("/api/v1/auth/inscription")
                .then().statusCode(201).body("accessToken", notNullValue())
                .extract().path("accessToken");
    }

    private String connecter(String telephone, String motDePasse) {
        return given().contentType(ContentType.JSON)
                .body(Map.of("telephone", telephone, "motDePasse", motDePasse))
                .when().post("/api/v1/auth/connexion")
                .then().statusCode(200).body("accessToken", notNullValue())
                .extract().path("accessToken");
    }

    private void passerPremium(String compteId) {
        new TransactionTemplate(transactionManager).executeWithoutResult(status -> {
            jdbc.queryForObject("SELECT set_config('noodo.compte_id', ?, true)", String.class, compteId);
            jdbc.update("UPDATE compte SET offre = 'PREMIUM' WHERE id = ?", UUID.fromString(compteId));
        });
    }

    private String telephone() {
        int suffix = Math.floorMod(UUID.randomUUID().hashCode(), 100_000_000);
        return String.format("+226%08d", suffix);
    }
}
