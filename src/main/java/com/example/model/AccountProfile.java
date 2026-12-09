package com.example.model;

import java.time.Instant;

public record AccountProfile(AccountId id, String email, String displayName, String avatarUrl, StorageQuota quota, Instant lastSyncedAt) {
}
