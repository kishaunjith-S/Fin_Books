package com.finbooks.expense;

import java.time.Instant;

public record ExpenseCategoryResponse(Long id, String name, boolean active, Instant createdAt) {

    static ExpenseCategoryResponse from(ExpenseCategory category) {
        return new ExpenseCategoryResponse(category.getId(), category.getName(), category.isActive(),
                category.getCreatedAt());
    }
}
