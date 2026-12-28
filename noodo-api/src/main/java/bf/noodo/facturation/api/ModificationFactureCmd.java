package bf.noodo.facturation.api;

import bf.noodo.api.dto.LigneFacture;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.LocalDate;
import java.util.List;

/**
 * Commande de modification d'une facture brouillon (dates, lignes).
 * Proprietes utilisees :
 * - dateEmission (LocalDate) : date d'emission de la facture
 * - dateEcheance (LocalDate) : date d'echeance de la facture
 * - lignes (List<LigneFacture>) : lignes de facture
 */
public record ModificationFactureCmd(
        @NotNull LocalDate dateEmission,
        @NotNull LocalDate dateEcheance,
        @NotNull @Size(min = 1, max = 50) List<@Valid LigneFacture> lignes
) {}
