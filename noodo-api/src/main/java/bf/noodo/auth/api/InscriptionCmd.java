package bf.noodo.auth.api;

import bf.noodo.commun.validation.TelephoneBf;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.util.List;

/**
 * Commande d'inscription propriétaire (AUTH-01).
 */
public record InscriptionCmd(
        @NotBlank @Size(min = 2, max = 80) String nom,
        @TelephoneBf String telephone,
        @NotBlank @Size(min = 8, max = 100)
        @Pattern(regexp = ".*\\d.*", message = "Le mot de passe doit contenir au moins un chiffre.")
        String motDePasse,
        @NotBlank @Size(min = 2, max = 60) String activite,
        @NotEmpty List<@Valid ConsentementCmd> consentements
) {
    public record ConsentementCmd(
            @NotBlank String type,
            @NotNull Boolean accepte,
            @NotBlank String versionTexte
    ) {}
}
