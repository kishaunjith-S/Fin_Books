package com.finbooks.expense;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;

import com.finbooks.common.payment.PaymentMode;
import com.finbooks.common.response.PageResponse;

/** Web-layer tests for both expense controllers. Services are mocked. */
@WebMvcTest({ExpenseController.class, ExpenseCategoryController.class})
// Web layer only: security filters are left out here and tested with the whole app in security/.
@AutoConfigureMockMvc(addFilters = false)
class ExpenseControllerTest {

    @Autowired
    private MockMvcTester mvc;

    @MockitoBean
    private ExpenseService expenseService;

    @MockitoBean
    private ExpenseCategoryService categoryService;

    private static final LocalDate DEC_23 = LocalDate.of(2026, 12, 23);

    private final ExpenseResponse laptop = new ExpenseResponse(5L, DEC_23, 3L, "Office supplies", 8L, "Croma",
            "Laptop", new BigDecimal("50000.00"), new BigDecimal("18.00"), new BigDecimal("4500.00"),
            new BigDecimal("4500.00"), new BigDecimal("0.00"), new BigDecimal("59000.00"), PaymentMode.CARD,
            null, null, Instant.parse("2026-12-23T10:00:00Z"), Instant.parse("2026-12-23T10:00:00Z"));

    @Test
    void createReturns201WithLocationAndTheTax() {
        when(expenseService.createExpense(any())).thenReturn(laptop);

        MvcTestResult result = mvc.post().uri("/api/expenses")
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"expenseDate": "2026-12-23", "categoryId": 3, "vendorId": 8, "description": "Laptop",
                         "amount": "50000", "gstRate": "18", "mode": "CARD"}
                        """)
                .exchange();

        assertThat(result).hasStatus(HttpStatus.CREATED).hasHeader("Location", "/api/expenses/5");
        assertThat(result).bodyJson().extractingPath("$.total").isEqualTo(59000.00);
        assertThat(result).bodyJson().extractingPath("$.categoryName").isEqualTo("Office supplies");
    }

    @Test
    void invalidExpenseGetsFieldErrors() {
        MvcTestResult result = mvc.post().uri("/api/expenses")
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"expenseDate": "2026-12-23", "amount": "0", "gstRate": "101", "description": "%s"}
                        """.formatted("x".repeat(201)))
                .exchange();

        assertThat(result).hasStatus(HttpStatus.BAD_REQUEST);
        assertThat(result).bodyJson().extractingPath("$.fieldErrors.categoryId").isEqualTo("must not be null");
        assertThat(result).bodyJson().extractingPath("$.fieldErrors.amount").isEqualTo("must be greater than 0");
        assertThat(result).bodyJson().extractingPath("$.fieldErrors.gstRate").asString().contains("100");
        assertThat(result).bodyJson().extractingPath("$.fieldErrors.mode").isEqualTo("must not be null");
        assertThat(result).bodyJson().extractingPath("$.fieldErrors.description").asString().contains("200");
        verify(expenseService, never()).createExpense(any());
    }

    @Test
    void listPassesTheDateRange() {
        when(expenseService.listExpenses(any(), any(), any(), any(), any(), any(Pageable.class)))
                .thenReturn(new PageResponse<>(List.of(laptop), 0, 20, 1, 1));

        MvcTestResult result = mvc.get().uri("/api/expenses?from=2026-12-01&to=2026-12-31&categoryId=3").exchange();

        assertThat(result).hasStatus(HttpStatus.OK);
        verify(expenseService).listExpenses(eq(null), eq(3L), eq(null),
                eq(LocalDate.of(2026, 12, 1)), eq(LocalDate.of(2026, 12, 31)), any(Pageable.class));
    }

    @Test
    void previewReturnsTheTax() {
        when(expenseService.previewTax(any())).thenReturn(new ExpenseTaxResponse(new BigDecimal("1000.00"),
                new BigDecimal("18.00"), new BigDecimal("0.00"), new BigDecimal("0.00"), new BigDecimal("180.00"),
                new BigDecimal("1180.00")));

        MvcTestResult result = mvc.post().uri("/api/expenses/preview")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"vendorId\": 8, \"amount\": \"1000\", \"gstRate\": \"18\"}")
                .exchange();

        assertThat(result).hasStatus(HttpStatus.OK);
        assertThat(result).bodyJson().extractingPath("$.igstAmount").isEqualTo(180.00);
    }

    @Test
    void updateAndDelete() {
        when(expenseService.updateExpense(eq(5L), any())).thenReturn(laptop);

        assertThat(mvc.put().uri("/api/expenses/5").contentType(MediaType.APPLICATION_JSON).content("""
                {"expenseDate": "2026-12-23", "categoryId": 3, "amount": "1", "gstRate": "0", "mode": "CASH"}
                """).exchange()).hasStatus(HttpStatus.OK);
        assertThat(mvc.delete().uri("/api/expenses/5").exchange()).hasStatus(HttpStatus.NO_CONTENT);
        verify(expenseService).deleteExpense(5L);
    }

    @Test
    void categoriesAreListedCreatedAndValidated() {
        when(categoryService.listCategories(true)).thenReturn(List.of(
                new ExpenseCategoryResponse(3L, "Office supplies", true, Instant.parse("2026-12-23T10:00:00Z"))));
        when(categoryService.createCategory(any())).thenReturn(
                new ExpenseCategoryResponse(12L, "Fuel", true, Instant.parse("2026-12-23T10:00:00Z")));

        MvcTestResult list = mvc.get().uri("/api/expense-categories?active=true").exchange();
        assertThat(list).bodyJson().extractingPath("$[0].name").isEqualTo("Office supplies");

        assertThat(mvc.post().uri("/api/expense-categories").contentType(MediaType.APPLICATION_JSON)
                .content("{\"name\": \"Fuel\"}").exchange())
                .hasStatus(HttpStatus.CREATED).hasHeader("Location", "/api/expense-categories/12");

        MvcTestResult blank = mvc.post().uri("/api/expense-categories").contentType(MediaType.APPLICATION_JSON)
                .content("{\"name\": \" \"}").exchange();
        assertThat(blank).hasStatus(HttpStatus.BAD_REQUEST);
        assertThat(blank).bodyJson().extractingPath("$.fieldErrors.name").isEqualTo("must not be blank");
    }
}
