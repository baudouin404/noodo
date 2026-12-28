package bf.noodo.api.dto;

/**
 * Erreur de validation attachee a un champ de formulaire.
 * Proprietes utilisees :
 * - champ (String) : nom du champ en erreur
 * - code (String) : code machine exploitable
 * - message (String) : message lisible par l'humain
 */
public record ChampErreur(String champ, String code, String message) {}
