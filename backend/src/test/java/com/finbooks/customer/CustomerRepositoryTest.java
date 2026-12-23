package com.finbooks.customer;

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
 * Runs the real queries against PostgreSQL: derived queries, search specifications,
 * paging and the database constraints. Mocks cannot test these.
 *
 * @DataJpaTest wraps each test in a transaction that is rolled back afterwards,
 * so nothing is left behind in the database.
 * replace = NONE: use the configured PostgreSQL instead of an in-memory database,
 * because the schema uses PostgreSQL features (regex CHECKs, lower() index).
 * Known issue: this is the development database; a separate test database comes later.
 */
@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
class CustomerRepositoryTest {

    @Autowired
    private CustomerRepository customerRepository;

    @Autowired
    private OrganizationRepository organizationRepository;

    private Organization orgA;
    private Organization orgB;

    @BeforeEach
    void setUp() {
        orgA = organizationRepository.save(new Organization("Test Org A", null, "29", "INR"));
        orgB = organizationRepository.save(new Organization("Test Org B", null, "33", "INR"));

        save(orgA, CustomerType.BUSINESS, "Acme Pvt Ltd", "accounts@acme.com", "29ABCDE1234F1Z5", true);
        save(orgA, CustomerType.BUSINESS, "Globex Traders", "hello@globex.in", null, false);
        save(orgA, CustomerType.INDIVIDUAL, "Priya Sharma", "priya@mail.com", null, true);
        save(orgB, CustomerType.BUSINESS, "Acme Pvt Ltd", "other@acme.com", null, true);
        customerRepository.flush();
    }

    private Customer save(Organization org, CustomerType type, String name, String email, String gstin,
            boolean active) {
        Customer customer = new Customer(org);
        customer.setCustomerType(type);
        customer.setDisplayName(name);
        customer.setEmail(email);
        customer.setGstin(gstin);
        // A GSTIN must start with its state code (V8), so a GSTIN decides the state.
        customer.setStateCode(gstin != null ? gstin.substring(0, 2) : org.getStateCode());
        if (!active) {
            customer.deactivate();
        }
        return customerRepository.save(customer);
    }

    private List<String> names(Specification<Customer> spec) {
        return customerRepository.findAll(spec, Sort.by("displayName")).stream()
                .map(Customer::getDisplayName)
                .toList();
    }

    @Test
    void listOnlyReturnsCustomersOfTheGivenOrganization() {
        assertThat(names(CustomerSpecifications.belongsTo(orgA.getId())))
                .containsExactly("Acme Pvt Ltd", "Globex Traders", "Priya Sharma");
        assertThat(names(CustomerSpecifications.belongsTo(orgB.getId())))
                .containsExactly("Acme Pvt Ltd");
    }

    @Test
    void searchIsCaseInsensitiveAndMatchesEmailToo() {
        Specification<Customer> spec = Specification.allOf(
                CustomerSpecifications.belongsTo(orgA.getId()),
                CustomerSpecifications.matchesSearch("GLOBEX"));
        assertThat(names(spec)).containsExactly("Globex Traders");

        Specification<Customer> byEmail = Specification.allOf(
                CustomerSpecifications.belongsTo(orgA.getId()),
                CustomerSpecifications.matchesSearch("mail.com"));
        assertThat(names(byEmail)).containsExactly("Priya Sharma");
    }

    @Test
    void searchTreatsPercentSignAsText() {
        Specification<Customer> spec = Specification.allOf(
                CustomerSpecifications.belongsTo(orgA.getId()),
                CustomerSpecifications.matchesSearch("%"));
        assertThat(names(spec)).isEmpty();
    }

    @Test
    void typeAndActiveFiltersCombine() {
        Specification<Customer> spec = Specification.allOf(
                CustomerSpecifications.belongsTo(orgA.getId()),
                CustomerSpecifications.hasType(CustomerType.BUSINESS),
                CustomerSpecifications.isActive(true));
        assertThat(names(spec)).containsExactly("Acme Pvt Ltd");
    }

    @Test
    void pagingReturnsTheRequestedSliceAndTotals() {
        Page<Customer> page = customerRepository.findAll(
                CustomerSpecifications.belongsTo(orgA.getId()),
                PageRequest.of(1, 2, Sort.by("displayName")));

        assertThat(page.getContent()).extracting(Customer::getDisplayName).containsExactly("Priya Sharma");
        assertThat(page.getTotalElements()).isEqualTo(3);
        assertThat(page.getTotalPages()).isEqualTo(2);
    }

    @Test
    void findByIdAndOrganizationIdDoesNotCrossOrganizations() {
        Long orgBCustomerId = customerRepository.findAll(CustomerSpecifications.belongsTo(orgB.getId()))
                .getFirst().getId();

        assertThat(customerRepository.findByIdAndOrganizationId(orgBCustomerId, orgB.getId())).isPresent();
        assertThat(customerRepository.findByIdAndOrganizationId(orgBCustomerId, orgA.getId())).isEmpty();
    }

    @Test
    void duplicateChecksIgnoreCaseAndStayInsideTheOrganization() {
        assertThat(customerRepository.existsByOrganizationIdAndDisplayNameIgnoreCase(orgA.getId(), "ACME PVT LTD"))
                .isTrue();
        assertThat(customerRepository.existsByOrganizationIdAndDisplayNameIgnoreCase(orgA.getId(), "Initech"))
                .isFalse();
        assertThat(customerRepository.existsByOrganizationIdAndGstin(orgB.getId(), "29ABCDE1234F1Z5"))
                .isFalse();
    }

    @Test
    void databaseRejectsDuplicateDisplayNameEvenIfJavaChecksAreSkipped() {
        // With IDENTITY ids, save() runs the INSERT immediately (it needs the generated id),
        // so the unique index rejects the row right here, not at a later flush.
        assertThatThrownBy(() -> save(orgA, CustomerType.BUSINESS, "acme pvt ltd", null, null, true))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void createdAtAndUpdatedAtAreSetOnInsert() {
        Customer customer = customerRepository.findAll(CustomerSpecifications.belongsTo(orgB.getId())).getFirst();

        assertThat(customer.getCreatedAt()).isNotNull();
        assertThat(customer.getUpdatedAt()).isEqualTo(customer.getCreatedAt());
    }
}
