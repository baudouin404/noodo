package bf.noodo.auth.api;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;

/**
 * Commande de connexion administrateur (telephone, mot de passe, code TOTP a 6 chiffres).
 * Proprietes utilisees :
 * - telephone (String) : numero de telephone
 * - motDePasse (String) : mot de passe
 * - codeMfa (String)
 */
public record AdminConnexionCmd(
        @NotBlank @Pattern(regexp = "\\+226[0-9]{8}") String telephone,
        @NotBlank String motDePasse,
        @NotBlank @Pattern(regexp = "[0-9]{6}") String codeMfa
) {}
