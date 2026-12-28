package bf.noodo.commun;

import bf.noodo.commun.erreur.ApiException;
import bf.noodo.commun.erreur.CodeErreur;
import bf.noodo.commun.idempotence.IdempotenceService;
import bf.noodo.commun.offre.OffreGuard;
import bf.noodo.config.BasePostgresIT;
import com.github.f4b6a3.uuid.UuidCreator;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Tests d'integration de l'idempotence des creations et des restrictions d'offre.
 */
class IdempotenceEtOffreIT extends BasePostgresIT {

    @Autowired
    private OffreGuard offreGuard;

    @Autowired
    private IdempotenceService idempotenceService;

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private TransactionTemplate tx;

    @Test
    void offreGuardRefuseFonctionsPremiumEtLimitesGratuites() {
        UUID compteGratuit = UuidCreator.getTimeOrderedEpoch();
        UUID userId = UuidCreator.getTimeOrderedEpoch();

        tx.executeWithoutResult(status -> {
            jdbc.update("INSERT INTO compte(id, type, nom_commerce, offre) VALUES (?, 'UTILISATRICE', 'Gratuit', 'GRATUIT')", compteGratuit);
            jdbc.update("INSERT INTO utilisateur(id, compte_id, role, nom, telephone, mdp_hash) VALUES (?, ?, 'PROPRIETAIRE', 'Mariam', '+22670000010', 'hash')", userId, compteGratuit);
            jdbc.queryForObject("SELECT set_config('noodo.compte_id', ?, true)", String.class, compteGratuit.toString());
            jdbc.update("INSERT INTO noeud(id, compte_id, nom, cible, date_cible) VALUES (?, ?, 'N1', 10000, '2027-01-01')", UuidCreator.getTimeOrderedEpoch(), compteGratuit);
            jdbc.update("INSERT INTO noeud(id, compte_id, nom, cible, date_cible) VALUES (?, ?, 'N2', 20000, '2027-01-01')", UuidCreator.getTimeOrderedEpoch(), compteGratuit);
        });

        assertThatThrownBy(() -> tx.executeWithoutResult(s -> {
            jdbc.queryForObject("SELECT set_config('noodo.compte_id', ?, true)", String.class, compteGratuit.toString());
            offreGuard.verifier(compteGratuit, "BUDGET_PLAFOND");
        })).isInstanceOf(bf.noodo.commun.erreur.PremiumRequisException.class)
                .satisfies(e -> assertThat(((bf.noodo.commun.erreur.NoodoException) e).code()).isEqualTo(CodeErreur.PREMIUM_REQUIS));

        assertThatThrownBy(() -> tx.executeWithoutResult(s -> {
            jdbc.queryForObject("SELECT set_config('noodo.compte_id', ?, true)", String.class, compteGratuit.toString());
            offreGuard.verifier(compteGratuit, "NOEUD");
        })).isInstanceOf(bf.noodo.commun.erreur.NoodoException.class)
                .satisfies(e -> assertThat(((bf.noodo.commun.erreur.NoodoException) e).code()).isEqualTo(CodeErreur.LIMITE_OFFRE_ATTEINTE));
    }

    @Test
    void alg15RejoueEtDetecteConflitIdempotence() {
        UUID compteId = UuidCreator.getTimeOrderedEpoch();
        String cle = UuidCreator.getTimeOrderedEpoch().toString();

        tx.executeWithoutResult(s ->
                jdbc.update("INSERT INTO compte(id, type, nom_commerce) VALUES (?, 'UTILISATRICE', 'Idem')", compteId));

        tx.executeWithoutResult(s -> {
            jdbc.queryForObject("SELECT set_config('noodo.compte_id', ?, true)", String.class, compteId.toString());
            var r1 = idempotenceService.executer(cle, compteId, "{\"a\":1}", () -> new IdempotenceService.ReponseStockee(201, "{\"ok\":true}"));
            assertThat(r1.statutHttp()).isEqualTo(201);
        });

        tx.executeWithoutResult(s -> {
            jdbc.queryForObject("SELECT set_config('noodo.compte_id', ?, true)", String.class, compteId.toString());
            var r2 = idempotenceService.executer(cle, compteId, "{\"a\":1}", () -> {
                throw new AssertionError("Ne doit pas réexécuter");
            });
            assertThat(r2.statutHttp()).isEqualTo(201);
            assertThat(r2.reponseJson()).isEqualTo("{\"ok\": true}");
        });

        assertThatThrownBy(() -> tx.executeWithoutResult(s -> {
            jdbc.queryForObject("SELECT set_config('noodo.compte_id', ?, true)", String.class, compteId.toString());
            idempotenceService.executer(cle, compteId, "{\"a\":2}", () -> new IdempotenceService.ReponseStockee(201, "{}"));
        })).isInstanceOf(ApiException.class)
                .satisfies(e -> assertThat(((ApiException) e).code()).isEqualTo(CodeErreur.IDEMPOTENCE_CONFLIT));
    }
}
