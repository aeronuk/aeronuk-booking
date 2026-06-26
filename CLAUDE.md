# aeronuk-booking — Claude Code guide

Part of **AeroNuk**. See `aeronuk-ops/README.md` for system-wide
architecture, ADRs, RabbitMQ topology, and event contracts.

## Settled decisions for this service

- **Spring Boot 3.5 / Java 21** — supersedes the briefing's "Spring Boot 3"
  pin, per explicit user request to use latest stable.
- **Booking code as PK** — `booking_code VARCHAR(8)` is the primary key and
  the public-facing PNR. The `X-Idempotency-Key` header value IS the
  booking code; clients call `GET /api/bookings/generate-code` first.
- **No `passengerId` in events** — removed; no passenger service exists yet.
- **Testcontainers, not a shared test DB** — `@ServiceConnection` on a
  `PostgreSQLContainer`. RabbitMQ is `@MockBean` in tests with listener
  `auto-startup: false` in `src/test/resources/application.yml`.
- **Flyway migrations auto-run** — no entrypoint script; Spring Boot handles
  migration on startup via `spring-boot-starter-flyway`.
