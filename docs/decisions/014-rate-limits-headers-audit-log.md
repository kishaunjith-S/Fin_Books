# 014: Rate limits, browser security headers, an audit log and a nightly clean-up

Date: 2026-12-24 · Status: Accepted

## Context
Phase 10b hardens the app before it goes on a public address (10c). Each account already has its own lockout after wrong passwords (Phase 7), but nothing stopped one machine from trying many accounts, creating accounts in bulk or guessing invitation links. Browsers got only Spring Security's default headers. Nothing recorded who changed what. Expired refresh tokens and invitations stayed in their tables forever.

## Decision

### Rate limits per address (`RateLimitFilter`, `TokenBucket`)
- A token bucket per address and endpoint, kept in memory:
  - login: 10 per minute
  - sign-up: 5 per hour
  - refresh: 30 per minute
  - opening an invitation: 30 per minute
  - accepting one: 10 per minute

  A bucket allows a burst, then refills a little at a time (for login, one more try every 6 seconds), so one burst never locks someone out for a whole window.
- A refused request gets **429** with `Retry-After`, in the usual problem+json shape. Every other endpoint is unlimited: a logged-in user's requests are already tied to an account.
- **Whole-number arithmetic.** The first version used `double`; the test found that 6 seconds refilled 0.9999… of a token, not 1.
- **Library or our own?** Bucket4j was the plan. The core is about 40 lines, and writing it shows how a token bucket works. One server instance needs no distributed store. With several instances, Bucket4j with Redis would replace it.
- **Which address counts.** In production the host's proxy is in front. `server.forward-headers-strategy` changes from `framework` (10a) to **`native`**:
  - `framework` trusts the *leftmost* `X-Forwarded-For` value, which the client writes, so a made-up address per request would get around the limit.
  - `native` uses Tomcat's RemoteIpValve. It reads from the right and skips only private-network proxies, so the client's own value is ignored.

  `ProxyAndHeadersTest` checks this with a real Tomcat. If a host's proxy ever reaches the app from a public address, set `server.tomcat.remoteip.internal-proxies` to its range.
- Ordinary tests run with the limiter off (`finbooks.rate-limit.enabled=false` in surefire), because many tests log in from 127.0.0.1 within a minute.

### Browser security headers (SecurityConfig)
- **Content-Security-Policy:** `'self'` only, no `unsafe-inline` or `unsafe-eval`, plus `object-src 'none'` and `frame-ancestors 'none'`. The React build loads nothing from other sites and has no inline scripts.
- **HSTS:** one year, sent only on HTTPS requests; behind the proxy, `X-Forwarded-Proto` says so.
- **`Referrer-Policy: no-referrer`:** invitation links carry their token in the URL.
- **Permissions-Policy:** turns off the camera, microphone, location and payment features.

### Audit log (`audit_events`, `com.finbooks.audit`)
- **One row per change that matters:**
  - invoices issued, voided or deleted
  - payments recorded or deleted
  - expenses recorded, changed or deleted
  - manual journals posted or reversed
  - accounts added, changed, deactivated or reactivated
  - team invitations, joins, role changes and removals
  - the organization's details, and sign-up
- **What a row holds:** who did it, when, the action, the record, and a sentence written at the time ("Issued INV-000007 to Acme for ₹1,180.00"). The sentence stays true after the record changes or is deleted.
- **How it is written:** each service calls `auditLog.record(...)` itself, in its own transaction (`Propagation.MANDATORY`), so a change and its row are saved together or not at all. A refused change leaves no row, and a change that saves nothing new (the same settings again, the same role) records nothing.
  - Other options considered: an AOP `@Audited` annotation is shorter but hides what is logged and cannot write a good sentence. Hibernate Envers stores whole row versions, which is more than an activity page needs.
- **Append-only:** a database trigger refuses `UPDATE`. Rows go only when their organization is deleted (CASCADE). If a user is ever deleted, the row stays, with a null user.
- **Who can read it:** `GET /api/audit-events` is **admins only** (it shows everyone's actions); the Activity page is in the sidebar for admins.
- **Money in summaries** uses Indian grouping (₹2,50,000.00), written by hand: Java's `en-IN` format groups in threes.

### Nightly clean-up (`NightlyCleanup`)
- At 03:30 India time it deletes refresh tokens and invitations **30 days after they expired**.
- Not sooner, because a revoked refresh token that turns up again ends all of that user's sessions, and that warning stays useful for a while.
- Plain SQL `DELETE`s, so running it twice or on two servers is harmless. `SchedulingConfig` switches scheduling on.

## Consequences
- **Rate-limit counts live in memory:** a restart forgets them, and two instances would each count separately. Fine for one instance.
- **Recording is explicit:** each new change-making feature must call `auditLog.record` itself. The tests check the main ones.
- **The CSP will refuse new inline scripts or third-party assets** (a font CDN, analytics) until the policy names them.
- **Old invitations disappear from the Team page** 30 days after expiry; the audit log keeps the history.
