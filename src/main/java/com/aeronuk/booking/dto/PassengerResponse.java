package com.aeronuk.booking.dto;

public record PassengerResponse(
    String firstName,
    String lastName,
    String email,
    String phone
) {}
