package com.finbooks.organization;

import java.util.Locale;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import com.finbooks.audit.AuditAction;
import com.finbooks.audit.AuditEntity;
import com.finbooks.audit.AuditLog;
import com.finbooks.common.exception.ConflictException;
import com.finbooks.common.exception.ResourceNotFoundException;

/** Business rules for the current organization's profile. */
@Service
public class OrganizationService {

    private final OrganizationRepository organizationRepository;
    private final CurrentOrganizationProvider currentOrganizationProvider;
    private final AuditLog auditLog;

    public OrganizationService(
            OrganizationRepository organizationRepository,
            CurrentOrganizationProvider currentOrganizationProvider,
            AuditLog auditLog) {
        this.organizationRepository = organizationRepository;
        this.currentOrganizationProvider = currentOrganizationProvider;
        this.auditLog = auditLog;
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

        String before = describe(organization);
        organization.updateProfile(request.name().trim(), gstin, request.stateCode());
        String after = describe(organization);
        if (!after.equals(before)) {
            auditLog.record(AuditAction.ORGANIZATION_UPDATED, AuditEntity.ORGANIZATION, organization.getId(),
                    "Changed the organization from " + before + " to " + after);
        }

        // No save() call: the entity was loaded inside this transaction, so Hibernate
        // tracks it and writes the changes with an UPDATE when the transaction commits
        // ("dirty checking").
        return OrganizationResponse.from(organization);
    }

    /**
     * For sign-up: a new organization (currency INR), before anyone is logged in to it.
     * Backend-internal: the auth module calls it and links the new user to it.
     */
    @Transactional
    public Organization createOrganization(String name, String gstin, String stateCode) {
        String normalizedGstin = normalizeGstin(gstin);
        if (normalizedGstin != null && organizationRepository.existsByGstin(normalizedGstin)) {
            throw new ConflictException("Another organization is already registered with GSTIN " + normalizedGstin);
        }
        return organizationRepository.save(new Organization(name.trim(), normalizedGstin, stateCode, "INR"));
    }

    /**
     * For the team module: locks the current organization's row until the caller's transaction
     * ends (see OrganizationRepository.findByIdForUpdate). MANDATORY: a lock outside a
     * transaction would be released at once, so calling this without one is a bug.
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public Organization lockCurrentOrganization() {
        Long organizationId = currentOrganizationProvider.getCurrentOrganizationId();
        return organizationRepository.findByIdForUpdate(organizationId)
                .orElseThrow(() -> new ResourceNotFoundException("Organization", organizationId));
    }

    /**
     * For other modules that need to link a new record to the current organization
     * (e.g. a new Customer). Returns a lazy reference: Hibernate only needs the id to
     * fill organization_id, so no SELECT is run. Backend-internal: never returned by
     * a controller.
     */
    public Organization getCurrentOrganizationReference() {
        return organizationRepository.getReferenceById(currentOrganizationProvider.getCurrentOrganizationId());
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

    /** "Asha Traders (GSTIN 29ABCDE1234F1Z5, state 29)", for the audit log. */
    private static String describe(Organization organization) {
        return organization.getName() + " (" + (organization.getGstin() == null ? "no GSTIN" : "GSTIN " + organization.getGstin())
                + ", state " + organization.getStateCode() + ")";
    }
}
