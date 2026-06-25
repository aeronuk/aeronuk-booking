# aeronuk-booking Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Replace the throwaway plain-Java HTTP stub with a real Spring Boot 3 service that persists bookings in PostgreSQL, publishes `booking.created` to RabbitMQ, and updates booking status when `payment.processed` arrives.

**Architecture:** A single Spring Boot web application with one JPA entity (`Booking`), Spring Data JPA repository, two REST controllers, one RabbitMQ publisher, and one RabbitMQ listener. Flyway runs migrations at startup. Testcontainers provides a real PostgreSQL container for all integration tests; RabbitMQ is mocked (`@MockBean RabbitTemplate`) in tests, with the listener disabled (`auto-startup: false`).

**Tech Stack:** Java 21, Spring Boot 3.5, Maven, Spring Data JPA + Hibernate, Flyway 10, Spring AMQP, PostgreSQL 16, Testcontainers, JUnit 5

## Global Constraints

- Java 21 (LTS); Spring Boot 3.5.0 (latest stable 3.x — update to the actual latest if higher is available)
- Maven build tool; `pom.xml` at repo root
- Root package: `com.aeronuk.booking`
- PostgreSQL 16 (`postgres:16-alpine`) everywhere — docker-compose, Testcontainers
- Docker: build stage `eclipse-temurin:21-jdk-alpine`, run stage `eclipse-temurin:21-jre-alpine`
- Booking code: exactly 8 uppercase alphanumeric chars from alphabet `ABCDEFGHJKLMNPQRSTUVWXYZ23456789` (no O/0, I/1)
- RabbitMQ exchange: `aeronuk.bookings`, routing key: `booking.created`
- RabbitMQ queue for consuming: `booking.payment-processed`, bound to exchange `aeronuk.payments` with routing key `payment.processed`
- Every commit must NOT include a `Co-Authored-By` trailer

---

## File Map

**Created:**
- `pom.xml`
- `src/main/java/com/aeronuk/booking/AeronukBookingApplication.java`
- `src/main/java/com/aeronuk/booking/controller/HealthController.java`
- `src/main/java/com/aeronuk/booking/controller/BookingController.java`
- `src/main/java/com/aeronuk/booking/domain/Booking.java`
- `src/main/java/com/aeronuk/booking/domain/BookingStatus.java`
- `src/main/java/com/aeronuk/booking/domain/Money.java`
- `src/main/java/com/aeronuk/booking/domain/Passenger.java`
- `src/main/java/com/aeronuk/booking/dto/BookingRequest.java`
- `src/main/java/com/aeronuk/booking/dto/BookingResponse.java`
- `src/main/java/com/aeronuk/booking/dto/GenerateCodeResponse.java`
- `src/main/java/com/aeronuk/booking/dto/PassengerRequest.java`
- `src/main/java/com/aeronuk/booking/dto/PassengerResponse.java`
- `src/main/java/com/aeronuk/booking/exception/BookingNotFoundException.java`
- `src/main/java/com/aeronuk/booking/exception/GlobalExceptionHandler.java`
- `src/main/java/com/aeronuk/booking/messaging/BookingCreatedEvent.java`
- `src/main/java/com/aeronuk/booking/messaging/BookingEventPublisher.java`
- `src/main/java/com/aeronuk/booking/messaging/PaymentEventConsumer.java`
- `src/main/java/com/aeronuk/booking/messaging/PaymentProcessedEvent.java`
- `src/main/java/com/aeronuk/booking/messaging/RabbitMQConfig.java`
- `src/main/java/com/aeronuk/booking/repository/BookingRepository.java`
- `src/main/java/com/aeronuk/booking/service/BookingCodeGenerator.java`
- `src/main/java/com/aeronuk/booking/service/BookingService.java`
- `src/main/resources/application.yml`
- `src/main/resources/db/migration/V1__create_booking_table.sql`
- `src/test/java/com/aeronuk/booking/AbstractIntegrationTest.java`
- `src/test/java/com/aeronuk/booking/BookingCodeGeneratorTest.java`
- `src/test/java/com/aeronuk/booking/BookingControllerTest.java`
- `src/test/java/com/aeronuk/booking/PaymentEventConsumerTest.java`
- `src/test/resources/application.yml`
- `.env.example`
- `README.md`
- `CLAUDE.md`

**Modified:**
- `Dockerfile` — replace throwaway javac build with multi-stage Maven build
- `docker-compose.yml` — update image, add RABBITMQ env vars, add DB healthcheck
- `../../aeronuk-ops/rabbitmq/definitions.json` — add `booking.payment-processed` queue + binding
- `../../aeronuk-ops/README.md` — update service responsibilities table and `booking.created` event contract

---

## Task 1: Spring Boot scaffolding + `GET /health`

**Files:**
- Create: `pom.xml`
- Create: `src/main/java/com/aeronuk/booking/AeronukBookingApplication.java`
- Create: `src/main/resources/application.yml`
- Create: `src/main/resources/db/migration/V1__create_booking_table.sql`
- Create: `src/main/java/com/aeronuk/booking/controller/HealthController.java`
- Create: `src/test/java/com/aeronuk/booking/AbstractIntegrationTest.java`
- Create: `src/test/resources/application.yml`
- Create: `src/test/java/com/aeronuk/booking/BookingControllerTest.java` (health test only)
- Create: `.gitignore`

**Interfaces:**
- Produces: `GET /health` → `{"status":"ok"}` (used by docker healthcheck and later tests)
- Produces: Testcontainers base class `AbstractIntegrationTest` (extended by all later test classes)
- Produces: Flyway migration `V1__create_booking_table.sql` (schema used by Tasks 2–6)

- [ ] **Step 1: Delete the old stub source file**

The throwaway `src/Main.java` is replaced entirely. Remove it:

```bash
rm src/Main.java
```

- [ ] **Step 2: Create `pom.xml`**

```xml
<?xml version="1.0" encoding="UTF-8"?>
<project xmlns="http://maven.apache.org/POM/4.0.0"
         xmlns:xsi="http://www.w3.org/2001/XMLSchema-instance"
         xsi:schemaLocation="http://maven.apache.org/POM/4.0.0 https://maven.apache.org/xsd/maven-4.0.0.xsd">
    <modelVersion>4.0.0</modelVersion>
    <parent>
        <groupId>org.springframework.boot</groupId>
        <artifactId>spring-boot-starter-parent</artifactId>
        <version>3.5.0</version>
        <relativePath/>
    </parent>
    <groupId>com.aeronuk</groupId>
    <artifactId>aeronuk-booking</artifactId>
    <version>0.0.1-SNAPSHOT</version>
    <name>aeronuk-booking</name>
    <properties>
        <java.version>21</java.version>
    </properties>
    <dependencies>
        <dependency>
            <groupId>org.springframework.boot</groupId>
            <artifactId>spring-boot-starter-web</artifactId>
        </dependency>
        <dependency>
            <groupId>org.springframework.boot</groupId>
            <artifactId>spring-boot-starter-data-jpa</artifactId>
        </dependency>
        <dependency>
            <groupId>org.springframework.boot</groupId>
            <artifactId>spring-boot-starter-amqp</artifactId>
        </dependency>
        <dependency>
            <groupId>org.springframework.boot</groupId>
            <artifactId>spring-boot-starter-validation</artifactId>
        </dependency>
        <dependency>
            <groupId>org.flywaydb</groupId>
            <artifactId>flyway-core</artifactId>
        </dependency>
        <dependency>
            <groupId>org.flywaydb</groupId>
            <artifactId>flyway-database-postgresql</artifactId>
        </dependency>
        <dependency>
            <groupId>org.postgresql</groupId>
            <artifactId>postgresql</artifactId>
            <scope>runtime</scope>
        </dependency>
        <dependency>
            <groupId>org.springframework.boot</groupId>
            <artifactId>spring-boot-starter-test</artifactId>
            <scope>test</scope>
        </dependency>
        <dependency>
            <groupId>org.springframework.boot</groupId>
            <artifactId>spring-boot-testcontainers</artifactId>
            <scope>test</scope>
        </dependency>
        <dependency>
            <groupId>org.testcontainers</groupId>
            <artifactId>postgresql</artifactId>
            <scope>test</scope>
        </dependency>
        <dependency>
            <groupId>org.testcontainers</groupId>
            <artifactId>junit-jupiter</artifactId>
            <scope>test</scope>
        </dependency>
    </dependencies>
    <build>
        <plugins>
            <plugin>
                <groupId>org.springframework.boot</groupId>
                <artifactId>spring-boot-maven-plugin</artifactId>
            </plugin>
        </plugins>
    </build>
</project>
```

- [ ] **Step 3: Create `src/main/java/com/aeronuk/booking/AeronukBookingApplication.java`**

```java
package com.aeronuk.booking;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

@SpringBootApplication
public class AeronukBookingApplication {
    public static void main(String[] args) {
        SpringApplication.run(AeronukBookingApplication.class, args);
    }
}
```

- [ ] **Step 4: Create `src/main/resources/application.yml`**

```yaml
spring:
  datasource:
    url: jdbc:postgresql://${DB_HOST:localhost}:${DB_PORT:5432}/${DB_NAME:booking}
    username: ${DB_USER:aeronuk}
    password: ${DB_PASSWORD:aeronuk}
  jpa:
    hibernate:
      ddl-auto: validate
    open-in-view: false
  flyway:
    enabled: true
  rabbitmq:
    host: ${RABBITMQ_HOST:localhost}
    port: ${RABBITMQ_PORT:5672}
    username: ${RABBITMQ_USER:aeronuk}
    password: ${RABBITMQ_PASSWORD:aeronuk}

server:
  port: 8080
```

- [ ] **Step 5: Create `src/main/resources/db/migration/V1__create_booking_table.sql`**

```sql
CREATE TABLE booking (
    booking_code         VARCHAR(8)     PRIMARY KEY,
    flight_id            UUID           NOT NULL,
    seat_number          VARCHAR(4)     NOT NULL,
    status               VARCHAR(20)    NOT NULL DEFAULT 'PENDING',
    total_amount         DECIMAL(10, 2) NOT NULL,
    currency             CHAR(3)        NOT NULL,
    passenger_first_name VARCHAR(255)   NOT NULL,
    passenger_last_name  VARCHAR(255)   NOT NULL,
    passenger_email      VARCHAR(255)   NOT NULL,
    passenger_phone      VARCHAR(50),
    created_at           TIMESTAMPTZ    NOT NULL DEFAULT now()
);
```

- [ ] **Step 6: Create `src/main/java/com/aeronuk/booking/controller/HealthController.java`**

```java
package com.aeronuk.booking.controller;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;
import java.util.Map;

@RestController
public class HealthController {
    @GetMapping("/health")
    public Map<String, String> health() {
        return Map.of("status", "ok");
    }
}
```

- [ ] **Step 7: Create `src/test/resources/application.yml`**

Prevents the RabbitMQ listener container from trying to connect to a broker during tests. All test classes inherit this automatically.

```yaml
spring:
  rabbitmq:
    listener:
      simple:
        auto-startup: false
```

- [ ] **Step 8: Create `src/test/java/com/aeronuk/booking/AbstractIntegrationTest.java`**

```java
package com.aeronuk.booking;

import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@Testcontainers
abstract class AbstractIntegrationTest {

    @Container
    @ServiceConnection
    static PostgreSQLContainer<?> postgres =
        new PostgreSQLContainer<>("postgres:16-alpine");

    @MockBean
    RabbitTemplate rabbitTemplate;

    @Autowired
    TestRestTemplate restTemplate;
}
```

- [ ] **Step 9: Write the failing test**

Create `src/test/java/com/aeronuk/booking/BookingControllerTest.java`:

```java
package com.aeronuk.booking;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import static org.assertj.core.api.Assertions.assertThat;

class BookingControllerTest extends AbstractIntegrationTest {

    @Test
    void healthReturnsOk() {
        var response = restTemplate.getForEntity("/health", String.class);
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(response.getBody()).isEqualTo("{\"status\":\"ok\"}");
    }
}
```

- [ ] **Step 10: Run the test to verify it fails (compilation error expected)**

```bash
cd /Users/yourwebmaker/Code/aeronuk/aeronuk-booking
mvn test -pl . -Dtest=BookingControllerTest#healthReturnsOk -q 2>&1 | tail -20
```

Expected: compilation error or test failure — the project doesn't have all classes yet.

- [ ] **Step 11: Verify the test passes**

```bash
mvn test -Dtest=BookingControllerTest#healthReturnsOk 2>&1 | tail -20
```

Expected: `BUILD SUCCESS`, `Tests run: 1, Failures: 0, Errors: 0`.

- [ ] **Step 12: Create `.gitignore`**

```
### Maven ###
target/
!.mvn/wrapper/maven-wrapper.jar

### Spring Boot ###
*.jar
!.mvn/**

### IDE ###
.idea/
*.iml
.vscode/
*.class

### Environment ###
.env
.DS_Store

### Worktrees ###
/.worktrees/
```

- [ ] **Step 13: Commit**

```bash
git add pom.xml \
  src/main/java/com/aeronuk/booking/AeronukBookingApplication.java \
  src/main/java/com/aeronuk/booking/controller/HealthController.java \
  src/main/resources/application.yml \
  src/main/resources/db/migration/V1__create_booking_table.sql \
  src/test/java/com/aeronuk/booking/AbstractIntegrationTest.java \
  src/test/java/com/aeronuk/booking/BookingControllerTest.java \
  src/test/resources/application.yml \
  .gitignore
git commit -m "feat: Spring Boot scaffolding with health endpoint and Flyway migration"
```

---

## Task 2: `Booking` entity, repository, `BookingCodeGenerator`, `GET /api/bookings/generate-code`

**Files:**
- Create: `src/main/java/com/aeronuk/booking/domain/BookingStatus.java`
- Create: `src/main/java/com/aeronuk/booking/domain/Money.java`
- Create: `src/main/java/com/aeronuk/booking/domain/Passenger.java`
- Create: `src/main/java/com/aeronuk/booking/domain/Booking.java`
- Create: `src/main/java/com/aeronuk/booking/repository/BookingRepository.java`
- Create: `src/main/java/com/aeronuk/booking/service/BookingCodeGenerator.java`
- Create: `src/main/java/com/aeronuk/booking/dto/GenerateCodeResponse.java`
- Create: `src/main/java/com/aeronuk/booking/controller/BookingController.java`
- Create: `src/test/java/com/aeronuk/booking/BookingCodeGeneratorTest.java`
- Modify: `src/test/java/com/aeronuk/booking/BookingControllerTest.java` (add generate-code test)

**Interfaces:**
- Produces: `BookingStatus` enum with values `PENDING`, `CONFIRMED`, `PAYMENT_FAILED` (used by Tasks 3, 6)
- Produces: `Money(BigDecimal amount, String currency)` — `@Embeddable` VO; getters `getAmount()`, `getCurrency()` (used by Tasks 3, 6)
- Produces: `Passenger(String firstName, String lastName, String email, String phone)` — `@Embeddable` VO; getters `getFirstName()`, `getLastName()`, `getEmail()`, `getPhone()` (used by Tasks 3, 5, 6)
- Produces: `Booking(String bookingCode, UUID flightId, String seatNumber, Money price, Passenger passenger)` constructor (used by Tasks 3, 5, 6)
- Produces: `booking.getPrice(): Money`, `booking.getPassenger(): Passenger` accessors (used by Tasks 3, 5)
- Produces: `BookingRepository extends JpaRepository<Booking, String>` (used by Tasks 3–6)
- Produces: `BookingCodeGenerator.generate(): String` — 8-char code (used by Task 3)
- Produces: `GET /api/bookings/generate-code` → `{"bookingCode":"AX3KF7AB"}` (used by client)

- [ ] **Step 1: Create `BookingStatus.java`**

```java
package com.aeronuk.booking.domain;

public enum BookingStatus {
    PENDING, CONFIRMED, PAYMENT_FAILED
}
```

- [ ] **Step 2: Create `Money.java`**

JPA `@Embeddable` value object. Column names are declared here so no `@AttributeOverrides` are needed on the embedding side.

```java
package com.aeronuk.booking.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import java.math.BigDecimal;

@Embeddable
public class Money {

    @Column(name = "total_amount", precision = 10, scale = 2, nullable = false)
    private BigDecimal amount;

    @Column(name = "currency", length = 3, nullable = false)
    private String currency;

    protected Money() {}

    public Money(BigDecimal amount, String currency) {
        this.amount = amount;
        this.currency = currency;
    }

    public BigDecimal getAmount() { return amount; }
    public String getCurrency() { return currency; }
}
```

- [ ] **Step 3: Create `Passenger.java`**

```java
package com.aeronuk.booking.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;

@Embeddable
public class Passenger {

    @Column(name = "passenger_first_name", nullable = false)
    private String firstName;

    @Column(name = "passenger_last_name", nullable = false)
    private String lastName;

    @Column(name = "passenger_email", nullable = false)
    private String email;

    @Column(name = "passenger_phone")
    private String phone;

    protected Passenger() {}

    public Passenger(String firstName, String lastName, String email, String phone) {
        this.firstName = firstName;
        this.lastName = lastName;
        this.email = email;
        this.phone = phone;
    }

    public String getFirstName() { return firstName; }
    public String getLastName() { return lastName; }
    public String getEmail() { return email; }
    public String getPhone() { return phone; }
}
```

- [ ] **Step 4: Create `Booking.java`**

Constructor now takes 5 parameters instead of 9 — `Money` and `Passenger` cluster the related fields. The DB schema is unchanged; column names live in the embeddable classes.

```java
package com.aeronuk.booking.domain;

import jakarta.persistence.*;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.UUID;

@Entity
@Table(name = "booking")
public class Booking {

    @Id
    @Column(name = "booking_code", length = 8)
    private String bookingCode;

    @Column(name = "flight_id", nullable = false, columnDefinition = "uuid")
    private UUID flightId;

    @Column(name = "seat_number", length = 4, nullable = false)
    private String seatNumber;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", length = 20, nullable = false)
    private BookingStatus status;

    @Embedded
    private Money price;

    @Embedded
    private Passenger passenger;

    @Column(name = "created_at", nullable = false, updatable = false)
    private OffsetDateTime createdAt;

    protected Booking() {}

    public Booking(String bookingCode, UUID flightId, String seatNumber,
                   Money price, Passenger passenger) {
        this.bookingCode = bookingCode;
        this.flightId = flightId;
        this.seatNumber = seatNumber;
        this.status = BookingStatus.PENDING;
        this.price = price;
        this.passenger = passenger;
        this.createdAt = OffsetDateTime.now(ZoneOffset.UTC);
    }

    public String getBookingCode() { return bookingCode; }
    public UUID getFlightId() { return flightId; }
    public String getSeatNumber() { return seatNumber; }
    public BookingStatus getStatus() { return status; }
    public Money getPrice() { return price; }
    public Passenger getPassenger() { return passenger; }
    public OffsetDateTime getCreatedAt() { return createdAt; }

    public void setStatus(BookingStatus status) { this.status = status; }
}
```

- [ ] **Step 5: Create `BookingRepository.java`**

```java
package com.aeronuk.booking.repository;

import com.aeronuk.booking.domain.Booking;
import org.springframework.data.jpa.repository.JpaRepository;

public interface BookingRepository extends JpaRepository<Booking, String> {}
```

- [ ] **Step 6: Create `BookingCodeGenerator.java`**

```java
package com.aeronuk.booking.service;

import org.springframework.stereotype.Component;
import java.security.SecureRandom;

@Component
public class BookingCodeGenerator {

    private static final String ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789";
    private static final int CODE_LENGTH = 8;
    private static final SecureRandom RANDOM = new SecureRandom();

    public String generate() {
        StringBuilder sb = new StringBuilder(CODE_LENGTH);
        for (int i = 0; i < CODE_LENGTH; i++) {
            sb.append(ALPHABET.charAt(RANDOM.nextInt(ALPHABET.length())));
        }
        return sb.toString();
    }
}
```

- [ ] **Step 7: Create `GenerateCodeResponse.java`**

```java
package com.aeronuk.booking.dto;

public record GenerateCodeResponse(String bookingCode) {}
```

- [ ] **Step 8: Create `BookingController.java`** (generate-code endpoint only; POST and GET will be added in Tasks 3 and 5)

```java
package com.aeronuk.booking.controller;

import com.aeronuk.booking.dto.GenerateCodeResponse;
import com.aeronuk.booking.service.BookingCodeGenerator;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/bookings")
public class BookingController {

    private final BookingCodeGenerator codeGenerator;

    public BookingController(BookingCodeGenerator codeGenerator) {
        this.codeGenerator = codeGenerator;
    }

    @GetMapping("/generate-code")
    public GenerateCodeResponse generateCode() {
        return new GenerateCodeResponse(codeGenerator.generate());
    }
}
```

- [ ] **Step 9: Write failing unit tests for `BookingCodeGenerator`**

Create `src/test/java/com/aeronuk/booking/BookingCodeGeneratorTest.java`:

```java
package com.aeronuk.booking;

import com.aeronuk.booking.service.BookingCodeGenerator;
import org.junit.jupiter.api.Test;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import static org.assertj.core.api.Assertions.assertThat;

class BookingCodeGeneratorTest {

    private static final String EXPECTED_ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789";
    private final BookingCodeGenerator generator = new BookingCodeGenerator();

    @Test
    void generatesEightCharCode() {
        assertThat(generator.generate()).hasSize(8);
    }

    @Test
    void usesOnlyAllowedAlphabet() {
        Set<Character> allowed = EXPECTED_ALPHABET.chars()
            .mapToObj(c -> (char) c)
            .collect(Collectors.toSet());
        for (int i = 0; i < 200; i++) {
            String code = generator.generate();
            for (char c : code.toCharArray()) {
                assertThat(allowed).contains(c);
            }
        }
    }

    @Test
    void generatesUniqueCodesAtScale() {
        Set<String> codes = IntStream.range(0, 1000)
            .mapToObj(_ -> generator.generate())
            .collect(Collectors.toSet());
        assertThat(codes).hasSizeGreaterThan(990);
    }
}
```

- [ ] **Step 10: Run unit tests to verify they fail**

```bash
mvn test -Dtest=BookingCodeGeneratorTest -q 2>&1 | tail -10
```

Expected: FAIL — `BookingCodeGenerator` class not found (if running before Step 4) or all pass if you ran steps in order. If the generator is already created, expect PASS.

- [ ] **Step 11: Add generate-code endpoint test to `BookingControllerTest.java`**

Add this test to the existing `BookingControllerTest` class (after the `healthReturnsOk` test):

```java
@Test
void generateCodeReturnsEightCharCode() {
    var response = restTemplate.getForEntity("/api/bookings/generate-code", GenerateCodeResponse.class);
    assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
    assertThat(response.getBody()).isNotNull();
    assertThat(response.getBody().bookingCode()).hasSize(8);
    assertThat(response.getBody().bookingCode())
        .matches("[ABCDEFGHJKLMNPQRSTUVWXYZ23456789]{8}");
}
```

Add import at top of `BookingControllerTest.java`:
```java
import com.aeronuk.booking.dto.GenerateCodeResponse;
```

- [ ] **Step 12: Run all tests**

```bash
mvn test -Dtest="BookingCodeGeneratorTest,BookingControllerTest" 2>&1 | tail -20
```

Expected: `Tests run: 4, Failures: 0, Errors: 0` (3 unit + 1 controller test + existing health test = 4 total across both classes, wait: health=1, generate-code=1 in controller; code generator=3 unit = 5 total).

Actually expected: `Tests run: 5, Failures: 0, Errors: 0`.

- [ ] **Step 13: Commit**

```bash
git add \
  src/main/java/com/aeronuk/booking/domain/BookingStatus.java \
  src/main/java/com/aeronuk/booking/domain/Money.java \
  src/main/java/com/aeronuk/booking/domain/Passenger.java \
  src/main/java/com/aeronuk/booking/domain/Booking.java \
  src/main/java/com/aeronuk/booking/repository/BookingRepository.java \
  src/main/java/com/aeronuk/booking/service/BookingCodeGenerator.java \
  src/main/java/com/aeronuk/booking/dto/GenerateCodeResponse.java \
  src/main/java/com/aeronuk/booking/controller/BookingController.java \
  src/test/java/com/aeronuk/booking/BookingCodeGeneratorTest.java \
  src/test/java/com/aeronuk/booking/BookingControllerTest.java
git commit -m "feat: booking entity, repository, code generator and generate-code endpoint"
```

---

## Task 3: `POST /api/bookings` — happy path

**Files:**
- Create: `src/main/java/com/aeronuk/booking/dto/PassengerRequest.java`
- Create: `src/main/java/com/aeronuk/booking/dto/PassengerResponse.java`
- Create: `src/main/java/com/aeronuk/booking/dto/BookingRequest.java`
- Create: `src/main/java/com/aeronuk/booking/dto/BookingResponse.java`
- Create: `src/main/java/com/aeronuk/booking/service/BookingService.java`
- Create: `src/main/java/com/aeronuk/booking/messaging/BookingCreatedEvent.java`
- Create: `src/main/java/com/aeronuk/booking/messaging/BookingEventPublisher.java`
- Create: `src/main/java/com/aeronuk/booking/messaging/RabbitMQConfig.java`
- Create: `src/main/java/com/aeronuk/booking/exception/GlobalExceptionHandler.java`
- Modify: `src/main/java/com/aeronuk/booking/controller/BookingController.java` (add POST endpoint)
- Modify: `src/test/java/com/aeronuk/booking/BookingControllerTest.java` (add POST happy-path test)

**Interfaces:**
- Consumes: `Booking(String bookingCode, UUID flightId, String seatNumber, Money price, Passenger passenger)` constructor from Task 2
- Consumes: `Money(BigDecimal amount, String currency)` and `Passenger(String firstName, String lastName, String email, String phone)` from Task 2
- Consumes: `BookingRepository extends JpaRepository<Booking, String>` from Task 2
- Consumes: `BookingCodeGenerator` (not used in this task — code comes from the client via header)
- Produces: `BookingService.createBooking(String bookingCode, BookingRequest request): BookingResponse` (used by Task 4)
- Produces: `BookingService.toResponse(Booking booking): BookingResponse` (used by Tasks 4, 5)
- Produces: `BookingService.findByCode(String bookingCode): Optional<BookingResponse>` (used by Task 4)

- [ ] **Step 1: Create `PassengerRequest.java`**

```java
package com.aeronuk.booking.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;

public record PassengerRequest(
    @NotBlank String firstName,
    @NotBlank String lastName,
    @NotBlank @Email String email,
    String phone
) {}
```

- [ ] **Step 2: Create `PassengerResponse.java`**

```java
package com.aeronuk.booking.dto;

public record PassengerResponse(
    String firstName,
    String lastName,
    String email,
    String phone
) {}
```

- [ ] **Step 3: Create `BookingRequest.java`**

```java
package com.aeronuk.booking.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;

public record BookingRequest(
    @NotBlank String flightId,
    @NotBlank String seatNumber,
    @NotNull @Positive BigDecimal totalAmount,
    @NotBlank @Size(min = 3, max = 3) String currency,
    @NotNull @Valid PassengerRequest passenger
) {}
```

- [ ] **Step 4: Create `BookingResponse.java`**

```java
package com.aeronuk.booking.dto;

import java.math.BigDecimal;

public record BookingResponse(
    String bookingCode,
    String flightId,
    String seatNumber,
    String status,
    BigDecimal totalAmount,
    String currency,
    PassengerResponse passenger,
    String createdAt
) {}
```

- [ ] **Step 5: Create `BookingCreatedEvent.java`**

```java
package com.aeronuk.booking.messaging;

import java.math.BigDecimal;

public record BookingCreatedEvent(
    String eventId,
    String bookingId,
    String flightId,
    String seatNumber,
    BigDecimal totalAmount,
    String currency,
    String occurredAt
) {}
```

- [ ] **Step 6: Create `RabbitMQConfig.java`**

```java
package com.aeronuk.booking.messaging;

import org.springframework.amqp.rabbit.config.SimpleRabbitListenerContainerFactory;
import org.springframework.amqp.rabbit.connection.ConnectionFactory;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.amqp.support.converter.Jackson2JsonMessageConverter;
import org.springframework.amqp.support.converter.MessageConverter;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class RabbitMQConfig {

    @Bean
    public MessageConverter jsonMessageConverter() {
        return new Jackson2JsonMessageConverter();
    }

    @Bean
    public RabbitTemplate rabbitTemplate(ConnectionFactory connectionFactory) {
        RabbitTemplate template = new RabbitTemplate(connectionFactory);
        template.setMessageConverter(jsonMessageConverter());
        return template;
    }

    @Bean
    public SimpleRabbitListenerContainerFactory rabbitListenerContainerFactory(
            ConnectionFactory connectionFactory) {
        SimpleRabbitListenerContainerFactory factory = new SimpleRabbitListenerContainerFactory();
        factory.setConnectionFactory(connectionFactory);
        factory.setMessageConverter(jsonMessageConverter());
        return factory;
    }
}
```

- [ ] **Step 7: Create `BookingEventPublisher.java`**

```java
package com.aeronuk.booking.messaging;

import com.aeronuk.booking.domain.Booking;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.stereotype.Component;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.UUID;

@Component
public class BookingEventPublisher {

    private static final String EXCHANGE = "aeronuk.bookings";
    private static final String ROUTING_KEY = "booking.created";

    private final RabbitTemplate rabbitTemplate;

    public BookingEventPublisher(RabbitTemplate rabbitTemplate) {
        this.rabbitTemplate = rabbitTemplate;
    }

    public void publishBookingCreated(Booking booking) {
        BookingCreatedEvent event = new BookingCreatedEvent(
            UUID.randomUUID().toString(),
            booking.getBookingCode(),
            booking.getFlightId().toString(),
            booking.getSeatNumber(),
            booking.getPrice().getAmount(),
            booking.getPrice().getCurrency(),
            OffsetDateTime.now(ZoneOffset.UTC).toString()
        );
        rabbitTemplate.convertAndSend(EXCHANGE, ROUTING_KEY, event);
    }
}
```

- [ ] **Step 8: Create `BookingService.java`**

```java
package com.aeronuk.booking.service;

import com.aeronuk.booking.domain.Booking;
import com.aeronuk.booking.domain.Money;
import com.aeronuk.booking.domain.Passenger;
import com.aeronuk.booking.dto.BookingRequest;
import com.aeronuk.booking.dto.BookingResponse;
import com.aeronuk.booking.dto.PassengerResponse;
import com.aeronuk.booking.messaging.BookingEventPublisher;
import com.aeronuk.booking.repository.BookingRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.util.Optional;
import java.util.UUID;

@Service
public class BookingService {

    private final BookingRepository bookingRepository;
    private final BookingEventPublisher publisher;

    public BookingService(BookingRepository bookingRepository, BookingEventPublisher publisher) {
        this.bookingRepository = bookingRepository;
        this.publisher = publisher;
    }

    @Transactional
    public BookingResponse createBooking(String bookingCode, BookingRequest request) {
        Booking booking = new Booking(
            bookingCode,
            UUID.fromString(request.flightId()),
            request.seatNumber(),
            new Money(request.totalAmount(), request.currency()),
            new Passenger(
                request.passenger().firstName(),
                request.passenger().lastName(),
                request.passenger().email(),
                request.passenger().phone()
            )
        );
        booking = bookingRepository.save(booking);
        publisher.publishBookingCreated(booking);
        return toResponse(booking);
    }

    public Optional<BookingResponse> findByCode(String bookingCode) {
        return bookingRepository.findById(bookingCode).map(this::toResponse);
    }

    public BookingResponse toResponse(Booking booking) {
        return new BookingResponse(
            booking.getBookingCode(),
            booking.getFlightId().toString(),
            booking.getSeatNumber(),
            booking.getStatus().name(),
            booking.getPrice().getAmount(),
            booking.getPrice().getCurrency(),
            new PassengerResponse(
                booking.getPassenger().getFirstName(),
                booking.getPassenger().getLastName(),
                booking.getPassenger().getEmail(),
                booking.getPassenger().getPhone()
            ),
            booking.getCreatedAt().toString()
        );
    }
}
```

- [ ] **Step 9: Create `GlobalExceptionHandler.java`**

```java
package com.aeronuk.booking.exception;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingRequestHeaderException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import java.util.Map;
import java.util.stream.Collectors;

@RestControllerAdvice
public class GlobalExceptionHandler {

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<Map<String, String>> handleValidation(MethodArgumentNotValidException e) {
        String message = e.getBindingResult().getFieldErrors().stream()
            .map(err -> err.getField() + ": " + err.getDefaultMessage())
            .collect(Collectors.joining(", "));
        return ResponseEntity.badRequest().body(Map.of("error", message));
    }

    @ExceptionHandler(MissingRequestHeaderException.class)
    public ResponseEntity<Map<String, String>> handleMissingHeader(MissingRequestHeaderException e) {
        return ResponseEntity.badRequest().body(Map.of("error", e.getMessage()));
    }

    @ExceptionHandler(MissingServletRequestParameterException.class)
    public ResponseEntity<Map<String, String>> handleMissingParam(MissingServletRequestParameterException e) {
        return ResponseEntity.badRequest().body(Map.of("error", e.getMessage()));
    }

    @ExceptionHandler(IllegalArgumentException.class)
    public ResponseEntity<Map<String, String>> handleBadRequest(IllegalArgumentException e) {
        return ResponseEntity.badRequest().body(Map.of("error", e.getMessage()));
    }
}
```

- [ ] **Step 10: Add POST endpoint to `BookingController.java`**

Replace the entire `BookingController.java` with (the generate-code endpoint is preserved):

```java
package com.aeronuk.booking.controller;

import com.aeronuk.booking.dto.BookingRequest;
import com.aeronuk.booking.dto.BookingResponse;
import com.aeronuk.booking.dto.GenerateCodeResponse;
import com.aeronuk.booking.service.BookingCodeGenerator;
import com.aeronuk.booking.service.BookingService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/bookings")
public class BookingController {

    private final BookingCodeGenerator codeGenerator;
    private final BookingService bookingService;

    public BookingController(BookingCodeGenerator codeGenerator, BookingService bookingService) {
        this.codeGenerator = codeGenerator;
        this.bookingService = bookingService;
    }

    @GetMapping("/generate-code")
    public GenerateCodeResponse generateCode() {
        return new GenerateCodeResponse(codeGenerator.generate());
    }

    @PostMapping
    public ResponseEntity<BookingResponse> createBooking(
            @RequestHeader("X-Idempotency-Key") String bookingCode,
            @Valid @RequestBody BookingRequest request) {
        BookingResponse response = bookingService.createBooking(bookingCode, request);
        return ResponseEntity.status(HttpStatus.CREATED).body(response);
    }
}
```

Note: `@RequestHeader("X-Idempotency-Key")` with no `required = false` means Spring returns 400 automatically if the header is absent — handled by `MissingRequestHeaderException` in `GlobalExceptionHandler`.

- [ ] **Step 11: Write failing POST happy-path test**

Add to `BookingControllerTest.java`:

```java
import com.aeronuk.booking.dto.BookingRequest;
import com.aeronuk.booking.dto.BookingResponse;
import com.aeronuk.booking.dto.PassengerRequest;
import com.aeronuk.booking.repository.BookingRepository;
import com.aeronuk.booking.messaging.BookingCreatedEvent;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import java.math.BigDecimal;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.times;
```

Add to `BookingControllerTest` class body:

```java
@Autowired
private BookingRepository bookingRepository;

@BeforeEach
void cleanUp() {
    bookingRepository.deleteAll();
}

@Test
void createBookingReturns201AndPersists() {
    var request = new BookingRequest(
        "019748c2-1234-7abc-8def-000000000001",
        "12A",
        new BigDecimal("299.99"),
        "USD",
        new PassengerRequest("John", "Doe", "john@example.com", "+1-555-0100")
    );

    HttpHeaders headers = new HttpHeaders();
    headers.set("X-Idempotency-Key", "TESTCODE");
    headers.set("Content-Type", "application/json");

    var response = restTemplate.exchange(
        "/api/bookings",
        HttpMethod.POST,
        new HttpEntity<>(request, headers),
        BookingResponse.class
    );

    assertThat(response.getStatusCode()).isEqualTo(HttpStatus.CREATED);
    assertThat(response.getBody()).isNotNull();
    assertThat(response.getBody().bookingCode()).isEqualTo("TESTCODE");
    assertThat(response.getBody().status()).isEqualTo("PENDING");
    assertThat(response.getBody().passenger().lastName()).isEqualTo("Doe");

    assertThat(bookingRepository.findById("TESTCODE")).isPresent();

    verify(rabbitTemplate, times(1))
        .convertAndSend(eq("aeronuk.bookings"), eq("booking.created"), any(BookingCreatedEvent.class));
}
```

- [ ] **Step 12: Run the test to verify it fails**

```bash
mvn test -Dtest=BookingControllerTest#createBookingReturns201AndPersists 2>&1 | tail -20
```

Expected: FAIL — `BookingService`, `BookingEventPublisher`, etc. not yet wired (or missing classes).

- [ ] **Step 13: Run all tests to verify happy path passes**

```bash
mvn test -Dtest=BookingControllerTest 2>&1 | tail -20
```

Expected: `Tests run: 3, Failures: 0, Errors: 0`.

- [ ] **Step 14: Commit**

```bash
git add \
  src/main/java/com/aeronuk/booking/dto/ \
  src/main/java/com/aeronuk/booking/service/BookingService.java \
  src/main/java/com/aeronuk/booking/messaging/BookingCreatedEvent.java \
  src/main/java/com/aeronuk/booking/messaging/BookingEventPublisher.java \
  src/main/java/com/aeronuk/booking/messaging/RabbitMQConfig.java \
  src/main/java/com/aeronuk/booking/exception/GlobalExceptionHandler.java \
  src/main/java/com/aeronuk/booking/controller/BookingController.java \
  src/test/java/com/aeronuk/booking/BookingControllerTest.java
git commit -m "feat: POST /api/bookings happy path with event publishing"
```

---

## Task 4: `POST /api/bookings` — idempotency and validation errors

**Files:**
- Modify: `src/main/java/com/aeronuk/booking/controller/BookingController.java` (catch `DataIntegrityViolationException`)
- Modify: `src/test/java/com/aeronuk/booking/BookingControllerTest.java` (add 3 new tests)

**Interfaces:**
- Consumes: `BookingService.findByCode(String bookingCode): Optional<BookingResponse>` from Task 3
- Consumes: `BookingService.createBooking(String bookingCode, BookingRequest request): BookingResponse` from Task 3

- [ ] **Step 1: Write failing tests**

Add to `BookingControllerTest.java`:

```java
import org.springframework.dao.DataIntegrityViolationException;
```

Add test methods:

```java
@Test
void duplicateIdempotencyKeyReturns200WithExistingBooking() {
    var request = new BookingRequest(
        "019748c2-1234-7abc-8def-000000000001",
        "12A",
        new BigDecimal("299.99"),
        "USD",
        new PassengerRequest("John", "Doe", "john@example.com", null)
    );
    HttpHeaders headers = new HttpHeaders();
    headers.set("X-Idempotency-Key", "IDEMCODE");
    headers.set("Content-Type", "application/json");

    // First call — 201
    var first = restTemplate.exchange("/api/bookings", HttpMethod.POST,
        new HttpEntity<>(request, headers), BookingResponse.class);
    assertThat(first.getStatusCode()).isEqualTo(HttpStatus.CREATED);

    // Second call with same key — 200, same booking
    var second = restTemplate.exchange("/api/bookings", HttpMethod.POST,
        new HttpEntity<>(request, headers), BookingResponse.class);
    assertThat(second.getStatusCode()).isEqualTo(HttpStatus.OK);
    assertThat(second.getBody().bookingCode()).isEqualTo("IDEMCODE");

    // Event published only once
    verify(rabbitTemplate, times(1))
        .convertAndSend(eq("aeronuk.bookings"), eq("booking.created"), any(BookingCreatedEvent.class));
}

@Test
void missingIdempotencyHeaderReturns400() {
    var request = new BookingRequest(
        "019748c2-1234-7abc-8def-000000000001", "12A",
        new BigDecimal("299.99"), "USD",
        new PassengerRequest("John", "Doe", "john@example.com", null)
    );
    HttpHeaders headers = new HttpHeaders();
    headers.set("Content-Type", "application/json");

    var response = restTemplate.exchange("/api/bookings", HttpMethod.POST,
        new HttpEntity<>(request, headers), String.class);
    assertThat(response.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
}

@Test
void missingRequiredFieldsReturns400() {
    var request = new BookingRequest(
        "", // blank flightId — fails @NotBlank
        "12A", new BigDecimal("299.99"), "USD",
        new PassengerRequest("John", "Doe", "john@example.com", null)
    );
    HttpHeaders headers = new HttpHeaders();
    headers.set("X-Idempotency-Key", "ERRCODE1");
    headers.set("Content-Type", "application/json");

    var response = restTemplate.exchange("/api/bookings", HttpMethod.POST,
        new HttpEntity<>(request, headers), String.class);
    assertThat(response.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
}
```

- [ ] **Step 2: Run tests to see failures**

```bash
mvn test -Dtest="BookingControllerTest#duplicateIdempotencyKeyReturns200WithExistingBooking,BookingControllerTest#missingIdempotencyHeaderReturns400,BookingControllerTest#missingRequiredFieldsReturns400" 2>&1 | tail -20
```

Expected: `duplicateIdempotencyKeyReturns200WithExistingBooking` FAILS (returns 500 on duplicate PK), others may pass.

- [ ] **Step 3: Update `BookingController.java` to handle duplicate key**

Replace the `createBooking` method only (the rest of the file stays the same):

```java
import org.springframework.dao.DataIntegrityViolationException;

@PostMapping
public ResponseEntity<BookingResponse> createBooking(
        @RequestHeader("X-Idempotency-Key") String bookingCode,
        @Valid @RequestBody BookingRequest request) {
    try {
        BookingResponse response = bookingService.createBooking(bookingCode, request);
        return ResponseEntity.status(HttpStatus.CREATED).body(response);
    } catch (DataIntegrityViolationException e) {
        return bookingService.findByCode(bookingCode)
            .map(ResponseEntity::ok)
            .orElseThrow(() -> new IllegalStateException("Duplicate key but booking not found", e));
    }
}
```

- [ ] **Step 4: Run all controller tests**

```bash
mvn test -Dtest=BookingControllerTest 2>&1 | tail -20
```

Expected: `Tests run: 6, Failures: 0, Errors: 0`.

- [ ] **Step 5: Commit**

```bash
git add \
  src/main/java/com/aeronuk/booking/controller/BookingController.java \
  src/test/java/com/aeronuk/booking/BookingControllerTest.java
git commit -m "feat: POST /api/bookings idempotency and validation error handling"
```

---

## Task 5: `GET /api/bookings/{code}?lastName=`

**Files:**
- Create: `src/main/java/com/aeronuk/booking/exception/BookingNotFoundException.java`
- Modify: `src/main/java/com/aeronuk/booking/service/BookingService.java` (add `findByCodeAndLastName`)
- Modify: `src/main/java/com/aeronuk/booking/exception/GlobalExceptionHandler.java` (add 404 handler)
- Modify: `src/main/java/com/aeronuk/booking/controller/BookingController.java` (add GET `/{code}` endpoint)
- Modify: `src/test/java/com/aeronuk/booking/BookingControllerTest.java` (add 4 tests)

**Interfaces:**
- Consumes: `BookingService.toResponse(Booking)` from Task 3
- Consumes: `BookingRepository.findById(String): Optional<Booking>` from Task 2
- Produces: `GET /api/bookings/{code}?lastName=` — 200 / 400 / 404

- [ ] **Step 1: Create `BookingNotFoundException.java`**

```java
package com.aeronuk.booking.exception;

public class BookingNotFoundException extends RuntimeException {
    public BookingNotFoundException() {
        super("Booking not found");
    }
}
```

- [ ] **Step 2: Add 404 handler to `GlobalExceptionHandler.java`**

Add this method to the existing `GlobalExceptionHandler` class:

```java
import com.aeronuk.booking.exception.BookingNotFoundException;

@ExceptionHandler(BookingNotFoundException.class)
public ResponseEntity<Map<String, String>> handleNotFound(BookingNotFoundException e) {
    return ResponseEntity.status(HttpStatus.NOT_FOUND).body(Map.of("error", e.getMessage()));
}
```

- [ ] **Step 3: Add `findByCodeAndLastName` to `BookingService.java`**

Add this method to the existing `BookingService` class:

```java
import com.aeronuk.booking.exception.BookingNotFoundException;

public BookingResponse findByCodeAndLastName(String bookingCode, String lastName) {
    return bookingRepository.findById(bookingCode)
        .filter(b -> b.getPassenger().getLastName().equalsIgnoreCase(lastName))
        .map(this::toResponse)
        .orElseThrow(BookingNotFoundException::new);
}
```

- [ ] **Step 4: Add `GET /{code}` endpoint to `BookingController.java`**

Add this method to the existing `BookingController` class:

```java
@GetMapping("/{code}")
public BookingResponse getBooking(
        @PathVariable String code,
        @RequestParam String lastName) {
    return bookingService.findByCodeAndLastName(code, lastName);
}
```

Note: `@RequestParam String lastName` with no `required = false` means Spring returns 400 automatically if `lastName` is missing — handled by `MissingServletRequestParameterException` in `GlobalExceptionHandler`.

Note: Spring matches the explicit path `/generate-code` before the variable path `/{code}` at the same level, so `GET /api/bookings/generate-code` is never routed to this method.

- [ ] **Step 5: Write failing tests**

Add to `BookingControllerTest.java`:

```java
@Test
void getBookingByCodeAndLastNameReturns200() {
    // Arrange: save a booking directly
    bookingRepository.save(new com.aeronuk.booking.domain.Booking(
        "GETTEST1",
        java.util.UUID.fromString("019748c2-1234-7abc-8def-000000000001"),
        "12A",
        new com.aeronuk.booking.domain.Money(new BigDecimal("299.99"), "USD"),
        new com.aeronuk.booking.domain.Passenger("Jane", "Smith", "jane@example.com", null)
    ));

    var response = restTemplate.getForEntity(
        "/api/bookings/GETTEST1?lastName=Smith",
        BookingResponse.class
    );
    assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
    assertThat(response.getBody().bookingCode()).isEqualTo("GETTEST1");
    assertThat(response.getBody().passenger().lastName()).isEqualTo("Smith");
}

@Test
void getBookingWrongLastNameReturns404() {
    bookingRepository.save(new com.aeronuk.booking.domain.Booking(
        "GETTEST2",
        java.util.UUID.fromString("019748c2-1234-7abc-8def-000000000001"),
        "12A",
        new com.aeronuk.booking.domain.Money(new BigDecimal("299.99"), "USD"),
        new com.aeronuk.booking.domain.Passenger("Jane", "Smith", "jane@example.com", null)
    ));

    var response = restTemplate.getForEntity(
        "/api/bookings/GETTEST2?lastName=Wrong",
        String.class
    );
    assertThat(response.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
}

@Test
void getBookingUnknownCodeReturns404() {
    var response = restTemplate.getForEntity(
        "/api/bookings/UNKNOWN1?lastName=Doe",
        String.class
    );
    assertThat(response.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
}

@Test
void getBookingMissingLastNameParamReturns400() {
    var response = restTemplate.getForEntity(
        "/api/bookings/ANYCODE1",
        String.class
    );
    assertThat(response.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
}
```

- [ ] **Step 6: Run failing tests**

```bash
mvn test -Dtest="BookingControllerTest#getBookingByCodeAndLastNameReturns200,BookingControllerTest#getBookingWrongLastNameReturns404" 2>&1 | tail -20
```

Expected: FAIL — `/{code}` endpoint doesn't exist yet.

- [ ] **Step 7: Run all controller tests**

```bash
mvn test -Dtest=BookingControllerTest 2>&1 | tail -20
```

Expected: `Tests run: 10, Failures: 0, Errors: 0`.

- [ ] **Step 8: Commit**

```bash
git add \
  src/main/java/com/aeronuk/booking/exception/BookingNotFoundException.java \
  src/main/java/com/aeronuk/booking/exception/GlobalExceptionHandler.java \
  src/main/java/com/aeronuk/booking/service/BookingService.java \
  src/main/java/com/aeronuk/booking/controller/BookingController.java \
  src/test/java/com/aeronuk/booking/BookingControllerTest.java
git commit -m "feat: GET /api/bookings/{code}?lastName= with PNR + last name lookup"
```

---

## Task 6: `PaymentEventConsumer`

**Files:**
- Create: `src/main/java/com/aeronuk/booking/messaging/PaymentProcessedEvent.java`
- Create: `src/main/java/com/aeronuk/booking/messaging/PaymentEventConsumer.java`
- Create: `src/test/java/com/aeronuk/booking/PaymentEventConsumerTest.java`

**Interfaces:**
- Consumes: `BookingRepository.findById(String): Optional<Booking>` from Task 2
- Consumes: `Booking.setStatus(BookingStatus)` from Task 2
- Consumes: `BookingStatus.CONFIRMED`, `BookingStatus.PAYMENT_FAILED` from Task 2
- Listens to queue: `booking.payment-processed`

- [ ] **Step 1: Create `PaymentProcessedEvent.java`**

```java
package com.aeronuk.booking.messaging;

import java.math.BigDecimal;

public record PaymentProcessedEvent(
    String eventId,
    String paymentId,
    String bookingId,
    BigDecimal amount,
    String currency,
    String status,
    String occurredAt
) {}
```

- [ ] **Step 2: Create `PaymentEventConsumer.java`**

```java
package com.aeronuk.booking.messaging;

import com.aeronuk.booking.domain.BookingStatus;
import com.aeronuk.booking.repository.BookingRepository;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
public class PaymentEventConsumer {

    private final BookingRepository bookingRepository;

    public PaymentEventConsumer(BookingRepository bookingRepository) {
        this.bookingRepository = bookingRepository;
    }

    @RabbitListener(queues = "booking.payment-processed")
    @Transactional
    public void handlePaymentProcessed(PaymentProcessedEvent event) {
        bookingRepository.findById(event.bookingId()).ifPresent(booking -> {
            if (booking.getStatus() != BookingStatus.PENDING) {
                return;
            }
            BookingStatus newStatus = "SUCCESS".equals(event.status())
                ? BookingStatus.CONFIRMED
                : BookingStatus.PAYMENT_FAILED;
            booking.setStatus(newStatus);
            bookingRepository.save(booking);
        });
    }
}
```

- [ ] **Step 3: Write failing tests**

Create `src/test/java/com/aeronuk/booking/PaymentEventConsumerTest.java`:

```java
package com.aeronuk.booking;

import com.aeronuk.booking.domain.Booking;
import com.aeronuk.booking.domain.BookingStatus;
import com.aeronuk.booking.domain.Money;
import com.aeronuk.booking.domain.Passenger;
import com.aeronuk.booking.messaging.PaymentEventConsumer;
import com.aeronuk.booking.messaging.PaymentProcessedEvent;
import com.aeronuk.booking.repository.BookingRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import java.math.BigDecimal;
import java.util.UUID;
import static org.assertj.core.api.Assertions.assertThat;

class PaymentEventConsumerTest extends AbstractIntegrationTest {

    @Autowired
    private PaymentEventConsumer consumer;

    @Autowired
    private BookingRepository bookingRepository;

    @BeforeEach
    void setUp() {
        bookingRepository.deleteAll();
    }

    private Booking savedPendingBooking(String code) {
        return bookingRepository.save(new Booking(
            code,
            UUID.fromString("019748c2-1234-7abc-8def-000000000001"),
            "12A",
            new Money(new BigDecimal("299.99"), "USD"),
            new Passenger("John", "Doe", "john@example.com", null)
        ));
    }

    private PaymentProcessedEvent event(String bookingId, String status) {
        return new PaymentProcessedEvent(
            UUID.randomUUID().toString(),
            UUID.randomUUID().toString(),
            bookingId,
            new BigDecimal("299.99"),
            "USD",
            status,
            "2024-01-15T10:31:00Z"
        );
    }

    @Test
    void successTransitionsToConfirmed() {
        savedPendingBooking("PAY1TEST");
        consumer.handlePaymentProcessed(event("PAY1TEST", "SUCCESS"));
        assertThat(bookingRepository.findById("PAY1TEST").get().getStatus())
            .isEqualTo(BookingStatus.CONFIRMED);
    }

    @Test
    void failedTransitionsToPaymentFailed() {
        savedPendingBooking("PAY2TEST");
        consumer.handlePaymentProcessed(event("PAY2TEST", "FAILED"));
        assertThat(bookingRepository.findById("PAY2TEST").get().getStatus())
            .isEqualTo(BookingStatus.PAYMENT_FAILED);
    }

    @Test
    void unknownBookingIdIsSkippedSilently() {
        // Must not throw
        consumer.handlePaymentProcessed(event("NOTEXIST", "SUCCESS"));
    }

    @Test
    void alreadyConfirmedIsSkippedSilently() {
        savedPendingBooking("PAY3TEST");
        consumer.handlePaymentProcessed(event("PAY3TEST", "SUCCESS")); // → CONFIRMED
        consumer.handlePaymentProcessed(event("PAY3TEST", "FAILED"));  // idempotent skip
        assertThat(bookingRepository.findById("PAY3TEST").get().getStatus())
            .isEqualTo(BookingStatus.CONFIRMED);
    }
}
```

- [ ] **Step 4: Run failing tests**

```bash
mvn test -Dtest=PaymentEventConsumerTest 2>&1 | tail -20
```

Expected: FAIL — `PaymentEventConsumer` not found.

- [ ] **Step 5: Run all tests**

```bash
mvn test 2>&1 | tail -20
```

Expected: `Tests run: 14, Failures: 0, Errors: 0` across all test classes.

- [ ] **Step 6: Commit**

```bash
git add \
  src/main/java/com/aeronuk/booking/messaging/PaymentProcessedEvent.java \
  src/main/java/com/aeronuk/booking/messaging/PaymentEventConsumer.java \
  src/test/java/com/aeronuk/booking/PaymentEventConsumerTest.java
git commit -m "feat: PaymentEventConsumer updates booking status on payment.processed"
```

---

## Task 7: Docker, ops changes, and documentation

**Files:**
- Modify: `Dockerfile`
- Modify: `docker-compose.yml`
- Modify: `../../aeronuk-ops/rabbitmq/definitions.json`
- Modify: `../../aeronuk-ops/README.md`
- Create: `.env.example`
- Create: `README.md`
- Create: `CLAUDE.md`

**Interfaces:**
- Produces: running Docker image accessible at `:8080`
- Produces: `booking.payment-processed` queue in RabbitMQ (consumed by `PaymentEventConsumer`)

- [ ] **Step 1: Replace `Dockerfile` with multi-stage build**

```dockerfile
FROM eclipse-temurin:21-jdk-alpine AS build
WORKDIR /app
COPY pom.xml .
RUN mvn --no-transfer-progress dependency:go-offline
COPY src ./src
RUN mvn --no-transfer-progress package -DskipTests

FROM eclipse-temurin:21-jre-alpine
WORKDIR /app
COPY --from=build /app/target/*.jar app.jar
EXPOSE 8080
ENTRYPOINT ["java", "-jar", "app.jar"]
```

Note: Maven is not installed in `eclipse-temurin:21-jdk-alpine`. Either install it (`RUN apk add --no-cache maven`) or use the `maven:3.9-eclipse-temurin-21-alpine` image for the build stage. The `maven:3.9-eclipse-temurin-21-alpine` image includes both Maven and JDK 21:

```dockerfile
FROM maven:3.9-eclipse-temurin-21-alpine AS build
WORKDIR /app
COPY pom.xml .
RUN mvn --no-transfer-progress dependency:go-offline
COPY src ./src
RUN mvn --no-transfer-progress package -DskipTests

FROM eclipse-temurin:21-jre-alpine
WORKDIR /app
COPY --from=build /app/target/*.jar app.jar
EXPOSE 8080
ENTRYPOINT ["java", "-jar", "app.jar"]
```

- [ ] **Step 2: Update `docker-compose.yml`**

Replace the entire file:

```yaml
services:

  aeronuk-booking:
    build: .
    container_name: aeronuk-booking
    ports:
      - "8080:8080"
    depends_on:
      booking-db:
        condition: service_healthy
    environment:
      DB_HOST: booking-db
      DB_PORT: 5432
      DB_NAME: booking
      DB_USER: aeronuk
      DB_PASSWORD: aeronuk
      RABBITMQ_HOST: ${RABBITMQ_HOST:-aeronuk-rabbitmq}
      RABBITMQ_PORT: ${RABBITMQ_PORT:-5672}
      RABBITMQ_USER: ${RABBITMQ_USER:-aeronuk}
      RABBITMQ_PASSWORD: ${RABBITMQ_PASSWORD:-aeronuk}
    networks:
      - aeronuk-network

  booking-db:
    image: postgres:16-alpine
    container_name: aeronuk-booking-db
    environment:
      POSTGRES_DB: booking
      POSTGRES_USER: aeronuk
      POSTGRES_PASSWORD: aeronuk
    volumes:
      - booking_postgres_data:/var/lib/postgresql/data
    healthcheck:
      test: ["CMD-SHELL", "pg_isready -U aeronuk -d booking"]
      interval: 10s
      timeout: 5s
      retries: 5
    networks:
      - aeronuk-network

volumes:
  booking_postgres_data:

networks:
  aeronuk-network:
    name: aeronuk-network
    driver: bridge
```

- [ ] **Step 3: Add new queue and binding to `aeronuk-ops/rabbitmq/definitions.json`**

In the `queues` array, add after the existing entries:

```json
{
  "name": "booking.payment-processed",
  "vhost": "/",
  "durable": true,
  "auto_delete": false,
  "arguments": {}
}
```

In the `bindings` array, add after the existing entries:

```json
{
  "source": "aeronuk.payments",
  "vhost": "/",
  "destination": "booking.payment-processed",
  "destination_type": "queue",
  "routing_key": "payment.processed",
  "arguments": {}
}
```

- [ ] **Step 4: Update `aeronuk-ops/README.md`**

In the **Service responsibilities** table, update the booking row from:

```
| `aeronuk-booking` | `POST /api/bookings` (idempotent), `GET /api/bookings/{id}` | `booking.created` → `aeronuk.bookings` | — |
```

to:

```
| `aeronuk-booking` | `POST /api/bookings` (idempotent), `GET /api/bookings/{code}?lastName=` | `booking.created` → `aeronuk.bookings` | `payment.processed` ← `aeronuk.payments` |
```

In the **Repos** table, update the `aeronuk-booking` row from:

```
| [aeronuk-booking](https://github.com/aeronuk/aeronuk-booking) | Java 21 + Spring Boot 3 | PostgreSQL 16 | 8080 |
```

to:

```
| [aeronuk-booking](https://github.com/aeronuk/aeronuk-booking) | Java 21 + Spring Boot 3.5 | PostgreSQL 16 | 8080 |
```

In the **Event contracts** section, replace the `booking.created` contract with:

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

(`passengerId` removed — no passenger service exists; `bookingId` is now the booking code, not a UUID.)

Also add to the RabbitMQ topology section and the event flow diagram:

```
aeronuk-booking ◄── aeronuk.payments (payment.processed)
  (updates booking status to CONFIRMED or PAYMENT_FAILED)
```

- [ ] **Step 5: Create `.env.example`**

```bash
# Copy to .env and adjust as needed for local development outside Docker
# This file is safe to commit — .env is gitignored

DB_HOST=localhost
DB_PORT=5432
DB_NAME=booking
DB_USER=aeronuk
DB_PASSWORD=aeronuk
RABBITMQ_HOST=localhost
RABBITMQ_PORT=5672
RABBITMQ_USER=aeronuk
RABBITMQ_PASSWORD=aeronuk
```

- [ ] **Step 6: Create `README.md`**

```markdown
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
```

- [ ] **Step 7: Create `CLAUDE.md`**

```markdown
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
```

- [ ] **Step 8: Verify Docker build compiles and starts**

```bash
cd /Users/yourwebmaker/Code/aeronuk/aeronuk-booking
docker compose up --build
```

Wait for `Started AeronukBookingApplication` in logs. Then:

```bash
curl http://localhost:8080/health
```

Expected: `{"status":"ok"}`. Then tear down:

```bash
docker compose down -v
```

- [ ] **Step 9: Commit aeronuk-booking changes**

```bash
git add Dockerfile docker-compose.yml .env.example README.md CLAUDE.md
git commit -m "feat: multi-stage Dockerfile, docker-compose RABBITMQ env vars, docs"
```

- [ ] **Step 10: Commit aeronuk-ops changes**

```bash
cd /Users/yourwebmaker/Code/aeronuk/aeronuk-ops
git add rabbitmq/definitions.json README.md
git commit -m "feat: add booking.payment-processed queue, update booking event contract"
```

---

## Self-review

**Spec coverage check:**

| Spec requirement | Task |
|-----------------|------|
| Spring Boot 3.5 / Java 21 / Maven | Task 1 |
| Flyway migration, `ddl-auto: validate` | Task 1 |
| `Money` + `Passenger` value objects (`@Embeddable`) | Task 2 |
| `Booking` 5-param constructor using VOs | Task 2 |
| `BookingCodeGenerator` 8-char from unambiguous alphabet | Task 2 |
| `booking_code` as PK | Task 2 |
| `GET /api/bookings/generate-code` | Task 2 |
| `POST /api/bookings` happy path, event published | Task 3 |
| `POST /api/bookings` idempotency (200 on retry, no duplicate event) | Task 4 |
| `POST /api/bookings` validation errors (400) | Task 4 |
| `GET /api/bookings/{code}?lastName=` — 200/404/400 | Task 5 |
| `PaymentEventConsumer` — CONFIRMED / PAYMENT_FAILED / idempotent | Task 6 |
| Testcontainers + `@MockBean RabbitTemplate` | Tasks 1–6 |
| Multi-stage Dockerfile | Task 7 |
| `docker-compose.yml` RABBITMQ env vars | Task 7 |
| `aeronuk-ops/rabbitmq/definitions.json` new queue + binding | Task 7 |
| `aeronuk-ops/README.md` updates | Task 7 |
| `README.md`, `CLAUDE.md`, `.env.example` | Task 7 |
| `GET /health` | Task 1 |

All 14 test cases from the spec are covered:
- `GET /generate-code` valid code ✓ (Task 2)
- `POST` 201 happy path + event published ✓ (Task 3)
- `POST` missing header → 400 ✓ (Task 4)
- `POST` duplicate → 200, no duplicate event ✓ (Task 4)
- `POST` missing required fields → 400 ✓ (Task 4)
- `GET /{code}?lastName=` happy path ✓ (Task 5)
- `GET /{code}?lastName=` wrong name → 404 ✓ (Task 5)
- `GET /{code}?lastName=` unknown code → 404 ✓ (Task 5)
- `GET /{code}?lastName=` missing param → 400 ✓ (Task 5)
- Consumer SUCCESS → CONFIRMED ✓ (Task 6)
- Consumer FAILED → PAYMENT_FAILED ✓ (Task 6)
- Consumer unknown bookingId → skip ✓ (Task 6)
- Consumer already terminal → skip ✓ (Task 6)
- `GET /health` → `{"status":"ok"}` ✓ (Task 1)
