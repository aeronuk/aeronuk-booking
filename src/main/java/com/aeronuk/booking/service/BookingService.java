package com.aeronuk.booking.service;

import com.aeronuk.booking.domain.Booking;
import com.aeronuk.booking.domain.Money;
import com.aeronuk.booking.domain.Passenger;
import com.aeronuk.booking.dto.BookingRequest;
import com.aeronuk.booking.dto.BookingResponse;
import com.aeronuk.booking.dto.PassengerResponse;
import com.aeronuk.booking.exception.BookingNotFoundException;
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

    public BookingResponse findByCodeAndLastName(String bookingCode, String lastName) {
        return bookingRepository.findById(bookingCode)
            .filter(b -> b.getPassenger().getLastName().equalsIgnoreCase(lastName))
            .map(this::toResponse)
            .orElseThrow(BookingNotFoundException::new);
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
