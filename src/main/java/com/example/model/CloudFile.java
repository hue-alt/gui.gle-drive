package com.example.model;

import java.time.Instant;

public record CloudFile(ItemId id, AccountId accountId, String name,
                        MimeType mimeType, ItemId parentId, Instant modifiedTime,
                        boolean trashed, boolean starred, ByteSize size, String md5Checksum) implements DriveItem {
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















