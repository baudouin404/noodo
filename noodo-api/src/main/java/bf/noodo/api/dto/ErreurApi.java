package bf.noodo.api.dto;

import java.util.List;
import java.util.Map;

/**
 * Enveloppe standard des erreurs HTTP de l'API (code, message, statut, correlation, erreurs de champ).
 * Proprietes utilisees :
 * - code (String) : code machine exploitable
 * - message (String) : message lisible par l'humain
 * - statut (int) : statut courant de l'objet
 * - correlationId (String) : identifiant de correlation de la requete
 * - erreurs (List<ChampErreur>) : liste des erreurs de validation
 * - retryApresS (Integer) : delai de reessai conseille en secondes
 * - details (Map<String, Object>) : contexte supplementaire de l'erreur
 */
public record ErreurApi(
        String code,
        String message,
        int statut,
        String correlationId,
        List<ChampErreur> erreurs,
        Integer retryApresS,
        Map<String, Object> details
) {}
