package bf.noodo.api.dto;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/**
 * Facture de vente ou d'achat avec lignes, totaux, reglements, pieces jointes et etat.
 * Proprietes utilisees :
 * - id (UUID) : identifiant technique
 * - sens (String) : sens (VENTE/ACHAT ou ENTREE/SORTIE)
 * - numero (String) : numero de piece/facture
 * - tiers (TiersResumeDto) : tiers associe (client/fournisseur)
 * - dateEmission (LocalDate) : date d'emission de la facture
 * - dateEcheance (LocalDate) : date d'echeance de la facture
 * - lignes (List<LigneFacture>) : lignes de facture
 * - total (long) : montant total
 * - regle (long) : montant deja regle
 * - reste (long) : montant restant a regler
 * - etat (String) : etat metier/affichage
 * - reglements (List<ReglementDto>) : reglements associes
 * - pieces (List<PieceJointeDto>) : pieces jointes associees
 */
public record FactureDto(
        UUID id,
        String sens,
        String numero,
        TiersResumeDto tiers,
        LocalDate dateEmission,
        LocalDate dateEcheance,
        List<LigneFacture> lignes,
        long total,
        long regle,
        long reste,
        String etat,
        List<ReglementDto> reglements,
        List<PieceJointeDto> pieces
) {}
