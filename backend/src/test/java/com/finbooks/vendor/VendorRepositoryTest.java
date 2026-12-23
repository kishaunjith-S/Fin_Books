package com.finbooks.vendor;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;

import com.finbooks.organization.Organization;
import com.finbooks.organization.OrganizationRepository;

/**
 * Real queries against PostgreSQL; each test is rolled back afterwards.
 * Known issue: this uses the development database (see docs/progress.md).
 */
@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
class VendorRepositoryTest {

    @Autowired
    private VendorRepository vendorRepository;

    @Autowired
    private OrganizationRepository organizationRepository;

    private Organization orgA;
    private Organization orgB;

    @BeforeEach
    void setUp() {
        orgA = organizationRepository.save(new Organization("Test Org A", null, "29", "INR"));
        orgB = organizationRepository.save(new Organization("Test Org B", null, "27", "INR"));

        save(orgA, "SteelCo Supplies", "Ravi Kumar", "sales@steelco.in", "27ABCDE1234F1Z5", true);
        save(orgA, "Office Rent - Landlord", "Meena Iyer", null, null, false);
        save(orgA, "Airtel Broadband", null, "billing@airtel.example", null, true);
        save(orgB, "SteelCo Supplies", null, null, "27ABCDE1234F1Z5", true);
        vendorRepository.flush();
    }

    private Vendor save(Organization org, String name, String contact, String email, String gstin, boolean active) {
        Vendor vendor = new Vendor(org);
        vendor.setDisplayName(name);
        vendor.setContactPerson(contact);
        vendor.setEmail(email);
        vendor.setGstin(gstin);
        // A GSTIN must start with its state code (V8), so a GSTIN decides the state.
        vendor.setStateCode(gstin != null ? gstin.substring(0, 2) : org.getStateCode());
        if (!active) {
            vendor.deactivate();
        }
        return vendorRepository.save(vendor);
    }

    private List<String> names(Specification<Vendor> spec) {
        return vendorRepository.findAll(spec, Sort.by("displayName")).stream()
                .map(Vendor::getDisplayName)
                .toList();
    }

    @Test
    void listOnlyReturnsVendorsOfTheGivenOrganization() {
        assertThat(names(VendorSpecifications.belongsTo(orgA.getId())))
                .containsExactly("Airtel Broadband", "Office Rent - Landlord", "SteelCo Supplies");
        assertThat(names(VendorSpecifications.belongsTo(orgB.getId())))
                .containsExactly("SteelCo Supplies");
    }

    @Test
    void searchFindsVendorsByContactPerson() {
        Specification<Vendor> spec = Specification.allOf(
                VendorSpecifications.belongsTo(orgA.getId()),
                VendorSpecifications.matchesSearch("meena"));
        assertThat(names(spec)).containsExactly("Office Rent - Landlord");
    }

    @Test
    void searchIsCaseInsensitiveAndTreatsUnderscoreAsText() {
        Specification<Vendor> byName = Specification.allOf(
                VendorSpecifications.belongsTo(orgA.getId()),
                VendorSpecifications.matchesSearch("AIRTEL"));
        assertThat(names(byName)).containsExactly("Airtel Broadband");

        Specification<Vendor> underscore = Specification.allOf(
                VendorSpecifications.belongsTo(orgA.getId()),
                VendorSpecifications.matchesSearch("_"));
        assertThat(names(underscore)).isEmpty();
    }

    @Test
    void activeFilterCombinesWithOrganization() {
        Specification<Vendor> spec = Specification.allOf(
                VendorSpecifications.belongsTo(orgA.getId()),
                VendorSpecifications.isActive(false));
        assertThat(names(spec)).containsExactly("Office Rent - Landlord");
    }

    @Test
    void pagingReturnsTheRequestedSliceAndTotals() {
        Page<Vendor> page = vendorRepository.findAll(
                VendorSpecifications.belongsTo(orgA.getId()), PageRequest.of(0, 2, Sort.by("displayName")));

        assertThat(page.getContent()).extracting(Vendor::getDisplayName)
                .containsExactly("Airtel Broadband", "Office Rent - Landlord");
        assertThat(page.getTotalElements()).isEqualTo(3);
        assertThat(page.getTotalPages()).isEqualTo(2);
    }

    @Test
    void findByIdAndOrganizationIdDoesNotCrossOrganizations() {
        Long orgBVendorId = vendorRepository.findAll(VendorSpecifications.belongsTo(orgB.getId())).getFirst().getId();

        assertThat(vendorRepository.findByIdAndOrganizationId(orgBVendorId, orgB.getId())).isPresent();
        assertThat(vendorRepository.findByIdAndOrganizationId(orgBVendorId, orgA.getId())).isEmpty();
    }

    @Test
    void sameGstinIsAllowedInDifferentOrganizationsButNotTwiceInOne() {
        // orgA and orgB both buy from the same supplier: allowed.
        assertThat(vendorRepository.existsByOrganizationIdAndGstin(orgB.getId(), "27ABCDE1234F1Z5")).isTrue();

        // A second vendor with that GSTIN inside orgA: rejected by the unique constraint.
        assertThatThrownBy(() -> save(orgA, "SteelCo Duplicate", null, null, "27ABCDE1234F1Z5", true))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void databaseRejectsDuplicateDisplayNameIgnoringCase() {
        assertThatThrownBy(() -> save(orgA, "steelco supplies", null, null, null, true))
                .isInstanceOf(DataIntegrityViolationException.class);
    }
}
