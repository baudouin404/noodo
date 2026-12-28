package bf.noodo.api.dto;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/**
 * Representation complete d'une operation financiere (categorie, tiers, unite, statut, liens de correction/annulation, version).
 * Proprietes utilisees :
 * - id (UUID) : identifiant technique
 * - type (String) : type metier (selon le contexte)
 * - destination (String) : destination comptable (ACTIVITE ou FOYER)
 * - montant (long) : montant en FCFA
 * - categorie (CategorieDto) : categorie associee
 * - moyen (String) : moyen de paiement (ESPECES, MOBILE_MONEY, AUTRE)
 * - dateOperation (LocalDate) : date de l'operation
 * - libelle (String) : libelle libre
 * - tiers (TiersResumeDto) : tiers associe (client/fournisseur)
 * - quantite (Integer) : quantite optionnelle
 * - unite (UniteDto) : unite de mesure associee
 * - statut (String) : statut courant de l'objet
 * - estAnnulation (boolean) : indique une operation de contrepassation
 * - annulationDeId (UUID) : identifiant de l'operation annulee
 * - corrigeDeId (UUID) : identifiant de l'operation corrigee
 * - motif (String) : motif (annulation, correction, traitement)
 * - saisiPar (UUID) : utilisateur ayant saisi l'operation
 * - origine (String) : canal de saisie (WEB, HORS_LIGNE...)
 * - version (int) : version de l'objet (concurrence optimiste)
 * - creeLe (Instant) : date de creation
 * - pieces (List<PieceJointeDto>) : pieces jointes associees
 */
public record OperationDto(
        UUID id,
        String type,
        String destination,
        long montant,
        CategorieDto categorie,
        String moyen,
        LocalDate dateOperation,
        String libelle,
        TiersResumeDto tiers,
        Integer quantite,
        UniteDto unite,
        String statut,
        boolean estAnnulation,
        UUID annulationDeId,
        UUID corrigeDeId,
        String motif,
        UUID saisiPar,
        String origine,
        int version,
        Instant creeLe,
        List<PieceJointeDto> pieces
) {}
