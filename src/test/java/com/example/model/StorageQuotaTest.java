package com.example.model;

import org.junit.jupiter.api.Test;

import java.time.Instant;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class StorageQuotaTest {

    @Test
    void calculatesUsageRatioAndCapsAtOne() {
        StorageQuota quarterFull = new StorageQuota(ByteSize.ofBytes(250), ByteSize.ofBytes(1000));
        StorageQuota overLimit = new StorageQuota(ByteSize.ofBytes(2000), ByteSize.ofBytes(1000));
        double quarterRatio = quarterFull.usageRatio();
        double cappedRatio = overLimit.usageRatio();
        assertEquals(0.25, quarterRatio, 0.0001);
        assertEquals(1.0, cappedRatio, 0.0001);
    }

    @Test
    void returnsZeroUsageRatioWhenLimitIsZeroOrUnknown() {
        StorageQuota zeroLimit = new StorageQuota(ByteSize.ofBytes(500), ByteSize.ofBytes(0));
        StorageQuota unknownLimit = new StorageQuota(ByteSize.ofBytes(500), ByteSize.unknown());
        double zeroResult = zeroLimit.usageRatio();
        double unknownResult = unknownLimit.usageRatio();
        assertEquals(0.0, zeroResult);
        assertEquals(0.0, unknownResult);
    }

    @Test
    void checksSpaceForIncomingFile() {
        StorageQuota quota = new StorageQuota(ByteSize.ofBytes(700), ByteSize.ofBytes(1000));

        boolean fitsExact = quota.hasSpaceFor(ByteSize.ofBytes(300));
        boolean exceeds = quota.hasSpaceFor(ByteSize.ofBytes(301));
        boolean nullFile = quota.hasSpaceFor(null);
        assertTrue(fitsExact);
        assertFalse(exceeds);
        assertFalse(nullFile);
    }

    @Test
    void allowsAnyFileWhenLimitIsUnknown() {
        StorageQuota unlimited = new StorageQuota(ByteSize.ofBytes(500), ByteSize.unknown());
        boolean fitsHugeFile = unlimited.hasSpaceFor(ByteSize.ofBytes(10_000_000));
        assertTrue(fitsHugeFile);
    }

    @Test
    void formatsSummaryForAccountProfile() {
        long gb = 1024L * 1024 * 1024;
        StorageQuota quota = new StorageQuota(ByteSize.ofBytes(5 * gb), ByteSize.ofBytes(15 * gb));
        AccountProfile profile = new AccountProfile(new AccountId("acc-1"), "piotr@gmail.com", "Piotr", null, quota, Instant.now());
        String summary = profile.quota().summary();
        assertEquals("5.0 GB / 15.0 GB", summary);
        assertEquals("piotr@gmail.com", profile.email());
    }
}
