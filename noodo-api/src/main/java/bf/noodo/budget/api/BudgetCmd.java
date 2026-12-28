package bf.noodo.budget.api;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;

import java.util.UUID;

/**
 * Commande de creation d'un budget mensuel (categorie, periode AAAA-MM, plafond, seuil d'alerte).
 * Proprietes utilisees :
 * - categorieId (UUID) : identifiant de la categorie
 * - periode (String) : periode concernee (mois ou date)
 * - plafond (long) : plafond du budget
 * - seuilPct (Integer) : seuil d'alerte en pourcentage
 */
public record BudgetCmd(
        @NotNull UUID categorieId,
        @NotBlank @Pattern(regexp = "^[0-9]{4}-(0[1-9]|1[0-2])$") String periode,
        @Positive long plafond,
        @Min(50) @Max(99) Integer seuilPct
) {}
