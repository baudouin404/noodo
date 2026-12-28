package bf.noodo.journal.api;

import bf.noodo.api.dto.OperationDto;
import bf.noodo.commun.validation.MontantFcfa;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

import java.time.LocalDate;
import java.util.UUID;

/**
 * Commande de correction d'une operation (nouvelles valeurs, motif, nouvelleId, versionBase).
 * Proprietes utilisees :
 * - type (String) : type metier (selon le contexte)
 * - montant (long) : montant en FCFA
 * - categorieId (UUID) : identifiant de la categorie
 * - moyen (String) : moyen de paiement (ESPECES, MOBILE_MONEY, AUTRE)
 * - dateOperation (LocalDate) : date de l'operation
 * - libelle (String) : libelle libre
 * - motif (String) : motif (annulation, correction, traitement)
 * - nouvelleId (UUID) : identifiant UUIDv7 de la nouvelle operation apres correction
 * - destination (String) : destination comptable (ACTIVITE ou FOYER)
 * - versionBase (Integer) : version connue par le client avant correction
 */
public record CorrectionCmd(
        @NotBlank @Pattern(regexp = "RECETTE|DEPENSE") String type,
        @MontantFcfa long montant,
        @NotNull UUID categorieId,
        @NotBlank @Pattern(regexp = "ESPECES|MOBILE_MONEY|AUTRE") String moyen,
        @NotNull LocalDate dateOperation,
        @Size(max = 80) String libelle,
        @NotBlank @Size(min = 3, max = 200) String motif,
        UUID nouvelleId,
        @Pattern(regexp = "ACTIVITE|FOYER") String destination,
        @Positive Integer versionBase
) {
    public CorrectionCmd(String type, long montant, UUID categorieId, String moyen,
                         LocalDate dateOperation, String libelle, String motif, UUID nouvelleId) {
        this(type, montant, categorieId, moyen, dateOperation, libelle, motif, nouvelleId, null, null);
    }

    public CorrectionCmd(String type, long montant, UUID categorieId, String moyen,
                         LocalDate dateOperation, String libelle, String motif, UUID nouvelleId,
                         String destination) {
        this(type, montant, categorieId, moyen, dateOperation, libelle, motif, nouvelleId, destination, null);
    }

    /**
     * Commande/DTO interne CorrectionDto utilise par l'API.
     * Proprietes utilisees :
     * - annulation (OperationDto) : operation de contrepassation creee
     * - nouvelle (OperationDto) : nouvelle operation issue de la correction
     */
    public record CorrectionDto(OperationDto annulation, OperationDto nouvelle) {}
}
