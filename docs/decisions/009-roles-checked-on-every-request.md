# 009: Roles checked against the database on every request; invitation links

Date: 2026-12-23 · Status: Accepted (changes part of [ADR 008](008-jwt-access-and-refresh-tokens.md))

## Context
Phase 7b adds team members with roles (ADMIN, ACCOUNTANT, VIEWER). Under ADR 008 the role was written into the 15-minute access token and nothing read the database, so a removed or demoted member would keep their old access until the token expired. For an accounting app, removing someone should take effect at once. People also need a way to join an organization without anyone else knowing their password.

## Decision
- **Membership and role are read from `organization_members` on every authenticated request** (`security/MembershipCheck`), using the unique (organization_id, user_id) index; it costs about a millisecond per request. A missing membership or an inactive user means 401. The token's `role` claim is now for display only.
- **One rule table** in `SecurityConfig` decides access by URL and HTTP method: reading is open to every member; changing records needs ADMIN or ACCOUNTANT; the team and organization settings need ADMIN. New endpoints fall under the strictest matching line. `RoleRulesTest` finds every endpoint through Spring MVC and checks it as each role.
- **Invitation links**: an admin invites an email with a role; the link holds 256 random bits, only its SHA-256 hash is stored, it works once and for 7 days. The link is shown only when made; "New link" replaces a lost one. A new person sets their own password; someone with an account confirms theirs.
- **Data rules in `TeamService`**: an organization keeps at least one admin (the organization row is locked while checking, so two admins cannot demote each other at once); nobody changes their own role.
- **Several organizations**: `GET /api/auth/organizations` and `POST /api/auth/switch-organization` (new tokens for another organization the user belongs to).

## Consequences
- Removing a member or changing a role applies on their next request, with no token revocation needed (refresh also checks membership).
- Authentication is no longer purely stateless: every request costs one small query.
- The frontend hides buttons a role cannot use, but only as a convenience; the backend decides.
- Preview endpoints (`POST .../preview`) count as changes, so viewers cannot call them; viewers cannot open those forms anyway.
