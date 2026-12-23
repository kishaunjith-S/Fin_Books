package com.finbooks.item;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;

import com.finbooks.organization.Organization;
import com.finbooks.organization.OrganizationRepository;

/**
 * Real queries and CHECK constraints against PostgreSQL; each test is rolled back afterwards.
 * Known issue: this uses the development database (see docs/progress.md).
 */
@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
class ItemRepositoryTest {

    @Autowired
    private ItemRepository itemRepository;

    @Autowired
    private OrganizationRepository organizationRepository;

    private Organization orgA;
    private Organization orgB;

    @BeforeEach
    void setUp() {
        orgA = organizationRepository.save(new Organization("Test Org A", null, "29", "INR"));
        orgB = organizationRepository.save(new Organization("Test Org B", null, "27", "INR"));

        save(orgA, ItemType.GOODS, "Ball Pen", "PEN-01", "9608", "12.50", true);
        save(orgA, ItemType.SERVICE, "Website Design", null, "998314", "25000.00", true);
        save(orgA, ItemType.GOODS, "Old Stapler", null, null, "150.00", false);
        save(orgB, ItemType.GOODS, "Ball Pen", "PEN-01", "9608", "10.00", true);
        itemRepository.flush();
    }

    private Item save(Organization org, ItemType type, String name, String sku, String code,
            String price, boolean active) {
        Item item = new Item(org);
        item.setItemType(type);
        item.setName(name);
        item.setSku(sku);
        item.setHsnSacCode(code);
        item.setSellingPrice(new BigDecimal(price));
        item.setGstRate(new BigDecimal("18.00"));
        if (!active) {
            item.deactivate();
        }
        return itemRepository.saveAndFlush(item);
    }

    private List<String> names(Specification<Item> spec) {
        return itemRepository.findAll(spec, Sort.by("name")).stream().map(Item::getName).toList();
    }

    private Specification<Item> inOrgA(Specification<Item> spec) {
        return Specification.allOf(ItemSpecifications.belongsTo(orgA.getId()), spec);
    }

    @Test
    void listOnlyReturnsItemsOfTheGivenOrganization() {
        assertThat(names(ItemSpecifications.belongsTo(orgA.getId())))
                .containsExactly("Ball Pen", "Old Stapler", "Website Design");
        assertThat(names(ItemSpecifications.belongsTo(orgB.getId()))).containsExactly("Ball Pen");
    }

    @Test
    void searchMatchesNameSkuAndCode() {
        assertThat(names(inOrgA(ItemSpecifications.matchesSearch("website")))).containsExactly("Website Design");
        assertThat(names(inOrgA(ItemSpecifications.matchesSearch("pen-0")))).containsExactly("Ball Pen");
        assertThat(names(inOrgA(ItemSpecifications.matchesSearch("9983")))).containsExactly("Website Design");
    }

    @Test
    void typeAndActiveFiltersCombine() {
        Specification<Item> activeGoods = Specification.allOf(
                ItemSpecifications.hasType(ItemType.GOODS), ItemSpecifications.isActive(true));
        assertThat(names(inOrgA(activeGoods))).containsExactly("Ball Pen");
    }

    @Test
    void moneyIsStoredExactly() {
        Item pen = itemRepository.findAll(inOrgA(ItemSpecifications.matchesSearch("ball"))).getFirst();
        assertThat(pen.getSellingPrice()).isEqualByComparingTo("12.50");
    }

    @Test
    void findByIdAndOrganizationIdDoesNotCrossOrganizations() {
        Long orgBItemId = itemRepository.findAll(ItemSpecifications.belongsTo(orgB.getId())).getFirst().getId();

        assertThat(itemRepository.findByIdAndOrganizationId(orgBItemId, orgB.getId())).isPresent();
        assertThat(itemRepository.findByIdAndOrganizationId(orgBItemId, orgA.getId())).isEmpty();
    }

    // After a failed statement PostgreSQL aborts the whole transaction, so each test
    // below makes exactly one insert that the database rejects.

    @Test
    void databaseRejectsDuplicateNameIgnoringCase() {
        assertRejected(ItemType.GOODS, "BALL PEN", null, null, "1.00");
    }

    @Test
    void databaseRejectsDuplicateSkuIgnoringCase() {
        assertRejected(ItemType.GOODS, "Gel Pen", "pen-01", null, "1.00");
    }

    @Test
    void manyItemsMayHaveNoSku() {
        // "Website Design" and "Old Stapler" both have a NULL SKU; a third is fine too.
        save(orgA, ItemType.GOODS, "Notebook", null, null, "40.00", true);
        assertThat(names(ItemSpecifications.belongsTo(orgA.getId()))).hasSize(4);
    }

    @Test
    void databaseRejectsServiceWithHsnCode() {
        assertRejected(ItemType.SERVICE, "Consulting", null, "9608", "1.00");
    }

    @Test
    void databaseRejectsGoodsWithSacCode() {
        assertRejected(ItemType.GOODS, "Gadget", null, "998311", "1.00");
    }

    @Test
    void databaseRejectsNegativePrice() {
        assertRejected(ItemType.GOODS, "Refund", null, null, "-1.00");
    }

    @Test
    void databaseRejectsGstRateAbove100() {
        Item tooTaxed = new Item(orgA);
        tooTaxed.setItemType(ItemType.GOODS);
        tooTaxed.setName("Too taxed");
        tooTaxed.setGstRate(new BigDecimal("100.01"));
        assertThatThrownBy(() -> itemRepository.saveAndFlush(tooTaxed))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    private void assertRejected(ItemType type, String name, String sku, String code, String price) {
        assertThatThrownBy(() -> save(orgA, type, name, sku, code, price, true))
                .isInstanceOf(DataIntegrityViolationException.class);
    }
}
