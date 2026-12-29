package com.example.sync;

import com.example.core.PageChanges;
import com.example.core.SyncChanges;
import com.example.core.exception.DriveSyncException;
import com.example.core.port.DriveGateway;
import com.example.model.AccountId;
import com.example.model.DriveItem;
import com.example.storage.SqliteDriveRepository;
import com.google.api.client.googleapis.json.GoogleJsonResponseException;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;

public class DiffSyncService {
    private final DriveGateway gateway;
    private final SqliteDriveRepository repository;

    public DiffSyncService(DriveGateway gateway, SqliteDriveRepository repository) {
        this.gateway = gateway;
        this.repository = repository;
    }

    public void fullSync(AccountId accountId) {
        String startToken = gateway.fetchStartPageToken(accountId);
        List<DriveItem> allItems = gateway.fetchAllMetadata(accountId);
        repository.driveSync(accountId, new SyncChanges(allItems, List.of()));
        repository.saveStartPageToken(accountId, startToken);
    }

    public void diffSync(AccountId accountId, String pageToken) {
        String currentToken = pageToken;
        String newStartPageToken = null;
        try {
            while (currentToken != null && !currentToken.isBlank()) {
                PageChanges page = gateway.fetchChanges(accountId, currentToken);
                repository.driveSync(accountId, page.changes());
                currentToken = page.nextPageToken();
                if (page.newStartPageToken() != null && !page.newStartPageToken().isBlank()) {
                    newStartPageToken = page.newStartPageToken();
                }
            }
            if (newStartPageToken != null) {
                repository.saveStartPageToken(accountId, newStartPageToken);
            }
        } catch (DriveSyncException e) {
            if (e.getCause() instanceof GoogleJsonResponseException jsonEx && jsonEx.getStatusCode() == 410) {
                repository.clearAccountItems(accountId);
                fullSync(accountId);
            } else {
                throw e;
            }
        }

    }

    public void syncChanges(AccountId accountId) {
        Optional<String> savedToken = repository.findStartPageToken(accountId);
        if (savedToken.isEmpty()) {
            fullSync(accountId);
        } else {
            diffSync(accountId, savedToken.get());
        }
    }

    public CompletableFuture<Void> syncAll(List<AccountId> accounts, ExecutorService executor) {
        List<CompletableFuture<Void>> futures = new ArrayList<>();
        for (AccountId accountId : accounts) {
            Runnable task = new Runnable() {
                @Override
                public void run() {
                    syncChanges(accountId);
                }
            };
            futures.add(CompletableFuture.runAsync(task, executor));
        }
        return CompletableFuture.allOf(futures.toArray(new CompletableFuture[0]));
    }
}
