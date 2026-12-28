package bf.noodo.api.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

/**
 * Ligne de facture (libelle, quantite, prix unitaire).
 * Proprietes utilisees :
 * - libelle (String) : libelle libre
 * - quantite (int) : quantite optionnelle
 * - prixUnitaire (long) : prix unitaire de la ligne
 */
public record LigneFacture(
        @NotBlank @Size(min = 2, max = 80) String libelle,
        @Positive int quantite,
        @Positive long prixUnitaire
) {}
