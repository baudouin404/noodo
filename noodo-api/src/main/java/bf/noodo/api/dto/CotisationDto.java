package bf.noodo.api.dto;

import java.util.UUID;

/**
 * Cotisation d'une tontine (tour, sens, montant, moyen).
 * Proprietes utilisees :
 * - id (UUID) : identifiant technique
 * - tour (int)
 * - sens (String) : sens (VENTE/ACHAT ou ENTREE/SORTIE)
 * - montant (long) : montant en FCFA
 * - moyen (String) : moyen de paiement (ESPECES, MOBILE_MONEY, AUTRE)
 */
public record CotisationDto(UUID id, int tour, String sens, long montant, String moyen) {}
