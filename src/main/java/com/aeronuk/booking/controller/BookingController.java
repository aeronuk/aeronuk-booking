package com.aeronuk.booking.controller;

import com.aeronuk.booking.dto.GenerateCodeResponse;
import com.aeronuk.booking.service.BookingCodeGenerator;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/bookings")
public class BookingController {

    private final BookingCodeGenerator codeGenerator;

    public BookingController(BookingCodeGenerator codeGenerator) {
        this.codeGenerator = codeGenerator;
    }

    @GetMapping("/generate-code")
    public GenerateCodeResponse generateCode() {
        return new GenerateCodeResponse(codeGenerator.generate());
    }
}
