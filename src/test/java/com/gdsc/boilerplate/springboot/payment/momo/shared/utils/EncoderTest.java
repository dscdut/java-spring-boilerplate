package com.gdsc.boilerplate.springboot.payment.momo.shared.utils;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class EncoderTest {

    @Test
    void decode64AcceptsStandardUrlSafeAndLineBrokenBase64() {
        assertEquals("hello", Encoder.decode64("aGVsbG8="));
        assertEquals("~~~", Encoder.decode64("fn5-"));
        assertEquals("hello", Encoder.decode64("aGVs\nbG8="));
    }
}
