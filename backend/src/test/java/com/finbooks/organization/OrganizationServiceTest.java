package com.finbooks.organization;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.finbooks.audit.AuditLog;
import com.finbooks.common.exception.ConflictException;
import com.finbooks.common.exception.ResourceNotFoundException;

/**
 * Unit tests for OrganizationService: no Spring, no database.
 * The repository is a Mockito mock, so each test decides exactly what it returns.
 */
@ExtendWith(MockitoExtension.class)
class OrganizationServiceTest {

    private static final Long ORG_ID = 1L;

    @Mock
    private AuditLog auditLog;

    @Mock
    private OrganizationRepository organizationRepository;

    private OrganizationService organizationService;
    private Organization organization;

    @BeforeEach
    void setUp() {
        // Plain constructor calls: constructor injection makes the service easy to build in tests.
        CurrentOrganizationProvider currentOrganization = () -> ORG_ID;
        organizationService = new OrganizationService(organizationRepository, currentOrganization, auditLog);
        organization = new Organization("Demo Company", null, "29", "INR");
    }

    @Test
    void getCurrentOrganizationReturnsItsDetails() {
        when(organizationRepository.findById(ORG_ID)).thenReturn(Optional.of(organization));

        OrganizationResponse response = organizationService.getCurrentOrganization();

        assertThat(response.name()).isEqualTo("Demo Company");
        assertThat(response.stateCode()).isEqualTo("29");
        assertThat(response.currencyCode()).isEqualTo("INR");
    }

    @Test
    void getCurrentOrganizationThrowsWhenItDoesNotExist() {
        when(organizationRepository.findById(ORG_ID)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> organizationService.getCurrentOrganization())
                .isInstanceOf(ResourceNotFoundException.class)
                .hasMessage("Organization with id 1 was not found");
    }

    @Test
    void updateChangesProfileTrimsNameAndUpperCasesGstin() {
        when(organizationRepository.findById(ORG_ID)).thenReturn(Optional.of(organization));
        when(organizationRepository.existsByGstinAndIdNot("29ABCDE1234F1Z5", null)).thenReturn(false);

        OrganizationResponse response = organizationService.updateCurrentOrganization(
                new UpdateOrganizationRequest("  Sharma Traders  ", "29abcde1234f1z5", "29"));

        assertThat(response.name()).isEqualTo("Sharma Traders");
        assertThat(response.gstin()).isEqualTo("29ABCDE1234F1Z5");
        assertThat(organization.getName()).isEqualTo("Sharma Traders");
    }

    @Test
    void updateStoresBlankGstinAsNullAndSkipsDuplicateCheck() {
        when(organizationRepository.findById(ORG_ID)).thenReturn(Optional.of(organization));

        OrganizationResponse response = organizationService.updateCurrentOrganization(
                new UpdateOrganizationRequest("Demo Company", "  ", "33"));

        assertThat(response.gstin()).isNull();
        assertThat(response.stateCode()).isEqualTo("33");
        verify(organizationRepository, never()).existsByGstinAndIdNot(anyString(), anyLong());
    }

    @Test
    void updateRejectsGstinUsedByAnotherOrganization() {
        when(organizationRepository.findById(ORG_ID)).thenReturn(Optional.of(organization));
        when(organizationRepository.existsByGstinAndIdNot("29ABCDE1234F1Z5", null)).thenReturn(true);

        assertThatThrownBy(() -> organizationService.updateCurrentOrganization(
                new UpdateOrganizationRequest("Sharma Traders", "29ABCDE1234F1Z5", "29")))
                .isInstanceOf(ConflictException.class);

        // The profile must stay unchanged when the update is rejected.
        assertThat(organization.getName()).isEqualTo("Demo Company");
    }
}
