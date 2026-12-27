package com.example.repository;

import com.example.core.DriveItemComparators;
import com.example.core.DriveQuery;
import com.example.core.SyncChanges;
import com.example.model.AccountId;
import com.example.model.DriveItem;
import com.example.model.ItemId;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

public class InMemoryDriveRepository extends AbstractDriveRepository {
    Map<AccountId, Map<ItemId, DriveItem>> savedItems = new ConcurrentHashMap<>();
    @Override
    public void saveAll(AccountId accountId, Collection<DriveItem> items) {
        Map<ItemId, DriveItem> accountItems = savedItems.get(accountId);
        if (accountItems == null) {
            savedItems.putIfAbsent(accountId, new ConcurrentHashMap<>());
            accountItems = savedItems.get(accountId);
        }
        for (DriveItem item : items) {
            accountItems.put(item.id(), item);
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
    public Optional<DriveItem> findById(AccountId accountId, ItemId itemId) {
        if (!savedItems.containsKey(accountId)) {
            return Optional.empty();
        }
        return Optional.ofNullable(savedItems.get(accountId).get(itemId));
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

    @Override
    public List<DriveItem> query(DriveQuery query) {
        Map<ItemId, DriveItem> accountItems = savedItems.get(query.accountId());
        if (accountItems == null) {
            return List.of();
        }
        String searchText = query.searchText();
        String needle = (searchText == null || searchText.isBlank()) ? null : searchText.toLowerCase(Locale.ROOT);
        return accountItems.values().stream()
                .filter(item -> query.parentId() == null || Objects.equals(item.parentId(), query.parentId()))
                .filter(item -> !item.trashed() || query.includeTrashed())
                .filter(item -> !query.starredOnly() || item.starred())
                .filter(item -> needle == null || item.name().toLowerCase(Locale.ROOT).contains(needle))
                .sorted(DriveItemComparators.compare(query.sortField(), query.sortDirection()))
                .toList();
    }
}
