package bf.noodo.epargne.api;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;

import java.time.LocalDate;
import java.math.BigDecimal;

/**
 * Commande de modification d'un noeud d'epargne (nom, cible, date cible).
 * Proprietes utilisees :
 * - nom (String) : nom affiche
 * - cible (BigDecimal) : montant ou valeur cible
 * - dateCible (LocalDate) : date cible de l'objectif
 */
public record NoeudModificationCmd(
        @NotBlank @Size(min = 2, max = 60) String nom,
        @NotNull @DecimalMin("1") @DecimalMax("9223372036854775807") @Digits(integer = 19, fraction = 0) BigDecimal cible,
        @NotNull LocalDate dateCible
) {}
