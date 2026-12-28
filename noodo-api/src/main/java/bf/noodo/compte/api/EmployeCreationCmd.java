package bf.noodo.compte.api;

import bf.noodo.commun.validation.TelephoneBf;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * Commande de creation d'un employe (nom, telephone, mot de passe initial).
 * Proprietes utilisees :
 * - nom (String) : nom affiche
 * - telephone (String) : numero de telephone
 * - motDePasse (String) : mot de passe
 */
public record EmployeCreationCmd(
        @NotBlank @Size(min = 2, max = 80) String nom,
        @TelephoneBf String telephone,
        @NotBlank @Size(min = 8, max = 100)
        @Pattern(regexp = ".*\\d.*", message = "Le mot de passe doit contenir au moins un chiffre.")
        String motDePasse
) {}
