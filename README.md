# aeronuk-booking

Booking service for the AeroNuk platform. Accepts flight bookings, persists
them in PostgreSQL, and publishes `booking.created` events to RabbitMQ.
Updates booking status when `payment.processed` events arrive.

## Stack

Java 21 · Spring Boot 3.5 · PostgreSQL 16 · Flyway · Spring AMQP · Maven

## Endpoints

| Method | Path | Description |
|--------|------|-------------|
| `GET` | `/api/bookings/generate-code` | Get a booking code (PNR) to use as idempotency key |
| `POST` | `/api/bookings` | Create a booking (`X-Idempotency-Key` header required) |
| `GET` | `/api/bookings/{code}?lastName=` | Look up a booking by PNR + passenger last name |
| `GET` | `/health` | Health check |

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
