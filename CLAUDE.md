# CLAUDE.md

This file provides guidance to Claude Code (claude.ai/code) when working with code in this repository.

Event ticketing with QR check-in: a Spring Boot 3.2 / Java 17 API (`backend/`), a Flutter app (`event_ticket_app/`) and MySQL 8. One app serves three roles: USER books tickets, ORGANIZER scans them, ADMIN manages events and users. Code comments, error messages, docs and commit bodies are in Vietnamese; keep it that way.

## Commands

Backend, from `backend/` (or use `./mvnw` / `.\mvnw.cmd`, which needs no Maven install):

```bash
mvn test                                                        # needs no MySQL: H2 in-memory
mvn test -Dtest=TicketLifecycleTest                             # one class
mvn test -Dtest=TicketLifecycleTest#dynamicQrFlow               # one method
mvn spring-boot:run                                             # needs backend/secrets.properties (copy secrets.example.properties)
```

Set `SPRING_PROFILES_ACTIVE=dev,https` before `spring-boot:run`: the app defaults to `https://10.0.2.2:8443`. With plain `dev` (the default profile) the server is on `http://localhost:8080` and the app needs `--dart-define=API_BASE_URL=http://10.0.2.2:8080`.

HTTPS dev certificate, from the repo root. Each run creates a new CA, so restart the backend and rebuild the app afterwards:

```powershell
powershell -ExecutionPolicy Bypass -File backend/scripts/make-dev-cert.ps1 [-LanIp <ip for a real phone>] [-TrustBrowser]
```

App, from `event_ticket_app/`:

```bash
flutter pub get
flutter analyze                                                 # baseline: 17 existing issues, 0 errors
flutter test
flutter test test/auth_session_test.dart --plain-name "redirect 302"
flutter run [--dart-define=API_BASE_URL=https://<LAN-IP>:8443]
```

Release builds require an `https://` `API_BASE_URL` (the app stops at launch without it) and `android/key.properties` for signing; see `TRIEN_KHAI.md`.

## Which document to trust

- `KE_HOACH_BAO_MAT.md`: the security plan (Phases 0–8, all implemented). It holds the reasoning, the rollout order and the rollback steps. Section 0 has the compatibility rules below.
- `NGHIEM_THU_BAO_MAT.md`: maps each security mechanism to the test that proves it, and lists what is still untested.
- `README.md` is the beginner setup guide; `TRIEN_KHAI.md` covers database upgrades, production and release builds.
- `SKILL.md`: the original MVP spec. Its layering rules still apply, but it predates the security work: QR content, cancellation, the ADMIN role and the schema have all changed. Where it conflicts with the code, follow the code.

## Rules that hold across the codebase

- **API compatibility:** do not change existing URLs, methods, field names or `errorCode` values; only add. Errors are always `{success, errorCode, message, timestamp}`, raised as `AppException(ErrorCode.X)` and rendered by `GlobalExceptionHandler`. The app branches on `errorCode`, never on `message`.
- **Schema changes touch three places:** the entity, `backend/schema.sql` (new installs) and an idempotent `backend/db/upgrade-phase<N>.sql` (existing databases). `dev` uses `ddl-auto=update` and will hide a missing script; `prod` uses `validate` and refuses to start.
- **Never hard-delete business data.** Cancelling is a status change, and an event that has any booking cannot be deleted.
- **No native SQL or JdbcTemplate:** `SecurityAcceptanceTest` scans the sources and fails on either.
- **Flutter layering:** Screen → Riverpod provider → Repository → Dio. Screens do not call the network themselves.

## Backend architecture

**Authorization has two layers plus an ownership check.** `SecurityConfig` ends in `anyRequest().denyAll()`, so every new endpoint must be declared there, and role-restricted ones also carry `@PreAuthorize`; `SecurityAcceptanceTest` checks that all `/api` endpoints reject anonymous callers. Per-event access goes through `EventAccessService` only: an organizer may operate just the events with a row in `event_staff`.

**Sessions.** JWTs are stateless but revocable: each carries the user's `token_version` and a fingerprint of the password hash, checked on every request. `password`, `is_active` and `token_version` on `User` are `updatable=false`, so setting them and calling `save()` silently does nothing. Use the dedicated queries in `UserRepository`, which exist so that a stale `save()` cannot undo a lock or a password change.

**Ticket lifecycle.** Admission is decided in one place, `TicketGate.inspect`, used by both verify and check-in. The order of its checks matters: access, ticket belongs to the event, cancelled, QR signature and expiry, time window, already used. The invariants around it are concurrency-sensitive:
- `BookingService.book` takes a pessimistic lock on the event row to protect capacity. `UNIQUE(user_id, event_id)` means rebooking after a cancel reactivates the old booking with a new ticket code.
- Cancelling writes the booking while check-in writes the ticket, so `cancelTicket` force-increments the ticket's `@Version`. Without that, both could commit.
- Double check-in is blocked by ticket status, `@Version` and `UNIQUE(check_ins.ticket_id)`.
- Seat counts must filter on `BookingStatus.CONFIRMED`.

**Dynamic QR.** A ticket with a `qr_secret` is shown as `EQR1.<code>.<window>.<signature>`, an HMAC over a 30-second window. It is implemented twice and the two must stay identical: `QrTokenService` (Java) and `lib/features/tickets/domain/qr_payload.dart`. A shared test vector in both test suites guards this. Tickets without a secret still accept the plain code. New tickets get a secret only when `app.qr.issue-secrets=true` (env `QR_ISSUE_SECRETS`, default false), because older app versions cannot show the dynamic code.

**Audit log.** Call `AuditService.success` or `failure` from services. Successes are written after commit; failures are written immediately and survive a rollback. It never throws into business code.

**Uploads.** Event images are public under `/uploads/events/`. Check-in photos live outside the static tree and are served by `FileController` at `/api/files/checkins/` with an access check; the app must load them with `AuthNetworkImage`, not `Image.network`.

**Configuration.** Secrets come from `secrets.properties` or environment variables. `DB_*`, `JWT_SECRET` and the admin password are read literally, without `${}` expansion, through `LiteralPropertyReader`. `secrets.properties` is ISO-8859-1. `ProfileSafetyGuard` refuses `prod` combined with `dev` or `test`. `prod` listens on 127.0.0.1 only and expects a reverse proxy for TLS.

## App architecture

`main()` checks `AppConfig`, installs the dev CA (`core/network/tls/`, never in release), then restores the session by asking the server for the role before the first frame. `authStateProvider` drives the `go_router` redirects; the role kept in secure storage is for navigation only.

All requests go through `createDio` in `core/network/api_client.dart`. It attaches the token only to the API's own origin, does not follow redirects, and clears the session on a 401 only if the rejected token is still the current one.

## Tests

Backend integration tests extend `RegressionTestSupport`, which drives the real API through MockMvc and has helpers for login, creating events and booking. `TestDataSourceConfig` hard-wires H2, so tests never reach a real database whatever the environment variables say. The database is shared within a test context: use the unique-email helpers and do not assume empty tables.
