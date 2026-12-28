package bf.noodo.api.dto;

/**
 * Montant agrege d'un rapport pour une categorie et un type d'operation.
 * Proprietes utilisees :
 * - categorie (String) : categorie associee
 * - type (String) : type metier (selon le contexte)
 * - montant (long) : montant en FCFA
 */
public record RapportCategorieDto(String categorie, String type, long montant) {}
