package com.example.accounts;

import com.example.async.AppExecutors;
import com.example.core.DriveSession;
import com.example.core.port.DriveGateway;
import com.example.google.GoogleAuthService;
import com.example.model.AccountId;
import com.example.model.AccountProfile;
import com.example.storage.SqliteDriveRepository;
import com.example.sync.DiffSyncService;

import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;

public class AccountManager {
    private final GoogleAuthService authService;
    private final DriveGateway gateway;
    private final SqliteDriveRepository repository;
    private final DiffSyncService diffSyncService;
    private final AppExecutors appExecutors;
    private final Map<AccountId, DriveSession> sessionsByAccount = new ConcurrentHashMap<>();

    public AccountManager(GoogleAuthService authService, DriveGateway gateway, SqliteDriveRepository repository, DiffSyncService diffSyncService, AppExecutors appExecutors) {
        this.authService = authService;
        this.gateway = gateway;
        this.repository = repository;
        this.diffSyncService = diffSyncService;
        this.appExecutors = appExecutors;
    }


    public List<AccountProfile> loadSavedAccounts() {
        List<AccountProfile> savedAccounts = repository.findAllAccounts();
        for (AccountProfile account : savedAccounts) {
            sessionsByAccount.putIfAbsent(account.id(), new DriveSession(account.id()));
        }
        return savedAccounts;
    }

    public DriveSession getDriveSession(AccountId accountId) {
        return sessionsByAccount.computeIfAbsent(accountId, DriveSession::new);
    }

    public CompletableFuture<AccountProfile> addAccountAsync(AccountId accountId) {
        return CompletableFuture.supplyAsync(() -> {
            authService.authorize(accountId);
            AccountProfile profile = gateway.fetchProfile(accountId);
            repository.saveAccountProfile(profile);
            diffSyncService.syncChanges(accountId);
            sessionsByAccount.putIfAbsent(accountId, new DriveSession(accountId));
            return profile;
        }, appExecutors.getExecutorService());
    }

    public void removeAccount(AccountId accountId) {
        authService.revokeLocalToken(accountId);
        repository.deleteAccount(accountId);
        sessionsByAccount.remove(accountId);
    }
}
