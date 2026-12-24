package com.finbooks.ledger;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface AccountRepository extends JpaRepository<Account, Long> {

    Optional<Account> findByOrganizationIdAndSystemKey(Long organizationId, SystemAccount systemKey);

    Optional<Account> findByOrganizationIdAndExpenseCategoryId(Long organizationId, Long expenseCategoryId);

    Optional<Account> findByOrganizationIdAndCode(Long organizationId, String code);

    Optional<Account> findByIdAndOrganizationId(Long id, Long organizationId);

    List<Account> findByOrganizationIdAndIdIn(Long organizationId, Collection<Long> ids);

    List<Account> findByOrganizationIdOrderByCodeAsc(Long organizationId);

    /** The highest expense account code in use, to number the next one (5000, 5010, ...). */
    @Query(value = "SELECT MAX(CAST(code AS integer)) FROM accounts WHERE organization_id = ?1 AND type = 'EXPENSE'",
            nativeQuery = true)
    Integer findHighestExpenseCode(Long organizationId);
}
