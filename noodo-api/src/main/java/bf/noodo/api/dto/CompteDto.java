package bf.noodo.api.dto;

import java.util.UUID;

/**
 * Compte commercial NOODO (nom, activite, offre, fuseau horaire).
 * Proprietes utilisees :
 * - id (UUID) : identifiant technique
 * - nomCommerce (String) : nom du commerce
 * - activite (String) : activite du commerce
 * - offre (String) : offre souscrite (GRATUIT ou PREMIUM)
 * - fuseau (String) : fuseau horaire du compte
 */
public record CompteDto(UUID id, String nomCommerce, String activite, String offre, String fuseau) {}
