package bf.noodo.facturation.api;

import bf.noodo.api.dto.LigneFacture;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/**
 * Commande de creation de facture (sens, numero, tiers, dates, lignes, brouillon).
 * Proprietes utilisees :
 * - sens (String) : sens (VENTE/ACHAT ou ENTREE/SORTIE)
 * - numero (String) : numero de piece/facture
 * - tiersId (UUID) : identifiant du tiers
 * - dateEmission (LocalDate) : date d'emission de la facture
 * - dateEcheance (LocalDate) : date d'echeance de la facture
 * - lignes (List<LigneFacture>) : lignes de facture
 * - brouillon (Boolean)
 */
public record CreationFactureCmd(
        @NotBlank @Pattern(regexp = "VENTE|ACHAT") String sens,
        @NotBlank @Size(min = 1, max = 60) String numero,
        @NotNull UUID tiersId,
        @NotNull LocalDate dateEmission,
        @NotNull LocalDate dateEcheance,
        @NotNull @Size(min = 1, max = 50) List<@Valid LigneFacture> lignes,
        Boolean brouillon
) {
    public CreationFactureCmd(String sens, String numero, UUID tiersId,
                              LocalDate dateEmission, LocalDate dateEcheance,
                              List<LigneFacture> lignes) {
        this(sens, numero, tiersId, dateEmission, dateEcheance, lignes, Boolean.FALSE);
    }
}
