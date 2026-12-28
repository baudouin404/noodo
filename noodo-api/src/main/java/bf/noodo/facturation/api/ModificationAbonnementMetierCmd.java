package bf.noodo.facturation.api;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

/**
 * Commande de modification d'un abonnement metier (prestation, montant, jour, statut).
 * Proprietes utilisees :
 * - prestation (String) : libelle de la prestation recurrente
 * - montant (long) : montant en FCFA
 * - jourFacturation (int) : jour du mois de facturation
 * - statut (String) : statut courant de l'objet
 */
public record ModificationAbonnementMetierCmd(
        @NotBlank @Size(min = 2, max = 80) String prestation,
        @Positive long montant,
        @Min(1) @Max(28) int jourFacturation,
        @Pattern(regexp = "ACTIF|PAUSE|TERMINE") String statut
) {}
