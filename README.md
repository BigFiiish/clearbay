# Clearbay

Multi-tenant 3PL operations API. A portfolio slice of the same problems as a warehouse SaaS: **tenant-scoped OAuth**, **sub-second inventory search**, an **MCP tool layer with guardrails**, a **configurable billing engine**, and **async jobs with retry**.

Java 21 · Spring Boot 4.1 · PostgreSQL · Redis · Flyway · JUnit

This is an original demo. It is **not** affiliated with any employer.

**Live:** [clearbay.onrender.com](https://clearbay.onrender.com) · **Agent + evals:** [dockline.onrender.com](https://dockline.onrender.com)

[![Deploy to Render](https://render.com/images/deploy-to-render-button.svg)](https://render.com/deploy?repo=https://github.com/BigFiiish/clearbay)

Free Render instance, in-memory H2, no Postgres/Redis required. Sleeps after ~15 minutes idle; first request after sleep can take 30–60s. Demo data resets on restart.

## Why this exists

Resume bullets are easy to claim and hard to show. Clearbay is a small, runnable service you can walk through in an interview:

| Resume highlight | What Clearbay implements |
| --- | --- |
| Tenant-scoped OAuth 2.1 | Client-credentials JWT with a `tid` claim. Tenant is taken from the token only. `X-Tenant-Id` is ignored. |
| RBAC from the token | `roles` claim becomes Spring `ROLE_OPS` / `ROLE_READ`. Read clients can search; writes return 403. |
| Data isolation | Hibernate filter `tenant_id = :tid` on every operational table, plus repository queries that always include tenant id. |
| Sub-second inventory search | One JPQL query (no N+1). Composite index `(tenant_id, sku)`. Cache key is `tenantId:version:sku:location` so Redis cannot leak across tenants. Mutating a wave bumps that tenant's version (other tenants keep their cache). |
| MCP action layer | JSON-RPC `tools/list` + `tools/call` with JSON Schema, unknown-field rejection, idempotent writes, audit log. Write tools require `ROLE_OPS`. |
| Billing engine | Pricing rules, billing period, supplier grouping, currency + payment terms, idempotent invoice generation. |
| Async + retry | Jobs persist first, run after commit. Transient failures reschedule via `next_attempt_at`; a poller claims due rows. |
| Request tracing | Every response has `X-Request-Id`. Logs include `request` + `tenant`. Inventory search records a Micrometer timer. |

## Quick start

Needs Java 21. Tests use in-memory H2 + Spring's simple cache (no Docker). Postgres + Redis are for a production-like local run.

**Clickable demo (no Docker):**

```bash
# Windows
$env:JAVA_HOME = "C:\Program Files\Microsoft\jdk-21.0.12.8-hotspot"
$env:SPRING_PROFILES_ACTIVE = "demo"
.\mvnw.cmd spring-boot:run
```

Open [http://localhost:8080](http://localhost:8080). Switch Acme / Acme read-only / Globex. Same SKU is isolated by JWT tenant; read-only cannot release a wave.

```bash
./mvnw verify
```

Windows: `mvnw.cmd verify` with `JAVA_HOME` pointing at JDK 21.

Run against Postgres/Redis:

```bash
docker compose up -d
./mvnw spring-boot:run
```

Demo clients (seeded on boot):

| client_id | secret | tenant | role |
| --- | --- | --- | --- |
| `acme-ops` | `acme-secret` | Acme (`11111111-...`) | ops (read + write) |
| `acme-read` | `acme-read-secret` | Acme (`11111111-...`) | read (search only) |
| `globex-ops` | `globex-secret` | Globex (`22222222-...`) | ops |

```bash
TOKEN=$(curl -s -X POST http://localhost:8080/oauth/token \
  -H 'Content-Type: application/json' \
  -d '{"grant_type":"client_credentials","client_id":"acme-ops","client_secret":"acme-secret"}' \
  | jq -r .access_token)

# Isolation: same SKU, different tenant data
curl -s -H "Authorization: Bearer $TOKEN" 'http://localhost:8080/api/v1/inventory?sku=WIDGET-100'

# Spoof header is ignored — tenant still comes from the JWT
curl -s -H "Authorization: Bearer $TOKEN" -H 'X-Tenant-Id: 22222222-2222-2222-2222-222222222222' \
  http://localhost:8080/api/v1/me

# MCP tools
curl -s -X POST http://localhost:8080/mcp \
  -H "Authorization: Bearer $TOKEN" -H 'Content-Type: application/json' \
  -d '{"jsonrpc":"2.0","id":1,"method":"tools/list"}'

# Read role: same tenant, writes are 403
READ=$(curl -s -X POST http://localhost:8080/oauth/token \
  -H 'Content-Type: application/json' \
  -d '{"grant_type":"client_credentials","client_id":"acme-read","client_secret":"acme-read-secret"}' \
  | jq -r .access_token)
curl -s -o /dev/null -w '%{http_code}\n' -X POST http://localhost:8080/api/v1/waves/W-100/release \
  -H "Authorization: Bearer $READ"
```

## Architecture

```
JWT (tid + roles) → TenantInterceptor → Hibernate filter + TenantContext
                │
                ├─ GET  /api/v1/inventory     one indexed query + tenant-versioned cache
                ├─ POST /api/v1/waves/{n}/release     ROLE_OPS; cache bump after reserve
                ├─ POST /api/v1/invoices/generate     ROLE_OPS
                └─ POST /mcp                  schema → role check → execute → audit
                            │
                            └─ jobs table → afterCommit worker
                                 transient fail → PENDING + next_attempt_at → poller claim
```

Production would use a real authorization server (Keycloak, Cognito) instead of the built-in `/oauth/token`. The important part is the same: **tenant in the token, never from the client body**.

## Interview talking points

1. **Isolation is a data-layer problem.** A header the client sends is not a security boundary. The test `tenantTokenIgnoresSpoofedHeader` exists to make that explicit.
2. **Authentication is not authorization.** JWT `roles` are mapped to Spring authorities. `acme-read` can search; wave release / invoice generate / MCP writes return 403. Test: `readRoleCanSearchButCannotWrite`.
3. **Cache keys are a security concern.** Keys are `tenantId:version:sku:location`. A shared Redis without the tenant prefix would be a cross-tenant leak. Writes bump **that tenant's** version so other tenants keep their cache. Test: `waveReleaseBumpsTenantCacheSoAvailableQtyUpdates`.
4. **N+1 vs one query.** Search is a single `SELECT` with optional `LIKE` on an indexed `(tenant_id, sku)`. Wave load uses `JOIN FETCH` so lines are not lazy-loaded in a loop. `open-in-view` is **false**; views are mapped before the session closes.
5. **MCP guardrails.** Unknown JSON fields are rejected before execution. Writes require an idempotency key, `ROLE_OPS`, and replay from `audit_logs`. `GET /api/v1/audit` is the read side of that log.
6. **Billing is configuration, not a fork.** Rules are per tenant (rate, currency, payment terms, optional supplier). Invoice generation is idempotent on `(tenant, period)`.
7. **Jobs after commit, retries later.** Workers start `afterCommit` so they never race the insert. Transient failures go back to `PENDING` with `next_attempt_at`; a scheduler claims due rows. Exhausted attempts go to `FAILED`.
8. **Optimistic locking on waves.** Concurrent releases increment `version`; the loser gets 409 and the transaction rolls back, so inventory is not double-reserved.
9. **You cannot debug isolation bugs without request context.** `X-Request-Id` is echoed on every response; logs include `request` and `tenant`; inventory search emits `clearbay.inventory.search`.

## API

| Method | Path | Purpose |
| --- | --- | --- |
| POST | `/oauth/token` | Client credentials → JWT |
| GET | `/api/v1/me` | Bound tenant (proves spoof header is ignored) |
| GET | `/api/v1/inventory?sku=&location=` | Tenant-scoped search |
| GET/POST | `/api/v1/waves/{waveNumber}` `/release` | Wave + async release |
| POST/GET | `/api/v1/invoices/generate` `/{id}` | Billing engine |
| GET | `/api/v1/jobs/{id}` | Job status |
| GET | `/api/v1/audit` | Recent MCP audit rows for this tenant |
| POST | `/mcp` | JSON-RPC tools/list and tools/call |

## License

MIT
