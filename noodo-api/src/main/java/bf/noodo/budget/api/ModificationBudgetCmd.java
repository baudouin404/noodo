package bf.noodo.budget.api;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Positive;

/**
 * Commande de modification du plafond et du seuil d'un budget.
 * Proprietes utilisees :
 * - plafond (long) : plafond du budget
 * - seuilPct (Integer) : seuil d'alerte en pourcentage
 */
public record ModificationBudgetCmd(
        @Positive long plafond,
        @Min(50) @Max(99) Integer seuilPct
) {}
