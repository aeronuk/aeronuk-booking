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
        consumer.handlePaymentProcessed(event("PAY3TEST", "SUCCESS")); // -> CONFIRMED
        consumer.handlePaymentProcessed(event("PAY3TEST", "FAILED"));  // idempotent skip
        assertThat(bookingRepository.findById("PAY3TEST").get().getStatus())
            .isEqualTo(BookingStatus.CONFIRMED);
    }
}
