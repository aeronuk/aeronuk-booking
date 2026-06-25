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
