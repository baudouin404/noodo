package bf.noodo.facturation.domaine;

import com.fasterxml.jackson.annotation.JsonProperty;

/**
 * Ligne de facture persistee (libelle, quantite, prix unitaire).
 * Proprietes utilisees :
 * - libelle (String) : libelle libre
 * - quantite (int) : quantite optionnelle
 * - prixUnitaire (long) : prix unitaire de la ligne
 */
public record LigneFactureEntity(
        String libelle,
        int quantite,
        @JsonProperty("prix_unitaire") long prixUnitaire
) {}
