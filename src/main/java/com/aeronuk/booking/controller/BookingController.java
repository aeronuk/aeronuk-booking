package com.aeronuk.booking.controller;

import com.aeronuk.booking.dto.BookingRequest;
import com.aeronuk.booking.dto.BookingResponse;
import com.aeronuk.booking.dto.GenerateCodeResponse;
import com.aeronuk.booking.service.BookingCodeGenerator;
import com.aeronuk.booking.service.BookingService;
import jakarta.validation.Valid;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/bookings")
public class BookingController {

    private final BookingCodeGenerator codeGenerator;
    private final BookingService bookingService;

    public BookingController(BookingCodeGenerator codeGenerator, BookingService bookingService) {
        this.codeGenerator = codeGenerator;
        this.bookingService = bookingService;
    }

    @GetMapping("/generate-code")
    public GenerateCodeResponse generateCode() {
        return new GenerateCodeResponse(codeGenerator.generate());
    }

    @PostMapping
    public ResponseEntity<BookingResponse> createBooking(
            @RequestHeader("X-Idempotency-Key") String bookingCode,
            @Valid @RequestBody BookingRequest request) {
        try {
            BookingResponse response = bookingService.createBooking(bookingCode, request);
            return ResponseEntity.status(HttpStatus.CREATED).body(response);
        } catch (DataIntegrityViolationException e) {
            return bookingService.findByCode(bookingCode)
                .map(ResponseEntity::ok)
                .orElseThrow(() -> new IllegalStateException("Duplicate key but booking not found", e));
        }
    }

    @GetMapping("/{code}")
    public BookingResponse getBooking(
            @PathVariable String code,
            @RequestParam String lastName) {
        return bookingService.findByCodeAndLastName(code, lastName);
    }
}
