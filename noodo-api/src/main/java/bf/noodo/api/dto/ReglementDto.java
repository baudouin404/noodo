package bf.noodo.api.dto;

import java.time.LocalDate;
import java.util.UUID;

/**
 * Reglement de facture (montant, moyen, date, annulation, operation liee).
 * Proprietes utilisees :
 * - id (UUID) : identifiant technique
 * - montant (long) : montant en FCFA
 * - moyen (String) : moyen de paiement (ESPECES, MOBILE_MONEY, AUTRE)
 * - dateReglement (LocalDate) : date du reglement
 * - annule (boolean) : indique si l'element est annule
 * - operationId (UUID)
 */
public record ReglementDto(
        UUID id,
        long montant,
        String moyen,
        LocalDate dateReglement,
        boolean annule,
        UUID operationId
) {}
