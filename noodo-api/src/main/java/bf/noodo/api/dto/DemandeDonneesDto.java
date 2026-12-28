package bf.noodo.api.dto;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

/**
 * Demande de donnees RGPD (export/suppression) avec statut, echeance et motif de traitement.
 * Proprietes utilisees :
 * - id (UUID) : identifiant technique
 * - type (String) : type metier (selon le contexte)
 * - statut (String) : statut courant de l'objet
 * - echeance (LocalDate)
 * - creeLe (Instant) : date de creation
 * - motifTraitement (String) : motif ou trace du traitement de la demande
 */
public record DemandeDonneesDto(UUID id, String type, String statut, LocalDate echeance,
                                Instant creeLe, String motifTraitement) {}
