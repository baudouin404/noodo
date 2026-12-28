package bf.noodo.api.dto;

import java.time.Instant;
import java.util.UUID;

/**
 * Vue d'administration masquee d'un compte (nom/telephone masques, offre, statut, blocage).
 * Proprietes utilisees :
 * - id (UUID) : identifiant technique
 * - nomMasque (String) : nom masque pour la confidentialite
 * - telephoneMasque (String) : telephone masque pour la confidentialite
 * - offre (String) : offre souscrite (GRATUIT ou PREMIUM)
 * - statut (String) : statut courant de l'objet
 * - derniereConnexion (Instant)
 * - bloque (boolean)
 */
public record CompteAdminDto(
        UUID id,
        String nomMasque,
        String telephoneMasque,
        String offre,
        String statut,
        Instant derniereConnexion,
        boolean bloque
) {}
