package bf.noodo.api.dto;

import bf.noodo.commun.validation.MontantFcfa;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.time.LocalDate;
import java.util.UUID;

/**
 * Commande de creation d'une operation financiere (identifiant UUIDv7 idempotent, type, montant, categorie, date).
 * Proprietes utilisees :
 * - id (UUID) : identifiant technique
 * - type (String) : type metier (selon le contexte)
 * - montant (long) : montant en FCFA
 * - categorieId (UUID) : identifiant de la categorie
 * - moyen (String) : moyen de paiement (ESPECES, MOBILE_MONEY, AUTRE)
 * - dateOperation (LocalDate) : date de l'operation
 * - libelle (String) : libelle libre
 * - tiersId (UUID) : identifiant du tiers
 * - quantite (Integer) : quantite optionnelle
 * - uniteId (UUID) : identifiant de l'unite
 * - destination (String) : destination comptable (ACTIVITE ou FOYER)
 */
public record OperationCreation(
        @NotNull
        UUID id,
        @NotBlank @Pattern(regexp = "RECETTE|DEPENSE")
        String type,
        @MontantFcfa
        long montant,
        @NotNull
        UUID categorieId,
        @NotBlank @Pattern(regexp = "ESPECES|MOBILE_MONEY|AUTRE")
        String moyen,
        @NotNull
        LocalDate dateOperation,
        @Size(max = 80)
        String libelle,
        UUID tiersId,
        Integer quantite,
        UUID uniteId,
        @Pattern(regexp = "ACTIVITE|FOYER")
        String destination
) {
    public OperationCreation {
        if (destination == null) {
            destination = "ACTIVITE";
        }
    }

    public OperationCreation(UUID id, String type, long montant, UUID categorieId, String moyen,
                             LocalDate dateOperation, String libelle, UUID tiersId, Integer quantite, UUID uniteId) {
        this(id, type, montant, categorieId, moyen, dateOperation, libelle, tiersId, quantite, uniteId, "ACTIVITE");
    }
}
