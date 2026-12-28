package bf.noodo.epargne.api;

import bf.noodo.commun.validation.MontantFcfa;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * Commande de versement sur un noeud d'epargne (montant, moyen, date).
 * Proprietes utilisees :
 * - montant (BigDecimal) : montant en FCFA
 * - moyen (String) : moyen de paiement (ESPECES, MOBILE_MONEY, AUTRE)
 * - dateVersement (LocalDate) : date du versement
 */
public record VersementCmd(
        @NotNull @MontantFcfa @Digits(integer = 7, fraction = 0) BigDecimal montant,
        @NotNull @Pattern(regexp = "ESPECES|MOBILE_MONEY|AUTRE") String moyen,
        @NotNull LocalDate dateVersement
) {}
