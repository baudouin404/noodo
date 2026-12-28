package bf.noodo.api.dto;

import java.time.Instant;
import java.util.UUID;

/**
 * Export genere par l'utilisatrice (statut, URL de telechargement, expiration).
 * Proprietes utilisees :
 * - id (UUID) : identifiant technique
 * - statut (String) : statut courant de l'objet
 * - url (String) : URL de telechargement
 * - expireLe (Instant) : date d'expiration
 */
public record ExportDto(UUID id, String statut, String url, Instant expireLe) {}
