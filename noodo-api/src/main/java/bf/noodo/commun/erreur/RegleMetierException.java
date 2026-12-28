package bf.noodo.commun.erreur;

import java.util.Map;

/**
 * Exception de violation d'une regle metier.
 * Role : porte un CodeErreur et des details (champs, valeurs en cause).
 * Utilite : renvoyer une erreur 4xx lisible par l'utilisatrice.
 */
public class RegleMetierException extends NoodoException {
    public RegleMetierException(CodeErreur code) {
        super(code);
    }

    public RegleMetierException(CodeErreur code, Map<String, Object> details) {
        super(code, details);
    }
}
