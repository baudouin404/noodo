package bf.noodo.api.dto;

import java.math.BigDecimal;
import java.util.UUID;

/**
 * Budget mensuel d'une categorie (plafond, consommation, pourcentage, seuil).
 * Proprietes utilisees :
 * - id (UUID) : identifiant technique
 * - categorie (CategorieDto) : categorie associee
 * - periode (String) : periode concernee (mois ou date)
 * - plafond (long) : plafond du budget
 * - consomme (long) : montant deja consomme
 * - pct (BigDecimal) : pourcentage atteint
 * - seuilPct (int) : seuil d'alerte en pourcentage
 */
public record BudgetDto(
        UUID id,
        CategorieDto categorie,
        String periode,
        long plafond,
        long consomme,
        BigDecimal pct,
        int seuilPct
) {}
