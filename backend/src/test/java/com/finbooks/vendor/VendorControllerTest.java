package com.finbooks.vendor;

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
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;

import com.finbooks.common.exception.ResourceNotFoundException;
import com.finbooks.common.response.PageResponse;

/** Web-layer tests: URLs, status codes, JSON, validation and paging parameters. Service is mocked. */
@WebMvcTest(VendorController.class)
// Web layer only: security filters are left out here and tested with the whole app in security/.
@AutoConfigureMockMvc(addFilters = false)
class VendorControllerTest {

    @Autowired
    private MockMvcTester mvc;

    @MockitoBean
    private VendorService vendorService;

    private final VendorResponse steelCo = new VendorResponse(
            3L, "SteelCo Supplies", null, "Ravi Kumar", "sales@steelco.in", null, null, "27",
            null, null, "Pune", null, 15, true,
            Instant.parse("2026-12-23T00:00:00Z"), Instant.parse("2026-12-23T00:00:00Z"));

    @Test
    void createReturns201WithLocationHeader() {
        when(vendorService.createVendor(any())).thenReturn(steelCo);

        MvcTestResult result = mvc.post().uri("/api/vendors")
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"displayName": "SteelCo Supplies", "contactPerson": "Ravi Kumar",
                         "stateCode": "27", "paymentTermsDays": 15}
                        """)
                .exchange();

        assertThat(result).hasStatus(HttpStatus.CREATED).hasHeader("Location", "/api/vendors/3");
        assertThat(result).bodyJson().extractingPath("$.contactPerson").isEqualTo("Ravi Kumar");
    }

    @Test
    void createWithInvalidBodyReturns400AndNeverCallsService() {
        MvcTestResult result = mvc.post().uri("/api/vendors")
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"displayName": " ", "contactPerson": "%s", "stateCode": "MH",
                         "postalCode": "41101", "paymentTermsDays": null}
                        """.formatted("x".repeat(101)))
                .exchange();

        assertThat(result).hasStatus(HttpStatus.BAD_REQUEST);
        assertThat(result).bodyJson().extractingPath("$.fieldErrors.displayName").isEqualTo("must not be blank");
        assertThat(result).bodyJson().extractingPath("$.fieldErrors.contactPerson")
                .isEqualTo("size must be between 0 and 100");
        assertThat(result).bodyJson().extractingPath("$.fieldErrors.stateCode")
                .isEqualTo("must be a 2-digit GST state code");
        assertThat(result).bodyJson().extractingPath("$.fieldErrors.postalCode")
                .isEqualTo("must be a 6-digit PIN code");
        assertThat(result).bodyJson().extractingPath("$.fieldErrors.paymentTermsDays").isEqualTo("must not be null");
        verify(vendorService, never()).createVendor(any());
    }

    @Test
    void gstinFromAnotherStateIsReportedOnTheGstinField() {
        MvcTestResult result = mvc.post().uri("/api/vendors")
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"displayName": "SteelCo Supplies", "gstin": "27ABCDE1234F1Z5",
                         "stateCode": "29", "paymentTermsDays": 15}
                        """)
                .exchange();

        assertThat(result).hasStatus(HttpStatus.BAD_REQUEST);
        assertThat(result).bodyJson().extractingPath("$.fieldErrors.gstin")
                .isEqualTo("must start with the selected state's code");
        verify(vendorService, never()).createVendor(any());
    }

    @Test
    void listPassesFiltersAndPagingToService() {
        when(vendorService.listVendors(eq("steel"), eq(false), any()))
                .thenReturn(new PageResponse<>(List.of(steelCo), 0, 10, 1, 1));

        MvcTestResult result = mvc.get().uri("/api/vendors?search=steel&active=false&size=10").exchange();

        assertThat(result).hasStatus(HttpStatus.OK);
        assertThat(result).bodyJson().extractingPath("$.content[0].displayName").isEqualTo("SteelCo Supplies");
        assertThat(result).bodyJson().extractingPath("$.totalElements").isEqualTo(1);

        ArgumentCaptor<Pageable> pageable = ArgumentCaptor.forClass(Pageable.class);
        verify(vendorService).listVendors(eq("steel"), eq(false), pageable.capture());
        assertThat(pageable.getValue().getPageSize()).isEqualTo(10);
        assertThat(pageable.getValue().getSort().getOrderFor("displayName")).isNotNull();
    }

    @Test
    void getUnknownVendorReturns404() {
        when(vendorService.getVendor(99L)).thenThrow(new ResourceNotFoundException("Vendor", 99L));

        MvcTestResult result = mvc.get().uri("/api/vendors/99").exchange();

        assertThat(result).hasStatus(HttpStatus.NOT_FOUND);
        assertThat(result).bodyJson().extractingPath("$.detail").isEqualTo("Vendor with id 99 was not found");
    }

    @Test
    void deactivateReturnsTheUpdatedVendor() {
        when(vendorService.deactivateVendor(3L)).thenReturn(steelCo);

        MvcTestResult result = mvc.post().uri("/api/vendors/3/deactivate").exchange();

        assertThat(result).hasStatus(HttpStatus.OK);
        verify(vendorService).deactivateVendor(3L);
    }

    @Test
    void deleteReturns204() {
        MvcTestResult result = mvc.delete().uri("/api/vendors/3").exchange();

        assertThat(result).hasStatus(HttpStatus.NO_CONTENT);
        verify(vendorService).deleteVendor(3L);
    }
}
