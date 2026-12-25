# 018: Nightly backups, error alerts, an uptime monitor and security scans

Date: 2026-12-25 · Status: Accepted

## Context
After Phase 10 the app was live, but if something went wrong nobody would find out, and some mistakes could not be undone:
- **Restore window.** Neon's free plan can restore the database only to a point in the last 6 hours (`history_retention_seconds: 21600`). A mistake noticed the next morning could not be undone.
- **Silent server errors.** A server error was written to Render's logs and nowhere else. Nobody would hear about it unless a user complained.
- **Slow first visit.** Render's free service sleeps after 15 minutes without visitors, so the next visitor waited about 2 minutes. Nothing warned anyone if the site went down.
- **No automatic security checks.** Nothing checked the libraries for known security holes, or read the code for security mistakes.

Everything had to stay free (no card on any account).

## Decision
1. **Nightly encrypted backup** ([.github/workflows/backup.yml](../../.github/workflows/backup.yml)).
   - **When:** at 03:00 India time, plus a button for a backup on demand.
   - **How:** `pg_dump` from the `postgres:18` image (it must be at least as new as the server) writes the custom format. `gpg` encrypts it with AES-256 using a passphrase kept in a repository secret, and the encrypted file is kept as a workflow artifact for 30 days.
   - **Why encrypted:** anyone signed in to GitHub can download a public repository's artifacts, so only the encrypted file is ever uploaded.
   - **Checked:** a dry run on a throwaway PostgreSQL 18 dumped, encrypted, decrypted and restored 5,000 rows with the same total. A wrong passphrase was refused.
2. **Error alerts with Sentry** (free plan), off unless `SENTRY_DSN` is set.
   - **Backend:** `sentry-spring-boot-4-starter`. `GlobalExceptionHandler` reports only unexpected errors (the 500s); 400, 404 and 409 are expected answers, not bugs.
   - **Frontend:** `@sentry/react`, loaded after the first render and only when the build was given a DSN. It reports uncaught errors: React 19 hands them to `window.reportError`, which Sentry listens for. Only `init` is imported, so the file is 31 KB gzipped instead of 155 KB.
   - **One project, one variable:** Render passes `SENTRY_DSN` to the Docker build as a build argument, which becomes `VITE_SENTRY_DSN`. The backend adds that DSN's host, and only that host, to the policy's `connect-src` so the browser may send reports.
   - **No personal data:** `sendDefaultPii` is false (no IP addresses, cookies, headers or request bodies). There is no tracing and no session replay, so the free quota is enough.
3. **Uptime monitor** (UptimeRobot, free).
   - It calls `/actuator/health/liveness` every 5 minutes and emails when the site is down.
   - As a side effect it keeps the Render service awake, so visitors no longer wait about 2 minutes. One service running all month needs about 744 hours, inside Render's 750 free hours.
4. **The connection pool empties when idle** (`minimum-idle=0`, `idle-timeout=60s` in the `prod` profile).
   - Hikari normally keeps the whole pool open and checks each connection every 2 minutes. With the app kept awake, those checks would keep Neon's database running all month.
   - Running all month at 0.25 CU uses about 186 compute-hours, but the free plan has 100 and then suspends the database.
   - The liveness check never touches the database, so the monitor alone lets Neon sleep after 5 minutes without queries.
5. **Security scans** on GitHub, free for public repositories.
   - **Dependabot** checks Maven, npm, Actions and Docker weekly or monthly. Minor and patch updates come in one grouped pull request per ecosystem, so the list stays short.
   - **CodeQL** reads the Java, JavaScript and workflow code without building it, on every push to main, on every pull request and once a week.

## Alternatives considered
- **A keep-awake ping from GitHub Actions.** GitHub delays scheduled runs and turns them off in quiet repositories. It also sends no alert when the site is down.
- **Separate Sentry projects for the API and the browser.** Sentry recommends them, but they mean two DSNs and two variables to set up. One project tags every event with its platform, which is enough at this size.
- **Backups in GitHub releases or a storage bucket.** A release would also be public. A bucket needs another account, and on most providers a card.
- **Neon's paid plan for a longer restore window.** It costs money.

## Consequences
- **Two secrets to set.** The owner sets `BACKUP_DATABASE_URL` and `BACKUP_PASSPHRASE` in GitHub, and `SENTRY_DSN` in Render ([deployment guide](../deployment.md#3-backups-error-alerts-and-uptime)). Until they are set, the backup job fails with a clear message and Sentry stays off.
- **The passphrase opens every backup.** Lose it and the backups cannot be opened; leak it and anyone could open them. Keep a copy outside GitHub.
- **Scheduled workflows can stop.** GitHub turns them off after 60 days without activity in a public repository, and emails a warning first. Re-enable them under **Actions**.
- **Deploys wait a few minutes longer.** Render deploys only after every check passes, and the CodeQL checks are now part of that.
- **The first request after a quiet minute opens a new database connection** (tens of milliseconds). After Neon has slept, it also waits for the database to wake (under a second).
