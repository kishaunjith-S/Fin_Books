package com.finbooks.expense;

import java.util.List;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.finbooks.common.exception.ConflictException;
import com.finbooks.common.exception.ResourceNotFoundException;
import com.finbooks.ledger.LedgerService;
import com.finbooks.organization.CurrentOrganizationProvider;
import com.finbooks.organization.Organization;
import com.finbooks.organization.OrganizationService;

/**
 * Business rules for expense categories. A short list per organization, so it is not paged.
 * A category that has expenses cannot be deleted; deactivate it instead.
 */
@Service
public class ExpenseCategoryService {

    /** Every new organization starts with these (V11 gave the same list to existing ones). */
    public static final List<String> DEFAULT_CATEGORY_NAMES = List.of("Rent", "Salaries", "Travel", "Office supplies",
            "Utilities", "Professional fees", "Marketing", "Software", "Other");

    private final ExpenseCategoryRepository categoryRepository;
    private final ExpenseRepository expenseRepository;
    private final OrganizationService organizationService;
    private final CurrentOrganizationProvider currentOrganizationProvider;
    private final LedgerService ledgerService;

    public ExpenseCategoryService(
            ExpenseCategoryRepository categoryRepository,
            ExpenseRepository expenseRepository,
            OrganizationService organizationService,
            CurrentOrganizationProvider currentOrganizationProvider,
            LedgerService ledgerService) {
        this.categoryRepository = categoryRepository;
        this.expenseRepository = expenseRepository;
        this.organizationService = organizationService;
        this.currentOrganizationProvider = currentOrganizationProvider;
        this.ledgerService = ledgerService;
    }

    /** All categories by name; with active given, only active (true) or inactive (false) ones. */
    @Transactional(readOnly = true)
    public List<ExpenseCategoryResponse> listCategories(Boolean active) {
        Long organizationId = currentOrganizationId();
        List<ExpenseCategory> categories = active == null
                ? categoryRepository.findByOrganizationIdOrderByNameAsc(organizationId)
                : categoryRepository.findByOrganizationIdAndActiveOrderByNameAsc(organizationId, active);
        return categories.stream().map(ExpenseCategoryResponse::from).toList();
    }

    @Transactional
    public ExpenseCategoryResponse createCategory(ExpenseCategoryRequest request) {
        String name = request.name().trim();
        if (categoryRepository.existsByOrganizationIdAndNameIgnoreCase(currentOrganizationId(), name)) {
            throw duplicateName(name);
        }
        Organization organization = organizationService.getCurrentOrganizationReference();
        ExpenseCategory category = categoryRepository.save(new ExpenseCategory(organization, name));
        ledgerService.createExpenseCategoryAccount(organization, category.getId(), name);
        return ExpenseCategoryResponse.from(category);
    }

    /** Renaming changes the name on every expense in it too: expenses link to the category. */
    @Transactional
    public ExpenseCategoryResponse renameCategory(Long id, ExpenseCategoryRequest request) {
        ExpenseCategory category = findCategory(id);
        String name = request.name().trim();
        if (categoryRepository.existsByOrganizationIdAndNameIgnoreCaseAndIdNot(currentOrganizationId(), name, id)) {
            throw duplicateName(name);
        }
        category.rename(name);
        ledgerService.renameExpenseCategoryAccount(id, name);
        return ExpenseCategoryResponse.from(category);
    }

    @Transactional
    public ExpenseCategoryResponse deactivateCategory(Long id) {
        ExpenseCategory category = findCategory(id);
        category.deactivate();
        return ExpenseCategoryResponse.from(category);
    }

    @Transactional
    public ExpenseCategoryResponse activateCategory(Long id) {
        ExpenseCategory category = findCategory(id);
        category.activate();
        return ExpenseCategoryResponse.from(category);
    }

    /** Only for a category never used. The foreign key would refuse anyway; this gives a clear message. */
    @Transactional
    public void deleteCategory(Long id) {
        ExpenseCategory category = findCategory(id);
        if (expenseRepository.existsByCategoryId(id)) {
            throw new ConflictException("Category '" + category.getName()
                    + "' has expenses, so it cannot be deleted; deactivate it instead");
        }
        ledgerService.deleteExpenseCategoryAccount(id);
        categoryRepository.delete(category);
    }

    /** For sign-up: gives a brand-new organization the default categories. */
    @Transactional
    public void createDefaultCategories(Organization organization) {
        // One at a time, so each category's account gets the next number (5000, 5010, ...).
        for (String name : DEFAULT_CATEGORY_NAMES) {
            ExpenseCategory category = categoryRepository.save(new ExpenseCategory(organization, name));
            ledgerService.createExpenseCategoryAccount(organization, category.getId(), name);
        }
    }

    /** For ExpenseService: the category entity, so an expense can link to it. */
    ExpenseCategory getCategoryForExpense(Long id) {
        return findCategory(id);
    }

    private ExpenseCategory findCategory(Long id) {
        return categoryRepository.findByIdAndOrganizationId(id, currentOrganizationId())
                .orElseThrow(() -> new ResourceNotFoundException("Expense category", id));
    }

    private Long currentOrganizationId() {
        return currentOrganizationProvider.getCurrentOrganizationId();
    }

    private static ConflictException duplicateName(String name) {
        return new ConflictException("A category named '" + name + "' already exists");
    }
}
