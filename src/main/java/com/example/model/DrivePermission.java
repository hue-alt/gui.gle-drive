package com.example.model;

import java.util.Objects;

public record DrivePermission(
        String id,
        String type,
        PermissionRole role,
        String emailAddress,
        String displayName,
        String domain) {

    public DrivePermission {
        Objects.requireNonNull(id, "id must not be null");
        type = type != null ? type.trim() : "";
        role = role != null ? role : PermissionRole.READER;
        emailAddress = normalize(emailAddress);
        displayName = normalize(displayName);
        domain = normalize(domain);
    }

    public boolean isOwner() {
        return role == PermissionRole.OWNER;
    }

    public boolean isAnyone() {
        return "anyone".equalsIgnoreCase(type);
    }

    public String principalLabel() {
        if (isAnyone()) {
            return "Każdy mający link";
        }
        if (displayName != null && emailAddress != null && !displayName.equalsIgnoreCase(emailAddress)) {
            return displayName + " (" + emailAddress + ")";
        }
        if (emailAddress != null) {
            return emailAddress;
        }
        if (displayName != null) {
            return displayName;
        }
        if (domain != null) {
            return "Domena: " + domain;
        }
        return type.isEmpty() ? id : type;
    }

    private static String normalize(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        return value.trim();
    }
}
