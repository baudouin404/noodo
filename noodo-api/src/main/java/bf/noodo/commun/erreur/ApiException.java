package bf.noodo.commun.erreur;

/**
 * Exception metier generique portant un CodeErreur et des details optionnels.
 * Role : permet de lever une erreur d'API standardisee avec code, details, erreurs de champ et delai de retry.
 * Utilite : convertie en reponse HTTP par ApiExceptionHandler.
 */
public class ApiException extends NoodoException {
    public ApiException(CodeErreur code) {
        super(code);
    }

    public ApiException(CodeErreur code, java.util.Map<String, Object> details) {
        super(code, details);
    }

    public ApiException(CodeErreur code, Integer retryApresS) {
        super(code, retryApresS);
    }

    public ApiException(CodeErreur code, java.util.Map<String, Object> details, Integer retryApresS,
                        java.util.List<bf.noodo.api.dto.ChampErreur> erreurs) {
        super(code, details, retryApresS, erreurs);
    }
}
