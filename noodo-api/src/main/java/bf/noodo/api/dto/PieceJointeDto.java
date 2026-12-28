package bf.noodo.api.dto;

import java.time.Instant;
import java.util.UUID;

/**
 * Metadonnees d'une piece jointe PDF (type MIME, taille, date de creation).
 * Proprietes utilisees :
 * - id (UUID) : identifiant technique
 * - typeMime (String) : type MIME du fichier
 * - tailleOctets (int) : taille du fichier en octets
 * - creeLe (Instant) : date de creation
 */
public record PieceJointeDto(UUID id, String typeMime, int tailleOctets, Instant creeLe) {}
