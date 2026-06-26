package com.aeronuk.booking.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;

public record BookingRequest(
    @NotBlank String flightId,
    @NotBlank @Size(max = 4) String seatNumber,
    @NotNull @Positive BigDecimal totalAmount,
    @NotBlank @Size(min = 3, max = 3) String currency,
    @NotNull @Valid PassengerRequest passenger
) {}
