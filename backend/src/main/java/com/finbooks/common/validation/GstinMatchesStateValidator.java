package com.finbooks.common.validation;

import java.util.regex.Pattern;

import jakarta.validation.ConstraintValidator;
import jakarta.validation.ConstraintValidatorContext;

/**
 * The logic behind @GstinMatchesState. Spring creates it and calls isValid() during @Valid.
 * The error is attached to the "gstin" field, not the class, so it arrives in the API's
 * fieldErrors as "gstin" and the form shows it under the GSTIN input.
 */
public class GstinMatchesStateValidator implements ConstraintValidator<GstinMatchesState, GstRegistration> {

    private static final Pattern GSTIN = Pattern.compile("^(?i)[0-9]{2}[A-Z]{5}[0-9]{4}[A-Z][1-9A-Z]Z[0-9A-Z]$");

    @Override
    public boolean isValid(GstRegistration value, ConstraintValidatorContext context) {
        if (value == null || value.gstin() == null || value.stateCode() == null) {
            return true;   // nothing to compare; @NotBlank reports a missing state
        }
        String gstin = value.gstin().trim();
        if (!GSTIN.matcher(gstin).matches()) {
            return true;   // empty (not registered) or malformed: the field's @Pattern reports it
        }
        if (gstin.startsWith(value.stateCode())) {
            return true;
        }

        // Replace the default class-level error with one on the gstin field.
        context.disableDefaultConstraintViolation();
        context.buildConstraintViolationWithTemplate(context.getDefaultConstraintMessageTemplate())
                .addPropertyNode("gstin")
                .addConstraintViolation();
        return false;
    }
}
