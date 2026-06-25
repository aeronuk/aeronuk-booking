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
