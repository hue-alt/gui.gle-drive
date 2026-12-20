package com.example.repository;

import com.example.core.SyncChanges;
import com.example.model.AccountId;
import com.example.model.DriveItem;
import com.example.model.ItemId;

import java.util.*;

public class InMemoryDriveRepository extends AbstractDriveRepository {
    Map<AccountId, Map<ItemId, DriveItem>> savedItems = new HashMap<>();
    @Override
    public void saveAll(AccountId accountId, Collection<DriveItem> items) {
        if(!savedItems.containsKey(accountId)) {
            savedItems.put(accountId, new HashMap<>());
        }
        for(DriveItem item : items) {
            savedItems.get(accountId).put(item.id(), item);
        }
    }

    @Override
    public List<DriveItem> listContent(AccountId accountId, ItemId parentId) {
        Map<ItemId, DriveItem> accountItems = savedItems.get(accountId);
        if (accountItems == null) {
            return List.of();
        }
        List<DriveItem> items = new ArrayList<>();
        for (DriveItem item : accountItems.values()) {
            if (!item.trashed() && Objects.equals(item.parentId(), parentId)) {
                items.add(item);
            }
        }
        return items;
    }

    @Override
    public DriveItem findById(AccountId accountId, ItemId itemId) {
        if(!savedItems.containsKey(accountId)) {
            return null;
        }else{
            return savedItems.get(accountId).get(itemId);
        }
    }

    @Override
    public void deleteByIds(AccountId accountId, Collection<ItemId> itemIds) {
        if(!savedItems.containsKey(accountId)) {
            throw new IllegalArgumentException("Account Id " + accountId + " does not exist");
        }else{
            for(ItemId itemId : itemIds){
                savedItems.get(accountId).remove(itemId);
            }
        }
    }

    @Override
    protected int saveChanges(AccountId accountId, SyncChanges changes) {
        int numOfChanges = 0;
        if (changes.upserted() != null && !changes.upserted().isEmpty()) {
            saveAll(accountId, changes.upserted());
            numOfChanges += changes.upserted().size();
        }
        Map<ItemId, DriveItem> accountItems = savedItems.get(accountId);
        if (accountItems != null && changes.removedIds() != null) {
            for (ItemId itemId : changes.removedIds()) {
                if (accountItems.remove(itemId) != null) {
                    numOfChanges++;
                }
            }
        }
        return numOfChanges;
    }
}
