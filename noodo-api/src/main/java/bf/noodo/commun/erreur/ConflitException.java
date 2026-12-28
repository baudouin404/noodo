package bf.noodo.commun.erreur;

import java.util.Map;

/**
 * Exception signifiant un conflit de ressource (code HTTP 409 en general).
 * Role : porte un CodeErreur et un contexte de details.
 * Utilite : distinguer les conflits metier (doublon, version obsolete) des autres erreurs.
 */
public class ConflitException extends NoodoException {
    public ConflitException(CodeErreur code) {
        super(code);
    }

    public ConflitException(CodeErreur code, Map<String, Object> details) {
        super(code, details);
    }
}
