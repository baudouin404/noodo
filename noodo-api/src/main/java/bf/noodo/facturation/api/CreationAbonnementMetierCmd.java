package bf.noodo.facturation.api;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

import java.time.LocalDate;
import java.util.UUID;

/**
 * Commande de creation d'un abonnement metier (tiers, prestation, montant, date, jour de facturation).
 * Proprietes utilisees :
 * - tiersId (UUID) : identifiant du tiers
 * - prestation (String) : libelle de la prestation recurrente
 * - montant (long) : montant en FCFA
 * - dateDebut (LocalDate) : date de debut
 * - jourFacturation (int) : jour du mois de facturation
 */
public record CreationAbonnementMetierCmd(
        @NotNull UUID tiersId,
        @NotBlank @Size(min = 2, max = 80) String prestation,
        @Positive long montant,
        @NotNull LocalDate dateDebut,
        @Min(1) @Max(28) int jourFacturation
) {}
