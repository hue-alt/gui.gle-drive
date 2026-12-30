package com.example.core.port;

import com.example.core.PageChanges;
import com.example.model.AccountId;
import com.example.model.AccountProfile;
import com.example.model.DriveItem;
import com.example.model.ItemId;

import java.util.List;

public interface DriveGateway {
    AccountProfile fetchProfile(AccountId accountId);
    List<DriveItem> fetchAllMetadata(AccountId accountId);
    DriveItem createFolder(AccountId accountId, ItemId parentId, String name);
    DriveItem rename(AccountId accountId, ItemId itemId, String newName);
    DriveItem move(AccountId accountId, ItemId itemId, ItemId previousParentId, ItemId targetParentId);
    default DriveItem move(AccountId accountId, ItemId itemId, ItemId targetParentId) {
        return move(accountId, itemId, null, targetParentId);
    }
    void moveToTrash(AccountId accountId, ItemId itemId);
    String fetchStartPageToken(AccountId accountId);
    PageChanges fetchChanges(AccountId accountId, String pageToken);
}
