package com.example.repository;

import com.example.core.port.DriveRepository;
import com.example.model.AccountId;
import com.example.model.DriveItem;
import com.example.model.ItemId;

import java.util.HashSet;
import java.util.LinkedList;
import java.util.List;
import java.util.Set;

public abstract class AbstractDriveRepository implements DriveRepository {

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
}
