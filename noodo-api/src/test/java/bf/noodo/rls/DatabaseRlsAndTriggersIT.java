package bf.noodo.rls;

import bf.noodo.config.BasePostgresIT;
import com.github.f4b6a3.uuid.UuidCreator;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.support.TransactionTemplate;

import java.sql.DriverManager;
import java.sql.SQLException;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Tests d'isolation RLS, triggers d'immuabilité, vues et privilèges (partie 9.8).
 */
class DatabaseRlsAndTriggersIT extends BasePostgresIT {

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private TransactionTemplate tx;

    @Test
    void tRlsIsolationCompleteEntreComptesEtSansContexte() throws SQLException {
        UUID compteA = UuidCreator.getTimeOrderedEpoch();
        UUID compteB = UuidCreator.getTimeOrderedEpoch();
        UUID userA = UuidCreator.getTimeOrderedEpoch();
        UUID catA = UuidCreator.getTimeOrderedEpoch();
        UUID tiersA = UuidCreator.getTimeOrderedEpoch();
        UUID opA = UuidCreator.getTimeOrderedEpoch();
        UUID factureA = UuidCreator.getTimeOrderedEpoch();
        UUID noeudA = UuidCreator.getTimeOrderedEpoch();
        UUID tontineA = UuidCreator.getTimeOrderedEpoch();
        UUID budgetA = UuidCreator.getTimeOrderedEpoch();
        UUID defiA = UuidCreator.getTimeOrderedEpoch();
        UUID aboA = UuidCreator.getTimeOrderedEpoch();
        UUID lotA = UuidCreator.getTimeOrderedEpoch();
        UUID uniteA = UuidCreator.getTimeOrderedEpoch();

        try (var ownerConn = DriverManager.getConnection(POSTGRES.getJdbcUrl(), "noodo_migration", "dev")) {
            ownerConn.setAutoCommit(false);
            try (var st = ownerConn.createStatement()) {
                st.execute("INSERT INTO compte(id, type, nom_commerce) VALUES ('" + compteA + "', 'UTILISATRICE', 'Awa Boutique'), ('" + compteB + "', 'UTILISATRICE', 'Bintou Couture')");
                st.execute("INSERT INTO utilisateur(id, compte_id, role, nom, telephone, mdp_hash) VALUES ('" + userA + "', '" + compteA + "', 'PROPRIETAIRE', 'Awa', '+22670000001', 'hash')");
                st.execute("SELECT set_config('noodo.compte_id', '" + compteA + "', true)");
                st.execute("INSERT INTO consentement(id, compte_id, utilisateur_id, type, accepte, version_texte) VALUES ('" + UuidCreator.getTimeOrderedEpoch() + "', '" + compteA + "', '" + userA + "', 'TRAITEMENT', true, 'v1')");
                st.execute("INSERT INTO categorie(id, compte_id, nom, type) VALUES ('" + catA + "', '" + compteA + "', 'Pagnes', 'RECETTE')");
                st.execute("INSERT INTO unite(id, compte_id, libelle) VALUES ('" + uniteA + "', '" + compteA + "', 'calebasse')");
                st.execute("INSERT INTO tiers(id, compte_id, type, nom) VALUES ('" + tiersA + "', '" + compteA + "', 'CLIENT', 'Mariam')");
                st.execute("INSERT INTO operation(id, compte_id, type, montant, categorie_id, moyen, date_operation, saisi_par) VALUES ('" + opA + "', '" + compteA + "', 'RECETTE', 15000, '" + catA + "', 'ESPECES', '2026-12-01', '" + userA + "')");
                st.execute("INSERT INTO operation_historique(compte_id, operation_id, evenement, acteur_id) VALUES ('" + compteA + "', '" + opA + "', 'CREEE', '" + userA + "')");
                st.execute("INSERT INTO facture(id, compte_id, sens, numero, tiers_id, date_emission, date_echeance, total, lignes, cree_par) VALUES ('" + factureA + "', '" + compteA + "', 'VENTE', 'F-2026-0001', '" + tiersA + "', '2026-12-01', '2026-12-10', 10000, '[{\"libelle\":\"Riz\",\"quantite\":1,\"prix_unitaire\":10000}]'::jsonb, '" + userA + "')");
                st.execute("INSERT INTO budget(id, compte_id, categorie_id, periode, plafond) VALUES ('" + budgetA + "', '" + compteA + "', '" + catA + "', '2026-12', 50000)");
                st.execute("INSERT INTO defi(id, compte_id, type, cible, semaine_debut) VALUES ('" + defiA + "', '" + compteA + "', 'VENTES_MIN', 100000, '2026-11-30')");
                st.execute("INSERT INTO noeud(id, compte_id, nom, cible, date_cible) VALUES ('" + noeudA + "', '" + compteA + "', 'Boutique', 200000, '2027-06-01')");
                st.execute("INSERT INTO tontine(id, compte_id, nom, montant_cotisation, frequence, nb_membres, mon_rang, date_debut) VALUES ('" + tontineA + "', '" + compteA + "', 'Tontine Marche', 5000, 'HEBDOMADAIRE', 10, 3, '2026-12-01')");
                st.execute("INSERT INTO abonnement(id, compte_id, statut) VALUES ('" + aboA + "', '" + compteA + "', 'EN_ATTENTE')");
                st.execute("INSERT INTO lot_synchro(id, compte_id, cle_idempotence, nb_operations, resultat) VALUES ('" + lotA + "', '" + compteA + "', 'cle-1', 1, '[]'::jsonb)");
            }
            ownerConn.commit();
        }

        List<String> tablesRls = List.of(
                "consentement", "categorie", "tiers", "operation", "operation_historique",
                "facture", "budget", "defi", "noeud", "tontine", "abonnement", "lot_synchro"
        );

        // T-RLS-*-3 : lecture sans contexte -> 0 ligne
        tx.executeWithoutResult(status -> {
            for (String table : tablesRls) {
                Integer count = jdbc.queryForObject("SELECT count(*) FROM " + table, Integer.class);
                assertThat(count).as("Sans contexte, %s doit retourner 0 ligne", table).isZero();
            }
            // unite globale visible (compte_id IS NULL), unite du compte A invisible
            Integer unitesPrivees = jdbc.queryForObject("SELECT count(*) FROM unite WHERE compte_id IS NOT NULL", Integer.class);
            assertThat(unitesPrivees).isZero();
        });

        // T-RLS-*-1 : lecture sous contexte B -> 0 ligne du compte A
        tx.executeWithoutResult(status -> {
            jdbc.queryForObject("SELECT set_config('noodo.compte_id', ?, true)", String.class, compteB.toString());
            for (String table : tablesRls) {
                Integer count = jdbc.queryForObject("SELECT count(*) FROM " + table + " WHERE compte_id = ?", Integer.class, compteA);
                assertThat(count).as("Sous contexte B, %s ne doit exposer aucune ligne de A", table).isZero();
            }
            Integer uniteCompteA = jdbc.queryForObject("SELECT count(*) FROM unite WHERE compte_id = ?", Integer.class, compteA);
            assertThat(uniteCompteA).isZero();
        });

        // T-RLS-*-2 : écriture pour A sous contexte B -> refus RLS
        assertThatThrownBy(() -> tx.executeWithoutResult(status -> {
            jdbc.queryForObject("SELECT set_config('noodo.compte_id', ?, true)", String.class, compteB.toString());
            jdbc.update("INSERT INTO tiers(id, compte_id, type, nom) VALUES (?, ?, 'CLIENT', 'Intrusion')",
                    UuidCreator.getTimeOrderedEpoch(), compteA);
        })).isInstanceOf(DataAccessException.class);

        // Lecture sous contexte A -> voit ses lignes
        tx.executeWithoutResult(status -> {
            jdbc.queryForObject("SELECT set_config('noodo.compte_id', ?, true)", String.class, compteA.toString());
            Integer count = jdbc.queryForObject("SELECT count(*) FROM operation", Integer.class);
            assertThat(count).isEqualTo(1);
        });
    }

    @Test
    void tDbTriggersImmuabiliteFactureReglementEtAppendOnly() {
        UUID compte = UuidCreator.getTimeOrderedEpoch();
        UUID user = UuidCreator.getTimeOrderedEpoch();
        UUID catRec = UuidCreator.getTimeOrderedEpoch();
        UUID catDep = UuidCreator.getTimeOrderedEpoch();
        UUID tiers = UuidCreator.getTimeOrderedEpoch();
        UUID op1 = UuidCreator.getTimeOrderedEpoch();
        UUID op2 = UuidCreator.getTimeOrderedEpoch();
        UUID facture = UuidCreator.getTimeOrderedEpoch();

        tx.executeWithoutResult(status -> {
            jdbc.update("INSERT INTO compte(id, type, nom_commerce) VALUES (?, 'UTILISATRICE', 'Test Boutique')", compte);
            jdbc.update("INSERT INTO utilisateur(id, compte_id, role, nom, telephone, mdp_hash) VALUES (?, ?, 'PROPRIETAIRE', 'Kadi', '+22670000002', 'hash')", user, compte);
            jdbc.queryForObject("SELECT set_config('noodo.compte_id', ?, true)", String.class, compte.toString());
            jdbc.update("INSERT INTO categorie(id, compte_id, nom, type) VALUES (?, ?, 'Ventes', 'RECETTE')", catRec, compte);
            jdbc.update("INSERT INTO categorie(id, compte_id, nom, type) VALUES (?, ?, 'Transport', 'DEPENSE')", catDep, compte);
            jdbc.update("INSERT INTO tiers(id, compte_id, type, nom) VALUES (?, ?, 'CLIENT', 'Sali')", tiers, compte);
            jdbc.update("INSERT INTO operation(id, compte_id, type, montant, categorie_id, moyen, date_operation, saisi_par) VALUES (?, ?, 'RECETTE', 25000, ?, 'ESPECES', ?, ?)",
                    op1, compte, catRec, LocalDate.of(2026, 12, 1), user);
            jdbc.update("INSERT INTO operation(id, compte_id, type, montant, categorie_id, moyen, date_operation, saisi_par) VALUES (?, ?, 'DEPENSE', 8000, ?, 'ESPECES', ?, ?)",
                    op2, compte, catDep, LocalDate.of(2026, 12, 1), user);
            jdbc.update("INSERT INTO operation_historique(compte_id, operation_id, evenement, acteur_id) VALUES (?, ?, 'CREEE', ?)",
                    compte, op1, user);
        });

        // T-DB-V-2 : résultat mensuel = 25000 - 8000 = 17000
        tx.executeWithoutResult(status -> {
            jdbc.queryForObject("SELECT set_config('noodo.compte_id', ?, true)", String.class, compte.toString());
            Long net = jdbc.queryForObject("SELECT resultat_net FROM v_resultat_mensuel WHERE compte_id = ? AND periode = '2026-12'", Long.class, compte);
            assertThat(net).isEqualTo(17000L);
        });

        // T-DB-OP-1 : UPDATE montant refusé (OPERATION_IMMUABLE)
        assertThatThrownBy(() -> tx.executeWithoutResult(status -> {
            jdbc.queryForObject("SELECT set_config('noodo.compte_id', ?, true)", String.class, compte.toString());
            jdbc.update("UPDATE operation SET montant = 999 WHERE id = ?", op1);
        })).hasMessageContaining("OPERATION_IMMUABLE");

        // T-DB-OP-2 & T-DB-R-1 : DELETE sur operation refusé (privilège révoqué ou trigger)
        assertThatThrownBy(() -> tx.executeWithoutResult(status -> {
            jdbc.queryForObject("SELECT set_config('noodo.compte_id', ?, true)", String.class, compte.toString());
            jdbc.update("DELETE FROM operation WHERE id = ?", op1);
        })).isInstanceOf(DataAccessException.class);

        // T-AO-operation_historique-1 : UPDATE sur append-only refusé
        assertThatThrownBy(() -> tx.executeWithoutResult(status -> {
            jdbc.queryForObject("SELECT set_config('noodo.compte_id', ?, true)", String.class, compte.toString());
            jdbc.update("UPDATE operation_historique SET evenement = 'ANNULEE' WHERE operation_id = ?", op1);
        })).isInstanceOf(DataAccessException.class);

        // T-DB-FA-1 : total incohérent refusé
        assertThatThrownBy(() -> tx.executeWithoutResult(status -> {
            jdbc.queryForObject("SELECT set_config('noodo.compte_id', ?, true)", String.class, compte.toString());
            jdbc.update("INSERT INTO facture(id, compte_id, sens, numero, tiers_id, date_emission, date_echeance, total, lignes, cree_par) VALUES (?, ?, 'VENTE', 'F-2026-0001', ?, '2026-12-01', '2026-12-05', 9999, '[{\"libelle\":\"Sac\",\"quantite\":1,\"prix_unitaire\":12000}]'::jsonb, ?)",
                    facture, compte, tiers, user);
        })).hasMessageContaining("FACTURE_TOTAL_INCOHERENT");

        // T-DB-FA-2 & T-DB-RG-1 : numérotation + règlement > reste refusé
        tx.executeWithoutResult(status -> {
            jdbc.queryForObject("SELECT set_config('noodo.compte_id', ?, true)", String.class, compte.toString());
            String num = jdbc.queryForObject("SELECT prochain_numero_facture(?)", String.class, compte);
            assertThat(num).matches("F-\\d{4}-0001");
            jdbc.update("INSERT INTO facture(id, compte_id, sens, numero, tiers_id, date_emission, date_echeance, total, lignes, cree_par) VALUES (?, ?, 'VENTE', ?, ?, '2026-12-01', '2026-12-02', 12000, '[{\"libelle\":\"Sac\",\"quantite\":1,\"prix_unitaire\":12000}]'::jsonb, ?)",
                    facture, compte, num, tiers, user);
            jdbc.update("INSERT INTO reglement(id, compte_id, facture_id, montant, moyen, date_reglement, operation_id) VALUES (?, ?, ?, 5000, 'ESPECES', '2026-12-03', ?)",
                    UuidCreator.getTimeOrderedEpoch(), compte, facture, op1);
        });

        assertThatThrownBy(() -> tx.executeWithoutResult(status -> {
            jdbc.queryForObject("SELECT set_config('noodo.compte_id', ?, true)", String.class, compte.toString());
            jdbc.update("INSERT INTO reglement(id, compte_id, facture_id, montant, moyen, date_reglement, operation_id) VALUES (?, ?, ?, 9000, 'ESPECES', '2026-12-03', ?)",
                    UuidCreator.getTimeOrderedEpoch(), compte, facture, op1);
        })).hasMessageContaining("REGLEMENT_SUPERIEUR_AU_RESTE");
    }
}
