package com.example.model;

import java.time.Instant;

public record DriveFolder(ItemId id, AccountId accountId, String name, MimeType mimeType, ItemId parentId, Instant modifiedTime, boolean trashed, boolean starred)  implements DriveItem{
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
