package com.finbooks.ledger;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/** Bodies of POST /api/accounts and PUT /api/accounts/{id}. */
public final class AccountRequests {

    private AccountRequests() {
    }

    public record CreateAccountRequest(

            @NotBlank
            @Pattern(regexp = "^[0-9]{3,10}$", message = "must be 3 to 10 digits")
            String code,

            @NotBlank
            @Size(max = 100)
            String name,

            @NotNull
            AccountType type) {
    }

    /** No type: an account's type decides which side of the books it is on, so it never changes. */
    public record UpdateAccountRequest(

            @NotBlank
            @Pattern(regexp = "^[0-9]{3,10}$", message = "must be 3 to 10 digits")
            String code,

            @NotBlank
            @Size(max = 100)
            String name) {
    }
}
