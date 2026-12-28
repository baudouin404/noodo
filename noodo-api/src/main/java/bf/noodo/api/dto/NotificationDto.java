package bf.noodo.api.dto;

import java.time.Instant;
import java.util.UUID;

/**
 * Notification in-app (type, titre, corps, cible, etat lu, date de creation).
 * Proprietes utilisees :
 * - id (UUID) : identifiant technique
 * - type (String) : type metier (selon le contexte)
 * - titre (String) : titre affiche
 * - corps (String) : contenu de la notification
 * - cible (String) : montant ou valeur cible
 * - lue (boolean) : indique si la notification a ete lue
 * - creeLe (Instant) : date de creation
 */
public record NotificationDto(
        UUID id,
        String type,
        String titre,
        String corps,
        String cible,
        boolean lue,
        Instant creeLe
) {}
