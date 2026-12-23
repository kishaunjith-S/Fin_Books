package com.finbooks.item;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;

import com.finbooks.common.exception.BadRequestException;
import com.finbooks.common.exception.ConflictException;
import com.finbooks.common.exception.ResourceNotFoundException;
import com.finbooks.organization.CurrentOrganizationProvider;
import com.finbooks.organization.Organization;
import com.finbooks.organization.OrganizationService;

/** Unit tests for ItemService: Mockito mocks, no Spring, no database. */
@ExtendWith(MockitoExtension.class)
class ItemServiceTest {

    private static final Long ORG_ID = 1L;

    @Mock
    private ItemRepository itemRepository;

    @Mock
    private OrganizationService organizationService;

    private ItemService itemService;
    private Organization organization;

    @BeforeEach
    void setUp() {
        itemService = new ItemService(itemRepository, organizationService, new CurrentOrganizationProvider(ORG_ID));
        organization = new Organization("Demo Company", null, "29", "INR");
    }

    private static ItemRequest request(ItemType type, String name, String sku, String code) {
        return new ItemRequest(type, name, sku, " Blue ink ", "", code, new BigDecimal("1250"), new BigDecimal("18"));
    }

    private void saveReturnsArgument() {
        when(organizationService.getCurrentOrganizationReference()).thenReturn(organization);
        when(itemRepository.save(any(Item.class))).thenAnswer(invocation -> invocation.getArgument(0));
    }

    @Test
    void createSavesItemForCurrentOrganizationWithCleanedValues() {
        saveReturnsArgument();

        ItemResponse response = itemService.createItem(request(ItemType.GOODS, "  Ball Pen ", " PEN-01 ", "9608"));

        ArgumentCaptor<Item> saved = ArgumentCaptor.forClass(Item.class);
        verify(itemRepository).save(saved.capture());
        Item item = saved.getValue();

        assertThat(item.getOrganization()).isSameAs(organization);
        assertThat(item.getName()).isEqualTo("Ball Pen");
        assertThat(item.getSku()).isEqualTo("PEN-01");
        assertThat(item.getDescription()).isEqualTo("Blue ink");
        assertThat(item.getUnit()).isNull();   // "" -> NULL
        assertThat(item.isActive()).isTrue();
        // Scale 2 is kept: "1250.00", not "1250".
        assertThat(response.sellingPrice()).hasToString("1250.00");
        assertThat(response.gstRate()).hasToString("18.00");
    }

    @Test
    void serviceWithSacCodeIsAccepted() {
        saveReturnsArgument();

        ItemResponse response = itemService.createItem(request(ItemType.SERVICE, "Consulting", null, "998311"));

        assertThat(response.hsnSacCode()).isEqualTo("998311");
    }

    @Test
    void serviceWithHsnCodeIsRejected() {
        assertThatThrownBy(() -> itemService.createItem(request(ItemType.SERVICE, "Consulting", null, "9608")))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("SAC");
        verify(itemRepository, never()).save(any());
    }

    @Test
    void goodsWithSacCodeIsRejected() {
        assertThatThrownBy(() -> itemService.createItem(request(ItemType.GOODS, "Ball Pen", null, "998311")))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("HSN");
        verify(itemRepository, never()).save(any());
    }

    @Test
    void createRejectsDuplicateNameIgnoringCase() {
        when(itemRepository.existsByOrganizationIdAndNameIgnoreCase(ORG_ID, "BALL PEN")).thenReturn(true);

        assertThatThrownBy(() -> itemService.createItem(request(ItemType.GOODS, "BALL PEN", null, null)))
                .isInstanceOf(ConflictException.class)
                .hasMessage("An item named 'BALL PEN' already exists");
        verify(itemRepository, never()).save(any());
    }

    @Test
    void createRejectsDuplicateSku() {
        when(itemRepository.existsByOrganizationIdAndSkuIgnoreCase(ORG_ID, "PEN-01")).thenReturn(true);

        assertThatThrownBy(() -> itemService.createItem(request(ItemType.GOODS, "Gel Pen", "PEN-01", null)))
                .isInstanceOf(ConflictException.class)
                .hasMessageContaining("SKU");
    }

    @Test
    void createSkipsSkuCheckWhenSkuIsBlank() {
        saveReturnsArgument();

        itemService.createItem(request(ItemType.GOODS, "Gel Pen", "  ", null));

        verify(itemRepository, never()).existsByOrganizationIdAndSkuIgnoreCase(anyLong(), anyString());
    }

    @Test
    void getItemOfAnotherOrganizationIsNotFound() {
        when(itemRepository.findByIdAndOrganizationId(99L, ORG_ID)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> itemService.getItem(99L))
                .isInstanceOf(ResourceNotFoundException.class)
                .hasMessage("Item with id 99 was not found");
    }

    @Test
    void updateRejectsAnotherItemsNameAndLeavesItemUnchanged() {
        Item existing = new Item(organization);
        when(itemRepository.findByIdAndOrganizationId(5L, ORG_ID)).thenReturn(Optional.of(existing));
        when(itemRepository.existsByOrganizationIdAndNameIgnoreCaseAndIdNot(ORG_ID, "Stapler", 5L)).thenReturn(true);

        assertThatThrownBy(() -> itemService.updateItem(5L, request(ItemType.GOODS, "Stapler", null, null)))
                .isInstanceOf(ConflictException.class);
        assertThat(existing.getName()).isNull();
    }

    @Test
    void deactivateAndActivateFlipTheActiveFlag() {
        Item existing = new Item(organization);
        when(itemRepository.findByIdAndOrganizationId(5L, ORG_ID)).thenReturn(Optional.of(existing));

        assertThat(itemService.deactivateItem(5L).active()).isFalse();
        assertThat(itemService.activateItem(5L).active()).isTrue();
    }

    @Test
    void deleteRemovesOnlyAnExistingItemOfThisOrganization() {
        Item existing = new Item(organization);
        when(itemRepository.findByIdAndOrganizationId(5L, ORG_ID)).thenReturn(Optional.of(existing));

        itemService.deleteItem(5L);

        verify(itemRepository).delete(existing);
    }

    @Test
    void listRejectsSortingByUnknownField() {
        PageRequest pageable = PageRequest.of(0, 20, Sort.by("organization"));

        assertThatThrownBy(() -> itemService.listItems(null, null, null, pageable))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("organization");
    }
}
