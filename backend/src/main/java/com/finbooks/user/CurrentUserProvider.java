package com.finbooks.user;

/**
 * Answers "who is making this request?", from the access token, like CurrentOrganizationProvider.
 * Unit tests can pass a lambda: {@code CurrentUserProvider provider = () -> 7L;}
 */
@FunctionalInterface
public interface CurrentUserProvider {

    Long getCurrentUserId();
}
