package bf.noodo.api.dto;

import java.time.LocalDate;
import java.util.UUID;

/**
 * Versement effectue sur un noeud d'epargne (montant, moyen, date).
 * Proprietes utilisees :
 * - id (UUID) : identifiant technique
 * - montant (long) : montant en FCFA
 * - moyen (String) : moyen de paiement (ESPECES, MOBILE_MONEY, AUTRE)
 * - dateVersement (LocalDate) : date du versement
 */
public record VersementDto(UUID id, long montant, String moyen, LocalDate dateVersement) {}
