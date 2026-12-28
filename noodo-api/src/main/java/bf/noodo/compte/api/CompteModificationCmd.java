package bf.noodo.compte.api;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * Commande de modification des informations du commerce (nom, activite, fuseau).
 * Proprietes utilisees :
 * - nomCommerce (String) : nom du commerce
 * - activite (String) : activite du commerce
 * - fuseau (String) : fuseau horaire du compte
 */
public record CompteModificationCmd(
        @Size(max = 80) String nomCommerce,
        @NotBlank @Size(min = 2, max = 60) String activite,
        @NotBlank @Size(max = 64) String fuseau
) {}
