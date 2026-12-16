package com.finbooks.organization;

import java.util.Locale;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.finbooks.common.exception.ConflictException;
import com.finbooks.common.exception.ResourceNotFoundException;

/** Business rules for the current organization's profile. */
@Service
public class OrganizationService {

    private final OrganizationRepository organizationRepository;
    private final CurrentOrganizationProvider currentOrganizationProvider;

    public OrganizationService(
            OrganizationRepository organizationRepository,
            CurrentOrganizationProvider currentOrganizationProvider) {
        this.organizationRepository = organizationRepository;
        this.currentOrganizationProvider = currentOrganizationProvider;
    }

    @Transactional(readOnly = true)
    public OrganizationResponse getCurrentOrganization() {
        return OrganizationResponse.from(findCurrentOrganization());
    }

    @Transactional
    public OrganizationResponse updateCurrentOrganization(UpdateOrganizationRequest request) {
        Organization organization = findCurrentOrganization();

        String gstin = normalizeGstin(request.gstin());
        if (gstin != null && organizationRepository.existsByGstinAndIdNot(gstin, organization.getId())) {
            throw new ConflictException("Another organization is already registered with GSTIN " + gstin);
        }

        organization.updateProfile(request.name().trim(), gstin, request.stateCode());

        // No save() call: the entity was loaded inside this transaction, so Hibernate
        // tracks it and writes the changes with an UPDATE when the transaction commits
        // ("dirty checking").
        return OrganizationResponse.from(organization);
    }

    private Organization findCurrentOrganization() {
        Long organizationId = currentOrganizationProvider.getCurrentOrganizationId();
        return organizationRepository.findById(organizationId)
                .orElseThrow(() -> new ResourceNotFoundException("Organization", organizationId));
    }

    /** Blank means "not registered" (stored as NULL); otherwise store upper case. */
    private static String normalizeGstin(String gstin) {
        if (gstin == null || gstin.isBlank()) {
            return null;
        }
        return gstin.trim().toUpperCase(Locale.ROOT);
    }
}
