# 008: Short-lived JWT access tokens plus rotating refresh tokens

Date: 2026-12-23 · Status: Accepted; the role part is changed by [ADR 009](009-roles-checked-on-every-request.md)

## Context
Phase 7 needs logins, and every request must know which organization it is for, taken from the logged-in user and never from the request. Options considered:
- **Server sessions** (a session cookie, data kept on the server): simple, but needs CSRF protection on every form and sticky sessions or a shared store once there is more than one server.
- **One long-lived JWT** in `localStorage`: simple, but any script injected into the page can read it, and it cannot be taken back before it expires.
- **A short JWT access token in memory, plus a refresh token in an httpOnly cookie** (chosen).

## Decision
- **Access token:** a JWT signed with HS256 by Spring Security's OAuth2 resource server support (Nimbus). Lifetime 15 minutes. Claims: `sub` (user id), `org` (organization id), `role`, `iss=fin-books`. The browser keeps it in a JavaScript variable only and sends it as `Authorization: Bearer ...`.
- **Signing key:** `JWT_SECRET` from `backend/.env` or the environment, at least 32 random bytes; the app refuses to start without it. Each developer makes their own; CI uses a throwaway one.
- **Refresh token:** 256 random bits, sent only as the cookie `fb_refresh` (HttpOnly, Secure, SameSite=Strict, Path=/api/auth), lifetime 14 days. The database stores only its SHA-256 hash (`refresh_tokens`).
- **Rotation and reuse detection:** each refresh revokes the token used and issues a new one. A revoked token that comes back means someone kept a copy, so every session of that user is ended. Refreshes of one token are serialised with `SELECT ... FOR UPDATE`.
- **Passwords:** bcrypt through `DelegatingPasswordEncoder` (`{bcrypt}` prefix, so the algorithm can change later). 12 to 64 characters, not equal to the email. Five wrong passwords in a row lock the account for 15 minutes. Every login failure gives the same message, and an unknown email still runs a bcrypt check, so neither the answer nor its timing reveals which emails exist.
- **Organization:** `CurrentOrganizationProvider` became an interface; `security/TokenOrganizationProvider` (renamed `TokenIdentity` in 7b) reads the `org` claim. No service changed.
- **CSRF protection is off:** API calls are authorised by a header the browser never adds by itself, and the one cookie is SameSite=Strict and limited to `/api/auth`.

## Consequences
- Stateless checks: a request needs no database lookup to be authenticated.
- An access token cannot be revoked; at worst it stays valid for 15 minutes after logout or removal from an organization. Refresh re-checks membership.
- A page reload costs one refresh call (the in-memory token is gone).
- Two tabs refreshing with the same cookie at the very same moment look like reuse and log the user out. The frontend shares one refresh within a tab; across tabs it is rare and costs a fresh login.
- Changing `JWT_SECRET` logs everyone out.
- Roles are in the token but not enforced yet (Phase 7b).
