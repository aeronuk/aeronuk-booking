package com.aeronuk.booking;

import com.aeronuk.booking.dto.BookingRequest;
import com.aeronuk.booking.dto.BookingResponse;
import com.aeronuk.booking.dto.GenerateCodeResponse;
import com.aeronuk.booking.dto.PassengerRequest;
import com.aeronuk.booking.messaging.BookingCreatedEvent;
import com.aeronuk.booking.repository.BookingRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import java.math.BigDecimal;
import java.util.Map;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.times;
class BookingControllerTest extends AbstractIntegrationTest {

    @Autowired
    private BookingRepository bookingRepository;

    @BeforeEach
    void cleanUp() {
        bookingRepository.deleteAll();
    }

    @Test
    void healthReturnsOk() {
        var response = restTemplate.getForEntity("/health", String.class);
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(response.getBody()).isEqualTo("{\"status\":\"ok\"}");
    }

    @Test
    void generateCodeReturnsEightCharCode() {
        var response = restTemplate.getForEntity("/api/bookings/generate-code", GenerateCodeResponse.class);
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(response.getBody()).isNotNull();
        assertThat(response.getBody().bookingCode()).hasSize(8);
        assertThat(response.getBody().bookingCode())
            .matches("[ABCDEFGHJKLMNPQRSTUVWXYZ23456789]{8}");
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
            new HttpEntity<>(request, headers), java.util.Map.class);
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(response.getBody()).containsEntry("error", "X-Idempotency-Key header is required");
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

    private HttpEntity<BookingRequest> createRequestWithKey(BookingRequest request, String key) {
        HttpHeaders headers = new HttpHeaders();
        headers.set("X-Idempotency-Key", key);
        headers.set("Content-Type", "application/json");
        return new HttpEntity<>(request, headers);
    }

    @Test
    void seatNumberTooLongReturns400() {
        var request = new BookingRequest("019748c2-1234-7abc-8def-000000000001", "12ABC",
                new BigDecimal("299.99"), "USD",
                new PassengerRequest("John", "Doe", "john@example.com", "+1-555-0100"));
        var response = restTemplate.exchange(
                "/api/bookings", HttpMethod.POST, createRequestWithKey(request, "TESTCODE"),
                Map.class);
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
    }

    @Test
    void idempotencyKeyTooLongReturns400() {
        var request = new BookingRequest("019748c2-1234-7abc-8def-000000000001", "12A",
                new BigDecimal("299.99"), "USD",
                new PassengerRequest("John", "Doe", "john@example.com", "+1-555-0100"));
        var response = restTemplate.exchange(
                "/api/bookings", HttpMethod.POST,
                createRequestWithKey(request, "WAYTOOLONGKEY"),
                Map.class);
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
    }
}
