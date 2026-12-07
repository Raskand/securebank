package com.securebank.core.model;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class IbanMaskTest {

    @Test
    void ilkDortVeSonDortGorunur() {
        assertEquals("TR33****1326", IbanMask.mask("TR330006100519786457841326"));
    }

    @Test
    void kisaVeNullGirdiTamamenMaskelenir() {
        assertEquals("****", IbanMask.mask(null));
        assertEquals("****", IbanMask.mask("TR33"));
    }
}
