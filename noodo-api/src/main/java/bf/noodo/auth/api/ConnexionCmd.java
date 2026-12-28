package bf.noodo.auth.api;

import jakarta.validation.constraints.NotBlank;

/**
 * Commande de connexion d'une utilisatrice (telephone et mot de passe).
 * Proprietes utilisees :
 * - telephone (String) : numero de telephone
 * - motDePasse (String) : mot de passe
 */
public record ConnexionCmd(
        @NotBlank(message = "Le numéro de téléphone est requis.") String telephone,
        @NotBlank(message = "Le mot de passe est requis.") String motDePasse
) {}
