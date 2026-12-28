package bf.noodo.commun;

import bf.noodo.api.dto.ErreurApi;
import bf.noodo.commun.erreur.ApiException;
import bf.noodo.commun.erreur.ApiExceptionHandler;
import bf.noodo.commun.erreur.CodeErreur;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.slf4j.MDC;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.ResponseEntity;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Tests unitaires de la traduction des exceptions metier vers les reponses ErreurApi.
 */
class ApiExceptionHandlerTest {

    private final ApiExceptionHandler handler = new ApiExceptionHandler();

    @AfterEach
    void clearMdc() {
        MDC.clear();
    }

    @Test
    void traduitApiExceptionAvecCorrelationIdEtDetails() {
        MDC.put("requestId", "0193a100-0000-7000-8000-000000000001");
        ResponseEntity<ErreurApi> response = handler.api(
                new ApiException(CodeErreur.LIMITE_OFFRE_ATTEINTE, Map.of("ressource", "NOEUD", "limite", 2))
        );

        assertThat(response.getStatusCode().value()).isEqualTo(402);
        assertThat(response.getBody()).isNotNull();
        assertThat(response.getBody().code()).isEqualTo("LIMITE_OFFRE_ATTEINTE");
        assertThat(response.getBody().correlationId()).isEqualTo("0193a100-0000-7000-8000-000000000001");
        assertThat(response.getBody().details()).containsEntry("limite", 2);
    }

    @Test
    void traduitTriggerPostgresEnCodeCatalogueSansStackTrace() {
        ResponseEntity<ErreurApi> response = handler.bd(
                new DataIntegrityViolationException("ERROR: REGLEMENT_SUPERIEUR_AU_RESTE")
        );

        assertThat(response.getStatusCode().value()).isEqualTo(422);
        assertThat(response.getBody()).isNotNull();
        assertThat(response.getBody().code()).isEqualTo("REGLEMENT_SUPERIEUR_AU_RESTE");
        assertThat(response.getBody().message()).doesNotContain("DataIntegrityViolationException");
    }

    @Test
    void masqueDetailsTechniquesSurErreurInterne() {
        ResponseEntity<ErreurApi> response = handler.autre(new RuntimeException("secret db password=xyz"));

        assertThat(response.getStatusCode().value()).isEqualTo(500);
        assertThat(response.getBody()).isNotNull();
        assertThat(response.getBody().code()).isEqualTo("ERREUR_INTERNE");
        assertThat(response.getBody().message()).doesNotContain("secret").doesNotContain("RuntimeException");
    }
}
