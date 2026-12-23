package com.finbooks.vendor;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;

import com.finbooks.common.exception.BadRequestException;
import com.finbooks.common.exception.ConflictException;
import com.finbooks.common.exception.ResourceNotFoundException;
import com.finbooks.organization.CurrentOrganizationProvider;
import com.finbooks.organization.Organization;
import com.finbooks.organization.OrganizationService;

/** Unit tests for VendorService: Mockito mocks, no Spring, no database. */
@ExtendWith(MockitoExtension.class)
class VendorServiceTest {

    private static final Long ORG_ID = 1L;

    @Mock
    private VendorRepository vendorRepository;

    @Mock
    private OrganizationService organizationService;

    private VendorService vendorService;
    private Organization organization;

    @BeforeEach
    void setUp() {
        vendorService = new VendorService(vendorRepository, organizationService, new CurrentOrganizationProvider(ORG_ID));
        organization = new Organization("Demo Company", null, "29", "INR");
    }

    private static VendorRequest request(String displayName, String gstin) {
        return new VendorRequest(displayName, "", " Ravi Kumar ", " sales@steelco.in ", "",
                gstin, "27", "Plot 4, MIDC", null, "Pune", "411019", 15);
    }

    @Test
    void createSavesVendorForCurrentOrganizationWithCleanedValues() {
        when(organizationService.getCurrentOrganizationReference()).thenReturn(organization);
        when(vendorRepository.save(any(Vendor.class))).thenAnswer(invocation -> invocation.getArgument(0));

        VendorResponse response = vendorService.createVendor(request("  SteelCo Supplies ", "27abcde1234f1z5"));

        ArgumentCaptor<Vendor> saved = ArgumentCaptor.forClass(Vendor.class);
        verify(vendorRepository).save(saved.capture());
        Vendor vendor = saved.getValue();

        assertThat(vendor.getOrganization()).isSameAs(organization);
        assertThat(vendor.getDisplayName()).isEqualTo("SteelCo Supplies");
        assertThat(vendor.getContactPerson()).isEqualTo("Ravi Kumar");
        assertThat(vendor.getGstin()).isEqualTo("27ABCDE1234F1Z5");
        assertThat(vendor.getCompanyName()).isNull();   // "" -> NULL
        assertThat(vendor.getPhone()).isNull();
        assertThat(vendor.getEmail()).isEqualTo("sales@steelco.in");
        assertThat(vendor.isActive()).isTrue();
        assertThat(response.paymentTermsDays()).isEqualTo(15);
    }

    @Test
    void createRejectsDuplicateDisplayNameIgnoringCase() {
        when(vendorRepository.existsByOrganizationIdAndDisplayNameIgnoreCase(ORG_ID, "STEELCO SUPPLIES"))
                .thenReturn(true);

        assertThatThrownBy(() -> vendorService.createVendor(request("STEELCO SUPPLIES", null)))
                .isInstanceOf(ConflictException.class)
                .hasMessageContaining("already exists");
        verify(vendorRepository, never()).save(any());
    }

    @Test
    void createRejectsDuplicateGstinInSameOrganization() {
        when(vendorRepository.existsByOrganizationIdAndGstin(ORG_ID, "27ABCDE1234F1Z5")).thenReturn(true);

        assertThatThrownBy(() -> vendorService.createVendor(request("SteelCo", "27ABCDE1234F1Z5")))
                .isInstanceOf(ConflictException.class)
                .hasMessageContaining("GSTIN");
        verify(vendorRepository, never()).save(any());
    }

    @Test
    void createSkipsGstinCheckWhenGstinIsBlank() {
        when(organizationService.getCurrentOrganizationReference()).thenReturn(organization);
        when(vendorRepository.save(any(Vendor.class))).thenAnswer(invocation -> invocation.getArgument(0));

        vendorService.createVendor(request("Local Stationers", "  "));

        verify(vendorRepository, never()).existsByOrganizationIdAndGstin(anyLong(), anyString());
    }

    @Test
    void getVendorOfAnotherOrganizationIsNotFound() {
        when(vendorRepository.findByIdAndOrganizationId(99L, ORG_ID)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> vendorService.getVendor(99L))
                .isInstanceOf(ResourceNotFoundException.class)
                .hasMessage("Vendor with id 99 was not found");
    }

    @Test
    void updateRejectsAnotherVendorsNameAndLeavesVendorUnchanged() {
        Vendor existing = new Vendor(organization);
        when(vendorRepository.findByIdAndOrganizationId(5L, ORG_ID)).thenReturn(Optional.of(existing));
        when(vendorRepository.existsByOrganizationIdAndDisplayNameIgnoreCaseAndIdNot(ORG_ID, "Globex", 5L))
                .thenReturn(true);

        assertThatThrownBy(() -> vendorService.updateVendor(5L, request("Globex", null)))
                .isInstanceOf(ConflictException.class);
        assertThat(existing.getDisplayName()).isNull();
    }

    @Test
    void deactivateAndActivateFlipTheActiveFlag() {
        Vendor existing = new Vendor(organization);
        when(vendorRepository.findByIdAndOrganizationId(5L, ORG_ID)).thenReturn(Optional.of(existing));

        assertThat(vendorService.deactivateVendor(5L).active()).isFalse();
        assertThat(vendorService.activateVendor(5L).active()).isTrue();
    }

    @Test
    void deleteRemovesOnlyAnExistingVendorOfThisOrganization() {
        Vendor existing = new Vendor(organization);
        when(vendorRepository.findByIdAndOrganizationId(5L, ORG_ID)).thenReturn(Optional.of(existing));

        vendorService.deleteVendor(5L);

        verify(vendorRepository).delete(existing);
    }

    @Test
    void listRejectsSortingByUnknownField() {
        PageRequest pageable = PageRequest.of(0, 20, Sort.by("customerType"));

        assertThatThrownBy(() -> vendorService.listVendors(null, null, pageable))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("customerType");
    }
}
