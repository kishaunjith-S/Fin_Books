package com.finbooks.customer;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.finbooks.common.exception.BadRequestException;
import com.finbooks.common.exception.ConflictException;
import com.finbooks.common.exception.ResourceNotFoundException;
import com.finbooks.common.response.PageResponse;
import com.finbooks.organization.CurrentOrganizationProvider;
import com.finbooks.organization.OrganizationService;

/** Business rules for customers. Every operation is limited to the current organization. */
@Service
public class CustomerService {

    /** Fields the list may be sorted by. Anything else is rejected with 400. */
    private static final Set<String> SORTABLE_FIELDS =
            Set.of("displayName", "companyName", "email", "createdAt", "updatedAt");

    private final CustomerRepository customerRepository;
    private final OrganizationService organizationService;
    private final CurrentOrganizationProvider currentOrganizationProvider;

    public CustomerService(
            CustomerRepository customerRepository,
            OrganizationService organizationService,
            CurrentOrganizationProvider currentOrganizationProvider) {
        this.customerRepository = customerRepository;
        this.organizationService = organizationService;
        this.currentOrganizationProvider = currentOrganizationProvider;
    }

    @Transactional(readOnly = true)
    public PageResponse<CustomerResponse> listCustomers(
            String search, CustomerType type, Boolean active, Pageable pageable) {

        checkSortFields(pageable.getSort());

        List<Specification<Customer>> conditions = new ArrayList<>();
        conditions.add(CustomerSpecifications.belongsTo(currentOrganizationId()));
        if (search != null && !search.isBlank()) {
            conditions.add(CustomerSpecifications.matchesSearch(search));
        }
        if (type != null) {
            conditions.add(CustomerSpecifications.hasType(type));
        }
        if (active != null) {
            conditions.add(CustomerSpecifications.isActive(active));
        }

        Page<Customer> page = customerRepository.findAll(Specification.allOf(conditions), pageable);
        return PageResponse.from(page, CustomerResponse::from);
    }

    @Transactional(readOnly = true)
    public CustomerResponse getCustomer(Long id) {
        return CustomerResponse.from(findCustomer(id));
    }

    @Transactional
    public CustomerResponse createCustomer(CustomerRequest request) {
        Long organizationId = currentOrganizationId();
        String displayName = request.displayName().trim();
        String gstin = normalizeGstin(request.gstin());

        if (customerRepository.existsByOrganizationIdAndDisplayNameIgnoreCase(organizationId, displayName)) {
            throw duplicateName(displayName);
        }
        if (gstin != null && customerRepository.existsByOrganizationIdAndGstin(organizationId, gstin)) {
            throw duplicateGstin(gstin);
        }

        Customer customer = new Customer(organizationService.getCurrentOrganizationReference());
        applyDetails(customer, request, displayName, gstin);

        // save() runs the INSERT now (IDENTITY ids come from the database),
        // so the returned customer already has its id.
        return CustomerResponse.from(customerRepository.save(customer));
    }

    @Transactional
    public CustomerResponse updateCustomer(Long id, CustomerRequest request) {
        Long organizationId = currentOrganizationId();
        Customer customer = findCustomer(id);
        String displayName = request.displayName().trim();
        String gstin = normalizeGstin(request.gstin());

        if (customerRepository.existsByOrganizationIdAndDisplayNameIgnoreCaseAndIdNot(
                organizationId, displayName, id)) {
            throw duplicateName(displayName);
        }
        if (gstin != null && customerRepository.existsByOrganizationIdAndGstinAndIdNot(organizationId, gstin, id)) {
            throw duplicateGstin(gstin);
        }

        applyDetails(customer, request, displayName, gstin);
        return flushAndMap(customer);
    }

    @Transactional
    public CustomerResponse deactivateCustomer(Long id) {
        Customer customer = findCustomer(id);
        customer.deactivate();
        return flushAndMap(customer);
    }

    @Transactional
    public CustomerResponse activateCustomer(Long id) {
        Customer customer = findCustomer(id);
        customer.activate();
        return flushAndMap(customer);
    }

    /**
     * Permanent delete, meant for records created by mistake. Once invoices exist
     * (Phase 5), the foreign key from invoices will make the database refuse to delete
     * a customer with transactions; that surfaces as 409.
     */
    @Transactional
    public void deleteCustomer(Long id) {
        customerRepository.delete(findCustomer(id));
    }

    /**
     * For the invoice and payment modules: the customer entity, so an invoice or payment can
     * link to it. Backend-internal: never returned by a controller. Same 404 rule as above.
     */
    @Transactional(readOnly = true)
    public Customer getCustomerForInvoice(Long id) {
        return findCustomer(id);
    }

    // --- helpers ---

    /** Only finds customers of the current organization; others look "not found" (404, not 403). */
    private Customer findCustomer(Long id) {
        return customerRepository.findByIdAndOrganizationId(id, currentOrganizationId())
                .orElseThrow(() -> new ResourceNotFoundException("Customer", id));
    }

    private Long currentOrganizationId() {
        return currentOrganizationProvider.getCurrentOrganizationId();
    }

    /**
     * Dirty checking would write the changes at commit, but @PreUpdate (which sets
     * updatedAt) only runs at that flush. Flushing now makes the response show the
     * new updatedAt.
     */
    private CustomerResponse flushAndMap(Customer customer) {
        customerRepository.flush();
        return CustomerResponse.from(customer);
    }

    private static void applyDetails(Customer customer, CustomerRequest request, String displayName, String gstin) {
        customer.setCustomerType(request.customerType());
        customer.setDisplayName(displayName);
        customer.setCompanyName(blankToNull(request.companyName()));
        customer.setEmail(blankToNull(request.email()));
        customer.setPhone(blankToNull(request.phone()));
        customer.setGstin(gstin);
        customer.setStateCode(request.stateCode());
        customer.setBillingAddressLine1(blankToNull(request.billingAddressLine1()));
        customer.setBillingAddressLine2(blankToNull(request.billingAddressLine2()));
        customer.setBillingCity(blankToNull(request.billingCity()));
        customer.setBillingPostalCode(blankToNull(request.billingPostalCode()));
        customer.setPaymentTermsDays(request.paymentTermsDays().shortValue());
    }

    private static void checkSortFields(Sort sort) {
        for (Sort.Order order : sort) {
            if (!SORTABLE_FIELDS.contains(order.getProperty())) {
                throw new BadRequestException(
                        "Cannot sort by '" + order.getProperty() + "'. Allowed: " + SORTABLE_FIELDS);
            }
        }
    }

    private static String blankToNull(String value) {
        return (value == null || value.isBlank()) ? null : value.trim();
    }

    private static String normalizeGstin(String gstin) {
        String value = blankToNull(gstin);
        return value == null ? null : value.toUpperCase(Locale.ROOT);
    }

    private static ConflictException duplicateName(String displayName) {
        return new ConflictException("A customer named '" + displayName + "' already exists");
    }

    private static ConflictException duplicateGstin(String gstin) {
        return new ConflictException("A customer with GSTIN " + gstin + " already exists");
    }
}
