package com.finbooks.organization;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Instant;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;

/**
 * Web-layer tests for OrganizationController: URL mapping, JSON in/out and validation.
 * The service is replaced by a mock, so no business logic or database runs here.
 */
@WebMvcTest(OrganizationController.class)
// Web layer only: security filters are left out here and tested with the whole app in security/.
@AutoConfigureMockMvc(addFilters = false)
class OrganizationControllerTest {

    @Autowired
    private MockMvcTester mvc;

    @MockitoBean
    private OrganizationService organizationService;

    private final OrganizationResponse demo = new OrganizationResponse(
            1L, "Demo Company", null, "29", "INR",
            Instant.parse("2026-12-16T00:00:00Z"), Instant.parse("2026-12-16T00:00:00Z"));

    @Test
    void getReturnsTheCurrentOrganizationAsJson() {
        when(organizationService.getCurrentOrganization()).thenReturn(demo);

        MvcTestResult result = mvc.get().uri("/api/organization").exchange();

        assertThat(result).hasStatus(HttpStatus.OK);
        assertThat(result).bodyJson().extractingPath("$.name").isEqualTo("Demo Company");
        assertThat(result).bodyJson().extractingPath("$.stateCode").isEqualTo("29");
        assertThat(result).bodyJson().extractingPath("$.currencyCode").isEqualTo("INR");
    }

    @Test
    void putWithValidBodyReturnsTheUpdatedOrganization() {
        when(organizationService.updateCurrentOrganization(any())).thenReturn(demo);

        MvcTestResult result = mvc.put().uri("/api/organization")
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"name": "Demo Company", "gstin": "29ABCDE1234F1Z5", "stateCode": "29"}
                        """)
                .exchange();

        assertThat(result).hasStatus(HttpStatus.OK);
    }

    @Test
    void putWithInvalidFieldsReturns400AndNeverCallsTheService() {
        MvcTestResult result = mvc.put().uri("/api/organization")
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"name": "", "gstin": "12345", "stateCode": "KA"}
                        """)
                .exchange();

        assertThat(result).hasStatus(HttpStatus.BAD_REQUEST);
        assertThat(result).bodyJson().extractingPath("$.fieldErrors.name").isEqualTo("must not be blank");
        assertThat(result).bodyJson().extractingPath("$.fieldErrors.gstin")
                .isEqualTo("must be a valid 15-character GSTIN");
        assertThat(result).bodyJson().extractingPath("$.fieldErrors.stateCode")
                .isEqualTo("must be a 2-digit GST state code");
        verify(organizationService, never()).updateCurrentOrganization(any());
    }
}
