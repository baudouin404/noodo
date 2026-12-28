package bf.noodo.commun;

import bf.noodo.config.BasePostgresIT;
import io.restassured.RestAssured;
import io.restassured.http.ContentType;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.web.server.LocalServerPort;

import java.util.Base64;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.notNullValue;

/**
 * Tests de sécurité transversale du socle (T-SEC-08, 17, 18, 19, 20, 22).
 */
class SecuritySocleIT extends BasePostgresIT {

    @LocalServerPort
    private int port;

    @BeforeEach
    void setup() {
        RestAssured.port = port;
    }

    @Test
    void tSec18ActuatorHealthPublicMaisMetricsEtOpenApiProteges() {
        given()
            .when().get("/actuator/health")
            .then()
            .statusCode(200)
            .header("X-Request-Id", notNullValue())
            .header("X-Content-Type-Options", equalTo("nosniff"))
            .header("Referrer-Policy", equalTo("no-referrer"))
            .header("Content-Security-Policy", containsString("default-src 'none'"));

        given()
            .when().get("/actuator/metrics")
            .then()
            .statusCode(401)
            .body("code", equalTo("NON_AUTHENTIFIE"));

        given()
            .when().get("/api/v1/openapi.json")
            .then()
            .statusCode(401)
            .body("code", equalTo("NON_AUTHENTIFIE"));
    }

    @Test
    void tSec08JetonAltereOuAlgNoneRefuse401() {
        String header = Base64.getUrlEncoder().withoutPadding().encodeToString("{\"alg\":\"none\",\"typ\":\"JWT\"}".getBytes());
        String payload = Base64.getUrlEncoder().withoutPadding().encodeToString("{\"sub\":\"0193a100-0000-7000-8000-000000000001\"}".getBytes());
        String noneJwt = header + "." + payload + ".";

        given()
            .header("Authorization", "Bearer " + noneJwt)
            .when().get("/api/v1/operations")
            .then()
            .statusCode(401)
            .body("code", equalTo("NON_AUTHENTIFIE"));
    }

    @Test
    void tSec19CorsOrigineTierceRefuse() {
        given()
            .header("Origin", "https://evil.example")
            .header("Access-Control-Request-Method", "GET")
            .when().options("/api/v1/auth/connexion")
            .then()
            .statusCode(403);
    }

    @Test
    void tSec19CorsOriginesLocalesAcceptees() {
        for (String origin : new String[] {"http://localhost:4200", "http://127.0.0.1:4200"}) {
            given()
                .header("Origin", origin)
                .header("Access-Control-Request-Method", "POST")
                .when().options("/api/v1/auth/connexion")
                .then()
                .statusCode(200)
                .header("Access-Control-Allow-Origin", equalTo(origin));
        }
    }

    @Test
    void tSec05AdminRefusePourUtilisateurProprietaire() {
        String telephone = "+226" + UUID.randomUUID().toString().replaceAll("[^0-9]", "").substring(0, 8);
        String jwt = given()
            .header("X-Forwarded-For", "198.51.100.43")
            .contentType(ContentType.JSON)
            .body(Map.of(
                "nom", "Awa Sécurité",
                "activite", "Commerce test",
                "telephone", telephone,
                "motDePasse", "Owner-Initial-Password-9384",
                "consentements", List.of(Map.of(
                    "type", "TRAITEMENT", "accepte", true, "versionTexte", "v1"))))
            .when().post("/api/v1/auth/inscription")
            .then()
            .statusCode(201)
            .extract().path("accessToken");

        given()
            .header("Authorization", "Bearer " + jwt)
            .when().get("/api/v1/admin/comptes")
            .then()
            .statusCode(403)
            .body("code", equalTo("INTERDIT"));
    }

    @Test
    void tSec22RateLimitAuth429Apres10Requetes() {
        for (int i = 0; i < 10; i++) {
            given()
                .header("X-Forwarded-For", "198.51.100.42")
                .contentType("application/json")
                .body("{\"telephone\":\"+22670000000\",\"motDePasse\":\"x\"}")
                .when().post("/api/v1/auth/connexion");
        }
        given()
            .header("X-Forwarded-For", "198.51.100.42")
            .contentType("application/json")
            .body("{\"telephone\":\"+22670000000\",\"motDePasse\":\"x\"}")
            .when().post("/api/v1/auth/connexion")
            .then()
            .statusCode(429)
            .header("Retry-After", notNullValue())
            .body("code", equalTo("LIMITE_DEBIT"));
    }
}
