package bf.noodo.facturation.api;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * Commande d'annulation d'un reglement (motif obligatoire).
 * Proprietes utilisees :
 * - motif (String) : motif (annulation, correction, traitement)
 */
public record AnnulationReglementCmd(
        @NotBlank @Size(min = 3, max = 200) String motif
) {}
