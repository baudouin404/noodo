package bf.noodo.commun.erreur;

import bf.noodo.api.dto.ChampErreur;
import bf.noodo.api.dto.ErreurApi;
import jakarta.validation.ConstraintViolationException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.dao.DataAccessException;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingRequestHeaderException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.servlet.resource.NoResourceFoundException;

import java.util.List;
import java.util.Map;

/**
 * Gestionnaire global unique traduisant toute exception vers ErreurApi (sections 6.5, 8.2 et 8.4).
 */
@RestControllerAdvice
public class ApiExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(ApiExceptionHandler.class);

    // Noms des exceptions levees par les triggers PostgreSQL (append-only, immutabilite, coherence facture) a retraduire en CodeErreur.
    private static final Map<String, CodeErreur> TRIGGER_MAPPINGS = Map.of(
            "REGLEMENT_SUPERIEUR_AU_RESTE", CodeErreur.REGLEMENT_SUPERIEUR_AU_RESTE,
            "FACTURE_TOTAL_INCOHERENT", CodeErreur.LIGNES_INVALIDES,
            "FACTURE_LIGNES_INVALIDES", CodeErreur.LIGNES_INVALIDES,
            "OPERATION_IMMUABLE", CodeErreur.OPERATION_IMMUABLE,
            "OPERATION_NON_SUPPRIMABLE", CodeErreur.OPERATION_NON_SUPPRIMABLE,
            "TABLE_APPEND_ONLY", CodeErreur.TABLE_APPEND_ONLY
    );

    @ExceptionHandler(NoodoException.class)
    public ResponseEntity<ErreurApi> api(NoodoException e) {
        return reponse(e.code(), e.details(), e.erreurs(), e.retryApresS(), e.code().httpStatus(), e.code().name());
    }

    // Validation Bean Validation des corps JSON : 422 avec la liste des champs en erreur.
    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<ErreurApi> validation(MethodArgumentNotValidException e) {
        List<ChampErreur> champs = e.getBindingResult().getFieldErrors().stream()
                .map(fe -> new ChampErreur(fe.getField(), mapValidationCode(fe.getCode()), fe.getDefaultMessage()))
                .toList();
        return reponse(CodeErreur.VALIDATION, null, champs, null, HttpStatus.UNPROCESSABLE_ENTITY, "VALIDATION");
    }

    @ExceptionHandler(ConstraintViolationException.class)
    public ResponseEntity<ErreurApi> constraint(ConstraintViolationException e) {
        List<ChampErreur> champs = e.getConstraintViolations().stream()
                .map(cv -> new ChampErreur(cv.getPropertyPath().toString(), "FORMAT", cv.getMessage()))
                .toList();
        return reponse(CodeErreur.VALIDATION, null, champs, null, HttpStatus.UNPROCESSABLE_ENTITY, "VALIDATION");
    }

    // JSON mal forme (ou decimal dans un champ entier refuse par Jackson) : 400 VALIDATION.
    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ResponseEntity<ErreurApi> jsonInvalide(HttpMessageNotReadableException e) {
        return reponse(CodeErreur.VALIDATION, null, null, null, HttpStatus.BAD_REQUEST, "VALIDATION");
    }

    // En-tete obligatoire manquant : message dedie pour Idempotency-Key (RG-12).
    @ExceptionHandler(MissingRequestHeaderException.class)
    public ResponseEntity<ErreurApi> missingHeader(MissingRequestHeaderException e) {
        CodeErreur code = "Idempotency-Key".equalsIgnoreCase(e.getHeaderName())
                ? CodeErreur.CLE_IDEMPOTENCE_REQUISE
                : CodeErreur.VALIDATION;
        return reponse(code, null, null, null, HttpStatus.BAD_REQUEST, code.name());
    }

    @ExceptionHandler(HttpRequestMethodNotSupportedException.class)
    public ResponseEntity<ErreurApi> methodNotAllowed(HttpRequestMethodNotSupportedException e) {
        return reponse(CodeErreur.VALIDATION, null, null, null, HttpStatus.METHOD_NOT_ALLOWED, "VALIDATION");
    }

    // Verrou optimiste JPA depasse (deux ecritures concurrentes) : 409 conflit de version.
    @ExceptionHandler(OptimisticLockingFailureException.class)
    public ResponseEntity<ErreurApi> optimisticLock(OptimisticLockingFailureException e) {
        return reponse(CodeErreur.ID_DEJA_UTILISE, null, null, null, HttpStatus.CONFLICT, CodeErreur.ID_DEJA_UTILISE.name());
    }

    @ExceptionHandler(AuthenticationException.class)
    public ResponseEntity<ErreurApi> unauthenticated(AuthenticationException e) {
        return reponse(CodeErreur.NON_AUTHENTIFIE, null, null, null, HttpStatus.UNAUTHORIZED, "NON_AUTHENTIFIE");
    }

    @ExceptionHandler(AccessDeniedException.class)
    public ResponseEntity<ErreurApi> accessDenied(AccessDeniedException e) {
        return reponse(CodeErreur.INTERDIT, null, null, null, HttpStatus.FORBIDDEN, "INTERDIT");
    }

    @ExceptionHandler(NoResourceFoundException.class)
    public ResponseEntity<ErreurApi> nonTrouve(NoResourceFoundException e) {
        return reponse(CodeErreur.INTROUVABLE, null, null, null, HttpStatus.NOT_FOUND, "INTROUVABLE");
    }

    // Traduit les erreurs de contraintes/triggers PostgreSQL en codes metier stables pour le client.
    @ExceptionHandler(DataAccessException.class)
    public ResponseEntity<ErreurApi> bd(DataAccessException e) {
        CodeErreur code = traduire(e);
        return reponse(code, null, null, null, code.httpStatus(), code.name());
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<ErreurApi> autre(Exception e) {
        log.error("Erreur interne non gérée", e);
        return reponse(CodeErreur.ERREUR_INTERNE, null, null, null, HttpStatus.INTERNAL_SERVER_ERROR, "ERREUR_INTERNE");
    }

    public static ErreurApi construireErreur(CodeErreur code, Map<String, Object> details,
                                             List<ChampErreur> erreurs, Integer retryApresS, String codeOverride) {
        String message = code.messageDefaut();
        if (code == CodeErreur.COMPTE_BLOQUE && retryApresS != null) {
            message = message.replace("{mm:ss}", String.format("%02d:%02d", retryApresS / 60, retryApresS % 60));
        }
        String correlationId = MDC.get("requestId");
        return new ErreurApi(
                codeOverride != null ? codeOverride : code.name(),
                message,
                code.httpStatus().value(),
                correlationId != null ? correlationId : "",
                erreurs,
                retryApresS,
                details
        );
    }

    private ResponseEntity<ErreurApi> reponse(CodeErreur code, Map<String, Object> details,
                                              List<ChampErreur> erreurs, Integer retryApresS,
                                              HttpStatus status, String codeOverride) {
        ErreurApi body = construireErreur(code, details, erreurs, retryApresS, codeOverride);
        if (body.statut() != status.value()) {
            body = new ErreurApi(body.code(), body.message(), status.value(), body.correlationId(),
                    body.erreurs(), body.retryApresS(), body.details());
        }
        ResponseEntity.BodyBuilder builder = ResponseEntity.status(status);
        // Retry-After n'est ajoute que pour les reponses 429 (debit) et 423 (compte bloque).
        if (retryApresS != null && (status == HttpStatus.TOO_MANY_REQUESTS || status == HttpStatus.LOCKED)) {
            builder.header(HttpHeaders.RETRY_AFTER, String.valueOf(retryApresS));
        }
        return builder.body(body);
    }

    private CodeErreur traduire(DataAccessException e) {
        String msg = e.getMostSpecificCause() != null ? e.getMostSpecificCause().getMessage() : e.getMessage();
        if (msg != null) {
            if (msg.contains("utilisateur_telephone_key")) {
                return CodeErreur.TEL_DEJA_UTILISE;
            }
            for (var entry : TRIGGER_MAPPINGS.entrySet()) {
                if (msg.contains(entry.getKey())) {
                    return entry.getValue();
                }
            }
        }
        log.error("Erreur d'accès aux données non traduite", e);
        return CodeErreur.ERREUR_INTERNE;
    }

    // Normalise le code Spring (NotNull, Min...) vers les codes applicatifs attendus par le frontend.
    private String mapValidationCode(String springCode) {
        if (springCode == null) {
            return "FORMAT";
        }
        return switch (springCode) {
            case "NotNull", "NotBlank", "NotEmpty" -> "REQUIS";
            case "Min", "DecimalMin", "Positive" -> "MIN";
            case "Max", "DecimalMax" -> "MAX";
            default -> "FORMAT";
        };
    }
}
