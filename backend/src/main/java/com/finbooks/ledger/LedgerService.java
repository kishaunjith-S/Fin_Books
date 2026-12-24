package com.finbooks.ledger;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import com.finbooks.organization.CurrentOrganizationProvider;
import com.finbooks.organization.Organization;
import com.finbooks.organization.OrganizationService;

/**
 * Writes the ledger. The invoice, payment and expense services call it inside their own
 * transactions (Propagation.MANDATORY), so an event and its journal entry are saved
 * together or not at all: the books can never miss an invoice that exists, or the reverse.
 *
 * Entries are never changed. A record that is voided, deleted or edited gets a reversing
 * entry (debits and credits swapped), dated like the entry it reverses: it says "this never
 * happened", so every period's figures stay as if the mistake had not been made.
 */
@Service
public class LedgerService {

    private static final int FIRST_EXPENSE_CODE = 5000;
    private static final int EXPENSE_CODE_STEP = 10;

    private final AccountRepository accountRepository;
    private final JournalEntryRepository entryRepository;
    private final OrganizationService organizationService;
    private final CurrentOrganizationProvider currentOrganizationProvider;

    public LedgerService(AccountRepository accountRepository, JournalEntryRepository entryRepository,
            OrganizationService organizationService, CurrentOrganizationProvider currentOrganizationProvider) {
        this.accountRepository = accountRepository;
        this.entryRepository = entryRepository;
        this.organizationService = organizationService;
        this.currentOrganizationProvider = currentOrganizationProvider;
    }

    // --- posting ---

    /**
     * Posts an entry for a record (invoice, payment, expense). Zero lines are left out; if
     * every line is zero (an invoice of 0.00) nothing is posted. Debits must equal credits:
     * that is a bug in the caller, not a user error, so it throws IllegalStateException
     * (and the database would refuse it at commit anyway).
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public void post(EntryKind kind, Long sourceId, LocalDate date, String description, List<Posting> postings) {
        List<Posting> lines = postings.stream().filter(p -> !p.isZero()).toList();
        if (lines.isEmpty()) {
            return;
        }
        BigDecimal debits = lines.stream().map(Posting::debit).reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal credits = lines.stream().map(Posting::credit).reduce(BigDecimal.ZERO, BigDecimal::add);
        if (debits.compareTo(credits) != 0) {
            throw new IllegalStateException(kind + " " + sourceId + " does not balance: debits " + debits
                    + ", credits " + credits);
        }

        Long organizationId = currentOrganizationId();
        JournalEntry entry = new JournalEntry(organizationService.getCurrentOrganizationReference(), date, kind,
                sourceId, description, null);
        Map<AccountRef, Account> accounts = new HashMap<>();
        for (Posting posting : lines) {
            Account account = accounts.computeIfAbsent(posting.account(), ref -> findAccount(organizationId, ref));
            entry.addLine(account, posting.debit(), posting.credit());
        }
        entryRepository.save(entry);
    }

    /**
     * Reverses the open entry of a record (for example its INVOICE_ISSUED entry when it is
     * voided). Does nothing if the record has no open entry (an invoice of 0.00 was never posted).
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public void reverse(EntryKind kind, Long sourceId, EntryKind reversalKind, String description) {
        entryRepository.findOpenEntry(currentOrganizationId(), kind, sourceId)
                .ifPresent(entry -> saveReversal(entry, reversalKind, description));
    }

    /**
     * For an edited record: if its posting changed (date, accounts or amounts), reverses the
     * old entry and posts the new one. An edit that changes no figure (only the notes, say)
     * posts nothing, so the ledger is not filled with pairs that cancel out.
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public void repost(EntryKind kind, Long sourceId, EntryKind reversalKind, LocalDate date, String description,
            List<Posting> postings) {
        Long organizationId = currentOrganizationId();
        var open = entryRepository.findOpenEntry(organizationId, kind, sourceId);
        if (open.isPresent() && samePosting(open.get(), date, postings, organizationId)) {
            return;
        }
        open.ifPresent(entry -> saveReversal(entry, reversalKind, "Changed: " + entry.getDescription()));
        post(kind, sourceId, date, description, postings);
    }

    /** The reversing entry of entry: same date, debits and credits swapped. Also used for manual journals. */
    JournalEntry saveReversal(JournalEntry entry, EntryKind reversalKind, String description) {
        JournalEntry reversal = new JournalEntry(organizationService.getCurrentOrganizationReference(),
                entry.getEntryDate(), reversalKind, entry.getSourceId(), description, entry.getId());
        for (JournalLine line : entry.getLines()) {
            reversal.addLine(line.getAccount(), line.getCredit(), line.getDebit());
        }
        return entryRepository.save(reversal);
    }

    private boolean samePosting(JournalEntry entry, LocalDate date, List<Posting> postings, Long organizationId) {
        if (!entry.getEntryDate().equals(date)) {
            return false;
        }
        List<Posting> lines = postings.stream().filter(p -> !p.isZero()).toList();
        if (lines.size() != entry.getLines().size()) {
            return false;
        }
        for (int i = 0; i < lines.size(); i++) {
            JournalLine old = entry.getLines().get(i);
            Posting now = lines.get(i);
            if (!Objects.equals(old.getAccount().getId(), findAccount(organizationId, now.account()).getId())
                    || old.getDebit().compareTo(now.debit()) != 0 || old.getCredit().compareTo(now.credit()) != 0) {
                return false;
            }
        }
        return true;
    }

    // --- accounts ---

    /** For sign-up: the system accounts of a brand-new organization (the same chart V14 gave existing ones). */
    @Transactional(propagation = Propagation.MANDATORY)
    public void createDefaultAccounts(Organization organization) {
        accountRepository.saveAll(Arrays.stream(SystemAccount.values())
                .map(key -> Account.system(organization, key))
                .toList());
    }

    /** A new expense category gets its own expense account, numbered after the last (5000, 5010, ...). */
    @Transactional(propagation = Propagation.MANDATORY)
    public void createExpenseCategoryAccount(Organization organization, Long categoryId, String name) {
        Integer highest = accountRepository.findHighestExpenseCode(organization.getId());
        int code = highest == null ? FIRST_EXPENSE_CODE : highest + EXPENSE_CODE_STEP;
        accountRepository.saveAndFlush(Account.forExpenseCategory(organization, String.valueOf(code), categoryId, name));
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public void renameExpenseCategoryAccount(Long categoryId, String name) {
        accountRepository.findByOrganizationIdAndExpenseCategoryId(currentOrganizationId(), categoryId)
                .ifPresent(account -> account.rename(name));
    }

    /** Only for a category never used: its account then has no lines either. */
    @Transactional(propagation = Propagation.MANDATORY)
    public void deleteExpenseCategoryAccount(Long categoryId) {
        accountRepository.findByOrganizationIdAndExpenseCategoryId(currentOrganizationId(), categoryId)
                .ifPresent(account -> {
                    accountRepository.delete(account);
                    accountRepository.flush();
                });
    }

    // --- helpers ---

    private Account findAccount(Long organizationId, AccountRef ref) {
        return switch (ref) {
            case SystemAccount key -> accountRepository.findByOrganizationIdAndSystemKey(organizationId, key)
                    .orElseThrow(() -> new IllegalStateException("Organization " + organizationId + " has no "
                            + key + " account"));
            case AccountRef.ExpenseCategoryAccount category -> accountRepository
                    .findByOrganizationIdAndExpenseCategoryId(organizationId, category.categoryId())
                    .orElseThrow(() -> new IllegalStateException("Expense category " + category.categoryId()
                            + " has no account"));
        };
    }

    private Long currentOrganizationId() {
        return currentOrganizationProvider.getCurrentOrganizationId();
    }
}
