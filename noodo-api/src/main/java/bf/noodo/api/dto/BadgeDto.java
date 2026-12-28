package bf.noodo.api.dto;

/**
 * Badge d'epargne ou de defi avec son libelle et son etat d'obtention.
 * Proprietes utilisees :
 * - code (String) : code machine exploitable
 * - titre (String) : titre affiche
 * - description (String) : description lisible
 * - obtenu (boolean) : indique si le badge est obtenu
 */
public record BadgeDto(
        String code,
        String titre,
        String description,
        boolean obtenu
) {}
