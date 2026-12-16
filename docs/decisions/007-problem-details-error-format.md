# 007: RFC 9457 Problem Details as the API error format

Date: 2026-12-16 · Status: Accepted

## Context
Every module needs to report errors (not found, conflicts, validation, unexpected failures) and the frontend should handle them in one way. Spring Boot's default error body differs between error types and, with DevTools, includes Java stack traces.

## Decision
- All errors use the **Problem Details** format from RFC 9457, which Spring supports natively through `ProblemDetail`:
  `{"type": ..., "title": "...", "status": 404, "detail": "..."}`, content type `application/problem+json`.
- Validation errors add a `fieldErrors` object: `{"email": "must be a well-formed email address"}`.
- One `@RestControllerAdvice`, `common/exception/GlobalExceptionHandler`, extends Spring's `ResponseEntityExceptionHandler` so built-in errors (404 unknown URL, 405, malformed JSON) use the same format.
- Our own exceptions: `ResourceNotFoundException` → 404, `ConflictException` → 409. Anything else → 500 with a generic message; the real cause is only logged.
- `server.error.include-stacktrace=never` and `server.error.include-message=never`.

## Consequences
- The frontend reads `title`, `detail` and `fieldErrors` the same way for every endpoint.
- A standard format that other tools and developers already recognise.
- Replaces the custom `{status, error, fieldErrors, timestamp}` example sketched in the early design discussion.
- New error types are added as exceptions in `common/exception` plus one handler method.
