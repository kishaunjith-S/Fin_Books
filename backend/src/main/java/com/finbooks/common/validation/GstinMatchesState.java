package com.finbooks.common.validation;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

import jakarta.validation.Constraint;
import jakarta.validation.Payload;

/**
 * Our own Bean Validation rule, used like @NotBlank but on a whole class:
 * the GSTIN's first two digits must be the state code ("29..." needs state 29).
 *
 * It sits on the class because it compares two fields; a field annotation only sees
 * its own field. (Python comparison: a Pydantic @model_validator.)
 *
 * The three members below are required by the Bean Validation specification for every
 * constraint annotation.
 */
@Documented
@Target(ElementType.TYPE)
@Retention(RetentionPolicy.RUNTIME)                       // kept at runtime so the validator can see it
@Constraint(validatedBy = GstinMatchesStateValidator.class) // which class does the checking
public @interface GstinMatchesState {

    String message() default "must start with the selected state's code";

    Class<?>[] groups() default {};

    Class<? extends Payload>[] payload() default {};
}
