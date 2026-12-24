package com.finbooks.ledger;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.finbooks.audit.AuditAction;
import com.finbooks.audit.AuditEntity;
import com.finbooks.audit.AuditLog;
import com.finbooks.common.exception.BadRequestException;
import com.finbooks.common.exception.ConflictException;
import com.finbooks.common.exception.ResourceNotFoundException;
import com.finbooks.common.response.PageResponse;
import com.finbooks.ledger.JournalModels.CreateJournalRequest;
import com.finbooks.ledger.JournalModels.JournalLineRequest;
import com.finbooks.ledger.JournalModels.JournalLineResponse;
import com.finbooks.ledger.JournalModels.JournalResponse;
import com.finbooks.ledger.JournalModels.JournalSummary;
import com.finbooks.organization.CurrentOrganizationProvider;
import com.finbooks.organization.OrganizationService;

/**
 * Manual journals: entries people write themselves, for what no invoice, payment or
 * expense records (opening balances, the owner putting money in, a loan, GST paid to the
 * government, a correction). Like every entry they never change: a mistake is reversed.
 */
@Service
public class JournalService {

    private static final List<EntryKind> MANUAL_KINDS = List.of(EntryKind.MANUAL, EntryKind.MANUAL_REVERSED);
    private static final Sort NEWEST_FIRST = Sort.by(Sort.Direction.DESC, "entryDate", "id");

    private final JournalEntryRepository entryRepository;
    private final AccountRepository accountRepository;
    private final LedgerService ledgerService;
    private final AuditLog auditLog;
    private final OrganizationService organizationService;
    private final CurrentOrganizationProvider currentOrganizationProvider;

    public JournalService(JournalEntryRepository entryRepository, AccountRepository accountRepository,
            LedgerService ledgerService, OrganizationService organizationService,
            CurrentOrganizationProvider currentOrganizationProvider, AuditLog auditLog) {
        this.entryRepository = entryRepository;
        this.accountRepository = accountRepository;
        this.ledgerService = ledgerService;
        this.organizationService = organizationService;
        this.currentOrganizationProvider = currentOrganizationProvider;
        this.auditLog = auditLog;
    }

    @Transactional
    public JournalResponse createJournal(CreateJournalRequest request) {
        Map<Long, Account> accounts = accountsOf(request.lines());
        JournalEntry entry = new JournalEntry(organizationService.getCurrentOrganizationReference(), request.date(),
                EntryKind.MANUAL, null, request.description().trim(), null);

        BigDecimal debits = BigDecimal.ZERO;
        BigDecimal credits = BigDecimal.ZERO;
        for (int i = 0; i < request.lines().size(); i++) {
            JournalLineRequest line = request.lines().get(i);
            String where = "Line " + (i + 1) + ": ";
            BigDecimal debit = orZero(line.debit());
            BigDecimal credit = orZero(line.credit());
            if ((debit.signum() > 0) == (credit.signum() > 0)) {
                throw new BadRequestException(where + "enter either a debit or a credit");
            }
            Account account = accounts.get(line.accountId());
            if (account == null) {
                throw new BadRequestException(where + "account " + line.accountId() + " not found");
            }
            if (!account.isActive()) {
                throw new BadRequestException(where + account.getName() + " is inactive");
            }
            if (account.getSystemKey() == SystemAccount.RECEIVABLE) {
                throw new BadRequestException(where + "Accounts receivable follows invoices and payments only, "
                        + "so it always equals what customers owe");
            }
            entry.addLine(account, debit, credit);
            debits = debits.add(debit);
            credits = credits.add(credit);
        }
        if (debits.compareTo(credits) != 0) {
            throw new BadRequestException("Debits (" + debits.setScale(2) + ") and credits (" + credits.setScale(2)
                    + ") must be equal");
        }
        JournalEntry saved = entryRepository.save(entry);
        auditLog.record(AuditAction.JOURNAL_POSTED, AuditEntity.JOURNAL, saved.getId(), "Posted manual journal \""
                + saved.getDescription() + "\" dated " + saved.getEntryDate() + " for " + AuditLog.money(debits));
        return response(saved, null);
    }

    /** Posts the reversal of a manual journal, on the same date: together they cancel out. */
    @Transactional
    public JournalResponse reverseJournal(Long id) {
        JournalEntry entry = findEntry(id);
        if (entry.getKind() != EntryKind.MANUAL) {
            throw new BadRequestException(entry.getKind() == EntryKind.MANUAL_REVERSED
                    ? "This entry is itself a reversal"
                    : "This entry belongs to an invoice, payment or expense: void or delete that instead");
        }
        if (entryRepository.findReversalOf(id).isPresent()) {
            throw new ConflictException("This journal has already been reversed");
        }
        JournalEntry reversal = ledgerService.saveReversal(entry, EntryKind.MANUAL_REVERSED,
                "Reversed: " + entry.getDescription());
        auditLog.record(AuditAction.JOURNAL_REVERSED, AuditEntity.JOURNAL, entry.getId(),
                "Reversed manual journal \"" + entry.getDescription() + "\" dated " + entry.getEntryDate());
        return response(reversal, null);
    }

    /** Manual journals and their reversals, newest first. */
    @Transactional(readOnly = true)
    public PageResponse<JournalSummary> listJournals(Pageable pageable) {
        Page<JournalEntry> page = entryRepository.findByOrganizationIdAndKindIn(organizationId(), MANUAL_KINDS,
                PageRequest.of(pageable.getPageNumber(), pageable.getPageSize(), NEWEST_FIRST));
        Set<Long> ids = page.getContent().stream().map(JournalEntry::getId).collect(Collectors.toSet());
        Map<Long, Long> reversedBy = ids.isEmpty() ? Map.of()
                : entryRepository.findReversalsOf(ids).stream()
                        .collect(Collectors.toMap(JournalEntry::getReversesEntryId, JournalEntry::getId));
        return PageResponse.from(page, entry -> new JournalSummary(entry.getId(), entry.getEntryDate(),
                entry.getKind(), entry.getDescription(), totalDebit(entry), entry.getReversesEntryId(),
                reversedBy.get(entry.getId())));
    }

    /** Any entry of the organization, with its lines (the account ledger links here). */
    @Transactional(readOnly = true)
    public JournalResponse getJournal(Long id) {
        JournalEntry entry = findEntry(id);
        Long reversedBy = entryRepository.findReversalOf(id).map(JournalEntry::getId).orElse(null);
        return response(entry, reversedBy);
    }

    // --- helpers ---

    private Map<Long, Account> accountsOf(List<JournalLineRequest> lines) {
        Set<Long> ids = new HashSet<>();
        lines.forEach(line -> ids.add(line.accountId()));
        return accountRepository.findByOrganizationIdAndIdIn(organizationId(), ids).stream()
                .collect(Collectors.toMap(Account::getId, Function.identity()));
    }

    private JournalEntry findEntry(Long id) {
        return entryRepository.findByIdAndOrganizationId(id, organizationId())
                .orElseThrow(() -> new ResourceNotFoundException("Journal entry", id));
    }

    private static JournalResponse response(JournalEntry entry, Long reversedBy) {
        List<JournalLineResponse> lines = entry.getLines().stream()
                .map(line -> new JournalLineResponse(line.getAccount().getId(), line.getAccount().getCode(),
                        line.getAccount().getName(), line.getAccount().getType(), money(line.getDebit()),
                        money(line.getCredit())))
                .toList();
        BigDecimal credits = entry.getLines().stream().map(JournalLine::getCredit)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        return new JournalResponse(entry.getId(), entry.getEntryDate(), entry.getKind(), entry.getSourceId(),
                entry.getDescription(), entry.getReversesEntryId(), reversedBy, entry.getCreatedAt(), lines,
                totalDebit(entry), money(credits));
    }

    private static BigDecimal totalDebit(JournalEntry entry) {
        return money(entry.getLines().stream().map(JournalLine::getDebit).reduce(BigDecimal.ZERO, BigDecimal::add));
    }

    private static BigDecimal orZero(BigDecimal value) {
        return value == null ? BigDecimal.ZERO : value;
    }

    private static BigDecimal money(BigDecimal value) {
        return value.setScale(2, RoundingMode.UNNECESSARY);
    }

    private Long organizationId() {
        return currentOrganizationProvider.getCurrentOrganizationId();
    }
}
