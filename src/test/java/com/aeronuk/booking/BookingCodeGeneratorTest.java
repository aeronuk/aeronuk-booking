package com.aeronuk.booking;

import com.aeronuk.booking.service.BookingCodeGenerator;
import org.junit.jupiter.api.Test;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import static org.assertj.core.api.Assertions.assertThat;

class BookingCodeGeneratorTest {

    private static final String EXPECTED_ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789";
    private final BookingCodeGenerator generator = new BookingCodeGenerator();

    @Test
    void generatesEightCharCode() {
        assertThat(generator.generate()).hasSize(8);
    }

    @Test
    void usesOnlyAllowedAlphabet() {
        Set<Character> allowed = EXPECTED_ALPHABET.chars()
            .mapToObj(c -> (char) c)
            .collect(Collectors.toSet());
        for (int i = 0; i < 200; i++) {
            String code = generator.generate();
            for (char c : code.toCharArray()) {
                assertThat(allowed).contains(c);
            }
        }
    }

    @Test
    void generatesUniqueCodesAtScale() {
        Set<String> codes = IntStream.range(0, 1000)
            .mapToObj(ignored -> generator.generate())
            .collect(Collectors.toSet());
        assertThat(codes).hasSizeGreaterThan(990);
    }
}
