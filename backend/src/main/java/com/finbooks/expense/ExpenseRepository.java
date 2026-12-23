package com.finbooks.expense;

import java.util.Optional;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

public interface ExpenseRepository extends JpaRepository<Expense, Long>, JpaSpecificationExecutor<Expense> {

    /** The list shows category and vendor names: load them in the same query (no N+1). */
    @Override
    @EntityGraph(attributePaths = {"category", "vendor"})
    Page<Expense> findAll(Specification<Expense> specification, Pageable pageable);

    Optional<Expense> findByIdAndOrganizationId(Long id, Long organizationId);

    boolean existsByCategoryId(Long categoryId);
}
