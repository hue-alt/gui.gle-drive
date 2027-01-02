package com.example.model;

import java.util.List;
import java.util.Locale;

public enum PermissionRole {
    OWNER("owner", "Właściciel"),
    ORGANIZER("organizer", "Organizator"),
    FILE_ORGANIZER("fileOrganizer", "Menedżer plików"),
    WRITER("writer", "Edytor"),
    COMMENTER("commenter", "Komentujący"),
    READER("reader", "Przeglądający");

    private final String apiValue;
    private final String polishLabel;

    PermissionRole(String apiValue, String polishLabel) {
        this.apiValue = apiValue;
        this.polishLabel = polishLabel;
    }

    public String apiValue() {
        return apiValue;
    }

    public String polishLabel() {
        return polishLabel;
    }

    public boolean isAssignable() {
        return this == READER || this == COMMENTER || this == WRITER;
    }

    public static List<PermissionRole> assignableRoles(boolean isFolder) {
        return isFolder
                ? List.of(READER, WRITER)
                : List.of(READER, COMMENTER, WRITER);
    }

    public static PermissionRole fromApiValue(String value) {
        if (value == null || value.isBlank()) {
            return READER;
        }
        String normalized = value.trim().toLowerCase(Locale.ROOT);
        return switch (normalized) {
            case "owner" -> OWNER;
            case "organizer" -> ORGANIZER;
            case "fileorganizer" -> FILE_ORGANIZER;
            case "writer" -> WRITER;
            case "commenter" -> COMMENTER;
            default -> READER;
        };
    }

    @Override
    public String toString() {
        return polishLabel;
    }
}
