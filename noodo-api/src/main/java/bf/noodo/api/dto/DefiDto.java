package bf.noodo.api.dto;

import java.time.LocalDate;
import java.util.UUID;

/**
 * Defi d'epargne hebdomadaire (type, cible, realise, pourcentage, statut).
 * Proprietes utilisees :
 * - id (UUID) : identifiant technique
 * - type (String) : type metier (selon le contexte)
 * - cible (long) : montant ou valeur cible
 * - realise (long) : montant realise
 * - pct (int) : pourcentage atteint
 * - statut (String) : statut courant de l'objet
 * - semaineDebut (LocalDate) : lundi de la semaine du defi
 */
public record DefiDto(
        UUID id,
        String type,
        long cible,
        long realise,
        int pct,
        String statut,
        LocalDate semaineDebut
) {}
