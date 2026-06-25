package com.aeronuk.booking.messaging;

import com.aeronuk.booking.domain.Booking;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.stereotype.Component;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.UUID;

@Component
public class BookingEventPublisher {

    private static final String EXCHANGE = "aeronuk.bookings";
    private static final String ROUTING_KEY = "booking.created";

    private final RabbitTemplate rabbitTemplate;

    public BookingEventPublisher(RabbitTemplate rabbitTemplate) {
        this.rabbitTemplate = rabbitTemplate;
    }

    public void publishBookingCreated(Booking booking) {
        BookingCreatedEvent event = new BookingCreatedEvent(
            UUID.randomUUID().toString(),
            booking.getBookingCode(),
            booking.getFlightId().toString(),
            booking.getSeatNumber(),
            booking.getPrice().getAmount(),
            booking.getPrice().getCurrency(),
            OffsetDateTime.now(ZoneOffset.UTC).toString()
        );
        rabbitTemplate.convertAndSend(EXCHANGE, ROUTING_KEY, event);
    }
}
