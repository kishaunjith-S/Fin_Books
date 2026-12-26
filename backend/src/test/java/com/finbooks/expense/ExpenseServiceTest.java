package com.finbooks.expense;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.catchThrowable;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.test.util.ReflectionTestUtils;

import com.finbooks.audit.AuditAction;
import com.finbooks.audit.AuditEntity;
import com.finbooks.audit.AuditLog;
import com.finbooks.ledger.LedgerService;
import com.finbooks.common.exception.BadRequestException;
import com.finbooks.common.exception.ResourceNotFoundException;
import com.finbooks.common.payment.PaymentMode;
import com.finbooks.organization.CurrentOrganizationProvider;
import com.finbooks.organization.Organization;
import com.finbooks.organization.OrganizationResponse;
import com.finbooks.organization.OrganizationService;
import com.finbooks.vendor.Vendor;
import com.finbooks.vendor.VendorService;

/** Unit tests for ExpenseService: Mockito mocks, no Spring, no database. */
@ExtendWith(MockitoExtension.class)
class ExpenseServiceTest {

    private static final Long ORG_ID = 1L;
    private static final LocalDate DEC_23 = LocalDate.of(2026, 12, 23);
    // 19:00 UTC on 25 December is 00:30 on 26 December in India: the server's date and the
    // business date differ, which is when a "future date" check must use India's date.
    private static final Clock AT_0030_IN_INDIA = Clock.fixed(Instant.parse("2026-12-25T19:00:00Z"), ZoneOffset.UTC);
    // The organization is in Karnataka (29). Whether it has a GSTIN does not matter for
    // expenses: an unregistered business still pays the GST its vendors charge.
    private static final OrganizationResponse KARNATAKA =
            new OrganizationResponse(ORG_ID, "Demo Company", null, "29", "INR", null, null);

    @Mock
    private LedgerService ledgerService;

    @Mock
    private AuditLog auditLog;

    @Mock
    private ExpenseRepository expenseRepository;

    @Mock
    private ExpenseCategoryService categoryService;

    @Mock
    private VendorService vendorService;

    @Mock
    private OrganizationService organizationService;

    private ExpenseService expenseService;
    private Organization organization;
    private ExpenseCategory travel;

    @BeforeEach
    void setUp() {
        expenseService = new ExpenseService(expenseRepository, categoryService, vendorService,
                organizationService, () -> ORG_ID, ledgerService, auditLog, AT_0030_IN_INDIA);
        organization = new Organization("Demo Company", null, "29", "INR");
        travel = category(3L, "Travel");
    }

    private ExpenseCategory category(Long id, String name) {
        ExpenseCategory category = new ExpenseCategory(organization, name);
        ReflectionTestUtils.setField(category, "id", id);
        return category;
    }

    private Vendor vendor(Long id, String gstin, String stateCode) {
        Vendor vendor = new Vendor(organization);
        ReflectionTestUtils.setField(vendor, "id", id);
        vendor.setDisplayName("Vendor " + id);
        vendor.setGstin(gstin);
        vendor.setStateCode(stateCode);
        return vendor;
    }

    private static ExpenseRequest request(Long vendorId, String amount, String rate) {
        return new ExpenseRequest(DEC_23, 3L, vendorId, " Laptop ", new BigDecimal(amount), new BigDecimal(rate),
                PaymentMode.CARD, null, "  ");
    }

    private ExpenseResponse create(ExpenseRequest request) {
        when(organizationService.getCurrentOrganizationReference()).thenReturn(organization);
        when(categoryService.getCategoryForExpense(3L)).thenReturn(travel);
        when(expenseRepository.save(any(Expense.class))).thenAnswer(invocation -> invocation.getArgument(0));
        return expenseService.createExpense(request);
    }

    @Test
    void vendorInTheSameStateChargesCgstAndSgst() {
        when(vendorService.getVendorForExpense(8L)).thenReturn(vendor(8L, "29ABCDE1234F1Z5", "29"));
        when(organizationService.getCurrentOrganization()).thenReturn(KARNATAKA);

        ExpenseResponse saved = create(request(8L, "1000", "18"));

        assertThat(saved.cgstAmount()).isEqualByComparingTo("90.00");
        assertThat(saved.sgstAmount()).isEqualByComparingTo("90.00");
        assertThat(saved.igstAmount()).isEqualByComparingTo("0");
        assertThat(saved.total()).isEqualByComparingTo("1180.00");
        assertThat(saved.amount().scale()).isEqualTo(2);
        assertThat(saved.description()).isEqualTo("Laptop");
        assertThat(saved.reference()).isNull();
        assertThat(saved.vendorName()).isEqualTo("Vendor 8");
        verify(auditLog).record(eq(AuditAction.EXPENSE_RECORDED), eq(AuditEntity.EXPENSE), isNull(),
                eq("Recorded ₹1,180.00 Expense: Travel - Laptop"));
    }

    @Test
    void vendorInAnotherStateChargesIgst() {
        when(vendorService.getVendorForExpense(8L)).thenReturn(vendor(8L, "27ABCDE1234F1Z5", "27"));
        when(organizationService.getCurrentOrganization()).thenReturn(KARNATAKA);

        ExpenseResponse saved = create(request(8L, "1000", "18"));

        assertThat(saved.igstAmount()).isEqualByComparingTo("180.00");
        assertThat(saved.cgstAmount()).isEqualByComparingTo("0");
        assertThat(saved.total()).isEqualByComparingTo("1180.00");
    }

    @Test
    void withoutAVendorThereIsNoGstWhateverRateWasAsked() {
        ExpenseResponse saved = create(request(null, "450", "18"));

        assertThat(saved.gstRate()).isEqualByComparingTo("0");
        assertThat(saved.total()).isEqualByComparingTo("450.00");
        assertThat(saved.vendorId()).isNull();
    }

    @Test
    void vendorWithoutAGstinChargesNoGst() {
        when(vendorService.getVendorForExpense(8L)).thenReturn(vendor(8L, null, "29"));

        ExpenseResponse saved = create(request(8L, "1000", "18"));

        assertThat(saved.gstRate()).isEqualByComparingTo("0");
        assertThat(saved.cgstAmount().add(saved.sgstAmount()).add(saved.igstAmount())).isEqualByComparingTo("0");
        assertThat(saved.total()).isEqualByComparingTo("1000.00");
    }

    @Test
    void expenseDateCannotBeInTheFuture() {
        ExpenseRequest tomorrow = new ExpenseRequest(LocalDate.of(2026, 12, 27), 3L, null, null,
                BigDecimal.TEN, BigDecimal.ZERO, PaymentMode.CASH, null, null);
        when(organizationService.getCurrentOrganizationReference()).thenReturn(organization);

        assertThatThrownBy(() -> expenseService.createExpense(tomorrow))
                .isInstanceOf(BadRequestException.class)
                .hasMessage("The expense date cannot be in the future");
        verify(expenseRepository, never()).save(any());
    }

    @Test
    void todayInIndiaIsNotTheFutureEvenWhileTheServersDateIsStillYesterday() {
        ExpenseRequest today = new ExpenseRequest(LocalDate.of(2026, 12, 26), 3L, null, null,
                BigDecimal.TEN, BigDecimal.ZERO, PaymentMode.CASH, null, null);
        when(organizationService.getCurrentOrganizationReference()).thenReturn(organization);

        // The mocks may stop it later; it only must not be refused as a future date.
        assertThat(catchThrowable(() -> expenseService.createExpense(today)))
                .satisfiesAnyOf(error -> assertThat(error).isNull(),
                        error -> assertThat(error).hasMessageNotContaining("future"));
    }

    @Test
    void inactiveCategoryCannotBeChosenForANewExpense() {
        travel.deactivate();
        when(organizationService.getCurrentOrganizationReference()).thenReturn(organization);
        when(categoryService.getCategoryForExpense(3L)).thenReturn(travel);

        assertThatThrownBy(() -> expenseService.createExpense(request(null, "10", "0")))
                .isInstanceOf(BadRequestException.class)
                .hasMessage("Category 'Travel' is inactive; choose another or activate it");
    }

    @Test
    void expenseMayKeepACategoryThatWasDeactivatedSince() {
        Expense existing = new Expense(organization);
        existing.setDetails(DEC_23, travel, null, null, PaymentMode.CASH, null, null);
        travel.deactivate();
        // Loaded again, as a different object with the same id (as a Hibernate proxy would be).
        when(categoryService.getCategoryForExpense(3L)).thenReturn(category(3L, "Travel"));
        ExpenseCategory reloaded = categoryService.getCategoryForExpense(3L);
        reloaded.deactivate();
        when(expenseRepository.findByIdAndOrganizationId(5L, ORG_ID)).thenReturn(Optional.of(existing));

        ExpenseResponse updated = expenseService.updateExpense(5L, request(null, "20", "0"));

        assertThat(updated.total()).isEqualByComparingTo("20.00");
    }

    @Test
    void inactiveVendorCannotBeChosenForANewExpense() {
        Vendor closed = vendor(8L, null, "29");
        closed.deactivate();
        when(organizationService.getCurrentOrganizationReference()).thenReturn(organization);
        when(categoryService.getCategoryForExpense(3L)).thenReturn(travel);
        when(vendorService.getVendorForExpense(8L)).thenReturn(closed);

        assertThatThrownBy(() -> expenseService.createExpense(request(8L, "10", "0")))
                .isInstanceOf(BadRequestException.class)
                .hasMessage("Vendor 'Vendor 8' is inactive; choose another or activate them");
    }

    @Test
    void previewWorksOutTheTaxAndSavesNothing() {
        when(vendorService.getVendorForExpense(8L)).thenReturn(vendor(8L, "29ABCDE1234F1Z5", "29"));
        when(organizationService.getCurrentOrganization()).thenReturn(KARNATAKA);

        ExpenseTaxResponse tax = expenseService.previewTax(
                new ExpenseTaxRequest(8L, new BigDecimal("0.10"), new BigDecimal("5")));

        // 5% of 0.10 is 0.005: each half (2.5% = 0.0025) rounds to 0.00 on its own, as on invoices.
        assertThat(tax.cgstAmount()).isEqualByComparingTo("0.00");
        assertThat(tax.total()).isEqualByComparingTo("0.10");
        verify(expenseRepository, never()).save(any());
    }

    @Test
    void listRefusesAFromDateAfterTheToDate() {
        assertThatThrownBy(() -> expenseService.listExpenses(null, null, null,
                LocalDate.of(2026, 12, 31), LocalDate.of(2026, 12, 1), PageRequest.of(0, 20)))
                .isInstanceOf(BadRequestException.class)
                .hasMessage("The 'from' date must be on or before the 'to' date");
    }

    @Test
    void listRefusesSortingByAnUnknownField() {
        assertThatThrownBy(() -> expenseService.listExpenses(null, null, null, null, null,
                PageRequest.of(0, 20, Sort.by("vendor"))))
                .isInstanceOf(BadRequestException.class);
    }

    @Test
    void expenseOfAnotherOrganizationIsNotFound() {
        when(expenseRepository.findByIdAndOrganizationId(5L, ORG_ID)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> expenseService.deleteExpense(5L)).isInstanceOf(ResourceNotFoundException.class);
        verify(expenseRepository, never()).delete(any(Expense.class));
    }
}
