package com.example.repository;

import com.example.core.port.DriveItem;
import com.example.core.port.DriveRepository;
import com.example.model.AccountId;
import com.example.model.ItemId;

import java.util.*;

public class InMemoryDriveRepository implements DriveRepository {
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
    public List<DriveItem> folderPath(AccountId accountId, ItemId folderId) {
        Set<ItemId> visited = new HashSet<>();
        List<DriveItem> listedItems = new LinkedList<>();
        ItemId currentId = folderId;
        while (currentId != null && visited.add(currentId)) {
            DriveItem folder = findById(accountId, currentId);
            if (folder == null) {
                break;
            }
            listedItems.addFirst(folder);
            if (currentId.equals(ItemId.root())) {
                break;
            }
            currentId = folder.parentId();
        }
        return listedItems;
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
}
