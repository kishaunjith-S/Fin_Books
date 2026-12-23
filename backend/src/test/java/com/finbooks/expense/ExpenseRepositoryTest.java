package com.finbooks.expense;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.jdbc.core.JdbcTemplate;

import com.finbooks.common.payment.PaymentMode;
import com.finbooks.organization.Organization;
import com.finbooks.organization.OrganizationRepository;
import com.finbooks.tax.GstCalculator;
import com.finbooks.vendor.Vendor;
import com.finbooks.vendor.VendorRepository;

import jakarta.persistence.EntityManager;

/**
 * Expenses, categories and the V11 checks against real PostgreSQL; rolled back after each test.
 * PostgreSQL aborts a transaction after a failed statement, so each test makes at most one
 * change the database rejects.
 */
@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
class ExpenseRepositoryTest {

    private static final LocalDate DEC_23 = LocalDate.of(2026, 12, 23);

    @Autowired
    private ExpenseRepository expenseRepository;

    @Autowired
    private ExpenseCategoryRepository categoryRepository;

    @Autowired
    private VendorRepository vendorRepository;

    @Autowired
    private OrganizationRepository organizationRepository;

    @Autowired
    private EntityManager entityManager;

    @Autowired
    private JdbcTemplate jdbc;

    private Organization org;
    private ExpenseCategory office;
    private Vendor croma;

    @BeforeEach
    void setUp() {
        org = organizationRepository.save(new Organization("Test Org", null, "29", "INR"));
        office = categoryRepository.save(new ExpenseCategory(org, "Office supplies"));
        croma = new Vendor(org);
        croma.setDisplayName("Croma Retail");
        croma.setGstin("29ABCDE1234F1Z5");
        croma.setStateCode("29");
        vendorRepository.save(croma);
    }

    /** 1000 at 18% from a vendor in the same state, or a 450 taxi ride with no vendor. */
    private Expense save(Vendor vendor, String description) {
        Expense expense = new Expense(org);
        expense.setDetails(DEC_23, office, vendor, description, PaymentMode.CARD, null, null);
        if (vendor != null) {
            expense.setAmounts(new BigDecimal("18.00"),
                    GstCalculator.calculateLine(BigDecimal.ONE, new BigDecimal("1000.00"), new BigDecimal("18.00"), true));
        } else {
            expense.setAmounts(new BigDecimal("0.00"),
                    GstCalculator.calculateLine(BigDecimal.ONE, new BigDecimal("450.00"), BigDecimal.ZERO, true));
        }
        return expenseRepository.saveAndFlush(expense);
    }

    private List<String> descriptions(String search) {
        Specification<Expense> spec = Specification.allOf(
                ExpenseSpecifications.belongsTo(org.getId()), ExpenseSpecifications.matchesSearch(search));
        return expenseRepository.findAll(spec, PageRequest.of(0, 20)).map(Expense::getDescription).getContent();
    }

    @Test
    void expenseIsSavedWithItsTax() {
        Long id = save(croma, "Laptop").getId();
        entityManager.clear();

        Expense loaded = expenseRepository.findByIdAndOrganizationId(id, org.getId()).orElseThrow();
        assertThat(loaded.getTotal()).isEqualByComparingTo("1180.00");
        assertThat(loaded.getCategory().getName()).isEqualTo("Office supplies");
        assertThat(loaded.getVendor().getDisplayName()).isEqualTo("Croma Retail");
        assertThat(expenseRepository.existsByCategoryId(office.getId())).isTrue();
    }

    @Test
    void searchFindsByDescriptionEvenWithoutAVendorAndByVendorName() {
        save(croma, "Laptop");
        save(null, "Taxi to airport");

        assertThat(descriptions("taxi")).containsExactly("Taxi to airport");  // the LEFT join keeps it
        assertThat(descriptions("croma")).containsExactly("Laptop");
    }

    @Test
    void categoryNamesAreUniqueIgnoringCase() {
        assertThatThrownBy(() -> categoryRepository.saveAndFlush(new ExpenseCategory(org, "OFFICE SUPPLIES")))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void totalMustAddUp() {
        Long id = save(croma, "Laptop").getId();

        assertThatThrownBy(() -> jdbc.update("UPDATE expenses SET total = total + 1 WHERE id = ?", id))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void noGstWithoutAVendor() {
        Long id = save(croma, "Laptop").getId();

        assertThatThrownBy(() -> jdbc.update("UPDATE expenses SET vendor_id = NULL WHERE id = ?", id))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void taxIsCgstPlusSgstOrIgstNeverBoth() {
        Long id = save(croma, "Laptop").getId();

        // Move 10 of the CGST to IGST: the total still adds up, but the split is impossible.
        assertThatThrownBy(() -> jdbc.update(
                "UPDATE expenses SET cgst_amount = cgst_amount - 10, igst_amount = 10 WHERE id = ?", id))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void categoryWithExpensesCannotBeDeleted() {
        save(null, "Taxi");

        assertThatThrownBy(() -> jdbc.update("DELETE FROM expense_categories WHERE id = ?", office.getId()))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void vendorWithExpensesCannotBeDeleted() {
        save(croma, "Laptop");

        assertThatThrownBy(() -> jdbc.update("DELETE FROM vendors WHERE id = ?", croma.getId()))
                .isInstanceOf(DataIntegrityViolationException.class);
    }
}
