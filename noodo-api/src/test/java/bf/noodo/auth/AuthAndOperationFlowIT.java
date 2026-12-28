package bf.noodo.auth;

import bf.noodo.config.BasePostgresIT;
import com.github.f4b6a3.uuid.UuidCreator;
import io.restassured.RestAssured;
import io.restassured.http.ContentType;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.boot.test.web.server.LocalServerPort;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.notNullValue;
import static org.hamcrest.Matchers.containsInAnyOrder;

/**
 * Parcours complet bout-en-bout API : inscription -> connexion -> dépense -> liste -> correction -> synchro -> déconnexion.
 */
class AuthAndOperationFlowIT extends BasePostgresIT {

    @Autowired
    private JdbcTemplate jdbc;

    @LocalServerPort
    private int port;

    @BeforeEach
    void setup() {
        RestAssured.port = port;
    }

    @Test
    void parcoursCompletAuthentificationOperationsContrepassationEtSynchro() {
        String tel = "+22670112233";
        String password = "Password123";

        // 1. Inscription (AUTH-01)
        var inscriptionRes = given()
                .contentType(ContentType.JSON)
                .body(Map.of(
                        "nom", "Awa Test",
                        "telephone", tel,
                        "motDePasse", password,
                        "activite", "Vente pagnes",
                        "consentements", List.of(Map.of("type", "TRAITEMENT", "accepte", true, "versionTexte", "v1"))
                ))
                .when().post("/api/v1/auth/inscription")
                .then()
                .statusCode(201)
                .cookie("noodo_refresh", notNullValue())
                .body("accessToken", notNullValue())
                .extract();

        String accessToken = inscriptionRes.path("accessToken");
        String refreshCookie = inscriptionRes.cookie("noodo_refresh");

        // Gestion des clients et fournisseurs (TI-01..05)
        String clientId = given()
                .header("Authorization", "Bearer " + accessToken)
                .contentType(ContentType.JSON)
                .body(Map.of("type", "CLIENT", "nom", "Aminata Traoré", "telephone", "70112233"))
                .when().post("/api/v1/tiers")
                .then().statusCode(201).body("soldeDu", equalTo(0))
                .extract().path("id");
        given().header("Authorization", "Bearer " + accessToken)
                .queryParam("type", "CLIENT")
                .when().get("/api/v1/tiers")
                .then().statusCode(200).body("", hasSize(1)).body("[0].id", equalTo(clientId));
        given().header("Authorization", "Bearer " + accessToken)
                .contentType(ContentType.JSON)
                .body(Map.of("nom", "Aminata T.", "telephone", "70112233", "adresse", "Ouagadougou"))
                .when().put("/api/v1/tiers/" + clientId)
                .then().statusCode(200).body("nom", equalTo("Aminata T."));
        given().header("Authorization", "Bearer " + accessToken)
                .when().post("/api/v1/tiers/" + clientId + "/archivage")
                .then().statusCode(200).body("archive", equalTo(true));
        given().header("Authorization", "Bearer " + accessToken)
                .when().get("/api/v1/tiers")
                .then().statusCode(200).body("", hasSize(0));
        given().header("Authorization", "Bearer " + accessToken)
                .when().post("/api/v1/tiers/" + clientId + "/restauration")
                .then().statusCode(200).body("archive", equalTo(false));

        // 2. Créer catégorie dépense (CAT-02)
        String catDepenseId = given()
                .header("Authorization", "Bearer " + accessToken)
                .contentType(ContentType.JSON)
                .body(Map.of("nom", "Marchandises", "type", "DEPENSE"))
                .when().post("/api/v1/categories")
                .then()
                .statusCode(201)
                .extract().path("id");

        // 3. Créer une dépense (OP-01) + rejeu idempotent
        UUID opId = UuidCreator.getTimeOrderedEpoch();
        String today = LocalDate.now().toString();
        String dateCible = LocalDate.now().plusDays(30).toString();
        given().header("Authorization", "Bearer " + accessToken)
                .contentType(ContentType.JSON)
                .body(Map.of("nom", "Cible décimale", "cible", 20000.5, "dateCible", dateCible))
                .when().post("/api/v1/noeuds")
                .then().statusCode(422);
        String noeudId = given().header("Authorization", "Bearer " + accessToken)
                .contentType(ContentType.JSON)
                .body(Map.of("nom", "Fonds équipement", "cible", 50000, "dateCible", dateCible))
                .when().post("/api/v1/noeuds")
                .then().statusCode(201).body("statut", equalTo("EN_COURS"))
                .body("epargne", equalTo(0))
                .extract().path("id");
        given().header("Authorization", "Bearer " + accessToken)
                .contentType(ContentType.JSON)
                .body(Map.of("nom", "Réserve urgence", "cible", 100000, "dateCible", dateCible))
                .when().post("/api/v1/noeuds")
                .then().statusCode(201);
        given().header("Authorization", "Bearer " + accessToken)
                .contentType(ContentType.JSON)
                .body(Map.of("nom", "Troisième réserve", "cible", 20000, "dateCible", dateCible))
                .when().post("/api/v1/noeuds")
                .then().statusCode(402).body("code", equalTo("LIMITE_OFFRE_ATTEINTE"));
        given().header("Authorization", "Bearer " + accessToken)
                .contentType(ContentType.JSON)
                .body(Map.of("montant", 20000.5, "moyen", "ESPECES", "dateVersement", today))
                .when().post("/api/v1/noeuds/" + noeudId + "/versements")
                .then().statusCode(422);
        for (int montant : List.of(20000, 30000)) {
            given().header("Authorization", "Bearer " + accessToken)
                    .contentType(ContentType.JSON)
                    .body(Map.of("montant", montant, "moyen", "ESPECES", "dateVersement", today))
                    .when().post("/api/v1/noeuds/" + noeudId + "/versements")
                    .then().statusCode(201);
        }
        given().header("Authorization", "Bearer " + accessToken)
                .when().get("/api/v1/noeuds")
                .then().statusCode(200).body("", hasSize(2))
                .body("find { it.id == '" + noeudId + "' }.epargne", equalTo(50000))
                .body("find { it.id == '" + noeudId + "' }.pct", equalTo(100))
                .body("find { it.id == '" + noeudId + "' }.statut", equalTo("ATTEINT"));
        given().header("Authorization", "Bearer " + accessToken)
                .when().get("/api/v1/noeuds/" + noeudId + "/versements")
                .then().statusCode(200).body("", hasSize(2));
        given().header("Authorization", "Bearer " + accessToken)
                .contentType(ContentType.JSON)
                .body(Map.of("nom", "Fonds équipement", "cible", 60000, "dateCible", dateCible))
                .when().put("/api/v1/noeuds/" + noeudId)
                .then().statusCode(200).body("statut", equalTo("EN_COURS"))
                .body("epargne", equalTo(50000));
        given().header("Authorization", "Bearer " + accessToken)
                .contentType(ContentType.JSON)
                .body(Map.of("montant", 10000, "moyen", "MOBILE_MONEY", "dateVersement", today))
                .when().post("/api/v1/noeuds/" + noeudId + "/versements")
                .then().statusCode(201);
        given().header("Authorization", "Bearer " + accessToken)
                .when().post("/api/v1/noeuds/" + noeudId + "/cloture")
                .then().statusCode(200).body("statut", equalTo("CLOS"));
        given().header("Authorization", "Bearer " + accessToken)
                .contentType(ContentType.JSON)
                .body(Map.of("montant", 1000, "moyen", "ESPECES", "dateVersement", today))
                .when().post("/api/v1/noeuds/" + noeudId + "/versements")
                .then().statusCode(409).body("code", equalTo("NOEUD_CLOS"));
        given().header("Authorization", "Bearer " + accessToken)
                .when().get("/api/v1/tableau-de-bord")
                .then().statusCode(200).body("resultatNet", equalTo(0));
        given().header("Authorization", "Bearer " + accessToken)
                .when().get("/api/v1/noeuds/" + noeudId + "/versements")
                .then().statusCode(200).body("", hasSize(3));

        Map<String, Object> opBody = Map.of(
                "id", opId.toString(),
                "type", "DEPENSE",
                "montant", 12000,
                "categorieId", catDepenseId,
                "moyen", "ESPECES",
                "dateOperation", today,
                "libelle", "Achat pagnes"
        );
        given().header("Authorization", "Bearer " + accessToken).contentType(ContentType.JSON).body(opBody)
                .when().post("/api/v1/operations").then().statusCode(201)
                .body("montant", equalTo(12000)).body("destination", equalTo("ACTIVITE"));
        given().header("Authorization", "Bearer " + accessToken).contentType(ContentType.JSON).body(opBody)
                .when().post("/api/v1/operations").then().statusCode(200).body("id", equalTo(opId.toString()));

        // 4. Vérifier dans la liste (OP-02)
        given().header("Authorization", "Bearer " + accessToken)
                .when().get("/api/v1/operations")
                .then().statusCode(200).body("contenu", hasSize(1));

        // 5. Correction par contrepassation (OP-05)
        given().header("Authorization", "Bearer " + accessToken).contentType(ContentType.JSON)
                .body(Map.of(
                        "type", "DEPENSE",
                        "montant", 15000,
                        "categorieId", catDepenseId,
                        "moyen", "ESPECES",
                        "dateOperation", today,
                        "libelle", "Achat pagnes corrigé",
                        "motif", "Erreur de saisie"
                ))
                .when().post("/api/v1/operations/" + opId + "/correction")
                .then()
                .statusCode(201)
                .body("annulation.estAnnulation", equalTo(true))
                .body("nouvelle.montant", equalTo(15000))
                .body("nouvelle.destination", equalTo("ACTIVITE"));

        // 6. Tableau de bord reflète uniquement la nouvelle opération confirmée (-15000)
        given().header("Authorization", "Bearer " + accessToken)
                .when().get("/api/v1/tableau-de-bord")
                .then().statusCode(200).body("resultatNet", equalTo(-15000));

        // 7. Synchro par lot idempotent (SY-01)
        UUID syncOpId = UuidCreator.getTimeOrderedEpoch();
        String lotKey = UuidCreator.getTimeOrderedEpoch().toString();
        Map<String, Object> lot = Map.of("operations", List.of(Map.of(
                "type", "OPERATION",
                "charge", Map.of(
                        "id", syncOpId.toString(),
                        "type", "DEPENSE",
                        "montant", 3000,
                        "categorieId", catDepenseId,
                        "moyen", "ESPECES",
                        "dateOperation", today,
                        "libelle", "Transport"
                )
        )));
        given().header("Authorization", "Bearer " + accessToken)
                .header("Idempotency-Key", lotKey)
                .contentType(ContentType.JSON).body(lot)
                .when().post("/api/v1/synchro/lots")
                .then().statusCode(200).body("resultats[0].resultat", equalTo("CREEE"));
        given().header("Authorization", "Bearer " + accessToken)
                .header("Idempotency-Key", lotKey)
                .contentType(ContentType.JSON).body(lot)
                .when().post("/api/v1/synchro/lots")
                .then().statusCode(200).body("resultats[0].resultat", equalTo("CREEE"));

        String cibleConflitId = given().header("Authorization", "Bearer " + accessToken)
                .contentType(ContentType.JSON)
                .body(Map.of(
                        "id", UuidCreator.getTimeOrderedEpoch().toString(),
                        "type", "DEPENSE",
                        "montant", 1000,
                        "categorieId", catDepenseId,
                        "moyen", "ESPECES",
                        "dateOperation", today,
                        "libelle", "Achat initial"
                ))
                .when().post("/api/v1/operations")
                .then().statusCode(201).extract().path("id");
        String versionServeurId = UuidCreator.getTimeOrderedEpoch().toString();
        given().header("Authorization", "Bearer " + accessToken)
                .contentType(ContentType.JSON)
                .body(Map.of(
                        "type", "DEPENSE",
                        "montant", 1200,
                        "categorieId", catDepenseId,
                        "moyen", "ESPECES",
                        "dateOperation", today,
                        "libelle", "Achat corrigé en ligne",
                        "motif", "Correction concurrente",
                        "nouvelleId", versionServeurId,
                        "versionBase", 1
                ))
                .when().post("/api/v1/operations/" + cibleConflitId + "/correction")
                .then().statusCode(201);

        String correctionLocaleId = UuidCreator.getTimeOrderedEpoch().toString();
        Map<String, Object> correctionLocale = Map.of("operations", List.of(Map.of(
                "type", "CORRECTION",
                "cibleId", cibleConflitId,
                "versionBase", 1,
                "charge", Map.of(
                        "type", "DEPENSE",
                        "montant", 1500,
                        "categorieId", catDepenseId,
                        "moyen", "ESPECES",
                        "dateOperation", today,
                        "libelle", "Achat corrigé hors ligne",
                        "motif", "Correction hors ligne",
                        "nouvelleId", correctionLocaleId
                )
        )));
        given().header("Authorization", "Bearer " + accessToken)
                .header("Idempotency-Key", UuidCreator.getTimeOrderedEpoch().toString())
                .contentType(ContentType.JSON).body(correctionLocale)
                .when().post("/api/v1/synchro/lots")
                .then().statusCode(200)
                .body("resultats[0].resultat", equalTo("CONFLIT"))
                .body("resultats[0].serveur.id", equalTo(versionServeurId))
                .body("resultats[0].serveur.montant", equalTo(1200));

        String correctionResolueId = UuidCreator.getTimeOrderedEpoch().toString();
        Map<String, Object> correctionResolue = Map.of("operations", List.of(Map.of(
                "type", "CORRECTION",
                "cibleId", versionServeurId,
                "versionBase", 1,
                "charge", Map.of(
                        "type", "DEPENSE",
                        "montant", 1500,
                        "categorieId", catDepenseId,
                        "moyen", "ESPECES",
                        "dateOperation", today,
                        "libelle", "Achat corrigé hors ligne",
                        "motif", "Version locale choisie",
                        "nouvelleId", correctionResolueId
                )
        )));
        given().header("Authorization", "Bearer " + accessToken)
                .header("Idempotency-Key", UuidCreator.getTimeOrderedEpoch().toString())
                .contentType(ContentType.JSON).body(correctionResolue)
                .when().post("/api/v1/synchro/lots")
                .then().statusCode(200)
                .body("resultats[0].resultat", equalTo("CREEE"))
                .body("resultats[0].serveur.id", equalTo(correctionResolueId));

        // 8. Facture client, règlements partiels et correction par contrepassation (FA-01..10)
        String categorieRecetteId = given().header("Authorization", "Bearer " + accessToken)
                .queryParam("type", "RECETTE")
                .when().get("/api/v1/categories")
                .then().statusCode(200).extract().path("[0].id");
        String factureId = given().header("Authorization", "Bearer " + accessToken)
                .contentType(ContentType.JSON)
                .body(Map.of(
                        "sens", "VENTE",
                        "numero", "E2E-F-001",
                        "tiersId", clientId,
                        "dateEmission", today,
                        "dateEcheance", LocalDate.now().plusDays(15).toString(),
                        "lignes", List.of(Map.of("libelle", "Repas", "quantite", 2, "prixUnitaire", 5000))
                ))
                .when().post("/api/v1/factures")
                .then().statusCode(201).body("total", equalTo(10000))
                .body("reste", equalTo(10000)).body("etat", equalTo("A_PAYER"))
                .extract().path("id");
        given().header("Authorization", "Bearer " + accessToken)
                .queryParam("sens", "VENTE").queryParam("tiersId", clientId)
                .when().get("/api/v1/factures")
                .then().statusCode(200).body("", hasSize(1)).body("[0].id", equalTo(factureId));
        given().header("Authorization", "Bearer " + accessToken)
                .when().get("/api/v1/factures/" + factureId)
                .then().statusCode(200).body("numero", equalTo("E2E-F-001"))
                .body("lignes[0].prixUnitaire", equalTo(5000));
        String factureAnnuleeId = given().header("Authorization", "Bearer " + accessToken)
                .contentType(ContentType.JSON)
                .body(Map.of(
                        "sens", "VENTE",
                        "numero", "E2E-F-002",
                        "tiersId", clientId,
                        "dateEmission", today,
                        "dateEcheance", LocalDate.now().plusDays(15).toString(),
                        "lignes", List.of(Map.of("libelle", "Dessert", "quantite", 1, "prixUnitaire", 2500))
                ))
                .when().post("/api/v1/factures")
                .then().statusCode(201).extract().path("id");
        given().header("Authorization", "Bearer " + accessToken)
                .when().post("/api/v1/factures/" + factureAnnuleeId + "/annulation")
                .then().statusCode(200).body("etat", equalTo("ANNULEE"));
        String reglementId = given().header("Authorization", "Bearer " + accessToken)
                .contentType(ContentType.JSON)
                .body(Map.of("montant", 4000, "categorieId", categorieRecetteId,
                        "moyen", "ESPECES", "dateReglement", today))
                .when().post("/api/v1/factures/" + factureId + "/reglements")
                .then().statusCode(201).body("regle", equalTo(4000))
                .body("reste", equalTo(6000)).body("etat", equalTo("PARTIELLEMENT_PAYEE"))
                .extract().path("reglements[0].id");
        given().header("Authorization", "Bearer " + accessToken)
                .contentType(ContentType.JSON)
                .body(Map.of("montant", 6001, "categorieId", categorieRecetteId,
                        "moyen", "ESPECES", "dateReglement", today))
                .when().post("/api/v1/factures/" + factureId + "/reglements")
                .then().statusCode(422).body("code", equalTo("REGLEMENT_SUPERIEUR_AU_RESTE"));
        given().header("Authorization", "Bearer " + accessToken)
                .contentType(ContentType.JSON)
                .body(Map.of("motif", "Montant saisi incorrect"))
                .when().post("/api/v1/factures/" + factureId + "/reglements/" + reglementId + "/annulation")
                .then().statusCode(200).body("regle", equalTo(0))
                .body("reste", equalTo(10000)).body("reglements[0].annule", equalTo(true));
        given().header("Authorization", "Bearer " + accessToken)
                .contentType(ContentType.JSON)
                .body(Map.of("montant", 10000, "categorieId", categorieRecetteId,
                        "moyen", "ESPECES", "dateReglement", today))
                .when().post("/api/v1/factures/" + factureId + "/reglements")
                .then().statusCode(201).body("regle", equalTo(10000))
                .body("reste", equalTo(0)).body("etat", equalTo("SOLDEE"));
        given().header("Authorization", "Bearer " + accessToken)
                .when().post("/api/v1/factures/" + factureId + "/annulation")
                .then().statusCode(409).body("code", equalTo("FACTURE_AVEC_REGLEMENT"));

        String periodeBudget = today.substring(0, 7);
        given().header("Authorization", "Bearer " + accessToken)
                .queryParam("periode", periodeBudget)
                .when().get("/api/v1/budgets")
                .then().statusCode(403).body("code", equalTo("PREMIUM_REQUIS"));
        UUID compteId = jdbc.queryForObject(
                "SELECT compte_id FROM utilisateur WHERE telephone = ?", UUID.class, tel);
        String dateRapport = LocalDate.now().minusDays(1).toString();
        String periodeRapport = dateRapport.substring(0, 7);
        String operationFoyerDepenseId = null;
        List<Map<String, Object>> operationsRapport = List.of(
                Map.<String, Object>of("type", "DEPENSE", "destination", "ACTIVITE", "montant", 7000,
                        "categorieId", catDepenseId, "libelle", "Achat activité"),
                Map.<String, Object>of("type", "DEPENSE", "destination", "FOYER", "montant", 2500,
                        "categorieId", catDepenseId, "libelle", "Dépense foyer"),
                Map.<String, Object>of("type", "RECETTE", "destination", "FOYER", "montant", 3000,
                        "categorieId", categorieRecetteId, "libelle", "Entrée foyer")
        );
        for (Map<String, Object> operationRapport : operationsRapport) {
            Map<String, Object> charge = new java.util.HashMap<>(operationRapport);
            String operationId = UuidCreator.getTimeOrderedEpoch().toString();
            charge.put("id", operationId);
            charge.put("moyen", "ESPECES");
            charge.put("dateOperation", dateRapport);
            if ("FOYER".equals(operationRapport.get("destination"))
                    && "DEPENSE".equals(operationRapport.get("type"))) {
                operationFoyerDepenseId = operationId;
            }
            given().header("Authorization", "Bearer " + accessToken)
                    .contentType(ContentType.JSON).body(charge)
                    .when().post("/api/v1/operations")
                    .then().statusCode(201);
        }
        given().header("Authorization", "Bearer " + accessToken)
                .contentType(ContentType.JSON)
                .body(Map.of("type", "DEPENSE", "montant", 2500, "categorieId", catDepenseId,
                        "moyen", "ESPECES", "dateOperation", dateRapport,
                        "libelle", "Dépense foyer corrigée", "motif", "Montant vérifié"))
                .when().post("/api/v1/operations/" + operationFoyerDepenseId + "/correction")
                .then().statusCode(201).body("nouvelle.destination", equalTo("FOYER"));
        given().header("Authorization", "Bearer " + accessToken)
                .queryParam("date", dateRapport).queryParam("destination", "FOYER")
                .when().get("/api/v1/rapports/journalier")
                .then().statusCode(200)
                .body("recettes", equalTo(3000)).body("depenses", equalTo(2500))
                .body("resultatNet", equalTo(500)).body("nombreOperations", equalTo(2))
                .body("fuseau", equalTo("Africa/Ouagadougou"));
        given().header("Authorization", "Bearer " + accessToken)
                .queryParam("date", dateRapport)
                .when().get("/api/v1/rapports/soir")
                .then().statusCode(200).body("destination", equalTo("FOYER"))
                .body("resultatNet", equalTo(500));
        given().header("Authorization", "Bearer " + accessToken)
                .queryParam("date", dateRapport)
                .when().get("/api/v1/rapports/journalier")
                .then().statusCode(200).body("recettes", equalTo(3000))
                .body("depenses", equalTo(9500)).body("resultatNet", equalTo(-6500));
        given().header("Authorization", "Bearer " + accessToken)
                .queryParam("date", dateRapport)
                .when().get("/api/v1/rapports/detaille/semaine")
                .then().statusCode(403).body("code", equalTo("PREMIUM_REQUIS"));
        given().header("Authorization", "Bearer " + accessToken)
                .queryParam("periode", periodeRapport).queryParam("destination", "FOYER")
                .when().get("/api/v1/rapports/mensuel")
                .then().statusCode(200).body("recettes", equalTo(3000))
                .body("depenses", equalTo(2500)).body("resultatNet", equalTo(500));
        jdbc.update("UPDATE compte SET offre = 'PREMIUM' WHERE id = ?", compteId);
        given().header("Authorization", "Bearer " + accessToken)
                .queryParam("date", dateRapport).queryParam("destination", "FOYER")
                .when().get("/api/v1/rapports/detaille/jour")
                .then().statusCode(200).body("resume.resultatNet", equalTo(500))
                .body("categories", hasSize(2));
        given().header("Authorization", "Bearer " + accessToken)
                .queryParam("periode", periodeRapport).queryParam("destination", "FOYER")
                .when().get("/api/v1/rapports/detaille/mois")
                .then().statusCode(200).body("resume.resultatNet", equalTo(500))
                .body("categories", hasSize(2));
        given().header("Authorization", "Bearer " + accessToken)
                .queryParam("date", dateRapport).queryParam("destination", "FOYER")
                .when().get("/api/v1/rapports/detaille/semaine")
                .then().statusCode(200).body("resume.resultatNet", equalTo(500))
                .body("resume.destination", equalTo("FOYER"))
                .body("categories", hasSize(2));
        given().header("Authorization", "Bearer " + accessToken)
                .queryParam("periode", periodeRapport)
                .when().get("/api/v1/rapports/foyer/mensuel")
                .then().statusCode(200).body("resume.resultatNet", equalTo(500))
                .body("resume.destination", equalTo("FOYER"))
                .body("comparaison.resultatNet", equalTo(0));
        for (int objectif = 1; objectif <= 3; objectif++) {
            given().header("Authorization", "Bearer " + accessToken)
                    .contentType(ContentType.JSON)
                    .body(Map.of("nom", "Objectif Premium " + objectif, "cible", 300000, "dateCible", dateCible))
                    .when().post("/api/v1/noeuds")
                    .then().statusCode(201);
        }
        given().header("Authorization", "Bearer " + accessToken)
                .when().get("/api/v1/noeuds")
                .then().statusCode(200).body("", hasSize(5));

        String categorieBudgetId = given().header("Authorization", "Bearer " + accessToken)
                .contentType(ContentType.JSON)
                .body(Map.of("nom", "Budget integration", "type", "DEPENSE"))
                .when().post("/api/v1/categories")
                .then().statusCode(201).extract().path("id");
        String budgetId = given().header("Authorization", "Bearer " + accessToken)
                .contentType(ContentType.JSON)
                .body(Map.of("categorieId", categorieBudgetId, "periode", periodeBudget, "plafond", 25000, "seuilPct", 80))
                .when().post("/api/v1/budgets")
                .then().statusCode(201).body("seuilPct", equalTo(80))
                .body("consomme", equalTo(0))
                .extract().path("id");
        given().header("Authorization", "Bearer " + accessToken)
                .contentType(ContentType.JSON)
                .body(Map.of("categorieId", categorieBudgetId, "periode", periodeBudget, "plafond", 25000, "seuilPct", 80))
                .when().post("/api/v1/budgets")
                .then().statusCode(409).body("code", equalTo("BUDGET_EXISTANT"));

        for (int montant : List.of(20000, 5000, 1000)) {
            Map<String, Object> operationBudget = Map.of(
                    "id", UuidCreator.getTimeOrderedEpoch().toString(),
                    "type", "DEPENSE",
                    "montant", montant,
                    "categorieId", categorieBudgetId,
                    "moyen", "ESPECES",
                    "dateOperation", today,
                    "libelle", "Dépense budget"
            );
            given().header("Authorization", "Bearer " + accessToken)
                    .contentType(ContentType.JSON).body(operationBudget)
                    .when().post("/api/v1/operations")
                    .then().statusCode(201);
        }
        var notifications = given().header("Authorization", "Bearer " + accessToken)
                .queryParam("nonLuesSeules", true)
                .when().get("/api/v1/notifications")
                .then().statusCode(200).body("", hasSize(2))
                .body("type", containsInAnyOrder("BUDGET_SEUIL", "BUDGET_100"))
                .extract();
        String notificationId = notifications.path("[0].id");
        given().header("Authorization", "Bearer " + accessToken)
                .when().post("/api/v1/notifications/" + notificationId + "/lecture")
                .then().statusCode(200).body("lue", equalTo(true));
        given().header("Authorization", "Bearer " + accessToken)
                .queryParam("nonLuesSeules", true)
                .when().get("/api/v1/notifications")
                .then().statusCode(200).body("", hasSize(1));
        given().header("Authorization", "Bearer " + accessToken)
                .when().get("/api/v1/tableau-de-bord")
                .then().statusCode(200).body("nbNotificationsNonLues", equalTo(1));
        String fournisseurId = given().header("Authorization", "Bearer " + accessToken)
                .contentType(ContentType.JSON)
                .body(Map.of("type", "FOURNISSEUR", "nom", "Fournisseur budget"))
                .when().post("/api/v1/tiers")
                .then().statusCode(201).extract().path("id");
        String factureAchatId = given().header("Authorization", "Bearer " + accessToken)
                .contentType(ContentType.JSON)
                .body(Map.of(
                        "sens", "ACHAT",
                        "numero", "E2E-A-BUDGET-001",
                        "tiersId", fournisseurId,
                        "dateEmission", today,
                        "dateEcheance", today,
                        "lignes", List.of(Map.of("libelle", "Fourniture", "quantite", 1, "prixUnitaire", 1000))
                ))
                .when().post("/api/v1/factures")
                .then().statusCode(201).extract().path("id");
        given().header("Authorization", "Bearer " + accessToken)
                .contentType(ContentType.JSON)
                .body(Map.of("montant", 1000, "categorieId", categorieBudgetId,
                        "moyen", "ESPECES", "dateReglement", today))
                .when().post("/api/v1/factures/" + factureAchatId + "/reglements")
                .then().statusCode(201);
        given().header("Authorization", "Bearer " + accessToken)
                .queryParam("periode", periodeBudget)
                .when().get("/api/v1/budgets")
                .then().statusCode(200).body("[0].consomme", equalTo(27000));
        given().header("Authorization", "Bearer " + accessToken)
                .contentType(ContentType.JSON)
                .body(Map.of("plafond", 30000, "seuilPct", 70))
                .when().put("/api/v1/budgets/" + budgetId)
                .then().statusCode(200).body("plafond", equalTo(30000))
                .body("seuilPct", equalTo(70));
        given().header("Authorization", "Bearer " + accessToken)
                .when().delete("/api/v1/budgets/" + budgetId)
                .then().statusCode(204);

        // 8. Refresh rotation + détection de réutilisation (AUTH-03)
        var refreshRes = given().cookie("noodo_refresh", refreshCookie)
                .when().post("/api/v1/auth/rafraichir")
                .then().statusCode(200).body("accessToken", notNullValue()).extract();
        String newAccess = refreshRes.path("accessToken");
        String newCookie = refreshRes.cookie("noodo_refresh");

        given().cookie("noodo_refresh", refreshCookie)
                .when().post("/api/v1/auth/rafraichir")
                .then().statusCode(401).body("code", equalTo("JETON_REUTILISE"));

        // 9. Déconnexion (AUTH-04)
        given().header("Authorization", "Bearer " + newAccess)
                .cookie("noodo_refresh", newCookie)
                .when().post("/api/v1/auth/deconnexion")
                .then().statusCode(204);
    }
}
