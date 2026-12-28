package bf.noodo.rapport.api;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;

import java.time.LocalDate;
import java.util.UUID;

/**
 * Commande de generation d'export (periode, format, destination, filtres).
 * Proprietes utilisees :
 * - du (LocalDate) : borne inferieure de la periode
 * - au (LocalDate) : borne superieure de la periode
 * - format (String) : format d'export (XLSX/CSV)
 * - destination (String) : destination comptable (ACTIVITE ou FOYER)
 * - type (String) : type metier (selon le contexte)
 * - categorieId (UUID) : identifiant de la categorie
 * - tiersId (UUID) : identifiant du tiers
 */
public record CreationExportCmd(
        @NotNull LocalDate du,
        @NotNull LocalDate au,
        @Pattern(regexp = "XLSX|CSV") String format,
        @Pattern(regexp = "TOUTES|ACTIVITE|FOYER") String destination,
        @Pattern(regexp = "RECETTE|DEPENSE") String type,
        UUID categorieId,
        UUID tiersId
) {}
