package com.aeronuk.booking.repository;

import com.aeronuk.booking.domain.Booking;
import org.springframework.data.jpa.repository.JpaRepository;

public interface BookingRepository extends JpaRepository<Booking, String> {}
