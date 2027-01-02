package com.example.model;

import java.time.Instant;

public sealed interface DriveItem permits DriveFolder, CloudFile, GoogleWorkspaceDoc {
    ItemId id();
    AccountId accountId();
    String name();
    MimeType mimeType();
    ItemId parentId();
    Instant modifiedTime();
    boolean trashed();
    boolean starred();
    default boolean sharedWithMe() {
        return false;
    }
    default String description() {
        return null;
    }
    default String webViewLink() {
        return null;
    }
    default String webContentLink() {
        return null;
    }
    String defaultAction();
    boolean isNavigable();
    boolean isSupportingDownloads();
    ByteSize displaySize();
}
