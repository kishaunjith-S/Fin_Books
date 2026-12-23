package com.finbooks.organization;

/**
 * Answers "which organization is this request for?"
 *
 * Every service asks this, and only this, so the rule lives in one place. The answer comes
 * from the logged-in user's access token (security/TokenOrganizationProvider), never from
 * the request body or URL. An interface, so unit tests can pass a fixed answer:
 * {@code CurrentOrganizationProvider provider = () -> 1L;}
 */
@FunctionalInterface
public interface CurrentOrganizationProvider {

    Long getCurrentOrganizationId();
}
