package com.finbooks.expense;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** Body of POST and PUT /api/expense-categories. */
public record ExpenseCategoryRequest(

        @NotBlank
        @Size(max = 60)
        String name) {
}
