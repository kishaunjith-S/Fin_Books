package com.finbooks.expense;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

/** Every lookup takes an organizationId, so a category is only found in its own organization. */
public interface ExpenseCategoryRepository extends JpaRepository<ExpenseCategory, Long> {

    Optional<ExpenseCategory> findByIdAndOrganizationId(Long id, Long organizationId);

    List<ExpenseCategory> findByOrganizationIdOrderByNameAsc(Long organizationId);

    List<ExpenseCategory> findByOrganizationIdAndActiveOrderByNameAsc(Long organizationId, boolean active);

    boolean existsByOrganizationIdAndNameIgnoreCase(Long organizationId, String name);

    boolean existsByOrganizationIdAndNameIgnoreCaseAndIdNot(Long organizationId, String name, Long id);
}
