package bf.noodo.compte.api;

import bf.noodo.commun.validation.TelephoneBf;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * Commande de modification du profil (nom, telephone, mot de passe actuel si necessaire).
 * Proprietes utilisees :
 * - nom (String) : nom affiche
 * - telephone (String) : numero de telephone
 * - motDePasseActuel (String) : mot de passe actuel pour verification
 */
public record ProfilModificationCmd(
        @NotBlank @Size(min = 2, max = 80) String nom,
        @TelephoneBf String telephone,
        String motDePasseActuel
) {}
