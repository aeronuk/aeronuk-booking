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
