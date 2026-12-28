package bf.noodo.api.dto;

import java.util.UUID;

/**
 * Categorie de recette ou de depense d'un compte (systeme ou personnalisee, active).
 * Proprietes utilisees :
 * - id (UUID) : identifiant technique
 * - nom (String) : nom affiche
 * - type (String) : type metier (selon le contexte)
 * - systeme (boolean) : indique une categorie/entite fournie par le systeme
 * - active (boolean) : indique si l'element est actif
 */
public record CategorieDto(UUID id, String nom, String type, boolean systeme, boolean active) {}
