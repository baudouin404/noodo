package bf.noodo.api.dto;

import java.util.UUID;

/**
 * Tiers client ou fournisseur avec son solde du et son etat d'archivage.
 * Proprietes utilisees :
 * - id (UUID) : identifiant technique
 * - type (String) : type metier (selon le contexte)
 * - nom (String) : nom affiche
 * - telephone (String) : numero de telephone
 * - adresse (String) : adresse postale
 * - archive (boolean) : indique si le tiers est archive
 * - soldeDu (long) : solde du par le tiers
 */
public record TiersDto(
        UUID id,
        String type,
        String nom,
        String telephone,
        String adresse,
        boolean archive,
        long soldeDu
) {}
