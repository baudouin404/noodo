package bf.noodo.api.dto;

/**
 * Reglage global administrable (cle, valeur, description, version).
 * Proprietes utilisees :
 * - cle (String) : cle du reglage
 * - valeur (String) : valeur du reglage
 * - description (String) : description lisible
 * - version (int) : version de l'objet (concurrence optimiste)
 */
public record ReglageDto(String cle, String valeur, String description, int version) {}
