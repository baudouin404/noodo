package bf.noodo.api.dto;

import java.util.Map;
import java.util.UUID;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;

/**
 * Element de synchronisation (creation ou correction) avec charge generique et version de base.
 * Proprietes utilisees :
 * - type (String) : type metier (selon le contexte)
 * - charge (Map<String, Object>) : charge utile de la commande hors ligne
 * - cibleId (UUID) : identifiant de la cible
 * - versionBase (Integer) : version connue par le client avant correction
 */
public record OperationSynchro(
        @NotBlank @Pattern(regexp = "OPERATION|CORRECTION") String type,
        @NotNull Map<String, Object> charge,
        UUID cibleId,
        @Positive Integer versionBase
) {}
