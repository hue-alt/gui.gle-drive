package com.example.model;

import java.time.Instant;

public record DriveFolder(
        ItemId id,
        AccountId accountId,
        String name,
        MimeType mimeType,
        ItemId parentId,
        Instant modifiedTime,
        boolean trashed,
        boolean starred,
        boolean sharedWithMe,
        String folderColorRgb,
        String description,
        String webViewLink) implements DriveItem {
    public DriveFolder(ItemId id, AccountId accountId, String name, MimeType mimeType, ItemId parentId, Instant modifiedTime, boolean trashed, boolean starred) {
        this(id, accountId, name, mimeType, parentId, modifiedTime, trashed, starred, false, null, null, null);
    }

    public DriveFolder(ItemId id, AccountId accountId, String name, MimeType mimeType, ItemId parentId, Instant modifiedTime, boolean trashed, boolean starred, boolean sharedWithMe) {
        this(id, accountId, name, mimeType, parentId, modifiedTime, trashed, starred, sharedWithMe, null, null, null);
    }

    public DriveFolder(ItemId id, AccountId accountId, String name, MimeType mimeType, ItemId parentId, Instant modifiedTime, boolean trashed, boolean starred, boolean sharedWithMe, String folderColorRgb) {
        this(id, accountId, name, mimeType, parentId, modifiedTime, trashed, starred, sharedWithMe, folderColorRgb, null, null);
    }

    public DriveFolder(ItemId id, AccountId accountId, String name, MimeType mimeType, ItemId parentId, Instant modifiedTime, boolean trashed, boolean starred, boolean sharedWithMe, String folderColorRgb, String description) {
        this(id, accountId, name, mimeType, parentId, modifiedTime, trashed, starred, sharedWithMe, folderColorRgb, description, null);
    }
    @Override
    public String defaultAction(){
        return "Otwórz folder";
    }
    @Override
    public boolean isNavigable(){
        return true;
    }
    @Override
    public boolean isSupportingDownloads(){
        return false;
    }
    @Override
    public ByteSize displaySize(){
        return ByteSize.unknown();
    }
}
