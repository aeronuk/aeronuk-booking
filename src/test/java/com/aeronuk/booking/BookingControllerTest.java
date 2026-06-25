package com.aeronuk.booking;

import com.aeronuk.booking.dto.GenerateCodeResponse;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import static org.assertj.core.api.Assertions.assertThat;

class BookingControllerTest extends AbstractIntegrationTest {

    @Test
    void healthReturnsOk() {
        var response = restTemplate.getForEntity("/health", String.class);
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(response.getBody()).isEqualTo("{\"status\":\"ok\"}");
    }

    @Test
    void generateCodeReturnsEightCharCode() {
        var response = restTemplate.getForEntity("/api/bookings/generate-code", GenerateCodeResponse.class);
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(response.getBody()).isNotNull();
        assertThat(response.getBody().bookingCode()).hasSize(8);
        assertThat(response.getBody().bookingCode())
            .matches("[ABCDEFGHJKLMNPQRSTUVWXYZ23456789]{8}");
    }
}
