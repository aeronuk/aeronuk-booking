package com.aeronuk.booking.messaging;

import com.aeronuk.booking.domain.BookingStatus;
import com.aeronuk.booking.repository.BookingRepository;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
public class PaymentEventConsumer {

    private final BookingRepository bookingRepository;

    public PaymentEventConsumer(BookingRepository bookingRepository) {
        this.bookingRepository = bookingRepository;
    }

    @RabbitListener(queues = "booking.payment-processed")
    @Transactional
    public void handlePaymentProcessed(PaymentProcessedEvent event) {
        bookingRepository.findById(event.bookingId()).ifPresent(booking -> {
            if (booking.getStatus() != BookingStatus.PENDING) {
                return;
            }
            BookingStatus newStatus = "SUCCESS".equals(event.status())
                ? BookingStatus.CONFIRMED
                : BookingStatus.PAYMENT_FAILED;
            booking.setStatus(newStatus);
            bookingRepository.save(booking);
        });
    }
}
