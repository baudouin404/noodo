package bf.noodo.compte.api;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;

/**
 * Commande de modification des reglages du compte (rapport, seuils, alertes).
 * Proprietes utilisees :
 * - heureRapport (String) : heure d'envoi du rapport
 * - rapportActif (boolean) : active le rapport periodique
 * - seuilBudgetDefaut (int) : seuil de budget par defaut
 * - alertesRetardActives (boolean) : active les alertes de retard
 */
public record ReglageCompteModificationCmd(
        @NotBlank @Pattern(regexp = "(?:[01]\\d|2[0-3]):[0-5]\\d") String heureRapport,
        boolean rapportActif,
        @Min(50) @Max(99) int seuilBudgetDefaut,
        boolean alertesRetardActives
) {}
