package com.example.model;

import java.time.Instant;

public record CloudFile(ItemId id, AccountId accountId, String name,
                        MimeType mimeType, ItemId parentId, Instant modifiedTime,
                        boolean trashed, boolean starred, ByteSize size, String md5Checksum,
                        boolean sharedWithMe, String description) implements DriveItem {
    public CloudFile(ItemId id, AccountId accountId, String name,
                     MimeType mimeType, ItemId parentId, Instant modifiedTime,
                     boolean trashed, boolean starred, ByteSize size, String md5Checksum) {
        this(id, accountId, name, mimeType, parentId, modifiedTime, trashed, starred, size, md5Checksum, false, null);
    }

    public CloudFile(ItemId id, AccountId accountId, String name,
                     MimeType mimeType, ItemId parentId, Instant modifiedTime,
                     boolean trashed, boolean starred, ByteSize size, String md5Checksum,
                     boolean sharedWithMe) {
        this(id, accountId, name, mimeType, parentId, modifiedTime, trashed, starred, size, md5Checksum, sharedWithMe, null);
    }
    @Override
    public String defaultAction() {
        return "Otwórz";
    }

    @Override
    public boolean isNavigable() {
        return false;
    }

    @Override
    public boolean isSupportingDownloads() {
        return true;
    }

    @Override
    public ByteSize displaySize() {
        if(size == null){
            return ByteSize.unknown();
        }
        return size;
    }
}















