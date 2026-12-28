package bf.noodo.api.dto;

import java.util.UUID;

/**
 * Unite de mesure (libelle, globale ou personnalisee).
 * Proprietes utilisees :
 * - id (UUID) : identifiant technique
 * - libelle (String) : libelle libre
 * - globale (boolean) : indique une unite globale (non personnalisee)
 */
public record UniteDto(UUID id, String libelle, boolean globale) {}
