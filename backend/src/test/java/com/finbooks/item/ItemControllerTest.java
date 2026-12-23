package com.finbooks.item;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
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

import com.finbooks.common.exception.BadRequestException;
import com.finbooks.common.exception.ResourceNotFoundException;
import com.finbooks.common.response.PageResponse;

/** Web-layer tests: URLs, status codes, JSON, validation and paging parameters. Service is mocked. */
@WebMvcTest(ItemController.class)
// Web layer only: security filters are left out here and tested with the whole app in security/.
@AutoConfigureMockMvc(addFilters = false)
class ItemControllerTest {

    @Autowired
    private MockMvcTester mvc;

    @MockitoBean
    private ItemService itemService;

    private final ItemResponse pen = new ItemResponse(
            7L, ItemType.GOODS, "Ball Pen", "PEN-01", null, "pcs", "9608",
            new BigDecimal("12.50"), new BigDecimal("18.00"), true,
            Instant.parse("2026-12-23T00:00:00Z"), Instant.parse("2026-12-23T00:00:00Z"));

    @Test
    void createReturns201WithLocationHeaderAndExactMoney() {
        when(itemService.createItem(any())).thenReturn(pen);

        MvcTestResult result = mvc.post().uri("/api/items")
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"itemType": "GOODS", "name": "Ball Pen", "sku": "PEN-01", "unit": "pcs",
                         "hsnSacCode": "9608", "sellingPrice": 12.50, "gstRate": 18}
                        """)
                .exchange();

        assertThat(result).hasStatus(HttpStatus.CREATED).hasHeader("Location", "/api/items/7");
        assertThat(result).bodyJson().extractingPath("$.itemType").isEqualTo("GOODS");
        assertThat(result).bodyJson().extractingPath("$.sellingPrice").isEqualTo(12.50);

        ArgumentCaptor<ItemRequest> sent = ArgumentCaptor.forClass(ItemRequest.class);
        verify(itemService).createItem(sent.capture());
        assertThat(sent.getValue().sellingPrice()).isEqualByComparingTo("12.50");
    }

    @Test
    void createWithInvalidBodyReturns400AndNeverCallsService() {
        MvcTestResult result = mvc.post().uri("/api/items")
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"itemType": null, "name": " ", "hsnSacCode": "12345",
                         "sellingPrice": 10.505, "gstRate": 101}
                        """)
                .exchange();

        assertThat(result).hasStatus(HttpStatus.BAD_REQUEST);
        assertThat(result).bodyJson().extractingPath("$.fieldErrors.itemType").isEqualTo("must not be null");
        assertThat(result).bodyJson().extractingPath("$.fieldErrors.name").isEqualTo("must not be blank");
        assertThat(result).bodyJson().extractingPath("$.fieldErrors.hsnSacCode").isEqualTo("must be 4, 6 or 8 digits");
        assertThat(result).bodyJson().extractingPath("$.fieldErrors.sellingPrice").asString()
                .contains("numeric value out of bounds");
        assertThat(result).bodyJson().extractingPath("$.fieldErrors.gstRate").asString()
                .contains("less than or equal to 100.00");
        verify(itemService, never()).createItem(any());
    }

    @Test
    void codeNotMatchingTypeReturns400WithMessage() {
        when(itemService.createItem(any()))
                .thenThrow(new BadRequestException("A service needs a SAC code, which starts with 99"));

        MvcTestResult result = mvc.post().uri("/api/items")
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"itemType": "SERVICE", "name": "Consulting", "hsnSacCode": "9608",
                         "sellingPrice": 5000, "gstRate": 18}
                        """)
                .exchange();

        assertThat(result).hasStatus(HttpStatus.BAD_REQUEST);
        assertThat(result).bodyJson().extractingPath("$.detail")
                .isEqualTo("A service needs a SAC code, which starts with 99");
    }

    @Test
    void listPassesFiltersAndPagingToService() {
        when(itemService.listItems(eq("pen"), eq(ItemType.GOODS), eq(true), any()))
                .thenReturn(new PageResponse<>(List.of(pen), 0, 10, 1, 1));

        MvcTestResult result = mvc.get().uri("/api/items?search=pen&type=GOODS&active=true&size=10").exchange();

        assertThat(result).hasStatus(HttpStatus.OK);
        assertThat(result).bodyJson().extractingPath("$.content[0].name").isEqualTo("Ball Pen");

        ArgumentCaptor<Pageable> pageable = ArgumentCaptor.forClass(Pageable.class);
        verify(itemService).listItems(eq("pen"), eq(ItemType.GOODS), eq(true), pageable.capture());
        assertThat(pageable.getValue().getPageSize()).isEqualTo(10);
        assertThat(pageable.getValue().getSort().getOrderFor("name")).isNotNull();
    }

    @Test
    void getUnknownItemReturns404() {
        when(itemService.getItem(99L)).thenThrow(new ResourceNotFoundException("Item", 99L));

        MvcTestResult result = mvc.get().uri("/api/items/99").exchange();

        assertThat(result).hasStatus(HttpStatus.NOT_FOUND);
        assertThat(result).bodyJson().extractingPath("$.detail").isEqualTo("Item with id 99 was not found");
    }

    @Test
    void deleteReturns204() {
        MvcTestResult result = mvc.delete().uri("/api/items/7").exchange();

        assertThat(result).hasStatus(HttpStatus.NO_CONTENT);
        verify(itemService).deleteItem(7L);
    }
}
