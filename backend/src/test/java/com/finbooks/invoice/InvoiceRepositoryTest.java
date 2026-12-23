package com.finbooks.invoice;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;

import com.finbooks.customer.Customer;
import com.finbooks.customer.CustomerRepository;
import com.finbooks.customer.CustomerType;
import com.finbooks.item.Item;
import com.finbooks.item.ItemRepository;
import com.finbooks.item.ItemType;
import com.finbooks.organization.Organization;
import com.finbooks.organization.OrganizationRepository;

import jakarta.persistence.EntityManager;

/**
 * Saving invoices with lines against real PostgreSQL; each test is rolled back afterwards.
 * Known issue: this uses the development database (see docs/progress.md).
 */
@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
class InvoiceRepositoryTest {

    private static final LocalDate DEC_23 = LocalDate.of(2026, 12, 23);

    @Autowired
    private InvoiceRepository invoiceRepository;

    @Autowired
    private CustomerRepository customerRepository;

    @Autowired
    private ItemRepository itemRepository;

    @Autowired
    private OrganizationRepository organizationRepository;

    @Autowired
    private InvoiceNumberSequenceRepository sequenceRepository;

    @Autowired
    private EntityManager entityManager;

    @Autowired
    private JdbcTemplate jdbc;

    private Organization org;
    private Customer customer;
    private Item pen;

    @BeforeEach
    void setUp() {
        org = organizationRepository.save(new Organization("Test Org", null, "29", "INR"));

        customer = new Customer(org);
        customer.setCustomerType(CustomerType.BUSINESS);
        customer.setDisplayName("Test Customer");
        customer.setStateCode("29");
        customerRepository.save(customer);

        pen = new Item(org);
        pen.setItemType(ItemType.GOODS);
        pen.setName("Test Pen");
        pen.setSellingPrice(new BigDecimal("12.50"));
        pen.setGstRate(new BigDecimal("18.00"));
        itemRepository.save(pen);
    }

    private InvoiceLine penLine(String quantity) {
        return new InvoiceLine(pen, "Test Pen", null, null, null,
                new BigDecimal(quantity), new BigDecimal("12.50"), new BigDecimal("18.00"));
    }

    private Invoice draft(InvoiceLine... lines) {
        Invoice invoice = new Invoice(org);
        invoice.billTo(customer);
        invoice.setDates(DEC_23, DEC_23.plusDays(30));
        invoice.setSeller("Demo Company", "29AAAAA0000A1Z5", "29");
        invoice.setPlaceOfSupply("29");
        invoice.replaceLines(List.of(lines));
        return invoiceRepository.saveAndFlush(invoice);
    }

    /** Forget the loaded objects so the next read really comes from the database. */
    private Invoice reload(Long id) {
        entityManager.clear();
        return invoiceRepository.findById(id).orElseThrow();
    }

    @Test
    void savingAnInvoiceSavesItsLinesInOrder() {
        Invoice saved = draft(penLine("1"), penLine("2"));

        Invoice loaded = reload(saved.getId());
        assertThat(loaded.getLines()).extracting(InvoiceLine::getLineNumber).containsExactly((short) 1, (short) 2);
        // Tax is rounded per line: line 1 is 12.50, 9% = 1.125 -> 1.13 (twice);
        // line 2 is 25.00 -> 2.25 (twice). 37.50 + 2.26 + 4.50 = 44.26, not 44.25.
        assertThat(loaded.getTotal()).isEqualByComparingTo("44.26");
        assertThat(loaded.getStatus()).isEqualTo(InvoiceStatus.DRAFT);
    }

    @Test
    void replacingLinesWorksThanksToTheDeferredUniqueConstraint() {
        Invoice saved = draft(penLine("1"), penLine("2"));

        // New line 1 and 2 are inserted while the old line 1 and 2 still exist.
        saved.replaceLines(List.of(penLine("5"), penLine("6"), penLine("7")));
        invoiceRepository.flush();

        Invoice loaded = reload(saved.getId());
        assertThat(loaded.getLines()).extracting(InvoiceLine::getQuantity)
                .usingElementComparator(BigDecimal::compareTo)
                .containsExactly(new BigDecimal("5"), new BigDecimal("6"), new BigDecimal("7"));
        // The deferred check really runs: force it now instead of at commit.
        jdbc.execute("SET CONSTRAINTS ALL IMMEDIATE");
    }

    @Test
    void deletingADraftDeletesItsLines() {
        Invoice saved = draft(penLine("1"));
        Long id = saved.getId();

        invoiceRepository.delete(saved);
        invoiceRepository.flush();

        Integer lines = jdbc.queryForObject("SELECT count(*) FROM invoice_items WHERE invoice_id = ?", Integer.class, id);
        assertThat(lines).isZero();
    }

    @Test
    void customerWithAnInvoiceCannotBeDeleted() {
        draft(penLine("1"));
        // Like a new request: nothing loaded, so only the database's foreign key can object.
        entityManager.clear();
        Customer loaded = customerRepository.findById(customer.getId()).orElseThrow();

        assertThatThrownBy(() -> {
            customerRepository.delete(loaded);
            customerRepository.flush();
        }).isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void itemOnAnInvoiceCannotBeDeleted() {
        draft(penLine("1"));
        entityManager.clear();
        Item loaded = itemRepository.findById(pen.getId()).orElseThrow();

        assertThatThrownBy(() -> {
            itemRepository.delete(loaded);
            itemRepository.flush();
        }).isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void databaseRejectsTotalsThatDoNotAddUp() {
        Invoice saved = draft(penLine("1"));

        assertThatThrownBy(() -> jdbc.update("UPDATE invoices SET total = total + 1 WHERE id = ?", saved.getId()))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void counterStartsAtOneAndIsCreatedOnlyOnce() {
        sequenceRepository.createIfMissing(org.getId());
        sequenceRepository.createIfMissing(org.getId());   // ON CONFLICT DO NOTHING: no error

        InvoiceNumberSequence sequence = sequenceRepository.findForUpdate(org.getId()).orElseThrow();
        assertThat(sequence.getPrefix()).isEqualTo("INV-");
        assertThat(sequence.takeNextNumber()).isEqualTo("INV-000001");
        assertThat(sequence.takeNextNumber()).isEqualTo("INV-000002");
        sequenceRepository.flush();

        entityManager.clear();
        assertThat(sequenceRepository.findById(org.getId()).orElseThrow().getNextNumber()).isEqualTo(3);
    }

    @Test
    void issuedAndVoidedInvoicesAreSaved() {
        Invoice invoice = draft(penLine("1"));
        invoice.issue("INV-000001", Instant.now());
        invoiceRepository.flush();
        invoice.markVoid(Instant.now());
        invoiceRepository.flush();

        Invoice loaded = reload(invoice.getId());
        assertThat(loaded.getStatus()).isEqualTo(InvoiceStatus.VOID);
        assertThat(loaded.getInvoiceNumber()).isEqualTo("INV-000001");
        assertThat(loaded.getIssuedAt()).isNotNull();
    }

    @Test
    void databaseRejectsAnIssuedInvoiceWithoutIssuedAt() {
        Invoice saved = draft(penLine("1"));

        assertThatThrownBy(() -> jdbc.update(
                "UPDATE invoices SET status = 'ISSUED', invoice_number = 'INV-000001' WHERE id = ?", saved.getId()))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void databaseRejectsGstOnAnInvoiceWithoutASellerGstin() {
        Invoice saved = draft(penLine("1"));   // charges CGST + SGST

        assertThatThrownBy(() -> jdbc.update("UPDATE invoices SET organization_gstin = NULL WHERE id = ?", saved.getId()))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void databaseRejectsACustomerGstinFromAnotherState() {
        assertThatThrownBy(() -> jdbc.update(
                "UPDATE customers SET gstin = '27ABCDE1234F1Z5' WHERE id = ?", customer.getId()))   // state is 29
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void databaseRejectsADraftWithANumber() {
        Invoice saved = draft(penLine("1"));

        assertThatThrownBy(() -> jdbc.update(
                "UPDATE invoices SET invoice_number = 'INV-000001' WHERE id = ?", saved.getId()))
                .isInstanceOf(DataIntegrityViolationException.class);
    }
}
