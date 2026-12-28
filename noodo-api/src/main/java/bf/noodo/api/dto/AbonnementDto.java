package bf.noodo.api.dto;

import java.time.Instant;
import java.util.UUID;

/**
 * Abonnement PREMIUM d'un compte (statut, periode, prix, motif de refus).
 * Proprietes utilisees :
 * - id (UUID) : identifiant technique
 * - statut (String) : statut courant de l'objet
 * - debut (Instant)
 * - fin (Instant)
 * - prix (int)
 * - motifRefus (String) : motif de refus d'abonnement
 * - creeLe (Instant) : date de creation
 */
public record AbonnementDto(UUID id, String statut, Instant debut, Instant fin,
                            int prix, String motifRefus, Instant creeLe) {}
