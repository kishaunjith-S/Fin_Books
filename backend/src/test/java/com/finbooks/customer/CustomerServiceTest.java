package com.finbooks.customer;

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

/** Unit tests for CustomerService: Mockito mocks, no Spring, no database. */
@ExtendWith(MockitoExtension.class)
class CustomerServiceTest {

    private static final Long ORG_ID = 1L;

    @Mock
    private CustomerRepository customerRepository;

    @Mock
    private OrganizationService organizationService;

    private CustomerService customerService;
    private Organization organization;

    @BeforeEach
    void setUp() {
        customerService = new CustomerService(
                customerRepository, organizationService, new CurrentOrganizationProvider(ORG_ID));
        organization = new Organization("Demo Company", null, "29", "INR");
    }

    private static CustomerRequest request(String displayName, String gstin) {
        return new CustomerRequest(CustomerType.BUSINESS, displayName, "  ", " a@acme.com ", "",
                gstin, "29", "12 MG Road", null, "Bengaluru", "560001", 30);
    }

    @Test
    void createSavesCustomerForCurrentOrganizationWithCleanedValues() {
        when(organizationService.getCurrentOrganizationReference()).thenReturn(organization);
        when(customerRepository.save(any(Customer.class))).thenAnswer(invocation -> invocation.getArgument(0));

        CustomerResponse response = customerService.createCustomer(request("  Acme Pvt Ltd ", "29abcde1234f1z5"));

        // Capture the object passed to save() to inspect exactly what would be stored.
        ArgumentCaptor<Customer> saved = ArgumentCaptor.forClass(Customer.class);
        verify(customerRepository).save(saved.capture());
        Customer customer = saved.getValue();

        assertThat(customer.getOrganization()).isSameAs(organization);
        assertThat(customer.getDisplayName()).isEqualTo("Acme Pvt Ltd");
        assertThat(customer.getGstin()).isEqualTo("29ABCDE1234F1Z5");
        assertThat(customer.getCompanyName()).isNull();   // "  " -> NULL
        assertThat(customer.getPhone()).isNull();         // ""   -> NULL
        assertThat(customer.getEmail()).isEqualTo("a@acme.com");
        assertThat(customer.isActive()).isTrue();
        assertThat(response.paymentTermsDays()).isEqualTo(30);
    }

    @Test
    void createRejectsDuplicateDisplayNameIgnoringCase() {
        when(customerRepository.existsByOrganizationIdAndDisplayNameIgnoreCase(ORG_ID, "ACME PVT LTD"))
                .thenReturn(true);

        assertThatThrownBy(() -> customerService.createCustomer(request("ACME PVT LTD", null)))
                .isInstanceOf(ConflictException.class)
                .hasMessageContaining("already exists");
        verify(customerRepository, never()).save(any());
    }

    @Test
    void createRejectsDuplicateGstinInSameOrganization() {
        when(customerRepository.existsByOrganizationIdAndGstin(ORG_ID, "29ABCDE1234F1Z5")).thenReturn(true);

        assertThatThrownBy(() -> customerService.createCustomer(request("Acme", "29ABCDE1234F1Z5")))
                .isInstanceOf(ConflictException.class)
                .hasMessageContaining("GSTIN");
        verify(customerRepository, never()).save(any());
    }

    @Test
    void createSkipsGstinCheckWhenGstinIsBlank() {
        when(organizationService.getCurrentOrganizationReference()).thenReturn(organization);
        when(customerRepository.save(any(Customer.class))).thenAnswer(invocation -> invocation.getArgument(0));

        customerService.createCustomer(request("Priya Sharma", ""));

        verify(customerRepository, never()).existsByOrganizationIdAndGstin(anyLong(), anyString());
    }

    @Test
    void getCustomerOfAnotherOrganizationIsNotFound() {
        // The repository only searches inside ORG_ID, so another organization's customer comes back empty.
        when(customerRepository.findByIdAndOrganizationId(99L, ORG_ID)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> customerService.getCustomer(99L))
                .isInstanceOf(ResourceNotFoundException.class)
                .hasMessage("Customer with id 99 was not found");
    }

    @Test
    void updateAllowsKeepingItsOwnNameButRejectsAnotherCustomersName() {
        Customer existing = new Customer(organization);
        when(customerRepository.findByIdAndOrganizationId(5L, ORG_ID)).thenReturn(Optional.of(existing));
        when(customerRepository.existsByOrganizationIdAndDisplayNameIgnoreCaseAndIdNot(ORG_ID, "Globex", 5L))
                .thenReturn(true);

        assertThatThrownBy(() -> customerService.updateCustomer(5L, request("Globex", null)))
                .isInstanceOf(ConflictException.class);
        assertThat(existing.getDisplayName()).isNull(); // unchanged
    }

    @Test
    void deactivateAndActivateFlipTheActiveFlag() {
        Customer existing = new Customer(organization);
        when(customerRepository.findByIdAndOrganizationId(5L, ORG_ID)).thenReturn(Optional.of(existing));

        assertThat(customerService.deactivateCustomer(5L).active()).isFalse();
        assertThat(customerService.activateCustomer(5L).active()).isTrue();
    }

    @Test
    void deleteRemovesOnlyAnExistingCustomerOfThisOrganization() {
        Customer existing = new Customer(organization);
        when(customerRepository.findByIdAndOrganizationId(5L, ORG_ID)).thenReturn(Optional.of(existing));

        customerService.deleteCustomer(5L);

        verify(customerRepository).delete(existing);
    }

    @Test
    void listRejectsSortingByUnknownField() {
        PageRequest pageable = PageRequest.of(0, 20, Sort.by("password"));

        assertThatThrownBy(() -> customerService.listCustomers(null, null, null, pageable))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("password");
    }
}
