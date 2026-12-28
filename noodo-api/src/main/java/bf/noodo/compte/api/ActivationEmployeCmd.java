package bf.noodo.compte.api;

import jakarta.validation.constraints.NotNull;

/**
 * Commande d'activation ou desactivation d'un employe.
 * Proprietes utilisees :
 * - actif (Boolean) : indique si l'element est actif
 */
public record ActivationEmployeCmd(@NotNull Boolean actif) {}
