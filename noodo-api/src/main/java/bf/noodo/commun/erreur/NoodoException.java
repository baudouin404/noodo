package bf.noodo.commun.erreur;

import bf.noodo.api.dto.ChampErreur;

import java.util.List;
import java.util.Map;

/**
 * Hiérarchie unique d'exceptions métier NOODO (P3, catalogue partie 8.4).
 */
public class NoodoException extends RuntimeException {

    private final CodeErreur code;
    private final Map<String, Object> details;
    private final Integer retryApresS;
    private final List<ChampErreur> erreurs;

    public NoodoException(CodeErreur code) {
        this(code, null, null, null);
    }

    public NoodoException(CodeErreur code, Map<String, Object> details) {
        this(code, details, null, null);
    }

    public NoodoException(CodeErreur code, Integer retryApresS) {
        this(code, null, retryApresS, null);
    }

    public NoodoException(CodeErreur code, Map<String, Object> details, Integer retryApresS, List<ChampErreur> erreurs) {
        super(code.messageDefaut());
        this.code = code;
        this.details = details;
        this.retryApresS = retryApresS;
        this.erreurs = erreurs;
    }

    public CodeErreur code() {
        return code;
    }

    public int statutHttp() {
        return code.httpStatus().value();
    }

    public Map<String, Object> details() {
        return details;
    }

    public Integer retryApresS() {
        return retryApresS;
    }

    public List<ChampErreur> erreurs() {
        return erreurs;
    }
}
