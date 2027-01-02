package com.example.model;

import java.time.Instant;
import java.util.List;
import java.util.Objects;

public record DriveItemDetails(
        ItemId id,
        String ownerDisplayName,
        String ownerEmail,
        Instant createdTime,
        Instant modifiedTime,
        ByteSize size,
        String mimeType,
        String md5Checksum,
        String description,
        String webViewLink,
        String webContentLink,
        List<DrivePermission> permissions) {

    public DriveItemDetails {
        Objects.requireNonNull(id, "id must not be null");
        ownerDisplayName = normalize(ownerDisplayName);
        ownerEmail = normalize(ownerEmail);
        size = size != null ? size : ByteSize.unknown();
        mimeType = normalize(mimeType);
        md5Checksum = normalize(md5Checksum);
        description = normalize(description);
        webViewLink = normalize(webViewLink);
        webContentLink = normalize(webContentLink);
        permissions = permissions != null ? List.copyOf(permissions) : List.of();
    }

    public String ownerLabel() {
        if (ownerDisplayName != null && ownerEmail != null
                && !ownerDisplayName.equalsIgnoreCase(ownerEmail)) {
            return ownerDisplayName + " (" + ownerEmail + ")";
        }
        if (ownerEmail != null) {
            return ownerEmail;
        }
        if (ownerDisplayName != null) {
            return ownerDisplayName;
        }
        return "Nieznany";
    }

    private static String normalize(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        return value.trim();
    }
}
