"""Phase 10d: one busy organization with about 10k invoices, through the real API, so every
invoice, payment and expense also posts its ledger entries exactly as in production.

    python perf/seed.py <folder for the login file>      # takes about 3 minutes

Run it only against a local stack (docker compose), never the live demo. It signs up
bulk@example.com with a random password and writes the email and password to
<folder>/bulk-login.txt, for perf/load-test.js. Delete that file and the stack afterwards.
"""
import json, secrets, urllib.request, datetime as dt, random, sys, time
from concurrent.futures import ThreadPoolExecutor
B = "http://localhost:8080/api"; S = sys.argv[1]   # local only: never point this at the live site
random.seed(10)
def call(method, path, body=None, token=None):
    req = urllib.request.Request(B + path, method=method, data=json.dumps(body).encode() if body is not None else None,
        headers={"Content-Type": "application/json", **({"Authorization": "Bearer " + token} if token else {})})
    for attempt in range(3):
        try:
            with urllib.request.urlopen(req, timeout=60) as r:
                t = r.read(); return json.loads(t) if t and r.headers.get_content_type().endswith("json") else None
        except urllib.error.HTTPError as e:
            if e.code == 409 and attempt < 2: time.sleep(0.2); continue
            raise RuntimeError(f"{method} {path} -> {e.code} {e.read()[:300]}")
pw = secrets.token_urlsafe(18)
open(S + "/bulk-login.txt", "w").write("bulk@example.com\n" + pw + "\n")
tok = call("POST", "/auth/signup", {"organizationName": "Sahyadri Wholesale Traders", "stateCode": "27", "gstin": "27AAKCS1234F1Z5",
    "fullName": "Load Tester", "email": "bulk@example.com", "password": pw})["accessToken"]
c = lambda m, p, b=None: call(m, p, b, tok)
pool = ThreadPoolExecutor(8)
def par(fn, args):
    return list(pool.map(fn, args))
STATES = ["27", "27", "27", "29", "33", "07", "24", "09"]
t0 = time.time()
cust = par(lambda k: (c("POST", "/customers", {"customerType": "BUSINESS", "displayName": f"Customer {k:04d} Traders",
    "companyName": f"Customer {k:04d} Traders", "email": f"c{k}@example.com", "stateCode": STATES[k % len(STATES)],
    "billingCity": "Pune", "paymentTermsDays": random.choice([0, 15, 30, 45])})["id"]), range(1500))
items = par(lambda k: c("POST", "/items", {"itemType": "GOODS", "name": f"Product {k:03d}", "sku": f"SKU-{k:03d}", "unit": "pcs",
    "hsnSacCode": "8471", "sellingPrice": random.choice([99, 249, 499, 1250, 3999]), "gstRate": random.choice([5, 12, 18])})["id"], range(200))
vend = par(lambda k: c("POST", "/vendors", {"displayName": f"Supplier {k:02d}", "companyName": f"Supplier {k:02d}", "stateCode": "27",
    "city": "Mumbai", "paymentTermsDays": 30})["id"], range(30))
print(f"masters in {time.time()-t0:.0f}s", flush=True)
today = dt.date(2026, 12, 24); start = dt.date(2025, 1, 1); span = (today - start).days
def make_invoice(k):
    r = random.Random(k)
    d = start + dt.timedelta(days=r.randint(0, span))
    cu = cust[int(r.paretovariate(1.2)) % len(cust)] if r.random() < 0.6 else r.choice(cust)
    lines = [{"itemId": r.choice(items), "quantity": r.randint(1, 40)} for _ in range(r.randint(1, 4))]
    inv = c("POST", "/invoices", {"customerId": cu, "invoiceDate": d.isoformat(), "lines": lines})
    if r.random() < 0.04: return None                          # stays a draft
    issued = c("POST", f"/invoices/{inv['id']}/issue")
    if r.random() < 0.02: c("POST", f"/invoices/{inv['id']}/void"); return None
    age = (today - d).days; p = r.random()
    if age > 60 and p < 0.85 or age > 20 and p < 0.5:
        total = float(issued.get("total") or issued.get("grandTotal"))
        amt = total if r.random() < 0.85 else round(total / 2, 2)
        pd = min(today, d + dt.timedelta(days=r.randint(3, 40)))
        c("POST", "/payments", {"customerId": cu, "paymentDate": pd.isoformat(), "amount": amt, "mode": r.choice(["BANK_TRANSFER", "UPI", "CHEQUE"]),
            "allocations": [{"invoiceId": inv["id"], "amount": amt}]})
    return inv["id"]
done = 0
for chunk in range(0, 10000, 500):
    list(pool.map(make_invoice, range(chunk, chunk + 500)))
    done += 500; print(f"{done} invoices, {time.time()-t0:.0f}s", flush=True)
cats = [x["id"] for x in c("GET", "/expense-categories")]
def make_expense(k):
    r = random.Random(100000 + k)
    d = start + dt.timedelta(days=r.randint(0, span))
    c("POST", "/expenses", {"expenseDate": d.isoformat(), "categoryId": r.choice(cats), "vendorId": r.choice(vend) if r.random() < 0.7 else None,
        "description": "Bulk expense", "amount": r.randint(500, 60000), "gstRate": r.choice([0, 5, 18]), "mode": r.choice(["BANK_TRANSFER", "UPI", "CASH"])})
par(make_expense, range(3000))
print(f"all seeded in {time.time()-t0:.0f}s", flush=True)
