package com.finbooks.item;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.finbooks.common.exception.BadRequestException;
import com.finbooks.common.exception.ConflictException;
import com.finbooks.common.exception.ResourceNotFoundException;
import com.finbooks.common.response.PageResponse;
import com.finbooks.organization.CurrentOrganizationProvider;
import com.finbooks.organization.OrganizationService;

/** Business rules for items. Every operation is limited to the current organization. */
@Service
public class ItemService {

    /** Fields the list may be sorted by. Anything else is rejected with 400. */
    private static final Set<String> SORTABLE_FIELDS =
            Set.of("name", "sku", "sellingPrice", "gstRate", "createdAt", "updatedAt");

    /** SAC (service) codes start with 99; HSN (goods) codes never do. */
    private static final String SAC_PREFIX = "99";

    private final ItemRepository itemRepository;
    private final OrganizationService organizationService;
    private final CurrentOrganizationProvider currentOrganizationProvider;

    public ItemService(
            ItemRepository itemRepository,
            OrganizationService organizationService,
            CurrentOrganizationProvider currentOrganizationProvider) {
        this.itemRepository = itemRepository;
        this.organizationService = organizationService;
        this.currentOrganizationProvider = currentOrganizationProvider;
    }

    @Transactional(readOnly = true)
    public PageResponse<ItemResponse> listItems(String search, ItemType type, Boolean active, Pageable pageable) {
        checkSortFields(pageable.getSort());

        List<Specification<Item>> conditions = new ArrayList<>();
        conditions.add(ItemSpecifications.belongsTo(currentOrganizationId()));
        if (search != null && !search.isBlank()) {
            conditions.add(ItemSpecifications.matchesSearch(search));
        }
        if (type != null) {
            conditions.add(ItemSpecifications.hasType(type));
        }
        if (active != null) {
            conditions.add(ItemSpecifications.isActive(active));
        }

        Page<Item> page = itemRepository.findAll(Specification.allOf(conditions), pageable);
        return PageResponse.from(page, ItemResponse::from);
    }

    @Transactional(readOnly = true)
    public ItemResponse getItem(Long id) {
        return ItemResponse.from(findItem(id));
    }

    @Transactional
    public ItemResponse createItem(ItemRequest request) {
        Long organizationId = currentOrganizationId();
        String name = request.name().trim();
        String sku = blankToNull(request.sku());
        String hsnSacCode = blankToNull(request.hsnSacCode());
        checkCodeMatchesType(request.itemType(), hsnSacCode);

        if (itemRepository.existsByOrganizationIdAndNameIgnoreCase(organizationId, name)) {
            throw duplicateName(name);
        }
        if (sku != null && itemRepository.existsByOrganizationIdAndSkuIgnoreCase(organizationId, sku)) {
            throw duplicateSku(sku);
        }

        Item item = new Item(organizationService.getCurrentOrganizationReference());
        applyDetails(item, request, name, sku, hsnSacCode);
        return ItemResponse.from(itemRepository.save(item));
    }

    @Transactional
    public ItemResponse updateItem(Long id, ItemRequest request) {
        Long organizationId = currentOrganizationId();
        Item item = findItem(id);
        String name = request.name().trim();
        String sku = blankToNull(request.sku());
        String hsnSacCode = blankToNull(request.hsnSacCode());
        checkCodeMatchesType(request.itemType(), hsnSacCode);

        if (itemRepository.existsByOrganizationIdAndNameIgnoreCaseAndIdNot(organizationId, name, id)) {
            throw duplicateName(name);
        }
        if (sku != null && itemRepository.existsByOrganizationIdAndSkuIgnoreCaseAndIdNot(organizationId, sku, id)) {
            throw duplicateSku(sku);
        }

        applyDetails(item, request, name, sku, hsnSacCode);
        return flushAndMap(item);
    }

    @Transactional
    public ItemResponse deactivateItem(Long id) {
        Item item = findItem(id);
        item.deactivate();
        return flushAndMap(item);
    }

    @Transactional
    public ItemResponse activateItem(Long id) {
        Item item = findItem(id);
        item.activate();
        return flushAndMap(item);
    }

    /**
     * Permanent delete for items created by mistake. Once invoice lines reference items,
     * their foreign keys will block deleting an item that has been invoiced (409).
     */
    @Transactional
    public void deleteItem(Long id) {
        itemRepository.delete(findItem(id));
    }

    /** For the invoice module: the item entity, so a line can link to it and copy its details. */
    @Transactional(readOnly = true)
    public Item getItemForInvoice(Long id) {
        return findItem(id);
    }

    // --- helpers ---

    /** Only finds items of the current organization; others look "not found" (404, not 403). */
    private Item findItem(Long id) {
        return itemRepository.findByIdAndOrganizationId(id, currentOrganizationId())
                .orElseThrow(() -> new ResourceNotFoundException("Item", id));
    }

    private Long currentOrganizationId() {
        return currentOrganizationProvider.getCurrentOrganizationId();
    }

    /** Flush so @PreUpdate runs now and the response shows the new updatedAt. */
    private ItemResponse flushAndMap(Item item) {
        itemRepository.flush();
        return ItemResponse.from(item);
    }

    private static void applyDetails(Item item, ItemRequest request, String name, String sku, String hsnSacCode) {
        item.setItemType(request.itemType());
        item.setName(name);
        item.setSku(sku);
        item.setDescription(blankToNull(request.description()));
        item.setUnit(blankToNull(request.unit()));
        item.setHsnSacCode(hsnSacCode);
        // Always store two decimals (1250 -> 1250.00) so responses look the same as the database.
        item.setSellingPrice(request.sellingPrice().setScale(2, RoundingMode.UNNECESSARY));
        item.setGstRate(request.gstRate().setScale(2, RoundingMode.UNNECESSARY));
    }

    /** Same rule as the ck_items_hsn_sac_code_matches_type check, with a clear message. */
    private static void checkCodeMatchesType(ItemType type, String hsnSacCode) {
        if (hsnSacCode == null) {
            return;
        }
        boolean isSacCode = hsnSacCode.startsWith(SAC_PREFIX);
        if (type == ItemType.SERVICE && !isSacCode) {
            throw new BadRequestException("A service needs a SAC code, which starts with 99");
        }
        if (type == ItemType.GOODS && isSacCode) {
            throw new BadRequestException("Codes starting with 99 are SAC codes for services; goods need an HSN code");
        }
    }

    private static void checkSortFields(Sort sort) {
        for (Sort.Order order : sort) {
            if (!SORTABLE_FIELDS.contains(order.getProperty())) {
                throw new BadRequestException(
                        "Cannot sort by '" + order.getProperty() + "'. Allowed: " + SORTABLE_FIELDS);
            }
        }
    }

    private static String blankToNull(String value) {
        return (value == null || value.isBlank()) ? null : value.trim();
    }

    private static ConflictException duplicateName(String name) {
        return new ConflictException("An item named '" + name + "' already exists");
    }

    private static ConflictException duplicateSku(String sku) {
        return new ConflictException("An item with SKU '" + sku + "' already exists");
    }
}
