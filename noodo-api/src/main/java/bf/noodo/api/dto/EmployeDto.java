package bf.noodo.api.dto;

import java.util.UUID;

/**
 * Employe d'un compte (nom, telephone, actif, mot de passe provisoire).
 * Proprietes utilisees :
 * - id (UUID) : identifiant technique
 * - nom (String) : nom affiche
 * - telephone (String) : numero de telephone
 * - actif (boolean) : indique si l'element est actif
 * - mdpProvisoire (boolean) : indique si un changement de mot de passe est impose
 */
public record EmployeDto(UUID id, String nom, String telephone, boolean actif, boolean mdpProvisoire) {}
