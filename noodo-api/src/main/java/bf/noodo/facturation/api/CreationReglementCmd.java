package bf.noodo.facturation.api;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;

import java.time.LocalDate;
import java.util.UUID;

/**
 * Commande d'enregistrement d'un reglement de facture (montant, categorie, moyen, date).
 * Proprietes utilisees :
 * - montant (long) : montant en FCFA
 * - categorieId (UUID) : identifiant de la categorie
 * - moyen (String) : moyen de paiement (ESPECES, MOBILE_MONEY, AUTRE)
 * - dateReglement (LocalDate) : date du reglement
 */
public record CreationReglementCmd(
        @Positive long montant,
        @NotNull UUID categorieId,
        @NotNull @Pattern(regexp = "ESPECES|MOBILE_MONEY|AUTRE") String moyen,
        @NotNull LocalDate dateReglement
) {}
