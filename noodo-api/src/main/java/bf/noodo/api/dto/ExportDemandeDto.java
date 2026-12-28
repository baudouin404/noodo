package bf.noodo.api.dto;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

/**
 * Demande d'export de donnees (format, periode, statut, expiration).
 * Proprietes utilisees :
 * - id (UUID) : identifiant technique
 * - format (String) : format d'export (XLSX/CSV)
 * - du (LocalDate) : borne inferieure de la periode
 * - au (LocalDate) : borne superieure de la periode
 * - statut (String) : statut courant de l'objet
 * - expireLe (Instant) : date d'expiration
 * - creeLe (Instant) : date de creation
 */
public record ExportDemandeDto(
        UUID id,
        String format,
        LocalDate du,
        LocalDate au,
        String statut,
        Instant expireLe,
        Instant creeLe
) {}
