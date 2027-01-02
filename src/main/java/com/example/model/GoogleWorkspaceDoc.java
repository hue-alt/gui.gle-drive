package com.example.model;

import java.time.Instant;
import java.util.List;

public record GoogleWorkspaceDoc(ItemId id, AccountId accountId, String name,
                                 MimeType mimeType, ItemId parentId, Instant modifiedTime,
                                 boolean trashed, boolean starred, boolean sharedWithMe,
                                 String description, String webViewLink) implements DriveItem {

    public GoogleWorkspaceDoc(ItemId id, AccountId accountId, String name,
                              MimeType mimeType, ItemId parentId, Instant modifiedTime, boolean trashed, boolean starred) {
        this(id, accountId, name, mimeType, parentId, modifiedTime, trashed, starred, false, null, null);
    }

    public GoogleWorkspaceDoc(ItemId id, AccountId accountId, String name,
                              MimeType mimeType, ItemId parentId, Instant modifiedTime, boolean trashed, boolean starred, boolean sharedWithMe) {
        this(id, accountId, name, mimeType, parentId, modifiedTime, trashed, starred, sharedWithMe, null, null);
    }

    public GoogleWorkspaceDoc(ItemId id, AccountId accountId, String name,
                              MimeType mimeType, ItemId parentId, Instant modifiedTime, boolean trashed, boolean starred, boolean sharedWithMe,
                              String description) {
        this(id, accountId, name, mimeType, parentId, modifiedTime, trashed, starred, sharedWithMe, description, null);
    }

    private static final MimeType DOCX = new MimeType("application/vnd.openxmlformats-officedocument.wordprocessingml.document");
    private static final MimeType XLSX = new MimeType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet");
    private static final MimeType PPTX = new MimeType("application/vnd.openxmlformats-officedocument.presentationml.presentation");
    private static final MimeType PDF = new MimeType("application/pdf");

    @Override
    public String defaultAction() {
        return "Otwórz w przeglądarce";
    }

    @Override
    public boolean isNavigable() {
        return false;
    }

    @Override
    public boolean isSupportingDownloads() {
        return false;
    }

    @Override
    public ByteSize displaySize() {
        return ByteSize.unknown();
    }
    public List<MimeType> supportedExportFormats() {
        List<MimeType> mimeTypes = switch (mimeType.category()) {
            case GOOGLE_DOC -> List.of(DOCX, PDF);
            case GOOGLE_SHEET -> List.of(XLSX, PDF);
            case GOOGLE_SLIDE -> List.of(PPTX, PDF);
            default -> List.of();
        };
        return mimeTypes;
    }
}
