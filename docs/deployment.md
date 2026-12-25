# Deploying Fin_Books for free (Render + Neon)

Fin_Books runs on two free plans: **Render** runs the Docker image, **Neon** holds the PostgreSQL database. Nothing here costs money: **do not add a payment card to Render** (or Neon). Without a card, going over a free limit only pauses the app until the next month; nothing is ever charged. ([ADR 015](decisions/015-free-deployment-render-neon.md) explains the choices.)

What to expect from the free plan:
- **A sleeping app takes about 2 minutes to answer.** Render puts it to sleep after 15 minutes with no visitors. Waking takes about a minute, then the app starts (about 70 seconds on its 0.1 CPU). After that, pages answer in well under a second. Before showing it to someone, open it yourself a couple of minutes early.
- The Neon database pauses after 5 idle minutes and wakes in under a second.
- Render may restart the app at any time; nothing is lost, because all the data is in Neon.

You create both accounts and enter the secrets yourself. Nothing secret goes into git.

## 1. The database (Neon)

1. Sign up at https://neon.com (signing in with GitHub is fine). Choose the **Free** plan.
2. **Create a project**:
   - name: `fin-books`
   - Postgres version: **18**
   - region: **AWS Asia Pacific (Singapore)**, the same place the app will run
3. On the project's dashboard click **Connect**. Leave the database as `neondb` and the role as `neondb_owner`. **Turn connection pooling off**: the app keeps its own small pool of connections, so it uses the direct address, without `-pooler` in it.
4. You see a connection string like this (made-up values):
   ```
   postgresql://neondb_owner:AbC123xyz@ep-cool-name-a1b2c3d4.ap-southeast-1.aws.neon.tech/neondb?sslmode=require
   ```
   Split it into the three values Render needs:

   | Render variable | Value | From the example |
   |---|---|---|
   | `DB_URL` | `jdbc:postgresql://` + the host + `/neondb?sslmode=require` | `jdbc:postgresql://ep-cool-name-a1b2c3d4.ap-southeast-1.aws.neon.tech/neondb?sslmode=require` |
   | `DB_USERNAME` | the part before `:` | `neondb_owner` |
   | `DB_PASSWORD` | the part between `:` and `@` | `AbC123xyz` |

   Keep the page open; you paste these in step 2. Do not save them in any file in the repository.

The tables are created by the app itself: Flyway runs every migration on the first start.

## 2. The app (Render)

1. Sign up at https://render.com with **GitHub** and allow Render to read the `Fin_Books` repository. Do not add a payment method.
2. **New → Blueprint**, pick the `Fin_Books` repository, branch `main`. Render reads [`render.yaml`](../render.yaml) and shows one web service, `fin-books`, on the **Free** plan in **Singapore**. Check that it says Free.
3. It asks for the three values marked `sync: false`: paste `DB_URL`, `DB_USERNAME` and `DB_PASSWORD` from step 1. `JWT_SECRET` is not asked for: Render makes a random one itself.
4. **Apply**. The first build takes several minutes (Render builds the Dockerfile: the React app, the jar, the class archive). Follow it under **Events** and **Logs**; it is live when the logs say `Started FinBooksApplication` and the service shows **Live**.
5. Your address is `https://fin-books-XXXX.onrender.com` (shown at the top of the service). Open it and **sign up** with your own email and a password of your own.

From then on, every push to `main` deploys by itself, but only once all GitHub Actions checks on that commit passed (`autoDeployTrigger: checksPass`).

## 3. Backups, error alerts and uptime

All free, all optional. Without them the app still works ([ADR 018](decisions/018-backups-error-alerts-uptime-security-scans.md)).

### Nightly backup (GitHub)
1. In Neon: **Connect**, copy the connection string (`postgresql://…?sslmode=require`).
2. Make a long random passphrase (a password manager can make one). **Save a copy outside GitHub**: without it, the backups cannot be opened.
3. On GitHub, open the repository's **Settings → Secrets and variables → Actions → New repository secret** and add two secrets:
   - `BACKUP_DATABASE_URL`: the connection string
   - `BACKUP_PASSPHRASE`: the passphrase
4. Open **Actions → Database backup → Run workflow** to try it. It then runs every night at 03:00 India time, and each run keeps an encrypted file under the run's **Artifacts** for 30 days.

**To restore** (into a new Neon branch first, never straight over the live data):
1. Download the artifact (a zip) and unzip it.
2. Decrypt it. Git Bash includes `gpg`, which asks for the passphrase:
   ```
   gpg --output fin_books.dump --decrypt fin_books-<date>.dump.gpg
   ```
3. In Neon, **Branches → New branch** and copy that branch's connection string.
4. Restore into it:
   ```
   pg_restore --no-owner --clean --if-exists --dbname "<branch connection string>" fin_books.dump
   ```
   The `postgres:18` Docker image has `pg_restore` if it is not installed.
5. Check the data. Then point Render's `DB_URL` at the branch, or copy the tables you need back.

### Error alerts (Sentry)
1. Sign up at https://sentry.io (free Developer plan, no card) and create a **React** project. One project receives errors from both the API and the browser.
2. Copy its **DSN** (Settings → Client Keys).
3. In Render, open the service's **Environment** and add `SENTRY_DSN` with that value, then save and redeploy.
   - The backend reads it when it starts.
   - The Docker build reads it too and builds it into the page.
   - The browser policy then lets the page send reports to that one Sentry host.

Only unexpected errors (500s and uncaught browser errors) are sent, with no IP addresses, cookies or request bodies.

### Uptime monitor (UptimeRobot)
1. Sign up at https://uptimerobot.com (free plan).
2. Add an **HTTP(s)** monitor with:
   - URL: `https://<your app>.onrender.com/actuator/health/liveness`
   - Interval: **5 minutes**
   - Alert: your email
3. It emails you when the site is down. As a side effect, it keeps the free service awake, so visitors no longer wait about 2 minutes for it to start.
   - One service running all month uses about 744 of Render's 750 free hours, so do this for **one** free service only.
   - The database still sleeps: the liveness check does not touch it, and the app closes idle database connections after a minute, so Neon's free compute hours are not used up.

## When something goes wrong

- **Logs:** the service's **Logs** tab. They are JSON lines; each request has a `requestId`, which is also in the response's `X-Request-Id` header.
- **Roll back a bad deploy:** **Deploys** → the last good deploy → **Rollback**. Rolling back turns auto-deploy off; turn it on again under **Settings** once a fix is pushed. Database migrations are not undone by a rollback. Flyway only moves forward, so a migration that broke something needs a new migration that fixes it. A free service keeps old builds for 7 days.
- **The deploy fails health checks:** Render waits up to 15 minutes for `/actuator/health/liveness`. The usual cause is a wrong `DB_URL`, user or password: the logs show Flyway failing to connect. Correct it under **Environment**, then **Manual Deploy → Deploy latest commit**.
- **Suspended:** the free hours (750 a month, enough for one app running all month) or the bandwidth ran out. It comes back on the 1st of next month; nothing is charged.
- **Database backups:** Neon's free plan can restore only to a point in the last 6 hours. For anything older, use the nightly backup (section 3).
