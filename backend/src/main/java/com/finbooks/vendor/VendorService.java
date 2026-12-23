package com.finbooks.vendor;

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

/** Business rules for vendors. Every operation is limited to the current organization. */
@Service
public class VendorService {

    /** Fields the list may be sorted by. Anything else is rejected with 400. */
    private static final Set<String> SORTABLE_FIELDS =
            Set.of("displayName", "companyName", "contactPerson", "email", "createdAt", "updatedAt");

    private final VendorRepository vendorRepository;
    private final OrganizationService organizationService;
    private final CurrentOrganizationProvider currentOrganizationProvider;

    public VendorService(
            VendorRepository vendorRepository,
            OrganizationService organizationService,
            CurrentOrganizationProvider currentOrganizationProvider) {
        this.vendorRepository = vendorRepository;
        this.organizationService = organizationService;
        this.currentOrganizationProvider = currentOrganizationProvider;
    }

    @Transactional(readOnly = true)
    public PageResponse<VendorResponse> listVendors(String search, Boolean active, Pageable pageable) {
        checkSortFields(pageable.getSort());

        List<Specification<Vendor>> conditions = new ArrayList<>();
        conditions.add(VendorSpecifications.belongsTo(currentOrganizationId()));
        if (search != null && !search.isBlank()) {
            conditions.add(VendorSpecifications.matchesSearch(search));
        }
        if (active != null) {
            conditions.add(VendorSpecifications.isActive(active));
        }

        Page<Vendor> page = vendorRepository.findAll(Specification.allOf(conditions), pageable);
        return PageResponse.from(page, VendorResponse::from);
    }

    @Transactional(readOnly = true)
    public VendorResponse getVendor(Long id) {
        return VendorResponse.from(findVendor(id));
    }

    @Transactional
    public VendorResponse createVendor(VendorRequest request) {
        Long organizationId = currentOrganizationId();
        String displayName = request.displayName().trim();
        String gstin = normalizeGstin(request.gstin());

        if (vendorRepository.existsByOrganizationIdAndDisplayNameIgnoreCase(organizationId, displayName)) {
            throw duplicateName(displayName);
        }
        if (gstin != null && vendorRepository.existsByOrganizationIdAndGstin(organizationId, gstin)) {
            throw duplicateGstin(gstin);
        }

        Vendor vendor = new Vendor(organizationService.getCurrentOrganizationReference());
        applyDetails(vendor, request, displayName, gstin);
        return VendorResponse.from(vendorRepository.save(vendor));
    }

    @Transactional
    public VendorResponse updateVendor(Long id, VendorRequest request) {
        Long organizationId = currentOrganizationId();
        Vendor vendor = findVendor(id);
        String displayName = request.displayName().trim();
        String gstin = normalizeGstin(request.gstin());

        if (vendorRepository.existsByOrganizationIdAndDisplayNameIgnoreCaseAndIdNot(organizationId, displayName, id)) {
            throw duplicateName(displayName);
        }
        if (gstin != null && vendorRepository.existsByOrganizationIdAndGstinAndIdNot(organizationId, gstin, id)) {
            throw duplicateGstin(gstin);
        }

        applyDetails(vendor, request, displayName, gstin);
        return flushAndMap(vendor);
    }

    @Transactional
    public VendorResponse deactivateVendor(Long id) {
        Vendor vendor = findVendor(id);
        vendor.deactivate();
        return flushAndMap(vendor);
    }

    @Transactional
    public VendorResponse activateVendor(Long id) {
        Vendor vendor = findVendor(id);
        vendor.activate();
        return flushAndMap(vendor);
    }

    /**
     * Permanent delete for records created by mistake. Once expenses reference vendors
     * (Phase 6), their foreign keys will block deleting a vendor with transactions (409).
     */
    @Transactional
    public void deleteVendor(Long id) {
        vendorRepository.delete(findVendor(id));
    }

    /**
     * For the expense module: the vendor entity, so an expense can link to it and read its
     * GSTIN and state. Backend-internal: never returned by a controller. Same 404 rule as above.
     */
    @Transactional(readOnly = true)
    public Vendor getVendorForExpense(Long id) {
        return findVendor(id);
    }

    // --- helpers ---

    /** Only finds vendors of the current organization; others look "not found" (404, not 403). */
    private Vendor findVendor(Long id) {
        return vendorRepository.findByIdAndOrganizationId(id, currentOrganizationId())
                .orElseThrow(() -> new ResourceNotFoundException("Vendor", id));
    }

    private Long currentOrganizationId() {
        return currentOrganizationProvider.getCurrentOrganizationId();
    }

    /** Flush so @PreUpdate runs now and the response shows the new updatedAt. */
    private VendorResponse flushAndMap(Vendor vendor) {
        vendorRepository.flush();
        return VendorResponse.from(vendor);
    }

    private static void applyDetails(Vendor vendor, VendorRequest request, String displayName, String gstin) {
        vendor.setDisplayName(displayName);
        vendor.setCompanyName(blankToNull(request.companyName()));
        vendor.setContactPerson(blankToNull(request.contactPerson()));
        vendor.setEmail(blankToNull(request.email()));
        vendor.setPhone(blankToNull(request.phone()));
        vendor.setGstin(gstin);
        vendor.setStateCode(request.stateCode());
        vendor.setAddressLine1(blankToNull(request.addressLine1()));
        vendor.setAddressLine2(blankToNull(request.addressLine2()));
        vendor.setCity(blankToNull(request.city()));
        vendor.setPostalCode(blankToNull(request.postalCode()));
        vendor.setPaymentTermsDays(request.paymentTermsDays().shortValue());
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
        return new ConflictException("A vendor named '" + displayName + "' already exists");
    }

    private static ConflictException duplicateGstin(String gstin) {
        return new ConflictException("A vendor with GSTIN " + gstin + " already exists");
    }
}
