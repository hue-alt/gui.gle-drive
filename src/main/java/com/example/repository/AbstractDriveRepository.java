package com.example.repository;

import com.example.core.SyncChanges;
import com.example.core.port.DriveChangeListener;
import com.example.core.port.DriveRepository;
import com.example.model.AccountId;
import com.example.model.DriveItem;
import com.example.model.ItemId;

import java.util.*;
import java.util.concurrent.CopyOnWriteArrayList;

public abstract class AbstractDriveRepository implements DriveRepository {
    @Override
    public List<DriveItem> folderPath(AccountId accountId, ItemId folderId) {
        Set<ItemId> visited = new HashSet<>();
        List<DriveItem> listedItems = new LinkedList<>();
        ItemId currentId = folderId;
        while (currentId != null && visited.add(currentId)) {
            Optional<DriveItem> maybeFolder = findById(accountId, currentId);
            if (maybeFolder.isEmpty()) {
                break;
            }
            DriveItem folder = maybeFolder.get();
            listedItems.addFirst(folder);
            if (currentId.equals(ItemId.root())) {
                break;
            }
            currentId = folder.parentId();
        }
        return listedItems;
    }
    private final List<DriveChangeListener> listeners = new CopyOnWriteArrayList<>();
    public void addListener(DriveChangeListener listener) {
        listeners.add(listener);
    }
    public void removeListener(DriveChangeListener listener) {
        listeners.remove(listener);
    }

    protected abstract int saveChanges(AccountId accountId, SyncChanges changes);

    public final void driveSync(AccountId accountId, SyncChanges syncChanges) {
        if(syncChanges == null || accountId == null) {
            throw new NullPointerException("SyncChanges/accountId must not be null");
        }
        int numberOfChanges = saveChanges(accountId, syncChanges);
        String message = String.format("Drive Sync Complete (%d changes)", numberOfChanges);
        for(DriveChangeListener listener : listeners) {
            listener.changedFilesOnDrive(accountId, message);
        }
    }
}
