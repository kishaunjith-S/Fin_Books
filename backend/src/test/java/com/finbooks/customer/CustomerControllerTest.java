package com.finbooks.customer;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Instant;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;

import com.finbooks.common.exception.ResourceNotFoundException;
import com.finbooks.common.response.PageResponse;

/** Web-layer tests: URLs, status codes, JSON, validation and paging parameters. Service is mocked. */
@WebMvcTest(CustomerController.class)
// Web layer only: security filters are left out here and tested with the whole app in security/.
@AutoConfigureMockMvc(addFilters = false)
class CustomerControllerTest {

    @Autowired
    private MockMvcTester mvc;

    @MockitoBean
    private CustomerService customerService;

    private final CustomerResponse acme = new CustomerResponse(
            7L, CustomerType.BUSINESS, "Acme Pvt Ltd", null, "a@acme.com", null, null, "29",
            null, null, null, null, 30, true,
            Instant.parse("2026-12-16T00:00:00Z"), Instant.parse("2026-12-16T00:00:00Z"));

    private static final String VALID_BODY = """
            {"customerType": "BUSINESS", "displayName": "Acme Pvt Ltd", "stateCode": "29", "paymentTermsDays": 30}
            """;

    @Test
    void createReturns201WithLocationHeader() {
        when(customerService.createCustomer(any())).thenReturn(acme);

        MvcTestResult result = mvc.post().uri("/api/customers")
                .contentType(MediaType.APPLICATION_JSON).content(VALID_BODY).exchange();

        assertThat(result).hasStatus(HttpStatus.CREATED).hasHeader("Location", "/api/customers/7");
        assertThat(result).bodyJson().extractingPath("$.displayName").isEqualTo("Acme Pvt Ltd");
    }

    @Test
    void createWithInvalidBodyReturns400AndNeverCallsService() {
        MvcTestResult result = mvc.post().uri("/api/customers")
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"customerType": null, "displayName": "", "email": "nope", "stateCode": "29",
                         "billingPostalCode": "123", "paymentTermsDays": 400}
                        """)
                .exchange();

        assertThat(result).hasStatus(HttpStatus.BAD_REQUEST);
        assertThat(result).bodyJson().extractingPath("$.fieldErrors.customerType").isEqualTo("must not be null");
        assertThat(result).bodyJson().extractingPath("$.fieldErrors.displayName").isEqualTo("must not be blank");
        assertThat(result).bodyJson().extractingPath("$.fieldErrors.email")
                .isEqualTo("must be a well-formed email address");
        assertThat(result).bodyJson().extractingPath("$.fieldErrors.billingPostalCode")
                .isEqualTo("must be a 6-digit PIN code");
        assertThat(result).bodyJson().extractingPath("$.fieldErrors.paymentTermsDays")
                .isEqualTo("must be less than or equal to 365");
        verify(customerService, never()).createCustomer(any());
    }

    @Test
    void listPassesFiltersAndPagingToServiceAndReturnsPageShape() {
        when(customerService.listCustomers(eq("acme"), eq(CustomerType.BUSINESS), eq(true), any()))
                .thenReturn(new PageResponse<>(List.of(acme), 1, 5, 6, 2));

        MvcTestResult result = mvc.get()
                .uri("/api/customers?search=acme&type=BUSINESS&active=true&page=1&size=5&sort=createdAt,desc")
                .exchange();

        assertThat(result).hasStatus(HttpStatus.OK);
        assertThat(result).bodyJson().extractingPath("$.content[0].id").isEqualTo(7);
        assertThat(result).bodyJson().extractingPath("$.totalElements").isEqualTo(6);
        assertThat(result).bodyJson().extractingPath("$.totalPages").isEqualTo(2);

        ArgumentCaptor<Pageable> pageable = ArgumentCaptor.forClass(Pageable.class);
        verify(customerService).listCustomers(eq("acme"), eq(CustomerType.BUSINESS), eq(true), pageable.capture());
        assertThat(pageable.getValue().getPageNumber()).isEqualTo(1);
        assertThat(pageable.getValue().getPageSize()).isEqualTo(5);
        assertThat(pageable.getValue().getSort().getOrderFor("createdAt").getDirection())
                .isEqualTo(Sort.Direction.DESC);
    }

    @Test
    void listDefaultsToFirstPageOf20SortedByDisplayName() {
        when(customerService.listCustomers(any(), any(), any(), any()))
                .thenReturn(new PageResponse<>(List.of(), 0, 20, 0, 0));

        mvc.get().uri("/api/customers").exchange();

        ArgumentCaptor<Pageable> pageable = ArgumentCaptor.forClass(Pageable.class);
        verify(customerService).listCustomers(any(), any(), any(), pageable.capture());
        assertThat(pageable.getValue().getPageNumber()).isZero();
        assertThat(pageable.getValue().getPageSize()).isEqualTo(20);
        assertThat(pageable.getValue().getSort().getOrderFor("displayName")).isNotNull();
    }

    @Test
    void listWithUnknownTypeReturns400() {
        MvcTestResult result = mvc.get().uri("/api/customers?type=ALIEN").exchange();

        assertThat(result).hasStatus(HttpStatus.BAD_REQUEST);
    }

    @Test
    void getUnknownCustomerReturns404() {
        when(customerService.getCustomer(99L)).thenThrow(new ResourceNotFoundException("Customer", 99L));

        MvcTestResult result = mvc.get().uri("/api/customers/99").exchange();

        assertThat(result).hasStatus(HttpStatus.NOT_FOUND);
        assertThat(result).bodyJson().extractingPath("$.detail").isEqualTo("Customer with id 99 was not found");
    }

    @Test
    void deleteReturns204WithNoBody() {
        MvcTestResult result = mvc.delete().uri("/api/customers/7").exchange();

        assertThat(result).hasStatus(HttpStatus.NO_CONTENT);
        verify(customerService).deleteCustomer(7L);
    }
}
