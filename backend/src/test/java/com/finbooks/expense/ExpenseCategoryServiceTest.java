package com.finbooks.expense;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.finbooks.ledger.LedgerService;
import com.finbooks.common.exception.ConflictException;
import com.finbooks.organization.CurrentOrganizationProvider;
import com.finbooks.organization.Organization;
import com.finbooks.organization.OrganizationService;

@ExtendWith(MockitoExtension.class)
class ExpenseCategoryServiceTest {

    private static final Long ORG_ID = 1L;

    @Mock
    private LedgerService ledgerService;

    @Mock
    private ExpenseCategoryRepository categoryRepository;

    @Mock
    private ExpenseRepository expenseRepository;

    @Mock
    private OrganizationService organizationService;

    private ExpenseCategoryService categoryService;
    private final Organization organization = new Organization("Demo Company", null, "29", "INR");

    @BeforeEach
    void setUp() {
        categoryService = new ExpenseCategoryService(categoryRepository, expenseRepository, organizationService,
                () -> ORG_ID, ledgerService);
    }

    @Test
    void createsWithATrimmedName() {
        when(organizationService.getCurrentOrganizationReference()).thenReturn(organization);
        when(categoryRepository.save(any(ExpenseCategory.class))).thenAnswer(invocation -> invocation.getArgument(0));

        ExpenseCategoryResponse created = categoryService.createCategory(new ExpenseCategoryRequest("  Fuel "));

        assertThat(created.name()).isEqualTo("Fuel");
        assertThat(created.active()).isTrue();
    }

    @Test
    void namesAreUniqueIgnoringCase() {
        when(categoryRepository.existsByOrganizationIdAndNameIgnoreCase(ORG_ID, "travel")).thenReturn(true);

        assertThatThrownBy(() -> categoryService.createCategory(new ExpenseCategoryRequest("travel")))
                .isInstanceOf(ConflictException.class)
                .hasMessage("A category named 'travel' already exists");
    }

    @Test
    void renamingToItsOwnNameIsAllowed() {
        ExpenseCategory travel = new ExpenseCategory(organization, "travel");
        when(categoryRepository.findByIdAndOrganizationId(3L, ORG_ID)).thenReturn(Optional.of(travel));
        when(categoryRepository.existsByOrganizationIdAndNameIgnoreCaseAndIdNot(ORG_ID, "Travel", 3L)).thenReturn(false);

        assertThat(categoryService.renameCategory(3L, new ExpenseCategoryRequest("Travel")).name()).isEqualTo("Travel");
    }

    @Test
    void categoryWithExpensesCannotBeDeleted() {
        ExpenseCategory rent = new ExpenseCategory(organization, "Rent");
        when(categoryRepository.findByIdAndOrganizationId(3L, ORG_ID)).thenReturn(Optional.of(rent));
        when(expenseRepository.existsByCategoryId(3L)).thenReturn(true);

        assertThatThrownBy(() -> categoryService.deleteCategory(3L))
                .isInstanceOf(ConflictException.class)
                .hasMessage("Category 'Rent' has expenses, so it cannot be deleted; deactivate it instead");
        verify(categoryRepository, never()).delete(any());
    }

    @Test
    void unusedCategoryIsDeleted() {
        ExpenseCategory fuel = new ExpenseCategory(organization, "Fuel");
        when(categoryRepository.findByIdAndOrganizationId(4L, ORG_ID)).thenReturn(Optional.of(fuel));

        categoryService.deleteCategory(4L);

        verify(categoryRepository).delete(fuel);
    }
}
