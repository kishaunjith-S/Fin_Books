package com.finbooks.expense;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.finbooks.audit.AuditAction;
import com.finbooks.audit.AuditEntity;
import com.finbooks.audit.AuditLog;
import com.finbooks.common.exception.BadRequestException;
import com.finbooks.common.time.IndianDates;
import com.finbooks.common.exception.ResourceNotFoundException;
import com.finbooks.common.response.PageResponse;
import com.finbooks.ledger.AccountRef;
import com.finbooks.ledger.EntryKind;
import com.finbooks.ledger.LedgerService;
import com.finbooks.ledger.Posting;
import com.finbooks.ledger.SystemAccount;
import com.finbooks.organization.CurrentOrganizationProvider;
import com.finbooks.organization.OrganizationService;
import com.finbooks.tax.GstCalculator;
import com.finbooks.vendor.Vendor;
import com.finbooks.vendor.VendorService;

/**
 * Business rules for expenses. Every operation is limited to the current organization.
 *
 * GST: only a vendor with a GSTIN can charge it. Vendor in the organization's state →
 * CGST + SGST, another state → IGST. No vendor, or a vendor without a GSTIN → no tax, and
 * the rate is stored as 0 (the rate actually charged), like invoices from an unregistered seller.
 */
@Service
public class ExpenseService {

    private static final Set<String> SORTABLE_FIELDS = Set.of("id", "expenseDate", "amount", "total", "createdAt");

    private final ExpenseRepository expenseRepository;
    private final ExpenseCategoryService categoryService;
    private final VendorService vendorService;
    private final OrganizationService organizationService;
    private final CurrentOrganizationProvider currentOrganizationProvider;
    private final LedgerService ledgerService;
    private final AuditLog auditLog;
    private final Clock clock;

    public ExpenseService(
            ExpenseRepository expenseRepository,
            ExpenseCategoryService categoryService,
            VendorService vendorService,
            OrganizationService organizationService,
            CurrentOrganizationProvider currentOrganizationProvider,
            LedgerService ledgerService,
            AuditLog auditLog,
            Clock clock) {
        this.expenseRepository = expenseRepository;
        this.categoryService = categoryService;
        this.vendorService = vendorService;
        this.organizationService = organizationService;
        this.currentOrganizationProvider = currentOrganizationProvider;
        this.ledgerService = ledgerService;
        this.auditLog = auditLog;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public PageResponse<ExpenseResponse> listExpenses(String search, Long categoryId, Long vendorId,
            LocalDate from, LocalDate to, Pageable pageable) {
        checkSortFields(pageable.getSort());
        if (from != null && to != null && from.isAfter(to)) {
            throw new BadRequestException("The 'from' date must be on or before the 'to' date");
        }

        List<Specification<Expense>> conditions = new ArrayList<>();
        conditions.add(ExpenseSpecifications.belongsTo(currentOrganizationId()));
        if (search != null && !search.isBlank()) {
            conditions.add(ExpenseSpecifications.matchesSearch(search));
        }
        if (categoryId != null) {
            conditions.add(ExpenseSpecifications.inCategory(categoryId));
        }
        if (vendorId != null) {
            conditions.add(ExpenseSpecifications.forVendor(vendorId));
        }
        if (from != null) {
            conditions.add(ExpenseSpecifications.onOrAfter(from));
        }
        if (to != null) {
            conditions.add(ExpenseSpecifications.onOrBefore(to));
        }

        Page<Expense> page = expenseRepository.findAll(Specification.allOf(conditions), pageable);
        return PageResponse.from(page, ExpenseResponse::from);
    }

    @Transactional(readOnly = true)
    public ExpenseResponse getExpense(Long id) {
        return ExpenseResponse.from(findExpense(id));
    }

    @Transactional
    public ExpenseResponse createExpense(ExpenseRequest request) {
        Expense expense = new Expense(organizationService.getCurrentOrganizationReference());
        applyRequest(expense, request);
        Expense saved = expenseRepository.save(expense);
        ledgerService.post(EntryKind.EXPENSE_RECORDED, saved.getId(), saved.getExpenseDate(), describe(saved),
                postings(saved));
        auditLog.record(AuditAction.EXPENSE_RECORDED, AuditEntity.EXPENSE, saved.getId(),
                "Recorded " + AuditLog.money(saved.getTotal()) + " " + describe(saved));
        return ExpenseResponse.from(saved);
    }

    @Transactional
    public ExpenseResponse updateExpense(Long id, ExpenseRequest request) {
        Expense expense = findExpense(id);
        applyRequest(expense, request);
        expenseRepository.flush(); // runs @PreUpdate now, so the response shows the new updatedAt
        ledgerService.repost(EntryKind.EXPENSE_RECORDED, expense.getId(), EntryKind.EXPENSE_REVERSED,
                expense.getExpenseDate(), describe(expense), postings(expense));
        auditLog.record(AuditAction.EXPENSE_UPDATED, AuditEntity.EXPENSE, expense.getId(),
                "Changed " + describe(expense) + ", now " + AuditLog.money(expense.getTotal()));
        return ExpenseResponse.from(expense);
    }

    @Transactional
    public void deleteExpense(Long id) {
        Expense expense = findExpense(id);
        ledgerService.reverse(EntryKind.EXPENSE_RECORDED, id, EntryKind.EXPENSE_REVERSED,
                "Deleted: " + describe(expense));
        auditLog.record(AuditAction.EXPENSE_DELETED, AuditEntity.EXPENSE, id,
                "Deleted " + AuditLog.money(expense.getTotal()) + " " + describe(expense) + " of " + expense.getExpenseDate());
        expenseRepository.delete(expense);
    }

    /** POST /api/expenses/preview: the tax saving would work out. Saves nothing. */
    @Transactional(readOnly = true)
    public ExpenseTaxResponse previewTax(ExpenseTaxRequest request) {
        Vendor vendor = request.vendorId() == null ? null : vendorService.getVendorForExpense(request.vendorId());
        Expense expense = new Expense(organizationService.getCurrentOrganizationReference());
        applyTax(expense, vendor, request.amount(), request.gstRate());
        return ExpenseTaxResponse.from(expense);
    }

    // --- helpers ---

    /** The category's expense and the GST paid (claimable as input tax), paid out of cash or bank. */
    private static List<Posting> postings(Expense expense) {
        return List.of(
                Posting.debit(AccountRef.expenseCategory(expense.getCategory().getId()), expense.getAmount()),
                Posting.debit(SystemAccount.INPUT_CGST, expense.getCgstAmount()),
                Posting.debit(SystemAccount.INPUT_SGST, expense.getSgstAmount()),
                Posting.debit(SystemAccount.INPUT_IGST, expense.getIgstAmount()),
                Posting.credit(SystemAccount.forPaymentMode(expense.getMode()), expense.getTotal()));
    }

    private static String describe(Expense expense) {
        String description = expense.getDescription();
        return "Expense: " + expense.getCategory().getName() + (description == null ? "" : " - " + description);
    }

    private void applyRequest(Expense expense, ExpenseRequest request) {
        // India's date, not the server's (UTC): at 00:30 in India, today is already the new day.
        if (request.expenseDate().isAfter(IndianDates.today(clock))) {
            throw new BadRequestException("The expense date cannot be in the future");
        }

        // An inactive category or vendor may stay on an expense that already has it,
        // but cannot be newly chosen.
        ExpenseCategory category = categoryService.getCategoryForExpense(request.categoryId());
        if (!category.isActive() && !category.getId().equals(currentCategoryId(expense))) {
            throw new BadRequestException("Category '" + category.getName() + "' is inactive; choose another or activate it");
        }

        Vendor vendor = null;
        if (request.vendorId() != null) {
            vendor = vendorService.getVendorForExpense(request.vendorId());
            if (!vendor.isActive() && !vendor.getId().equals(currentVendorId(expense))) {
                throw new BadRequestException("Vendor '" + vendor.getDisplayName() + "' is inactive; choose another or activate them");
            }
        }

        expense.setDetails(request.expenseDate(), category, vendor, blankToNull(request.description()),
                request.mode(), blankToNull(request.reference()), blankToNull(request.notes()));
        applyTax(expense, vendor, request.amount(), request.gstRate());
    }

    private void applyTax(Expense expense, Vendor vendor, BigDecimal amount, BigDecimal requestedRate) {
        boolean vendorChargesGst = vendor != null && vendor.getGstin() != null;
        BigDecimal rate = vendorChargesGst ? requestedRate.setScale(2, RoundingMode.UNNECESSARY) : new BigDecimal("0.00");
        boolean sameState = vendorChargesGst
                && vendor.getStateCode().equals(organizationService.getCurrentOrganization().stateCode());

        GstCalculator.LineTax tax = GstCalculator.calculateLine(
                BigDecimal.ONE, amount.setScale(2, RoundingMode.UNNECESSARY), rate, sameState);
        expense.setAmounts(rate, tax);
    }

    // Ids, not the objects: the stored link may be a Hibernate proxy, a different object
    // from the one just loaded. Reading a proxy's id does not load it from the database.
    private static Long currentCategoryId(Expense expense) {
        return expense.getCategory() == null ? null : expense.getCategory().getId();
    }

    private static Long currentVendorId(Expense expense) {
        return expense.getVendor() == null ? null : expense.getVendor().getId();
    }

    private Expense findExpense(Long id) {
        return expenseRepository.findByIdAndOrganizationId(id, currentOrganizationId())
                .orElseThrow(() -> new ResourceNotFoundException("Expense", id));
    }

    private Long currentOrganizationId() {
        return currentOrganizationProvider.getCurrentOrganizationId();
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
}
