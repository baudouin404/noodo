package bf.noodo.commun.validation;

import jakarta.validation.Constraint;
import jakarta.validation.Payload;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Numéro de téléphone du Burkina Faso au format E.164 : +226XXXXXXXX (D-09).
 */
@Documented
@NotBlank(message = "Le numéro de téléphone est requis.")
@Pattern(regexp = "^\\+226[0-9]{8}$", message = "Format attendu : +226XXXXXXXX.")
@Constraint(validatedBy = {})
@Target({ElementType.FIELD, ElementType.PARAMETER, ElementType.RECORD_COMPONENT})
@Retention(RetentionPolicy.RUNTIME)
public @interface TelephoneBf {
    String message() default "Numéro de téléphone burkinabè invalide.";
    Class<?>[] groups() default {};
    Class<? extends Payload>[] payload() default {};
}
