package com.finbooks.common.validation;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Set;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import com.finbooks.organization.UpdateOrganizationRequest;

import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import jakarta.validation.ValidatorFactory;

/** @GstinMatchesState on its own: a plain Bean Validation validator, no Spring. */
class GstinMatchesStateValidatorTest {

    private static ValidatorFactory factory;
    private static Validator validator;

    @BeforeAll
    static void createValidator() {
        factory = Validation.buildDefaultValidatorFactory();
        validator = factory.getValidator();
    }

    @AfterAll
    static void closeValidator() {
        factory.close();
    }

    private static Set<ConstraintViolation<UpdateOrganizationRequest>> check(String gstin, String stateCode) {
        return validator.validate(new UpdateOrganizationRequest("Demo Company", gstin, stateCode));
    }

    @Test
    void gstinOfTheSameStateIsValid() {
        assertThat(check("29AAAAA0000A1Z5", "29")).isEmpty();
        assertThat(check("29aaaaa0000a1z5", "29")).isEmpty();   // lower case is upper-cased later
    }

    @Test
    void gstinOfAnotherStateIsReportedOnTheGstinField() {
        Set<ConstraintViolation<UpdateOrganizationRequest>> violations = check("27AAAAA0000A1Z5", "29");

        assertThat(violations).hasSize(1);
        ConstraintViolation<UpdateOrganizationRequest> violation = violations.iterator().next();
        assertThat(violation.getPropertyPath()).hasToString("gstin");
        assertThat(violation.getMessage()).isEqualTo("must start with the selected state's code");
    }

    @Test
    void noGstinMeansNothingToCompare() {
        assertThat(check(null, "29")).isEmpty();
        assertThat(check("", "29")).isEmpty();
    }

    @Test
    void malformedGstinIsLeftToItsOwnPatternCheck() {
        // Exactly one error, from @Pattern, not a second one from @GstinMatchesState.
        assertThat(check("27ABC", "29")).extracting(ConstraintViolation::getMessage)
                .containsExactly("must be a valid 15-character GSTIN");
    }
}
