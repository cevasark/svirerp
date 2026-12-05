# SVIR ERP

Non-profit ERP system for the SVIR organization — Spring Boot 3 REST API backed by MySQL 8 with Flyway schema migrations.

See [ARCHITECTURE.md](ARCHITECTURE.md) for a design/architecture overview (backend + frontend structure, auth model, third-party dependencies), or [SETUP.md](SETUP.md) for step-by-step install instructions starting from a blank machine — this file covers configuration and the full API/migration reference.

---

## Table of Contents

1. [Prerequisites](#prerequisites)
2. [Project Structure](#project-structure)
3. [Quick Start](#quick-start)
4. [Configuration](#configuration)
5. [Authentication](#authentication)
6. [Admin Settings](#admin-settings)
7. [Building](#building)
8. [Database Migrations](#database-migrations)
9. [Running the API](#running-the-api)
10. [Production Access](#production-access)
11. [Angular UI](#angular-ui)
12. [API Overview](#api-overview)
13. [Migration Reference](#migration-reference)

---

## Prerequisites

| Requirement | Minimum | Notes |
|---|---|---|
| Java JDK | 25 | `java -version` to confirm |
| MySQL | 8.0 | Must be running before starting the app |
| Maven | — | **Not required** — use the included wrapper (`mvnw`) |
| Node.js | 20 LTS | Only needed for the Angular UI |
| Google Cloud / Workspace admin access | — | Needed once to create an OAuth 2.0 Client — see [Authentication](#authentication). Unlike MySQL credentials, the app starts fine without one configured; Google sign-in just won't work until it's set on the admin [Settings page](#admin-settings). |

---

## Project Structure

```
svirerp/
├── src/
│   └── main/
│       ├── java/com/svivanrilski/svirerp/
│       │   ├── common/          # GlobalExceptionHandler, ResourceNotFoundException
│       │   ├── person/          # Entity, Repository, Service, Controller
│       │   ├── organization/
│       │   ├── membership/
│       │   ├── governance/
│       │   ├── event/
│       │   ├── volunteer/
│       │   ├── finance/
│       │   ├── zeffyintegration/ # Zeffy API campaigns, signed webhook inbox, and sync history
│       │   ├── stripeintegration/  # Stripe webhook receiver — spans membership + finance
│       │   ├── settings/       # Admin-only app_setting key/value store (Google OAuth creds, etc.)
│       │   └── email/          # Gmail API email sending + Connect Gmail OAuth flow
│       └── resources/
│           ├── application.properties              # Base config (env-var placeholders)
│           ├── application-local.properties.example  # Copy & fill for local dev
│           └── db/migration/                       # Flyway V1–V55 SQL scripts
├── ui/                          # Angular 21 front-end (see Angular UI section)
├── mvnw                         # Unix Maven Wrapper
├── mvnw.cmd                     # Windows Maven Wrapper
└── pom.xml
```

---

## Quick Start

```bash
# 1. Create the MySQL database (once)
mysql -u root -p -e "CREATE DATABASE svirerp CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci;"

# 2. Configure credentials (see Configuration section)
cp src/main/resources/application-local.properties.example \
   src/main/resources/application-local.properties
# Edit application-local.properties with your MySQL user/password

# 3. Run Flyway migrations (creates the application schema)
./mvnw flyway:migrate \
  -Dflyway.url="jdbc:mysql://localhost:3306/svirerp?useSSL=false&serverTimezone=UTC&allowPublicKeyRetrieval=true" \
  -Dflyway.user=root \
  -Dflyway.password=your_password

# 4. Set up Google sign-in (see Authentication section): enable the
#    break-glass local admin login via env vars/application-local.properties,
#    log in at /portal-access, then enter your dev OAuth Client's id/secret
#    on the admin Settings page.

# 5. Build and run
./mvnw clean package -DskipTests
java -jar target/svirerp-1.0.0-SNAPSHOT.jar --spring.profiles.active=local

# API is now available at http://localhost:8080/api
```

> **Windows CMD / PowerShell:** replace `./mvnw` with `mvnw.cmd` in every command below.

---

## Configuration

### Environment variables (production / CI)

The preferred way to supply credentials in any non-local environment is via environment variables:

| Variable | Description | Default (local) |
|---|---|---|
| `SVIRERP_DB_URL` | Full JDBC URL | `jdbc:mysql://localhost:3306/svirerp?...` |
| `SVIRERP_DB_USER` | Database username | `root` |
| `SVIRERP_DB_PASSWORD` | Database password | *(empty)* |

```bash
export SVIRERP_DB_URL="jdbc:mysql://db-host:3306/svirerp?useSSL=true&serverTimezone=UTC"
export SVIRERP_DB_USER=svirerp
export SVIRERP_DB_PASSWORD=strong-secret
java -jar target/svirerp-1.0.0-SNAPSHOT.jar
```

### Local developer override

For local development, credentials can be placed in a gitignored file instead of exporting environment variables:

```bash
# 1. Copy the example
cp src/main/resources/application-local.properties.example \
   src/main/resources/application-local.properties

# 2. Edit application-local.properties — fill in your MySQL user/password
#    (this file is listed in .gitignore and will never be committed)

# 3. Activate the local profile when starting the app
./mvnw spring-boot:run -Dspring-boot.run.profiles=local
# or
java -jar target/svirerp-1.0.0-SNAPSHOT.jar --spring.profiles.active=local
```

### Command-line override (one-off)

Any property can be overridden on the command line without touching any file:

```bash
java -jar target/svirerp-1.0.0-SNAPSHOT.jar \
  --spring.datasource.username=root \
  --spring.datasource.password=secret \
  --server.port=9090
```

### Key properties

| Property | Default | Description |
|---|---|---|
| `server.port` | `8080` | HTTP port |
| `spring.jpa.show-sql` | `false` | Log SQL to console |
| `spring.flyway.baseline-on-migrate` | `true` | Safe for databases that already have data |
| `app.cors.allowed-origins` | `http://localhost:4200` | Comma-separated origins allowed to call `/api/**`; override via `SVIRERP_CORS_ALLOWED_ORIGINS` when the UI is served from a different host |
| `app.auth.google.allowed-domain` | `svivanrilski.com` | Google Workspace hosted domain allowed to sign in; override via `SVIRERP_GOOGLE_ALLOWED_DOMAIN` |
| `app.auth.admin.username` / `app.auth.admin.password-hash` | *(empty — disabled)* | Break-glass local admin login; blank disables it. Set via `SVIRERP_ADMIN_USERNAME` / `SVIRERP_ADMIN_PASSWORD_HASH` |
| `app.settings.encryption-key` / `app.settings.encryption-salt` | *(empty — required for SECRET settings)* | Encrypts `SECRET`-type rows in the `app_setting` table (e.g. the Google OAuth client secret). Salt must be hex-encoded. Set via `SVIRERP_SETTINGS_ENCRYPTION_KEY` / `SVIRERP_SETTINGS_ENCRYPTION_SALT` — see [Admin Settings](#admin-settings) |
| `server.servlet.session.timeout` / `server.servlet.session.cookie.max-age` | `7d` / `7d` | How long a login lasts — both the server-side session and the browser's session cookie survive a browser restart for 7 days, rather than Spring Boot's defaults (30-minute inactivity timeout, and a cookie that's wiped the instant the browser closes) |

> **Note:** The Google OAuth 2.0 client ID/secret are **not** properties — they're configured at runtime via the admin-only Settings page and stored (secret encrypted) in the `app_setting` table, so they can be rotated with no restart. See [Admin Settings](#admin-settings).

---

## Authentication

The API is gated behind a login — every `/api/**` request requires an authenticated session. Login is purely a gate: once signed in, via either method below, a user has the same full access the API already exposes. There are two ways in:

### Google sign-in (primary)

Restricted to accounts in the org's Google Workspace domain (`app.auth.google.allowed-domain`, default `svivanrilski.com`), enforced twice — once by Google itself (consent screen set to "Internal") and again by the app (checking the `hd` claim on the ID token).

**One-time Google Cloud Console setup:**

1. **OAuth consent screen** → set **User Type = Internal**. This restricts sign-in to your Workspace org at Google's level, before the app ever sees the request.
2. **Create two OAuth 2.0 Client IDs** (Web application type) — one per environment, so dev and prod secrets are independent:
   - **Dev**: Authorized redirect URI `http://localhost:8080/login/oauth2/code/google`
   - **Prod**: Authorized redirect URI `https://svirerp.svivanrilski.com/login/oauth2/code/google`
3. Log in as the [local admin](#local-admin-login-break-glass-fallback) and enter the **dev** client's id/secret on the admin-only Settings page (`/settings`). For prod, log in as the prod deployment's local admin and do the same there — each environment's credentials live only in its own database, never in a properties file. See [Admin Settings](#admin-settings) for details.

Unlike MySQL credentials, a blank Google client ID does **not** prevent the app from starting — it just means the `google` OAuth2 client registration resolves to nothing, so Google sign-in fails (`/oauth2/authorization/google` 404s) until it's configured on the Settings page. This is also why the local admin login must be set up first: it's the only way to reach the Settings page and bootstrap Google sign-in.

### Local admin login (break-glass fallback)

A single admin account, for when Google sign-in is unavailable. Disabled by default (both properties blank). To enable it:

1. Generate a bcrypt hash of your chosen password — there's no script for this in the repo; the simplest way is a throwaway call to `new BCryptPasswordEncoder().encode("your-password")` (e.g. in a scratch test or a `jshell` session with Spring Security on the classpath).
2. Set `app.auth.admin.username` and `app.auth.admin.password-hash` (the bcrypt hash, never the plaintext password) via `SVIRERP_ADMIN_USERNAME` / `SVIRERP_ADMIN_PASSWORD_HASH` in prod, or in `application-local.properties` for local testing.
3. Sign in at `/portal-access` — this route is intentionally not linked from the login page or any navigation; it's meant to be known only to whoever holds the admin credentials.

Failed attempts are rate-limited (5 failures per IP within 15 minutes triggers a 15-minute lockout) and every attempt — success, failure, or lockout — is audit-logged under the `AUDIT.local-admin-login` logger name.

### Session duration

A login persists for 7 days (`server.servlet.session.timeout` / `server.servlet.session.cookie.max-age`, see [Key properties](#key-properties)) — the session cookie survives closing the browser instead of dying immediately, the original Spring Boot/Tomcat default. Sessions are in-memory only (no Redis/JDBC session store), so restarting the app still forces a fresh login regardless of this setting.

---

## Admin Settings

An admin-only Settings area (`/settings` in the UI, gated by `ROLE_ADMIN` — only the [local admin login](#local-admin-login-break-glass-fallback) has this role, so Google-authenticated users never see it) covers the following:

### Google settings

The Google tab (`/settings/google`) has three sub-tabs: **Login** (`/settings/google/login`, formerly the top-level General tab), **Gmail** (`/settings/google/gmail`), and **Calendar** (`/settings/google/calendar`). Login lists the generic `app_setting` rows not owned by a purpose-built tab. The Gmail sub-tab's first section is the Outgoing Email central switch (formerly its own top-level Email tab). Top-level tab order: Organization, Users, Google, Stripe, Zeffy; `/settings` opens Organization.

Generic key/value configuration backed by the `app_setting` table (migration V28) — new settings are a migration row away rather than new plumbing. Each row has a `valueType`; `SECRET` values are encrypted at rest with `app.settings.encryption-key`/`app.settings.encryption-salt` and are **never** sent back to the frontend, even as ciphertext — the API only reports a `hasValue` flag. Changing a credential takes effect on the next use without restarting the application.

- `GET /api/settings` — list all settings (secrets redacted)
- `PUT /api/settings/{key}` — update a single setting's value

### Organization

This is a single-organization installation. The Organization tab under Settings (`/settings/organization`) is the one place to view/edit the profile through `GET/PUT /api/organization`. The database permits at most one organization row, and domain records belong to it implicitly without repeated `org_id` columns.

### Gmail (email sending)

The Gmail sub-tab under Settings → Google (`/settings/google/gmail`, migration V31) lets an admin connect a Gmail account so the app can send email through the **Gmail API** (not SMTP) using an OAuth2 refresh token — no app password or SMTP credentials ever touch the server.

**One-time Google Cloud Console setup** (separate OAuth Client from the one used for [Google sign-in](#authentication)):

1. Create an OAuth 2.0 Client ID (Web application type) with authorized redirect URI `{origin}/api/settings/gmail/callback` (e.g. `http://localhost:8080/api/settings/gmail/callback` for local dev) and both the `gmail.send` and `userinfo.email` scopes — the latter is required because the callback also calls Google's userinfo endpoint to record the connected account's address (`gmail.sender-address`); a token minted with `gmail.send` alone gets a 401 from that call.
2. On the admin Settings → Google → Gmail page, paste the client ID and secret and save.
3. Click **Connect Gmail** — this starts the OAuth consent flow (`GET /api/settings/gmail/authorize-url`) and, on approval, the callback (`GET /api/settings/gmail/callback`) exchanges the auth code for a refresh token and stores it (encrypted) along with the connected account's address (`gmail.sender-address`) in `app_setting`.
4. Use **Send Test Email** on the same page to confirm the connection works end-to-end (subject to the [Email switch](#email-central-onofftest-switch) below — it's `DISABLED` by default, so connect that first if the test send is unexpectedly blocked).

Access tokens are minted on demand from the stored refresh token (`GmailTokenService`, cached in memory until near expiry) — rotating the client secret or reconnecting the account takes effect immediately, no restart needed, same pattern as Google sign-in's client credentials.

- `GET /api/settings/gmail/authorize-url` — builds the Google consent URL (`ROLE_ADMIN`)
- `GET /api/settings/gmail/callback` — OAuth2 redirect target; not called directly
- `POST /api/settings/gmail/test-send` — `{ "to": "..." }`, sends a canned test email (`ROLE_ADMIN`)

### Email (central on/off/test switch)

The Outgoing Email section at the top of Settings → Google → Gmail (`/settings/google/gmail`, migration V39) is a single gate every outgoing email passes through, checked inside `EmailService.send()` itself rather than at each call site — so any future feature that sends email inherits it automatically, with no per-feature wiring. Backed by two `app_setting` rows: `email.mode` (`DISABLED` / `LIVE` / `TEST`) and `email.test-address`.

- **Disabled** (the default on a fresh deploy) — blocks every send, including the Gmail tab's own Send Test Email button. Fails with a clear 400 rather than silently dropping the email.
- **Live** — sends normally to the real recipient.
- **Test** — every email is redirected to the configured `email.test-address` instead of its real recipient, content unchanged (no "would have gone to" annotation) — lets you verify email content/formatting before real people receive anything.

No dedicated endpoints — both settings are read/written through the existing generic `GET /api/settings` / `PUT /api/settings/{key}`, same as any other setting; the Outgoing Email section is just a purpose-built radio-group UI over those two keys (the generic Settings → Google → Login page deliberately excludes settings managed by purpose-built tabs, including `email.*`, `gmail.*`, `calendar.*`, `stripe.*`, and `zeffy.*`).

### Stripe (payment webhook receiver)

The Stripe tab under Settings (`/settings/stripe`, migration V42) lets svirerp receive completed Stripe payments — membership dues, paid church services (weddings, baptisms, etc.), event tickets, and general income like candles or room rentals — and post them straight into the Finance module. **svirerp never hosts a checkout page itself** — the church's WordPress site, a Stripe Invoice sent directly to a payer, and a mobile card-reader/Tap-to-Pay app for in-person food & drink sales at events all own the actual payment UI; svirerp only listens for Stripe's `checkout.session.completed` / `invoice.payment_succeeded` / `payment_intent.succeeded` webhook events and reacts to them.

**One-time Stripe Dashboard setup:**

1. In the Stripe Dashboard, add a webhook endpoint pointing at `{origin}/api/webhooks/stripe` (e.g. `https://svirerp.svivanrilski.com/api/webhooks/stripe` in prod — this endpoint is intentionally unauthenticated, see below), subscribed to the `checkout.session.completed`, `invoice.payment_succeeded`, and `payment_intent.succeeded` events. Both Checkout and Invoicing create a real PaymentIntent under the hood, so a single payment through either one fires its own event *and* a `payment_intent.succeeded` companion for the same payment — `StripeWebhookService` only treats a bare `payment_intent.succeeded` as actionable when it carries an explicit `price_id` metadata tag (the mobile Tap-to-Pay path), so the companion is deliberately ignored rather than double-posting.
2. On the admin Settings → Stripe page, paste the **Secret Key** (`sk_live_...` / `sk_test_...`) and the webhook's **Signing Secret** (`whsec_...`) and save. Both are stored encrypted in `app_setting` (`stripe.secret-key`, `stripe.webhook-signing-secret`), same pattern as the Google/Gmail OAuth credentials — rotating either takes effect on the next webhook delivery, no restart needed.
3. Under Finance → Stripe → Mappings, map each Stripe Price to what a completed payment against it means: **Membership Dues** (posts a `MemberPayment` and recomputes the payer's Follower/Member/Benefactor tier, same as Zeffy), **Church Service** (creates a `ServiceRequest` for the office to schedule), **Event Ticket**, or **General Income** — plus which `Fund`/`Account` it posts to. The mapping list has a "Sync from Stripe" action that pulls in your account's current active Prices so you don't have to type Price IDs by hand.

`POST /api/webhooks/stripe` is one of the two exact unauthenticated webhook routes under `/api/**` (see `SecurityConfig`) — Stripe calls it server-to-server with no session, authenticated instead by the request's `Stripe-Signature` header. A validly-signed event always gets a `200` back, even if applying it failed for a business reason (e.g. its Price isn't mapped yet) — Stripe would otherwise keep retrying for up to ~3 days, which wouldn't fix a mapping problem. Those events land under Finance → Stripe → Payments with a status (`needs_mapping`/`error`/`processed`) and a **Reprocess** action once the underlying issue (usually: add the missing mapping) is fixed. A bad/forged signature gets a `400`; the secrets not being configured yet gets a `503`.

An event's data object only deserializes "safely" when its Stripe API version's release train (e.g. `2026-04-22.dahlia`) matches the one the `stripe-java` dependency in `pom.xml` is pinned to — otherwise Stripe's own SDK refuses to risk silently-wrong field mapping and the request 500s. Keep that dependency's version bumped to whatever train the church's Stripe account is on (see the comment on the dependency in `pom.xml`); `StripeWebhookService#deserialize` also falls back to Stripe's `deserializeUnsafe()` for the gap in between an account moving trains and this dependency catching up.

**Processing fees** (migration V43): Stripe deducts its fee before ever depositing to the bank, so the amount recorded as income is more than what actually lands in Checking. `StripeWebhookService` resolves the fee from the underlying charge's `BalanceTransaction` (one extra Stripe API call per payment, keyed off whichever PaymentIntent backs the event — available synchronously, no need to wait for the eventual payout) and stores it on the `stripe_webhook_event` row for audit visibility. `FinanceService#recordIncome` then posts a 3-line entry instead of 2 when a fee is present: the deposit line gets the *net* amount, a new "Payment Processing Fees" account (5320, lazily created per org via `findOrCreateAccountByNumber` since an already-established chart of accounts won't otherwise pick up a newly-added default) gets debited for the fee, and the category account is still credited for the full *gross* amount — so donor giving history and membership tier computation are unaffected, only the Finance-side posting changes. Falls back to the plain 2-line entry if the fee couldn't be resolved, or defensively if the fee is somehow ≥ the gross amount.

### Zeffy (API integration)

The Zeffy tab under Settings (`/settings/zeffy`, migrations V53–V62) configures the encrypted API key, webhook signing secret, and `DISABLED`/`RECORD_ONLY`/`LIVE` mode. Phase 1 supports connection testing and full campaign-catalog synchronization. Phase 2 receives signature-authenticated events at `https://svirerp.svivanrilski.com/api/webhooks/zeffy`; `RECORD_ONLY` stores them without business writes. Phase 3 applies `payment.completed` events in `LIVE` mode. Phase 4 retrieves historical succeeded payments through an API-only preview/apply workflow with paginated per-payment outcomes. Phase 5 records payment lifecycle changes, posts approved idempotent corrections, and synchronizes Zeffy contacts into People and active Follower baselines. Enabling LIVE performs a connection test and requires credentials, synchronized campaigns, and confirmed mappings for every current campaign. The API client requests up to 100 records per page and globally limits all outbound Zeffy requests to one per second.

Configuration remains in `app_setting`: `zeffy.api-key`, `zeffy.webhook-signing-secret`, and `zeffy.integration-mode`. Synchronization results are operational history and are stored in `zeffy_sync_run`, including successful, partial, and failed attempts, timestamps, cursors, initiating user, counts, and a sanitized error summary. The latest status is derived from that history; there are no `zeffy.last-*` settings.

Under Finance → Zeffy, each synchronized campaign must be explicitly assigned `APPLY` or `IGNORE`. Applying a campaign requires a Fund and revenue Account and records whether its payments grant membership credit. Zeffy type/category suggestions remain inactive until an operator confirms them. Campaign identity uses the immutable Zeffy campaign ID, so a title change does not lose the local policy.

Finance → Zeffy → Webhook Events shows the paginated receipt audit with filters for event type, status, payment/contact ID, and receipt dates. The raw signed JSON is retained in `zeffy_webhook_event` for recovery but is never returned by the list API or exposed in the UI. Event IDs are unique; a retry increments its delivery count, while the same event ID carrying a different signed payload is flagged `NEEDS_REVIEW`. In LIVE mode, completed/created payments are upserted into `zeffy_payment` by immutable payment ID, and an ID-only `payment.updated` causes a paced `GET /api/v1/payments/{id}` before comparison. The lifecycle dialog shows normalized field changes, refunds, disputes, correction state, and deletion tombstones. Approved refunds, lost disputes, and amount changes create linked correction journals without editing the original entry, and then rebuild the integration-owned membership contribution. Confirmed APPLY mappings create or match the payer, optionally create a membership contribution and recompute the tier, and post positive amounts to `1020 Undeposited Funds – Zeffy` against the mapped Fund and revenue Account. Missing mappings or ambiguous/invalid data create no partial business records and can be reprocessed after correction.

**Sync Contacts** under Settings loads the complete Zeffy contact catalog and stores one stable `zeffy_contact` row per Zeffy ID. Contact webhooks maintain the same records in LIVE mode. Resolution prefers the stable link, then a Person linked by a payment, then a unique normalized email; ambiguous identities are held for review. Every resolved contact receives an active Follower baseline with email opt-in enabled, including contacts with no payments or only zero-dollar payments. Existing Member and Benefactor tiers are preserved, while qualifying membership payments remain responsible for upgrades and expiration dates. The existing **People** page shows membership and linked Zeffy status, contribution totals, counts, dates, and contact details.

The older Zeffy Contacts and Transactions spreadsheet imports were removed in V53. The generic Member CSV import remains available.

### Membership payment totals

The Members table shows **Total Paid** after Expiry Date: the person's lifetime successful payments, less recorded refunds and lost disputes, before processing fees. It includes all campaigns and payment purposes, regardless of membership tier, status, or expiry. The application reports amounts in USD.

Migration V63 provides read-only database views combining successful Zeffy payments, posted income/refund journal lines (including Stripe and manual income), successful Stripe events awaiting accounting, and standalone completed membership payments. Integration links and external transaction references prevent their membership/accounting copies from being counted again. Zeffy historical refund snapshots and lifecycle rows are reconciled by external ID. Historical payments can resolve through a linked contact, membership contribution, or an unambiguous normalized email. Unattributable payments are excluded; separately entered manual records with no shared source identity are treated as separate payments.

Totals reflect locally recorded data. Stripe refund webhooks are not currently imported, so Stripe refunds affect this total when recorded in the local ledger. The read-only `Member.totalPaid` field uses the database aggregate, allowing `/api/members?sort=totalPaid,desc` to sort before pagination with member ID as a stable tie-breaker. Click the **Total Paid** column header to sort ascending or descending, or select it from **Sort by** on mobile. Changing the sort returns to the first page and preserves the membership filters.

If V63 failed with MariaDB error 1267 (mixed `utf8mb4_general_ci` and `utf8mb4_uca1400_ai_ci` collations), rebuild and deploy the corrected migration, remove only its failed history entry from the affected database, and restart:

```sql
DELETE FROM flyway_schema_history WHERE version = '63' AND success = 0;
```

V63 explicitly aligns text comparisons and replaces its views on retry, so existing table collations and payment records remain unchanged. This recovery is for a **failed** V63; do not delete a successful migration entry. If V63 already succeeded in another environment, changing its checksum alone does not install the corrected views there.

---

## Building

The project ships with **Maven Wrapper** (`mvnw` / `mvnw.cmd`).  
On first run the wrapper downloads Maven 3.9.6 automatically into your local Maven cache (`~/.m2/wrapper/`). No system-wide Maven installation is needed.

```bash
# Compile and run all tests
./mvnw verify

# Build the executable fat JAR (skip tests for speed)
./mvnw clean package -DskipTests

# The JAR is produced at:
#   target/svirerp-1.0.0-SNAPSHOT.jar
```

The fat JAR produced by `spring-boot-maven-plugin` embeds Tomcat and all dependencies. It is fully self-contained — no application server required.

The payment-total database tests require a disposable MariaDB 11.8 database, matching production and the existing migrations' column CHECK behavior. They exercise the actual Flyway views, JSON refund parsing, Hibernate pagination, and migration/retry with legacy and current collations. The collation test creates and removes its own temporary schema. Set `TOTAL_PAID_TEST_URL` to its MySQL-driver JDBC URL (root user, empty password) before running the tests; without it, only those database tests are skipped. For example, in PowerShell after starting an isolated MariaDB container:

```powershell
$env:TOTAL_PAID_TEST_URL = 'jdbc:mysql://127.0.0.1:3307/svirerp_total_paid_test'
.\mvnw.cmd test
```

### Release build (UI + API in one jar)

In production, the Spring Boot app serves the Angular build itself as static resources, so UI and API share one origin — no separate reverse proxy needed. This is a two-command build; `mvnw` does **not** invoke `npm` itself:

```bash
# 1. Build the Angular production bundle
cd ui && npm run build && cd ..

# 2. Build the jar — a Maven step copies ui/dist/svirerp-ui/browser into the
#    jar automatically if present. A backend-only build (skip step 1) still
#    works fine; the jar just won't have a UI to serve.
./mvnw clean package -DskipTests

java -jar target/svirerp-1.0.0-SNAPSHOT.jar --spring.profiles.active=local
# → http://localhost:8080 now serves both the Angular app and /api/**
```

### Regenerate the Maven Wrapper

If you need to upgrade the bundled Maven version:

```bash
./mvnw wrapper:wrapper -Dmaven=3.9.6
```

---

## Database Migrations

All schema changes are managed by **Flyway**. Migration scripts live in `src/main/resources/db/migration/` and follow the naming convention `V{n}__{description}.sql`.

**Flyway runs automatically** every time the Spring Boot application starts. It applies any pending migrations in version order before the application accepts requests.

### First-time database setup

```bash
# Create the schema (replace credentials as needed)
mysql -u root -p -e "CREATE DATABASE svirerp CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci;"
```

### Run migrations with the Maven plugin (standalone — no app start)

The Flyway Maven plugin lets you apply or inspect migrations without starting the Spring Boot context, which is useful for CI pipelines and first-time setup.

```bash
# Apply all pending migrations
./mvnw flyway:migrate \
  -Dflyway.url="jdbc:mysql://localhost:3306/svirerp?useSSL=false&serverTimezone=UTC&allowPublicKeyRetrieval=true" \
  -Dflyway.user=root \
  -Dflyway.password=your_password

# Check migration status (applied vs pending)
./mvnw flyway:info \
  -Dflyway.url="jdbc:mysql://..." \
  -Dflyway.user=root \
  -Dflyway.password=your_password

# Validate that applied checksums match the scripts on disk
./mvnw flyway:validate \
  -Dflyway.url="jdbc:mysql://..." \
  -Dflyway.user=root \
  -Dflyway.password=your_password
```

> **Tip:** The connection parameters can also be set permanently in `~/.m2/settings.xml` or passed as environment variables `FLYWAY_URL`, `FLYWAY_USER`, `FLYWAY_PASSWORD` to avoid repeating them on every invocation.

### Adding a new migration

1. Create `src/main/resources/db/migration/V40__your_description.sql` (check `db/migration/` for the current highest version first — don't assume it matches this doc)
2. Write your `ALTER TABLE` / `CREATE TABLE` / etc.
3. Update the corresponding JPA entity
4. Restart the app (or run `./mvnw flyway:migrate`) — Flyway applies it automatically

> **Working against a database migrated by a different branch?** If your local DB already has migrations applied that aren't in your current branch's `db/migration/` folder (e.g. after switching branches), Flyway fails with "Detected applied migration not resolved locally." Uncomment `spring.flyway.ignore-migration-patterns=*:missing` in `application-local.properties` and number your new migration past the DB's current highest applied version, not just this branch's highest local file.

> **Never edit an already-applied migration.** Flyway validates checksums and will refuse to start if a committed script has changed.

---

## Running the API

### Development (with Maven, hot-reload via DevTools if added)

```bash
./mvnw spring-boot:run -Dspring-boot.run.profiles=local
```

### From the executable JAR (production-style)

```bash
java -jar target/svirerp-1.0.0-SNAPSHOT.jar

# With a specific profile
java -jar target/svirerp-1.0.0-SNAPSHOT.jar --spring.profiles.active=local

# Changing port without rebuilding
java -jar target/svirerp-1.0.0-SNAPSHOT.jar --server.port=9090

# Full production example using environment variables
SVIRERP_DB_URL="jdbc:mysql://db.prod:3306/svirerp?useSSL=true&serverTimezone=UTC" \
SVIRERP_DB_USER=svirerp \
SVIRERP_DB_PASSWORD=prod-secret \
java -jar target/svirerp-1.0.0-SNAPSHOT.jar
```

The API starts at `http://localhost:8080` (or `--server.port` value). All REST endpoints are under `/api/`.

---

## Production Access

`https://svirerp.svivanrilski.com` is the public URL for the running app. TLS termination and reverse proxying are handled by a **Caddy** instance (not part of this repo) running as a Windows service on the host machine, config at `H:\caddy-w\Caddyfile`:

```caddy
svirerp.svivanrilski.com {
	reverse_proxy 127.0.0.1:8080
}
```

Caddy obtains and renews the Let's Encrypt certificate automatically — no cert files or manual renewal needed. This is the same Caddy instance already fronting `app.svivanrilski.com` (a separate ERPNext installation, unrelated to this app), just with an additional site block.

### WSL2 Networking Configuration

The app runs inside a WSL2 VM rather than natively on Windows. To allow Caddy running on the Windows host to forward traffic directly to `127.0.0.1:8080` without dynamic IP complications, WSL2 is configured with **mirrored networking mode**.

On the Windows host, the user configuration file `%USERPROFILE%\.wslconfig` (e.g. `C:\Users\<user>\.wslconfig`) contains:

```ini
[wsl2]
networkingMode=mirrored
```

With `networkingMode=mirrored`:
- WSL2 shares the host network interfaces and loopback adapter (`127.0.0.1` / `localhost`).
- Applications listening on `8080` inside WSL2 are accessible directly on Windows via `127.0.0.1:8080`.
- Caddy's reverse-proxy upstream in `H:\caddy-w\Caddyfile` is static (`127.0.0.1:8080`).

*(Note: Prior to mirrored networking, WSL2 used a virtual NAT subnet where the VM's internal IP changed on every restart from `172.x.x.x`, which required a scheduled task `H:\caddy-w\update-wsl-ip.ps1` to rewrite the Caddyfile. With `networkingMode=mirrored`, that script and scheduled task are no longer needed for SVIR ERP).*

Reloading after a manual Caddyfile edit: `caddy reload --config H:\caddy-w\Caddyfile` (or restart the `caddy` Windows service).

---

## Angular UI

The Angular 21 front-end lives in `ui/`. It runs separately from the Spring Boot API and communicates with it over HTTP.

```bash
cd ui
npm install          # first time only
npm start            # dev server at http://localhost:4200
npm run build        # production build → ui/dist/svirerp-ui/browser/
```

`npm start` proxies `/api`, `/oauth2`, `/login`, and `/logout` to `http://localhost:8080` (see `ui/proxy.conf.json`), so the browser sees the dev server as same-origin — matching production, where Spring Boot serves both the UI and the API from one origin. This matters for session-cookie-based login: cross-origin cookies would need extra `SameSite`/HTTPS handling that same-origin avoids entirely.

Visiting the app while logged out redirects to `/login` (Google sign-in). The break-glass local admin form lives at `/portal-access` — see [Authentication](#authentication).

**Shareable links** (e.g. a Project or Meeting Minutes detail page) work even when the recipient isn't logged in yet: `authGuard` (`ui/src/app/core/guards/auth.guard.ts`) saves the originally-requested URL to `sessionStorage` before redirecting to `/login`, then restores and navigates to it as soon as the user is authenticated — regardless of which login method they use. This is `sessionStorage`-backed rather than a `?returnUrl=` query param or in-memory router state, specifically because Google sign-in is a full-page redirect away to accounts.google.com and back; `sessionStorage` (scoped to the tab + origin) is what actually survives that round trip. The error interceptor (`error.interceptor.ts`) does the same thing on a mid-session 401 (session expired while already on a page), via the shared `ReturnUrlService`.

---

## API Overview

All endpoints return JSON. Errors follow the envelope `{ timestamp, status, error, message }`.

| Domain | Base path | Notes |
|---|---|---|
| Auth | `GET /api/auth/me` | Current user `{ email, name, provider }`; 401 means not logged in |
| Persons | `GET/POST /api/persons` | `GET /api/persons/{id}`, `PUT`, `DELETE`; `GET /api/persons/search?field=&q=` — autocomplete search (case-insensitive "contains"), `field` validated against an allow-list (`firstName`/`lastName`) before querying, `400` on any other field. Same pattern is meant to be copied onto other entities — see `com.svivanrilski.svirerp.common.SearchSpecifications` |
| Organization profile (admin) | `GET/PUT /api/organization` | Singleton profile; `PUT` creates it when absent and updates it when present; no collection, ID path, or delete endpoint |
| Membership types | `GET /api/membership-types` | `POST/PUT /api/membership-types[/{id}]`, `DELETE /api/membership-types/{id}` |
| Members | `GET /api/members` | `?status=&membershipTypeId=` filters (combinable); `POST/PUT /api/members[/{id}]`, `DELETE`, `GET .../expired` |
| Member CSV import | `GET /api/members/import-template` | `POST /api/members/import` (multipart CSV, best-effort per-row) |
| Member contributions | `GET /api/member-payments` | `?fromDate=` filter; `POST/PUT /api/member-payments[/{id}]`, `DELETE`; per-member history at `GET /api/members/{memberId}/payments` |
| Trustees | `GET /api/trustees` | `POST/PUT /api/trustees[/{id}]`, `DELETE`, `POST .../{id}/renew` (re-elects for a fresh 2-year term) |
| Committees | `GET/POST /api/committees` | |
| Meeting minutes | `GET /api/meeting-minutes` | `POST/PUT /api/meeting-minutes[/{id}]`, `DELETE` (cascades to its action items); board/trustee meetings, not tied to a committee |
| Action items | `GET /api/meeting-minutes/{id}/action-items` | `POST/PUT /api/action-items[/{id}]`, `DELETE`; unpaginated list, optional trustee assignee |
| Projects (Governance) | `GET /api/projects` | `?status=` filter; `POST/PUT /api/projects[/{id}]`, `DELETE` (cascades to its tasks/comments); optional `Person` assignee. Distinct from Finance's Fund/"project" restricted-fund-accounting concept above |
| Project tasks | `GET /api/projects/{id}/tasks` | `POST/PUT /api/project-tasks[/{id}]`, `DELETE` (cascades to its comments); unpaginated list, optional `Person` assignee |
| Project / task comments | `GET /api/projects/{id}/comments`, `GET /api/project-tasks/{id}/comments` | `POST` on either (body is just `{comment}` — `authorName` is always resolved server-side from the logged-in session, never client input); `DELETE /api/project-comments/{id}`, `DELETE /api/project-task-comments/{id}` |
| Project checklists | `GET /api/projects/{id}/checklists` | Unpaginated; a sibling of Tasks under Project (not nested under one — reworked in V50 after "create a task first" proved one step too many), a project can hold multiple. `POST` same URL to create (body `{title, completionDate}`); `PUT/DELETE /api/project-checklists/{id}` |
| Checklist items | `GET /api/project-checklists/{id}/items` | Unpaginated. `POST` same URL to add (body `{text}`, starts `new`); `DELETE /api/project-checklist-items/{id}`; 3-state, not a checkbox — `POST .../{id}/done`, `.../skip` (either is terminal, body `{detail}` — an optional one-line note, e.g. why it was skipped), `.../reopen` (no body — always back to `new` and always clears `detail` server-side, the only transition out of `done`/`skipped`) |
| Calendar events | `GET/POST /api/events` | `?from=&to=` date filter; `PUT/DELETE /api/events/{id}` (delete cascades to church details/registrations/resources) |
| Church service details | `GET /api/events/{id}/church-details` | 1:1 with an event, 404 if not recorded; `POST/PUT/DELETE /api/church-events[/{id}]` |
| Event registrations | `GET /api/events/{id}/registrations` | `POST/PUT/DELETE /api/event-registrations[/{id}]`; at most one registration per (event, person) |
| Event resources | `GET /api/events/{id}/resources` | `POST/PUT/DELETE /api/event-resources[/{id}]` |
| Volunteers | `GET/POST /api/volunteers` | Supports `contactPerson` + `areas` |
| Volunteer areas | `GET/POST /api/volunteer-areas` | Installation lookup (Construction, Cooking Crew, etc.); lazily seeded with 7 starter areas on first request |
| Volunteer hours | `GET/POST /api/volunteers/{id}/hours` | `GET …/total-approved` |
| Funds (Projects) | `GET /api/funds` | `POST/PUT/DELETE /api/funds[/{id}]`; `GET /api/funds/{id}/summary` — opening balance, total income, total expense, balance for the "project financial status" view |
| Accounts (Categories) | `GET /api/accounts` | `POST/PUT/DELETE /api/accounts[/{id}]`, `GET /api/accounts/roots`; the first request lazily seeds a default chart of accounts (see `FinanceService#seedDefaultChartOfAccounts`) |
| Vendors | `GET /api/vendors` | `POST/PUT/DELETE /api/vendors[/{id}]` — payees for expenses |
| Service requests | `GET /api/service-requests` | `POST/PUT/DELETE /api/service-requests[/{id}]`; `GET .../{id}/balance` — agreedAmount minus every posted payment tagged with the request |
| Income / expense / transfer transactions | `POST /api/income-transactions` | `POST /api/expense-transactions`, `POST /api/transfer-transactions` — Record Income/Expense/Payout; each builds a balanced, immediately-posted `JournalEntry` behind the scenes, no debit/credit UI needed. Transfer is the "platform payout landed" flow: moves money from a pass-through platform's "Undeposited Funds" clearing account into Checking, no revenue account touched — see the Reports row below for why that clearing-account split exists |
| Journal entries | `GET /api/journal-entries` | `?fundId=&paymentMethod=&entryDateFrom=&entryDateTo=` filters (all optional, combinable); `POST/PUT /api/journal-entries[/{id}]`, `POST …/{id}/post?approvedBy=`, `GET …/{id}/lines` |
| Financial reports | `GET /api/reports/statement-of-activities` | `?entryDateFrom=&entryDateTo=&fundId=` — income/expense by category for a period. `GET /api/reports/statement-of-financial-position?asOf=` — every account's balance as of a date, Assets/Liabilities/Equity, with a live-computed (not stored) "Net Income to date" equity line since this app has no period-closing process. `GET /api/reports/funds-overview` — every active fund's opening/income/expense/balance in one batched call |
| Bank accounts | `GET/POST /api/bank-accounts` | |
| Reconciliations | `GET/POST /api/reconciliations` | |
| App settings (admin) | `GET /api/settings` | `PUT /api/settings/{key}`; `ROLE_ADMIN` only, `SECRET` values never returned |
| Gmail (admin) | `GET /api/settings/gmail/authorize-url` | `GET .../callback` (OAuth redirect target), `POST .../test-send`; `ROLE_ADMIN` only — see [Admin Settings](#admin-settings) |
| Google Calendar (admin) | `GET /api/settings/calendar/authorize-url` | `GET .../callback`, `POST .../test-connection`; `ROLE_ADMIN` only. One-way push only (ERP → Calendar, never the reverse) — see `CalendarEvent.publishToOfficial`/`publishToInternal` and their `google*SyncError` fields |
| Zeffy settings and synchronization (admin) | `GET /api/settings/zeffy/status` | `PUT .../configuration`, `POST .../test-connection`, `POST .../sync-campaigns`, `POST .../sync-payments`, `GET .../sync-runs`, `GET .../sync-runs/{id}/payment-results`; credentials are redacted, every sync attempt is retained, and all outbound requests are paced at one per second |
| Zeffy API campaigns | `GET /api/zeffy-campaigns` | Paginated synchronized campaign catalog; `PUT /api/zeffy-campaigns/{campaignId}/mapping` confirms APPLY/IGNORE, Fund, revenue Account, and membership-credit policy by immutable Zeffy ID |
| Zeffy webhook (unauthenticated) | `POST /api/webhooks/zeffy` | Accepts at most 1 MiB of JSON, authenticated by raw-body HMAC in `Zeffy-Signature`; available only outside `DISABLED` mode and records events without domain writes in `RECORD_ONLY` |
| Zeffy webhook events | `GET /api/zeffy-webhook-events` | Authenticated, paginated, filterable receipt/payment audit; deliberately excludes raw payloads. `GET /api/zeffy-webhook-events/{id}/lifecycle` returns normalized changes/refunds/disputes, and `POST /api/zeffy-webhook-events/{id}/reprocess` retries a blocked payment event in LIVE mode |
| Recompute member tiers | `POST /api/members/recompute-tiers` | Re-runs Follower/Member/Benefactor tier computation for every member; a Follower with no qualifying payments keeps the staff/import-assigned active status |
| Stripe webhook (unauthenticated) | `POST /api/webhooks/stripe` | Checkout happens on WordPress, a Stripe Invoice, or a mobile card-reader app, never in svirerp — this is purely a receiver for `checkout.session.completed` / `invoice.payment_succeeded` / `payment_intent.succeeded`, authenticated by the `Stripe-Signature` header instead of a session. Always `200`s a validly-signed event (even on a business-rule failure — see [Admin Settings](#admin-settings)); `400` on a bad signature, `503` if the secrets aren't configured yet |
| Stripe product mappings | `GET/POST /api/stripe-product-mappings` | `PUT/DELETE /api/stripe-product-mappings/{id}` — routes a Stripe Price to a purpose (`membership_dues`/`service_request`/`event_ticket`/`general_income`) plus `Fund`/`Account`; `GET /api/stripe-prices` lists active Prices straight from the Stripe API to map without waiting for a live payment |
| Stripe payment events | `GET /api/stripe-events` | Audit log of every webhook received, with status (`received`/`processed`/`needs_mapping`/`error`/`ignored`) and the `Person`/`Member`/`MemberPayment`/`ServiceRequest`/`JournalEntry` it produced; `POST /api/stripe-events/{id}/reprocess` re-applies one once whatever blocked it (usually a missing mapping) is fixed |
| Room rentals | `GET /api/room-rentals` | `?status=` single-status filter, or repeatable `?excludeStatus=` (e.g. `excludeStatus=cancelled&excludeStatus=completed` for the "All Active" view; `status` wins if both are given); `POST/PUT /api/room-rentals[/{id}]`; `DELETE` is refused (400) while the rental has recorded payments. `GET .../schedule?roomName=&start=&end=` (week grid), `GET .../check-overlap?roomName=&start=&end=&excludeId=` (non-cancelled overlaps; warning only). Each rental carries read-only `feePaid`/`depositReceived`/`depositRefunded` totals. Status is advanced manually — payments never change it |
| Room rental payments | `GET /api/room-rentals/{id}/payments` | `POST` same URL with a JSON **array** (saved atomically, so one receipt split between fee and deposit is all-or-nothing); `DELETE /api/room-rentals/{id}/payments/{paymentId}`. `paymentType` is `fee`, `deposit` (refundable security deposit — separate from the fee) or `deposit_refund`; a refund may not exceed the deposit currently held, and a deposit can't be deleted while that would leave more refunded than received |

Pagination is available on all list endpoints via `?page=0&size=20&sort=field,asc`.

---

## Migration Reference

| Version | Table created |
|---|---|
| V1 | `person` |
| V2 | `organization` |
| V3 | `membership_type` |
| V4 | `member` |
| V5 | `member_payment` |
| V6 | `trustee` |
| V7 | `trustee_document` |
| V8 | `volunteer` |
| V9 | `volunteer_hour` |
| V10 | `committee` |
| V11 | `committee_member` |
| V12 | `committee_meeting` |
| V13 | `committee_resolution` |
| V14 | `calendar_event` + deferred FK on `volunteer_hour.event_id` |
| V15 | `church_event` |
| V16 | `event_registration` |
| V17 | `event_resource` |
| V18 | `fund` |
| V19 | `account` (self-referential parent FK) |
| V20 | `journal_entry` (dual FK to `person` for created_by / approved_by) |
| V21 | `journal_line` |
| V22 | `budget` |
| V23 | `bank_account` |
| V24 | `bank_transaction` |
| V25 | `bank_reconciliation` (`difference` is a MySQL generated column) |
| V26 | `reconciliation_item` |
| V27 | `membership_type` + `can_vote` column |
| V28 | `app_setting` |
| V29 | `meeting_minutes` |
| V30 | `action_item` (nullable FK to `trustee` — assignee is optional) |
| V31 | `app_setting` rows for Gmail OAuth (`gmail.oauth.client-id`/`client-secret`/`refresh-token`, `gmail.sender-address`) — no new table, reuses V28's `app_setting` |
| V32 | `volunteer.contact_person_id` (nullable FK to `person`, `ON DELETE SET NULL`) |
| V33 | `volunteer_area` (initially organization-scoped; scope removed by V52) |
| V34 | `volunteer_area_assignment` (many-to-many join, `volunteer` ↔ `volunteer_area`) |
| V35 | `calendar_event.publish_to_official`/`publish_to_internal` + their `google_*_event_id`/`google_*_sync_error` tracking columns; seeds `calendar.*` `app_setting` rows for the Google Calendar OAuth connection |
| V36 | `vendor` (initially organization-scoped payee list; scope removed by V52) |
| V37 | `service_request` (pre-paid church services — weddings, baptisms, funerals, memorials — tracked independently of scheduling, optional FK to `church_event`) |
| V38 | `journal_entry` transaction tags: `payment_method`, `check_number`, and nullable FKs `payer_id`→`person`, `vendor_id`→`vendor`, `service_request_id`→`service_request`, `category_account_id`/`fund_id`→`account`/`fund` — denormalized so the Finance transaction list doesn't need to join `journal_line` |
| V39 | `app_setting` rows for the central email switch (`email.mode` defaulting to `DISABLED`, `email.test-address`) — no new table, reuses V28's `app_setting` |
| V40 | Widens `member_payment.payment_method`'s CHECK to accept `'zeffy'` (via `MODIFY COLUMN` — MariaDB 11.8 embeds this CHECK in the column definition itself, not as a droppable named table constraint) |
| V41 | Historical Zeffy spreadsheet-import tables (`zeffy_campaign_mapping`, `zeffy_import_batch`, `zeffy_import_row`); all removed by V53 |
| V42 | `stripe_product_mapping` (initially organization-scoped Stripe Price → purpose/`fund`/`account` routing; scope removed by V52), `stripe_webhook_event` (one row per webhook delivery, keyed by Stripe's event id for idempotency — the audit trail and "needs mapping"/"error"/reprocess staging area); widens `member_payment.payment_method` and `journal_entry.payment_method`'s CHECKs to accept `'stripe'`; seeds `stripe.secret-key`/`stripe.webhook-signing-secret` `app_setting` rows (reuses V28's `app_setting`) |
| V43 | `stripe_webhook_event.fee` — Stripe's processing fee, resolved from the underlying charge's `BalanceTransaction`, stored for audit visibility alongside the existing `amount` column |
| V44 | Widens `journal_entry.payment_method`'s CHECK to accept `'zelle'`/`'facebook'`. No table for the three new "Undeposited Funds" clearing accounts (Zeffy/Stripe/Facebook) — they're lazily seeded like the rest of the default chart of accounts (see `FinanceService#DEFAULT_ACCOUNTS`/`#findOrCreateAccountByNumber`) |
| V45 | Historical Transactions-format update to `zeffy_import_row`; the table is removed by V53 |
| V48 | `project` (Governance task-tracking, nullable FK `assignee_person_id`→`person`), `project_task` (FK `project_id` `ON DELETE CASCADE`, nullable `assignee_person_id`→`person`), `project_comment` + `project_task_comment` (FK to `project`/`project_task` `ON DELETE CASCADE`; `author_name` is a plain string stamped from the logged-in session, not a FK — this app has no separate `User` table) |
| V49 | `task_checklist` (1 per `project_task`, enforced by `UNIQUE project_task_id`, FK `ON DELETE CASCADE`; `title` + user-set `completion_date`, alongside — not replacing — the task's own `description`), `task_checklist_item` (FK `checklist_id` `ON DELETE CASCADE`; `status` CHECK `new`/`done`/`skipped` — 3-state, not a boolean checkbox; `done`/`skipped` are both terminal, either reachable back to `new` via a single "Re-open" action). **Superseded by V50** — kept here for history, not the current shape |
| V50 | Reworks the checklist tables from V49's 1-per-task shape into a project-scoped sibling of `project_task` — data-preserving (backfills `project_id` from each checklist's former task, since real checklist data already existed by the time this was requested), then renames `task_checklist`→`project_checklist` (drops the `UNIQUE project_task_id` FK/column, adds a plain FK `project_id`→`project` `ON DELETE CASCADE` — a project can now hold multiple independent checklists) and `task_checklist_item`→`project_checklist_item` (FK re-pointed at the renamed parent table, same CHECK/columns otherwise unchanged) |
| V51 | `project_checklist_item.detail` — nullable `VARCHAR(500)`, an optional one-line note captured when an item is marked Done/Skipped (e.g. why it was skipped); always cleared server-side on Re-open (`GovernanceService#reopenChecklistItem`), not just a frontend-side clear |
| V52 | Enforces one organization profile with a singleton key; removes `org_id` foreign keys/indexes from domain tables and makes formerly organization-scoped business keys installation-wide |
| V53 | Removes the obsolete Zeffy Contacts/Transactions spreadsheet-import tables: `zeffy_import_row`, `zeffy_import_batch`, and title-based `zeffy_campaign_mapping` |
| V54 | Zeffy API Phase 1: `zeffy_campaign`, durable `zeffy_sync_run` history, and the three Zeffy configuration rows in `app_setting` |
| V55 | Zeffy Phase 2 signed webhook inbox: `zeffy_webhook_event`, event-ID idempotency, delivery audit counts, processing status, resource identity, raw recovery payload, and payload hash |
| V56 | Zeffy Phase 3 payment application: one `zeffy_payment` row per provider payment ID, mapping snapshots, processing outcomes, links to Person/Member/MemberPayment/JournalEntry, and the webhook-event payment link |
| V57 | Zeffy Phase 4 historical synchronization: preview/apply run metadata and one durable outcome per fetched payment |
| V58 | Zeffy Phase 5A payment lifecycle audit: fetched snapshots and field-change history, refund/dispute records with correction state, payment tombstones, and operator-facing processing summaries |
| V59 | Corrects the three Phase 5A SHA-256 columns from fixed-width `CHAR(64)` to JPA-compatible `VARCHAR(64)` |
| V60 | Adds the original Zeffy source timestamp to membership contributions for deterministic membership rebuilding |
| V61 | Zeffy Phase 5B correction links and audit fields for refunds, disputes, amount changes, and membership results |
| V62 | Zeffy Phase 5C contact synchronization: stable contact identity, Person link, normalized details and contribution aggregates, processing outcome, webhook link, and deletion tombstone |
| V63 | Member lifetime net payments: derived (never separately maintained) total-paid views over contributions, with explicit collations for natural-key/currency comparisons |
| V64 | `room_rental` — church facility rental requests: room, renter `Person`, optional trustee point of contact, time slot, status workflow, fee and deposit |
| V65 | Drops the unused `event_type` column from `room_rental` |
| V66 | Adds `contract_url` (link to the signed rental contract) to `room_rental` |
| V67 | `app_user` and `user_login_history` — who has logged in and when (login trace) |
| V68 | `room_rental_payment` — one row per fee payment, security deposit received, or deposit refund (FK `ON DELETE RESTRICT`); copies payments recorded in the old flat columns into it, then drops `deposit_paid_date`, `deposit_payment_method`, `final_amount_paid`, `final_payment_date`, `final_payment_method` from `room_rental`. `deposit_amount` now means only "security deposit required" |
