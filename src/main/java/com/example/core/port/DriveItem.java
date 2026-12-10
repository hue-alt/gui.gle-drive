package com.example.core.port;

import com.example.model.AccountId;
import com.example.model.ItemId;
import com.example.model.MimeType;

import java.time.Instant;

public interface DriveItem {
    ItemId id();
    AccountId accountId();
    String name();
    MimeType mimeType();
    ItemId parentId();
    Instant modifiedTime();
    boolean trashed();
    boolean starred();
}
