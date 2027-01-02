package com.example.model;

public record MimeType(String mimeType) {
    public MimeType {
        if (mimeType == null || mimeType.isBlank()) {
            throw new IllegalArgumentException("mimeType cannot be null");
        }
        mimeType = mimeType.trim().toLowerCase();
    }

    public FileCategory category() {
        return switch (mimeType) {
            case "application/vnd.google-apps.folder" -> FileCategory.FOLDER;
            case "application/vnd.google-apps.document" -> FileCategory.GOOGLE_DOC;
            case "application/vnd.google-apps.spreadsheet" -> FileCategory.GOOGLE_SHEET;
            case "application/vnd.google-apps.presentation" -> FileCategory.GOOGLE_SLIDE;
            case "application/pdf" -> FileCategory.PDF;
            case "application/json", "application/xml" -> FileCategory.TEXT;
            case "application/zip", "application/gzip", "application/x-tar", "application/x-7z-compressed",
                 "application/x-rar-compressed", "application/vnd.rar" -> FileCategory.ARCHIVE;
            default -> {
                if (mimeType.startsWith("image/")) {
                    yield FileCategory.IMAGE;
                }
                if (mimeType.startsWith("video/")) {
                    yield FileCategory.VIDEO;
                }
                if (mimeType.startsWith("audio/")) {
                    yield FileCategory.AUDIO;
                }
                if (mimeType.startsWith("text/")) {
                    yield FileCategory.TEXT;
                }
                yield FileCategory.OTHER;
            }
        };
    }
    
    public boolean isFolder() {
        return category() == FileCategory.FOLDER;
    }

    public boolean isShortcut() {
        return "application/vnd.google-apps.shortcut".equals(mimeType);
    }

    public boolean isImage() {
        return category() == FileCategory.IMAGE;
    }

    public boolean isTextual() {
        return category() == FileCategory.TEXT;
    }

    public boolean isGoogleWorkspace() {
        FileCategory category = category();
        return category == FileCategory.GOOGLE_DOC || category == FileCategory.GOOGLE_SHEET  || category == FileCategory.GOOGLE_SLIDE;
    }
}
