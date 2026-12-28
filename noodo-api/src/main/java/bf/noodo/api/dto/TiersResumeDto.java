package bf.noodo.api.dto;

import java.util.UUID;

/**
 * Resume leger d'un tiers (id, nom, type) pour les listes et relations.
 * Proprietes utilisees :
 * - id (UUID) : identifiant technique
 * - nom (String) : nom affiche
 * - type (String) : type metier (selon le contexte)
 */
public record TiersResumeDto(UUID id, String nom, String type) {}
