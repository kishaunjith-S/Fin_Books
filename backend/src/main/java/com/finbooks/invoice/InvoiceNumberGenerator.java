package com.finbooks.invoice;

import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/** Hands out consecutive invoice numbers, one organization at a time. */
@Component
class InvoiceNumberGenerator {

    private final InvoiceNumberSequenceRepository sequenceRepository;

    InvoiceNumberGenerator(InvoiceNumberSequenceRepository sequenceRepository) {
        this.sequenceRepository = sequenceRepository;
    }

    /**
     * MANDATORY: must run inside the caller's transaction (the issue), never its own.
     * Then the lock is held until the invoice is saved with its number, and a failure
     * rolls the counter back with everything else. Called without a transaction, Spring
     * throws instead of quietly handing out a number that could be lost.
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public String nextNumber(Long organizationId) {
        sequenceRepository.createIfMissing(organizationId);
        InvoiceNumberSequence sequence = sequenceRepository.findForUpdate(organizationId)
                .orElseThrow(() -> new IllegalStateException("No invoice counter for organization " + organizationId));
        // No save(): the row is managed, so the new next_number is written on commit.
        return sequence.takeNextNumber();
    }
}
