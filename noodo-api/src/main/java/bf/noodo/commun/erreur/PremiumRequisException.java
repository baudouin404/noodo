package bf.noodo.commun.erreur;

import java.util.Map;

/**
 * Exception indiquant qu'une fonctionnalite necessite l'offre PREMIUM.
 * Role : associe le code PREMIUM_REQUIS et le nom de la fonction concernee.
 * Utilite : declencher l'invitation a passer en PREMIUM cote client.
 */
public class PremiumRequisException extends NoodoException {
    public PremiumRequisException(String fonction) {
        super(CodeErreur.PREMIUM_REQUIS, Map.of("fonction", fonction));
    }
}
