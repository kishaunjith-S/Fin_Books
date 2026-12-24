# 015: A free public deployment on Render and Neon

Date: 2026-12-24 · Status: Accepted

## Context
Phase 10c puts Fin_Books on a public address so it can be shown in interviews. The one hard rule is that it must cost nothing, ever. Free plans as of December 2026:
- **Render:** one free web service (0.1 CPU, 512 MB), 750 hours a month. It sleeps after 15 idle minutes, and waking takes about a minute. Its free PostgreSQL is deleted after 30 days.
- **Koyeb:** one free instance, also 0.1 CPU and 512 MB.
- **Railway and Fly.io:** only trial credit.
- **Neon PostgreSQL:** free, with 100 compute hours a month per project and 1 GB, pausing after 5 idle minutes. It has no overage charges.

## Decision
- **Render (free web service, Docker) plus Neon (free PostgreSQL 18), both in Singapore.** Render builds the existing Dockerfile, gives HTTPS, and is described in the repository by [`render.yaml`](../../render.yaml). Neon keeps the data when Render restarts or redeploys the app.
- **Nothing can be charged:**
  - **No payment card on Render:** past a free limit, Render suspends the service until the next month instead of billing.
  - **Neon's free plan** has no overage charges.
  - **`plan: free`** is written in `render.yaml`. Without it, a new service defaults to a paid plan.
- **Deploys wait for CI:** `autoDeployTrigger: checksPass` makes Render deploy a commit only after every GitHub Actions check passed. No deploy key is stored in GitHub.
- **Secrets:**
  - The three database values are entered once in Render's dashboard (`sync: false`) and are never in git.
  - `JWT_SECRET` uses `generateValue: true`: Render makes a random 256-bit Base64 key, which SecurityConfig accepts (it needs at least 32 bytes), and nobody ever types or sees it.
- **Health check on liveness, not readiness.** Render checks a running service every few seconds, and readiness queries the database. That would keep Neon awake all month and use up its 100 compute hours in about 17 days. Liveness does not touch the database. A deploy that cannot reach the database still never goes live, because startup runs Flyway first.
- **Starting fast on 0.1 CPU.** Measured in Docker limited to 0.1 CPU and 512 MB:

  | Setup | Startup | Memory |
  |---|---|---|
  | The 10a image as it was | 267 s | 389 MB |
  | + SerialGC, C1 compiler only, lazy bean creation | 99 s | 283 MB |
  | + unpacked jar and Class Data Sharing | **69 s** | 279 MB |

  - **The image now unpacks the jar and builds a CDS archive** in a practice start during `docker build`. The practice start runs without a database: Flyway off, Hibernate told the dialect, schema check off; real starts still do all three. Every start, on any machine, benefits. The image grows from 581 to 832 MB.
  - **The JVM and lazy-start settings are in `render.yaml` only**, because they suit a tiny machine. On a bigger one the full compiler is faster once running.
  - **Lazy creation does not stop the nightly clean-up:** Spring Boot creates beans with `@Scheduled` methods at startup anyway. `LazyStartupTest` checks this.
- **Considered:**
  - Render Starter ($7 a month, no sleep): ruled out, because it costs money.
  - Koyeb: the same CPU, so no faster.
  - A GraalVM native image (starts in about 1 s): much harder to build with Hibernate, Nimbus and OpenPDF, so not for now.
  - Pinging the app to keep it awake: not built in. Render's free hours would cover it, but it is the account owner's choice.

## Consequences
- **The first visitor after 15 quiet minutes waits about 2 minutes** (wake about 60 s, start about 70 s). After that, pages answer in under a second.
- **Rate limits and the server's memory** reset whenever Render restarts or wakes the app.
- **The rate limiter reads `CF-Connecting-IP` on Render.** Found on the live site: Render's `onrender.com` addresses sit behind Cloudflare, and 13 wrong logins in a row were never refused. `X-Forwarded-For` names Cloudflare's edge servers, which change per request, so every request looked like a new visitor. Cloudflare sets `CF-Connecting-IP` to the real visitor and overwrites any value the visitor sends, so `render.yaml` sets `server.tomcat.remoteip.remote-ip-header` to it. `CloudflareClientAddressTest` covers this. Checked live with a temporary probe (removed again): `X-Forwarded-For` arrives as `visitor, Cloudflare edge, Render proxy` (for example `49.205.x.x, 162.158.x.x, 10.29.x.x`), with the edge and proxy changing per request; the app now sees the visitor's address every time; 14 quick wrong logins got 429 from the 13th (the bucket refills one token every 6 s while the requests take about 0.7 s each); Cloudflare refuses a request that sends its own `CF-Connecting-IP` (403), and a made-up `X-Forwarded-For` entry is ignored. Render's advice to take the first `X-Forwarded-For` entry would trust whatever the visitor wrote there. Elsewhere (Docker Compose, another host) the app still reads `X-Forwarded-For`.
- **Database migrations are forward-only:** a Render rollback brings back old code but never old tables.
