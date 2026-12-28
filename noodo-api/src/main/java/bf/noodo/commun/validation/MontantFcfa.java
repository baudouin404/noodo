package bf.noodo.commun.validation;

import jakarta.validation.Constraint;
import jakarta.validation.Payload;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Montant entier FCFA compris entre 1 et 2 000 000 (EX-04).
 */
@Documented
@Min(value = 1, message = "Le montant doit être supérieur à 0.")
@Max(value = 2_000_000L, message = "Le montant ne peut pas dépasser 2 000 000 F.")
@Constraint(validatedBy = {})
@Target({ElementType.FIELD, ElementType.PARAMETER, ElementType.RECORD_COMPONENT})
@Retention(RetentionPolicy.RUNTIME)
public @interface MontantFcfa {
    String message() default "Le montant doit être entre 1 et 2 000 000 F.";
    Class<?>[] groups() default {};
    Class<? extends Payload>[] payload() default {};
}
