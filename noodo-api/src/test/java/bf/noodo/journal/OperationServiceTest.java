package bf.noodo.journal;

import bf.noodo.api.dto.OperationCreation;
import bf.noodo.commun.audit.AuditService;
import bf.noodo.commun.erreur.CodeErreur;
import bf.noodo.commun.erreur.RegleMetierException;
import bf.noodo.commun.securite.CurrentUser;
import bf.noodo.commun.securite.NoodoProperties;
import bf.noodo.commun.temps.HorlogeMetier;
import bf.noodo.commun.parametre.ReglageGlobalService;
import bf.noodo.budget.service.BudgetEvaluator;
import bf.noodo.journal.depot.OperationRepository;
import bf.noodo.journal.service.OperationService;
import bf.noodo.referentiel.depot.CategorieRepository;
import bf.noodo.referentiel.domaine.CategorieEntity;
import com.github.f4b6a3.uuid.UuidCreator;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.jdbc.core.JdbcTemplate;

import java.time.Instant;
import java.time.Duration;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.when;

/**
 * Tests unitaires du service des operations (validation, idempotence, corrections).
 */
@ExtendWith(MockitoExtension.class)
class OperationServiceTest {

    @Mock
    private OperationRepository operations;
    @Mock
    private CategorieRepository categories;
    @Mock
    private AuditService auditService;
    @Mock
    private JdbcTemplate jdbc;
    @Mock
    private BudgetEvaluator budgetEvaluator;
    @Mock
    private ReglageGlobalService reglagesGlobaux;

    @Test
    void rejetteMontantInvalideEtDateFutureEtCategorieIncoherente() {
        HorlogeMetier horloge = new HorlogeMetier();
        when(reglagesGlobaux.entierLong("operation.plafond")).thenReturn(2_000_000L);
        OperationService service = new OperationService(
                operations, categories, horloge, auditService, jdbc, properties(), budgetEvaluator, reglagesGlobaux);
        UUID compteId = UuidCreator.getTimeOrderedEpoch();
        UUID catId = UuidCreator.getTimeOrderedEpoch();
        CurrentUser user = new CurrentUser(UuidCreator.getTimeOrderedEpoch(), compteId, "PROPRIETAIRE");
        LocalDate today = horloge.aujourdHui();

        OperationCreation montantZero = new OperationCreation(
                UuidCreator.getTimeOrderedEpoch(), "DEPENSE", 0, catId, "ESPECES", today, "Test", null, null, null);
        assertThatThrownBy(() -> service.creer(montantZero, "WEB", user))
                .isInstanceOf(RegleMetierException.class)
                .satisfies(e -> assertThat(((RegleMetierException) e).code()).isEqualTo(CodeErreur.MONTANT_INVALIDE));

        OperationCreation montantTropEleve = new OperationCreation(
                UuidCreator.getTimeOrderedEpoch(), "DEPENSE", 2_000_001, catId, "ESPECES", today, "Test", null, null, null);
        assertThatThrownBy(() -> service.creer(montantTropEleve, "WEB", user))
                .isInstanceOf(RegleMetierException.class)
                .satisfies(e -> assertThat(((RegleMetierException) e).code()).isEqualTo(CodeErreur.MONTANT_INVALIDE));

        OperationCreation dateFuture = new OperationCreation(
                UuidCreator.getTimeOrderedEpoch(), "DEPENSE", 5000, catId, "ESPECES", today.plusDays(1), "Test", null, null, null);
        assertThatThrownBy(() -> service.creer(dateFuture, "WEB", user))
                .isInstanceOf(RegleMetierException.class)
                .satisfies(e -> assertThat(((RegleMetierException) e).code()).isEqualTo(CodeErreur.DATE_INVALIDE));

        when(operations.findById(org.mockito.ArgumentMatchers.any())).thenReturn(Optional.empty());
        when(categories.findById(catId)).thenReturn(Optional.of(
                CategorieEntity.creer(catId, compteId, "Ventes", "RECETTE", Instant.now())));
        OperationCreation typeIncoherent = new OperationCreation(
                UuidCreator.getTimeOrderedEpoch(), "DEPENSE", 5000, catId, "ESPECES", today, "Test", null, null, null);
        assertThatThrownBy(() -> service.creer(typeIncoherent, "WEB", user))
                .isInstanceOf(RegleMetierException.class)
                .satisfies(e -> assertThat(((RegleMetierException) e).code()).isEqualTo(CodeErreur.CATEGORIE_TYPE_INCOHERENT));
    }

    private static NoodoProperties properties() {
        return new NoodoProperties(
                List.of("http://localhost:4200"),
                new NoodoProperties.Jwt("noodo", Duration.ofMinutes(15), Duration.ofDays(30), Duration.ofHours(8),
                        "noodo/jwt", "", "", true, false),
                new NoodoProperties.Limites(2_000_000, 50, 5_242_880, 3),
                new NoodoProperties.Paiements(false),
                new NoodoProperties.S3("noodo-dev-fichiers", Duration.ofMinutes(5)),
                new NoodoProperties.Push("", "noodo/vapid-private")
        );
    }
}
