package com.example.core.port;

import com.example.model.AccountId;
import com.example.model.DriveItem;
import com.example.model.ItemId;

import java.util.Collection;
import java.util.List;

public interface DriveRepository {
    void saveAll(AccountId accountId, Collection<DriveItem> items);
    List<DriveItem> listContent(AccountId accountId, ItemId parentId);
    DriveItem findById(AccountId accountId, ItemId itemId);
    List<DriveItem> folderPath(AccountId accountId, ItemId folderId);
    void deleteByIds(AccountId accountId, Collection<ItemId> itemIds);
}
