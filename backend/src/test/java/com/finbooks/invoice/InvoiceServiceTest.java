package com.finbooks.invoice;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.ArgumentMatchers.startsWith;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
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
import com.finbooks.common.exception.ConflictException;
import com.finbooks.common.exception.ResourceNotFoundException;
import com.finbooks.customer.Customer;
import com.finbooks.customer.CustomerService;
import com.finbooks.customer.CustomerType;
import com.finbooks.invoice.pdf.InvoicePdfRenderer;
import com.finbooks.item.Item;
import com.finbooks.item.ItemService;
import com.finbooks.item.ItemType;
import com.finbooks.organization.CurrentOrganizationProvider;
import com.finbooks.organization.Organization;
import com.finbooks.organization.OrganizationResponse;
import com.finbooks.organization.OrganizationService;

/** Unit tests for InvoiceService: Mockito mocks, no Spring, no database. */
@ExtendWith(MockitoExtension.class)
class InvoiceServiceTest {

    private static final Long ORG_ID = 1L;
    private static final LocalDate DEC_23 = LocalDate.of(2026, 12, 23);

    /** The organization as the service sees it: GST-registered in Karnataka (29). */
    private static final OrganizationResponse REGISTERED =
            new OrganizationResponse(ORG_ID, "Demo Company", "29AAAAA0000A1Z5", "29", "INR", null, null);
    private static final OrganizationResponse UNREGISTERED =
            new OrganizationResponse(ORG_ID, "Demo Company", null, "29", "INR", null, null);

    @Mock
    private LedgerService ledgerService;

    @Mock
    private AuditLog auditLog;

    @Mock
    private InvoiceRepository invoiceRepository;

    @Mock
    private InvoiceNumberGenerator numberGenerator;

    @Mock
    private CustomerService customerService;

    @Mock
    private ItemService itemService;

    @Mock
    private OrganizationService organizationService;

    @Mock
    private InvoicePdfRenderer pdfRenderer;

    private InvoiceService invoiceService;
    private Organization organization;
    private Customer acme;
    private Item pen;

    @BeforeEach
    void setUp() {
        invoiceService = new InvoiceService(invoiceRepository, numberGenerator, customerService, itemService,
                organizationService, () -> ORG_ID, pdfRenderer, ledgerService, auditLog);
        organization = new Organization("Demo Company", null, "29", "INR");

        acme = new Customer(organization);
        acme.setCustomerType(CustomerType.BUSINESS);
        acme.setDisplayName("Acme Private Limited");
        acme.setGstin("29ABCDE1234F1Z5");
        acme.setStateCode("29");
        acme.setBillingCity("Bengaluru");
        acme.setPaymentTermsDays((short) 30);

        pen = new Item(organization);
        pen.setItemType(ItemType.GOODS);
        pen.setName("Ball Pen");
        pen.setHsnSacCode("9608");
        pen.setUnit("pcs");
        pen.setSellingPrice(new BigDecimal("12.50"));
        pen.setGstRate(new BigDecimal("18.00"));
    }

    private static InvoiceLineRequest itemLine(Long itemId, String quantity) {
        return new InvoiceLineRequest(itemId, null, null, null, null, new BigDecimal(quantity), null, null);
    }

    private static InvoiceRequest request(String placeOfSupply, LocalDate dueDate, InvoiceLineRequest... lines) {
        return new InvoiceRequest(75L, DEC_23, dueDate, placeOfSupply, null, List.of(lines));
    }

    /** Stubs for a create that reaches save(); organization state is Karnataka (29). */
    private void readyToSave() {
        when(organizationService.getCurrentOrganizationReference()).thenReturn(organization);
        when(organizationService.getCurrentOrganization()).thenReturn(REGISTERED);
        when(customerService.getCustomerForInvoice(75L)).thenReturn(acme);
        when(invoiceRepository.save(any(Invoice.class))).thenAnswer(invocation -> invocation.getArgument(0));
    }

    @Test
    void createCopiesCustomerAndItemAndChargesCgstSgstInTheSameState() {
        readyToSave();
        when(itemService.getItemForInvoice(5L)).thenReturn(pen);

        InvoiceResponse invoice = invoiceService.createInvoice(request(null, null, itemLine(5L, "100")));

        assertThat(invoice.status()).isEqualTo(InvoiceStatus.DRAFT);
        assertThat(invoice.invoiceNumber()).isNull();
        assertThat(invoice.customerName()).isEqualTo("Acme Private Limited");
        assertThat(invoice.billingCity()).isEqualTo("Bengaluru");
        assertThat(invoice.placeOfSupply()).isEqualTo("29");            // from the customer
        assertThat(invoice.organizationName()).isEqualTo("Demo Company"); // the seller, copied
        assertThat(invoice.dueDate()).isEqualTo(DEC_23.plusDays(30));    // the customer's terms

        InvoiceLineResponse line = invoice.lines().getFirst();
        assertThat(line.lineNumber()).isEqualTo(1);
        assertThat(line.name()).isEqualTo("Ball Pen");
        assertThat(line.hsnSacCode()).isEqualTo("9608");
        assertThat(line.unitPrice()).isEqualByComparingTo("12.50");

        // 100 x 12.50 = 1250.00; 18% same state = 112.50 CGST + 112.50 SGST.
        assertThat(invoice.subtotal()).isEqualByComparingTo("1250.00");
        assertThat(invoice.cgstAmount()).isEqualByComparingTo("112.50");
        assertThat(invoice.sgstAmount()).isEqualByComparingTo("112.50");
        assertThat(invoice.igstAmount()).isEqualByComparingTo("0");
        assertThat(invoice.total()).isEqualByComparingTo("1475.00");
    }

    @Test
    void previewCalculatesLikeSavingButNeverTouchesTheRepository() {
        when(organizationService.getCurrentOrganizationReference()).thenReturn(organization);
        when(organizationService.getCurrentOrganization()).thenReturn(REGISTERED);
        when(customerService.getCustomerForInvoice(75L)).thenReturn(acme);
        when(itemService.getItemForInvoice(5L)).thenReturn(pen);

        InvoiceResponse preview = invoiceService.previewInvoice(request(null, null, itemLine(5L, "100")));

        // The same figures as createCopiesCustomerAndItem... above: one calculation, two uses.
        assertThat(preview.id()).isNull();
        assertThat(preview.status()).isEqualTo(InvoiceStatus.DRAFT);
        assertThat(preview.lines().getFirst().name()).isEqualTo("Ball Pen");
        assertThat(preview.cgstAmount()).isEqualByComparingTo("112.50");
        assertThat(preview.total()).isEqualByComparingTo("1475.00");
        verifyNoInteractions(invoiceRepository, numberGenerator);
    }

    @Test
    void anotherPlaceOfSupplyChargesIgst() {
        readyToSave();
        when(itemService.getItemForInvoice(5L)).thenReturn(pen);

        InvoiceResponse invoice = invoiceService.createInvoice(request("27", null, itemLine(5L, "100")));

        assertThat(invoice.placeOfSupply()).isEqualTo("27");
        assertThat(invoice.igstAmount()).isEqualByComparingTo("225.00");
        assertThat(invoice.cgstAmount()).isEqualByComparingTo("0");
        assertThat(invoice.total()).isEqualByComparingTo("1475.00");
    }

    @Test
    void valuesTypedOnTheLineOverrideTheItem() {
        readyToSave();
        when(itemService.getItemForInvoice(5L)).thenReturn(pen);
        InvoiceLineRequest discounted = new InvoiceLineRequest(5L, "Ball Pen (box of 10)", null, null, "box",
                new BigDecimal("2"), new BigDecimal("110.00"), null);

        InvoiceLineResponse line = invoiceService.createInvoice(request(null, null, discounted)).lines().getFirst();

        assertThat(line.name()).isEqualTo("Ball Pen (box of 10)");
        assertThat(line.unit()).isEqualTo("box");
        assertThat(line.unitPrice()).isEqualByComparingTo("110.00");
        assertThat(line.gstRate()).isEqualByComparingTo("18.00");   // not typed: from the item
        assertThat(line.amount()).isEqualByComparingTo("220.00");
    }

    @Test
    void oneOffLineWithoutAnItemNeedsNamePriceAndRate() {
        when(organizationService.getCurrentOrganizationReference()).thenReturn(organization);
        when(customerService.getCustomerForInvoice(75L)).thenReturn(acme);
        InvoiceLineRequest noPrice = new InvoiceLineRequest(null, "Delivery", null, null, null,
                BigDecimal.ONE, null, new BigDecimal("18"));

        assertThatThrownBy(() -> invoiceService.createInvoice(request(null, null, noPrice)))
                .isInstanceOf(BadRequestException.class)
                .hasMessageStartingWith("Line 1:");
        verify(invoiceRepository, never()).save(any());
    }

    @Test
    void inactiveCustomerCannotBeInvoiced() {
        when(organizationService.getCurrentOrganizationReference()).thenReturn(organization);
        acme.deactivate();
        when(customerService.getCustomerForInvoice(75L)).thenReturn(acme);

        assertThatThrownBy(() -> invoiceService.createInvoice(request(null, null, itemLine(5L, "1"))))
                .isInstanceOf(BadRequestException.class)
                .hasMessage("Customer 'Acme Private Limited' is inactive");
        verify(invoiceRepository, never()).save(any());
    }

    @Test
    void inactiveItemCannotBeInvoiced() {
        when(organizationService.getCurrentOrganizationReference()).thenReturn(organization);
        when(customerService.getCustomerForInvoice(75L)).thenReturn(acme);
        pen.deactivate();
        when(itemService.getItemForInvoice(5L)).thenReturn(pen);

        assertThatThrownBy(() -> invoiceService.createInvoice(request(null, null, itemLine(5L, "1"))))
                .isInstanceOf(BadRequestException.class)
                .hasMessage("Line 1: item 'Ball Pen' is inactive");
    }

    @Test
    void dueDateBeforeInvoiceDateIsRejected() {
        when(organizationService.getCurrentOrganizationReference()).thenReturn(organization);
        when(customerService.getCustomerForInvoice(75L)).thenReturn(acme);

        assertThatThrownBy(() -> invoiceService.createInvoice(
                request(null, DEC_23.minusDays(1), itemLine(5L, "1"))))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("due date");
    }

    @Test
    void updateReplacesTheLinesAndRecalculates() {
        when(organizationService.getCurrentOrganization()).thenReturn(REGISTERED);
        when(customerService.getCustomerForInvoice(75L)).thenReturn(acme);
        when(itemService.getItemForInvoice(5L)).thenReturn(pen);
        Invoice existing = new Invoice(organization);
        existing.billTo(acme);
        when(invoiceRepository.findForUpdate(9L, ORG_ID)).thenReturn(Optional.of(existing));

        InvoiceResponse updated = invoiceService.updateInvoice(9L,
                request(null, null, itemLine(5L, "1"), itemLine(5L, "3")));

        assertThat(updated.lines()).extracting(InvoiceLineResponse::lineNumber).containsExactly(1, 2);
        assertThat(updated.subtotal()).isEqualByComparingTo("50.00");   // 4 x 12.50
        verify(invoiceRepository).flush();
    }

    @Test
    void invoiceOfAnotherOrganizationIsNotFound() {
        when(invoiceRepository.findByIdAndOrganizationId(99L, ORG_ID)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> invoiceService.getInvoice(99L))
                .isInstanceOf(ResourceNotFoundException.class)
                .hasMessage("Invoice with id 99 was not found");
    }

    @Test
    void deleteRemovesADraft() {
        Invoice draft = new Invoice(organization);
        when(invoiceRepository.findForUpdate(9L, ORG_ID)).thenReturn(Optional.of(draft));

        invoiceService.deleteInvoice(9L);

        verify(invoiceRepository).delete(draft);
    }

    // --- issue and void ---

    /** A draft saved while the organization was REGISTERED. */
    private Invoice draftFor(Customer customer) {
        Invoice invoice = new Invoice(organization);
        invoice.billTo(customer);
        invoice.setSeller(REGISTERED.name(), REGISTERED.gstin(), REGISTERED.stateCode());
        return invoice;
    }

    private Invoice issued(String number) {
        Invoice invoice = draftFor(acme);
        invoice.issue(number, Instant.parse("2026-12-23T10:00:00Z"));
        return invoice;
    }

    @Test
    void issueGivesTheDraftTheNextNumber() {
        when(invoiceRepository.findForUpdate(9L, ORG_ID)).thenReturn(Optional.of(draftFor(acme)));
        when(organizationService.getCurrentOrganization()).thenReturn(REGISTERED);
        when(numberGenerator.nextNumber(ORG_ID)).thenReturn("INV-000007");

        InvoiceResponse invoice = invoiceService.issueInvoice(9L);

        assertThat(invoice.status()).isEqualTo(InvoiceStatus.ISSUED);
        assertThat(invoice.invoiceNumber()).isEqualTo("INV-000007");
        assertThat(invoice.issuedAt()).isNotNull();
        verify(invoiceRepository).flush();
        verify(auditLog).record(eq(AuditAction.INVOICE_ISSUED), eq(AuditEntity.INVOICE), isNull(),
                startsWith("Issued INV-000007 to "));
    }

    @Test
    void issuedInvoiceGetsTheOrganizationNameInUseOnTheDayItIsIssued() {
        when(invoiceRepository.findForUpdate(9L, ORG_ID)).thenReturn(Optional.of(draftFor(acme)));
        // Renamed after the draft was saved; the GST details are unchanged, so no new save is needed.
        when(organizationService.getCurrentOrganization()).thenReturn(
                new OrganizationResponse(ORG_ID, "Demo Company Pvt Ltd", "29AAAAA0000A1Z5", "29", "INR", null, null));
        when(numberGenerator.nextNumber(ORG_ID)).thenReturn("INV-000007");

        InvoiceResponse invoice = invoiceService.issueInvoice(9L);

        assertThat(invoice.organizationName()).isEqualTo("Demo Company Pvt Ltd");
    }

    @Test
    void pdfOfAnIssuedInvoiceIsNamedAfterItsNumber() {
        Invoice invoice = draftFor(acme);
        invoice.issue("INV-000007", Instant.parse("2026-12-23T10:00:00Z"));
        when(invoiceRepository.findByIdAndOrganizationId(9L, ORG_ID)).thenReturn(Optional.of(invoice));
        when(pdfRenderer.render(any(InvoiceResponse.class))).thenReturn(new byte[] {1, 2, 3});

        InvoicePdf pdf = invoiceService.getInvoicePdf(9L);

        assertThat(pdf.fileName()).isEqualTo("INV-000007.pdf");
        assertThat(pdf.content()).containsExactly(1, 2, 3);
    }

    @Test
    void draftCannotBeDownloadedAsAPdf() {
        when(invoiceRepository.findByIdAndOrganizationId(9L, ORG_ID)).thenReturn(Optional.of(draftFor(acme)));

        assertThatThrownBy(() -> invoiceService.getInvoicePdf(9L))
                .isInstanceOf(ConflictException.class)
                .hasMessageContaining("issue it first");
        verify(pdfRenderer, never()).render(any());
    }

    @Test
    void issuingTwiceIsRejectedWithoutTakingANumber() {
        when(invoiceRepository.findForUpdate(9L, ORG_ID)).thenReturn(Optional.of(issued("INV-000001")));

        assertThatThrownBy(() -> invoiceService.issueInvoice(9L))
                .isInstanceOf(ConflictException.class)
                .hasMessage("Invoice INV-000001 is already ISSUED");
        verify(numberGenerator, never()).nextNumber(any());
    }

    @Test
    void draftForAnInactiveCustomerCannotBeIssued() {
        acme.deactivate();
        when(invoiceRepository.findForUpdate(9L, ORG_ID)).thenReturn(Optional.of(draftFor(acme)));

        assertThatThrownBy(() -> invoiceService.issueInvoice(9L))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("inactive");
        verify(numberGenerator, never()).nextNumber(any());
    }

    @Test
    void draftSavedBeforeTheGstDetailsChangedCannotBeIssued() {
        when(invoiceRepository.findForUpdate(9L, ORG_ID)).thenReturn(Optional.of(draftFor(acme)));
        // The organization has since removed its GSTIN.
        when(organizationService.getCurrentOrganization()).thenReturn(UNREGISTERED);

        assertThatThrownBy(() -> invoiceService.issueInvoice(9L))
                .isInstanceOf(ConflictException.class)
                .hasMessageContaining("GST details changed");
        verify(numberGenerator, never()).nextNumber(any());
    }

    @Test
    void unregisteredOrganizationChargesNoGst() {
        when(organizationService.getCurrentOrganizationReference()).thenReturn(organization);
        when(organizationService.getCurrentOrganization()).thenReturn(UNREGISTERED);
        when(customerService.getCustomerForInvoice(75L)).thenReturn(acme);
        when(invoiceRepository.save(any(Invoice.class))).thenAnswer(invocation -> invocation.getArgument(0));
        when(itemService.getItemForInvoice(5L)).thenReturn(pen);   // the item itself is 18%

        InvoiceResponse invoice = invoiceService.createInvoice(request(null, null, itemLine(5L, "100")));

        assertThat(invoice.organizationGstin()).isNull();
        assertThat(invoice.lines().getFirst().gstRate()).isEqualByComparingTo("0");
        assertThat(invoice.cgstAmount().add(invoice.sgstAmount()).add(invoice.igstAmount())).isEqualByComparingTo("0");
        assertThat(invoice.total()).isEqualByComparingTo("1250.00");
    }

    @Test
    void issuedInvoiceCannotBeEditedOrDeleted() {
        when(invoiceRepository.findForUpdate(9L, ORG_ID)).thenReturn(Optional.of(issued("INV-000001")));

        assertThatThrownBy(() -> invoiceService.updateInvoice(9L, request(null, null, itemLine(5L, "1"))))
                .isInstanceOf(ConflictException.class)
                .hasMessage("Invoice INV-000001 is ISSUED; only draft invoices can be changed or deleted");
        assertThatThrownBy(() -> invoiceService.deleteInvoice(9L))
                .isInstanceOf(ConflictException.class);
        verify(invoiceRepository, never()).delete(any(Invoice.class));
    }

    @Test
    void voidKeepsTheNumber() {
        when(invoiceRepository.findForUpdate(9L, ORG_ID)).thenReturn(Optional.of(issued("INV-000001")));

        InvoiceResponse invoice = invoiceService.voidInvoice(9L);

        assertThat(invoice.status()).isEqualTo(InvoiceStatus.VOID);
        assertThat(invoice.invoiceNumber()).isEqualTo("INV-000001");
        assertThat(invoice.voidedAt()).isNotNull();
    }

    @Test
    void draftCannotBeVoided() {
        when(invoiceRepository.findForUpdate(9L, ORG_ID)).thenReturn(Optional.of(draftFor(acme)));

        assertThatThrownBy(() -> invoiceService.voidInvoice(9L))
                .isInstanceOf(ConflictException.class)
                .hasMessageContaining("delete it instead");
    }

    @Test
    void voidedInvoiceCannotBeVoidedAgain() {
        Invoice voided = issued("INV-000001");
        voided.markVoid(Instant.now());
        when(invoiceRepository.findForUpdate(9L, ORG_ID)).thenReturn(Optional.of(voided));

        assertThatThrownBy(() -> invoiceService.voidInvoice(9L))
                .isInstanceOf(ConflictException.class)
                .hasMessageContaining("VOID");
    }

    // --- payments (V10) ---

    /** INV-000001 for Acme (customer 75): 100 pens, total 1475.00, saved as invoice 9. */
    private Invoice issuedFor1475() {
        ReflectionTestUtils.setField(acme, "id", 75L); // ids are set by the database; none here
        Invoice invoice = draftFor(acme);
        invoice.setPlaceOfSupply("29");
        invoice.replaceLines(List.of(new InvoiceLine(pen, "Ball Pen", null, "9608", "pcs",
                new BigDecimal("100"), new BigDecimal("12.50"), new BigDecimal("18.00"))));
        invoice.issue("INV-000001", Instant.parse("2026-12-23T10:00:00Z"));
        ReflectionTestUtils.setField(invoice, "id", 9L);
        return invoice;
    }

    private void locks(Invoice... invoices) {
        when(invoiceRepository.findAllForUpdate(any(), eq(ORG_ID)))
                .thenReturn(List.of(invoices));
    }

    @Test
    void paymentsMoveAnInvoiceThroughPartiallyPaidToPaidAndBack() {
        Invoice invoice = issuedFor1475();
        locks(invoice);

        invoiceService.receivePayment(75L, Map.of(9L, new BigDecimal("1000.00")));
        assertThat(invoice.getStatus()).isEqualTo(InvoiceStatus.PARTIALLY_PAID);
        assertThat(invoice.getBalanceDue()).isEqualByComparingTo("475.00");

        invoiceService.receivePayment(75L, Map.of(9L, new BigDecimal("475.00")));
        assertThat(invoice.getStatus()).isEqualTo(InvoiceStatus.PAID);
        assertThat(invoice.getBalanceDue()).isEqualByComparingTo("0");

        invoiceService.reversePayment(Map.of(9L, new BigDecimal("475.00")));
        assertThat(invoice.getStatus()).isEqualTo(InvoiceStatus.PARTIALLY_PAID);
        invoiceService.reversePayment(Map.of(9L, new BigDecimal("1000.00")));
        assertThat(invoice.getStatus()).isEqualTo(InvoiceStatus.ISSUED);
        assertThat(invoice.getAmountPaid()).isEqualByComparingTo("0");
    }

    @Test
    void paymentCannotBeMoreThanTheBalanceDue() {
        Invoice invoice = issuedFor1475();
        locks(invoice);

        assertThatThrownBy(() -> invoiceService.receivePayment(75L, Map.of(9L, new BigDecimal("1475.01"))))
                .isInstanceOf(ConflictException.class)
                .hasMessage("Invoice INV-000001 has only 1475.00 due, less than the 1475.01 applied to it");
        assertThat(invoice.getAmountPaid()).isEqualByComparingTo("0");
    }

    @Test
    void paymentOnlyPaysThePayingCustomersInvoices() {
        locks(issuedFor1475());

        assertThatThrownBy(() -> invoiceService.receivePayment(76L, Map.of(9L, new BigDecimal("10.00"))))
                .isInstanceOf(BadRequestException.class)
                .hasMessage("Invoice INV-000001 belongs to another customer");
    }

    @Test
    void draftOrVoidInvoiceCannotReceivePayments() {
        Invoice voided = issuedFor1475();
        voided.markVoid(Instant.now());
        locks(voided);

        assertThatThrownBy(() -> invoiceService.receivePayment(75L, Map.of(9L, new BigDecimal("10.00"))))
                .isInstanceOf(ConflictException.class)
                .hasMessageContaining("is VOID; only issued invoices with a balance due can receive payments");
    }

    @Test
    void unknownOrOtherOrganizationsInvoiceIsNotFound() {
        locks(); // the query found nothing for this organization

        assertThatThrownBy(() -> invoiceService.receivePayment(75L, Map.of(404L, new BigDecimal("10.00"))))
                .isInstanceOf(BadRequestException.class)
                .hasMessage("Invoice 404 was not found");
    }

    @Test
    void invoiceWithPaymentsCannotBeVoided() {
        Invoice invoice = issuedFor1475();
        locks(invoice);
        invoiceService.receivePayment(75L, Map.of(9L, new BigDecimal("100.00")));
        when(invoiceRepository.findForUpdate(9L, ORG_ID)).thenReturn(Optional.of(invoice));

        assertThatThrownBy(() -> invoiceService.voidInvoice(9L))
                .isInstanceOf(ConflictException.class)
                .hasMessage("Invoice INV-000001 has received payments; delete them before voiding it");
    }

    @Test
    void listRejectsSortingByUnknownField() {
        PageRequest pageable = PageRequest.of(0, 20, Sort.by("customer"));

        assertThatThrownBy(() -> invoiceService.listInvoices(null, null, null, false, pageable))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("customer");
    }
}
