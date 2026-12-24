# Performance tests (Phase 10d)

How the numbers in [ADR 017](../docs/decisions/017-performance-ledger-paging-indexes-smaller-image.md) were measured, so anyone can measure again. **Local only:** never run these against the live demo, which is a shared free machine.

1. Start the stack with a fresh database: `docker compose up -d --build` (see [docs/development.md](../docs/development.md)).
2. Seed one busy organization, about 3 minutes:

   ```bash
   python perf/seed.py /some/private/folder
   ```

   This creates 1,500 customers, 200 items, 30 vendors, 10,000 invoices (some drafts, some voided, most paid in full or in part), 3,000 expenses and every ledger entry for them. The login it creates is written to `/some/private/folder/bulk-login.txt`.

3. Run the load test with the official k6 image (50 people at once, for 100 seconds):

   ```bash
   docker run --rm -i --add-host=host.docker.internal:host-gateway \
     -e BASE_URL=http://host.docker.internal:8080 -e EMAIL=bulk@example.com -e PASSWORD=<from bulk-login.txt> \
     grafana/k6 run - < perf/load-test.js
   ```

   The test fails unless 95% of list requests answer within 300 ms, 95% of report requests within 800 ms, and fewer than 1% fail.

4. To see a query's plan, log slow statements (`ALTER SYSTEM SET log_min_duration_statement = 3; SELECT pg_reload_conf();` in the database container), open the page, then run `EXPLAIN (ANALYZE, BUFFERS)` on the statement from the log.

Afterwards: `docker compose down -v` removes the stack and its data, and delete `bulk-login.txt`.
