package com.example;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class EnvironmentSanityTest {

    @Test
    void java25AndJUnit5Work() {
        assertTrue(Runtime.version().feature() >= 25, "Expected Java 25+");
        assertEquals(2, 1 + 1);
    }
}
