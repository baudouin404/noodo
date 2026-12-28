package bf.noodo.api.dto;

/**
 * Reglages du compte (heure du rapport, activation, seuil de budget, alertes de retard).
 * Proprietes utilisees :
 * - heureRapport (String) : heure d'envoi du rapport
 * - rapportActif (boolean) : active le rapport periodique
 * - seuilBudgetDefaut (int) : seuil de budget par defaut
 * - alertesRetardActives (boolean) : active les alertes de retard
 */
public record ReglageCompteDto(
        String heureRapport,
        boolean rapportActif,
        int seuilBudgetDefaut,
        boolean alertesRetardActives
) {}
