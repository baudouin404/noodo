package bf.noodo.api.dto;

import java.util.UUID;

/**
 * Utilisateur authentifie (nom, telephone, role, compte, indicateur de mot de passe provisoire).
 * Proprietes utilisees :
 * - id (UUID) : identifiant technique
 * - nom (String) : nom affiche
 * - telephone (String) : numero de telephone
 * - role (String) : role de l'utilisateur
 * - compteId (UUID) : identifiant du compte commercial
 * - mdpProvisoire (boolean) : indique si un changement de mot de passe est impose
 */
public record UtilisateurDto(
        UUID id,
        String nom,
        String telephone,
        String role,
        UUID compteId,
        boolean mdpProvisoire
) {}
