package com.example.model;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ByteSizeTest {

    @Test
    void zeroBytesAndKnownState() {
        ByteSize zero = ByteSize.ofBytes(0);
        assertTrue(zero.isKnown());
        assertEquals("0 B", zero.formatted());
    }

    @Test
    void negativeBytesThrowsException() {
        assertThrows(IllegalArgumentException.class, () -> ByteSize.ofBytes(-1));
        assertThrows(IllegalArgumentException.class, () -> ByteSize.ofBytes(-1024));
    }

    @Test
    void unknownSizeProperties() {
        ByteSize unknown = ByteSize.unknown();
        assertFalse(unknown.isKnown());
        assertEquals("-", unknown.formatted());
        assertFalse(ByteSize.ofBytes(100).add(unknown).isKnown());
        assertFalse(unknown.subtract(ByteSize.ofBytes(50)).isKnown());
    }

    @Test
    void formatsUnitsAt1024Boundaries() {
        assertEquals("1023 B", ByteSize.ofBytes(1023).formatted());
        assertEquals("1.0 KB", ByteSize.ofBytes(1024).formatted());
        assertEquals("1.5 KB", ByteSize.ofBytes(1536).formatted());
        assertEquals("1.0 MB", ByteSize.ofBytes(1024L * 1024).formatted());
        assertEquals("1.0 GB", ByteSize.ofBytes(1024L * 1024 * 1024).formatted());
        assertEquals("1.0 TB", ByteSize.ofBytes(1024L * 1024 * 1024 * 1024).formatted());
    }

    @Test
    void addAndSubtractRespectNonNegativeFloor() {
        ByteSize sum = ByteSize.ofBytes(600).add(ByteSize.ofBytes(424));
        assertEquals(ByteSize.ofBytes(1024), sum);

        ByteSize diff = ByteSize.ofBytes(500).subtract(ByteSize.ofBytes(1000));
        assertEquals(ByteSize.ofBytes(0), diff);
    }

    @Test
    void equalsHashCodeAndCompareTo() {
        ByteSize a = ByteSize.ofBytes(2048);
        ByteSize b = ByteSize.ofBytes(2048);
        ByteSize c = ByteSize.ofBytes(4096);

        assertEquals(a, b);
        assertEquals(a.hashCode(), b.hashCode());
        assertNotEquals(a, c);
        assertTrue(a.compareTo(c) < 0);
        assertTrue(c.compareTo(a) > 0);
        assertEquals(0, a.compareTo(b));
    }
}
