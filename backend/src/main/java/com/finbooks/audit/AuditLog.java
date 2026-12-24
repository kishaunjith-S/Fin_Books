package com.finbooks.audit;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;

import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import com.finbooks.common.response.PageResponse;
import com.finbooks.organization.CurrentOrganizationProvider;
import com.finbooks.user.CurrentUserProvider;

/**
 * Writes and reads the audit log. Services call record(...) right after making a change.
 *
 * MANDATORY: record joins the caller's transaction and refuses to run without one, so the
 * audit row and the change are saved together or not at all, like the ledger's entries.
 */
@Service
public class AuditLog {

    static final int SUMMARY_MAX = 300;

    private final AuditEventRepository repository;
    private final CurrentOrganizationProvider currentOrganizationProvider;
    private final CurrentUserProvider currentUserProvider;
    private final Clock clock;

    public AuditLog(AuditEventRepository repository, CurrentOrganizationProvider currentOrganizationProvider,
            CurrentUserProvider currentUserProvider, Clock clock) {
        this.repository = repository;
        this.currentOrganizationProvider = currentOrganizationProvider;
        this.currentUserProvider = currentUserProvider;
        this.clock = clock;
    }

    /** A change by the logged-in user, in their current organization. */
    @Transactional(propagation = Propagation.MANDATORY)
    public void record(AuditAction action, AuditEntity entityType, Long entityId, String summary) {
        recordFor(currentOrganizationProvider.getCurrentOrganizationId(), currentUserProvider.getCurrentUserId(),
                action, entityType, entityId, summary);
    }

    /**
     * For the moments with no logged-in user yet (signing up, accepting an invitation): the
     * caller says which organization and who.
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public void recordFor(Long organizationId, Long userId, AuditAction action, AuditEntity entityType,
            Long entityId, String summary) {
        repository.save(new AuditEvent(organizationId, userId, action, entityType, entityId,
                shorten(summary), clock.instant()));
    }

    @Transactional(readOnly = true)
    public PageResponse<AuditEventResponse> list(Pageable pageable) {
        // The order is fixed by the query; a ?sort= from the URL is ignored.
        Pageable unsorted = PageRequest.of(pageable.getPageNumber(), pageable.getPageSize());
        return PageResponse.from(repository.findPage(currentOrganizationProvider.getCurrentOrganizationId(),
                unsorted), event -> event);
    }

    /**
     * ₹2,50,000.00: rupees with Indian grouping (the last three digits, then pairs: lakh,
     * crore), as the frontend shows them. Java's en-IN format groups in threes (₹250,000.00).
     */
    public static String money(BigDecimal amount) {
        String digits = amount.abs().setScale(2, RoundingMode.HALF_UP).toPlainString();
        String rupees = digits.substring(0, digits.length() - 3);
        StringBuilder grouped = new StringBuilder(rupees.substring(Math.max(0, rupees.length() - 3)));
        for (int end = rupees.length() - 3; end > 0; end -= 2) {
            grouped.insert(0, rupees.substring(Math.max(0, end - 2), end) + ",");
        }
        return (amount.signum() < 0 ? "-₹" : "₹") + grouped + digits.substring(digits.length() - 3);
    }

    private static String shorten(String summary) {
        return summary.length() <= SUMMARY_MAX ? summary : summary.substring(0, SUMMARY_MAX - 1) + "…";
    }
}
