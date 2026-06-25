package com.aeronuk.booking.domain;

import jakarta.persistence.*;
import org.springframework.data.domain.Persistable;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.UUID;

@Entity
@Table(name = "booking")
public class Booking implements Persistable<String> {

    @Id
    @Column(name = "booking_code", length = 8)
    private String bookingCode;

    @Transient
    private boolean isNew = false;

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
        this.isNew = true;
    }

    @PostLoad
    @PostPersist
    private void markNotNew() {
        this.isNew = false;
    }

    @Override
    public String getId() { return bookingCode; }

    @Override
    public boolean isNew() { return isNew; }

    public String getBookingCode() { return bookingCode; }
    public UUID getFlightId() { return flightId; }
    public String getSeatNumber() { return seatNumber; }
    public BookingStatus getStatus() { return status; }
    public Money getPrice() { return price; }
    public Passenger getPassenger() { return passenger; }
    public OffsetDateTime getCreatedAt() { return createdAt; }

    public void setStatus(BookingStatus status) { this.status = status; }
}
