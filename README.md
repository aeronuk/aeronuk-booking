# aeronuk-booking

Booking service for the AeroNuk platform. Accepts flight bookings, persists
them in PostgreSQL, and publishes `booking.created` events to RabbitMQ.
Updates booking status when `payment.processed` events arrive.

## Stack

Java 21 · Spring Boot 3.5 · PostgreSQL 16 · Flyway · Spring AMQP · Maven

## Endpoints

### `GET /api/bookings/generate-code`

Generates and returns a unique 8-character booking code (PNR). Stateless — nothing is persisted. The client uses this code as the `X-Idempotency-Key` header on the subsequent `POST /api/bookings`.

```bash
curl http://localhost:8080/api/bookings/generate-code
```

```json
{ "bookingCode": "AX3KF7AB" }
```

### `POST /api/bookings`

Creates a booking. Requires the `X-Idempotency-Key` header set to a code obtained from `generate-code`. On a duplicate key (retry), returns the existing booking with `200` — no duplicate event is published.

```bash
curl -X POST http://localhost:8080/api/bookings \
  -H "Content-Type: application/json" \
  -H "X-Idempotency-Key: AX3KF7AB" \
  -d '{
    "flightId": "019748c2-1234-7abc-8def-000000000001",
    "seatNumber": "12A",
    "totalAmount": "299.99",
    "currency": "USD",
    "passenger": {
      "firstName": "John",
      "lastName": "Doe",
      "email": "john@example.com",
      "phone": "+1-555-0100"
    }
  }'
```

Returns `201 Created` (first call) or `200 OK` (duplicate key — same body):

```json
{
  "bookingCode": "AX3KF7AB",
  "flightId": "019748c2-1234-7abc-8def-000000000001",
  "seatNumber": "12A",
  "status": "PENDING",
  "totalAmount": 299.99,
  "currency": "USD",
  "passenger": {
    "firstName": "John",
    "lastName": "Doe",
    "email": "john@example.com",
    "phone": "+1-555-0100"
  },
  "createdAt": "2026-06-25T21:00:00Z"
}
```

Returns `400` if `X-Idempotency-Key` is missing or a required field is blank.

### `GET /api/bookings/{code}?lastName=`

Looks up a booking by PNR + passenger last name — the standard airline retrieval pattern. Returns `404` if the code doesn't exist or if the last name doesn't match (no information leak about which check failed). Returns `400` if `lastName` is omitted.

```bash
curl "http://localhost:8080/api/bookings/AX3KF7AB?lastName=Doe"
```

Returns `200 OK` with the same body shape as `POST`, reflecting the current `status` (`PENDING`, `CONFIRMED`, or `PAYMENT_FAILED`). Returns `404` with `{"error": "Booking not found"}` on mismatch.

### `GET /health`

```bash
curl http://localhost:8080/health
```

```json
{ "status": "ok" }
```

## Running with Docker

```bash
docker compose up --build
```

Flyway migrations run automatically at startup.

## Running tests

```bash
mvn test
```

Testcontainers spins up a real `postgres:16-alpine` container. Docker must be
running. RabbitMQ is mocked — no broker needed for tests.

## Environment variables

See `.env.example`. When running standalone, set `RABBITMQ_HOST` to point at
a running broker; Spring AMQP retries on startup if the broker is unavailable.

## Event contracts

**Publishes** `booking.created` to exchange `aeronuk.bookings`:

```json
{
  "eventId": "uuid",
  "bookingId": "AX3KF7AB",
  "flightId": "uuid",
  "seatNumber": "12A",
  "totalAmount": 299.99,
  "currency": "USD",
  "occurredAt": "2024-01-15T10:30:00Z"
}
```

**Consumes** `payment.processed` from queue `booking.payment-processed`:

```json
{
  "eventId": "uuid",
  "paymentId": "uuid",
  "bookingId": "AX3KF7AB",
  "amount": 299.99,
  "currency": "USD",
  "status": "SUCCESS | FAILED",
  "occurredAt": "2024-01-15T10:31:00Z"
}
```
