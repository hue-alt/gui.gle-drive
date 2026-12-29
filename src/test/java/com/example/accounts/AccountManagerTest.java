package com.example.accounts;

import com.example.async.AppExecutors;
import com.example.core.DriveSession;
import com.example.core.PageChanges;
import com.example.core.port.DriveGateway;
import com.example.google.GoogleAuthService;
import com.example.model.AccountId;
import com.example.model.AccountProfile;
import com.example.model.ByteSize;
import com.example.model.CloudFile;
import com.example.model.DriveFolder;
import com.example.model.DriveItem;
import com.example.model.ItemId;
import com.example.model.MimeType;
import com.example.model.StorageQuota;
import com.example.storage.DatabaseManager;
import com.example.storage.SchemaInitializer;
import com.example.storage.SqliteDriveRepository;
import com.example.sync.DiffSyncService;
import com.google.api.client.auth.oauth2.Credential;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class AccountManagerTest {
    private static final MimeType FOLDER_MIME = new MimeType("application/vnd.google-apps.folder");
    private static final MimeType TEXT_MIME = new MimeType("text/plain");

    @Test
    void addsAccountsAsyncAndReloadsProfilesWithSessions(@TempDir Path tempDir) {
        AppExecutors executors = new AppExecutors();
        try (DatabaseManager db = new DatabaseManager(tempDir.resolve("drive.db"))) {
            SchemaInitializer.initialize(db);
            SqliteDriveRepository repo = new SqliteDriveRepository(db);
            FakeAuthService auth = new FakeAuthService(tempDir);
            FakeMultiAccountGateway gateway = new FakeMultiAccountGateway();
            DiffSyncService syncService = new DiffSyncService(gateway, repo);
            AccountManager manager = new AccountManager(auth, gateway, repo, syncService, executors);

            AccountId alice = new AccountId("alice@gmail.com");
            AccountId bob = new AccountId("bob@gmail.com");
            Instant now = Instant.parse("2026-12-29T15:00:00Z");
            AccountProfile aliceProfile = new AccountProfile(alice, "alice@gmail.com", "Alice", "https://example.com/a.png", new StorageQuota(ByteSize.ofBytes(100), ByteSize.ofBytes(1000)), now);
            AccountProfile bobProfile = new AccountProfile(bob, "bob@gmail.com", "Bob", null, new StorageQuota(ByteSize.ofBytes(200), ByteSize.ofBytes(2000)), now);
            gateway.profiles.put(alice, aliceProfile);
            gateway.profiles.put(bob, bobProfile);
            gateway.tokens.put(alice, "tok-a");
            gateway.tokens.put(bob, "tok-b");
            gateway.items.put(alice, List.of(new CloudFile(new ItemId("f1"), alice, "Alice.txt", TEXT_MIME, ItemId.root(), now, false, false, ByteSize.ofBytes(10), "md5-a")));
            gateway.items.put(bob, List.of(new CloudFile(new ItemId("f2"), bob, "Bob.txt", TEXT_MIME, ItemId.root(), now, false, false, ByteSize.ofBytes(20), "md5-b")));

            AccountProfile addedAlice = manager.addAccountAsync(alice).join();
            AccountProfile addedBob = manager.addAccountAsync(bob).join();

            assertEquals(aliceProfile, addedAlice);
            assertEquals(bobProfile, addedBob);
            assertTrue(auth.authorizedAccounts.containsAll(List.of(alice, bob)));
            assertEquals("Alice.txt", repo.findById(alice, new ItemId("f1")).map(DriveItem::name).orElse(""));
            assertEquals("Bob.txt", repo.findById(bob, new ItemId("f2")).map(DriveItem::name).orElse(""));

            AccountManager restarted = new AccountManager(auth, gateway, repo, syncService, executors);
            List<AccountProfile> loaded = restarted.loadSavedAccounts();
            assertEquals(2, loaded.size());
            assertEquals(alice, loaded.get(0).id());
            assertEquals("Alice", loaded.get(0).displayName());
            assertEquals("https://example.com/a.png", loaded.get(0).avatarUrl());
            assertEquals(aliceProfile.quota(), loaded.get(0).quota());
            assertNotNull(loaded.get(0).lastSyncedAt());
            assertEquals(bob, loaded.get(1).id());
            assertEquals("Bob", loaded.get(1).displayName());
            assertEquals(bobProfile.quota(), loaded.get(1).quota());
            assertNotNull(loaded.get(1).lastSyncedAt());
            assertEquals(ItemId.root(), restarted.getDriveSession(alice).getCurrentFolderId());
            assertEquals(ItemId.root(), restarted.getDriveSession(bob).getCurrentFolderId());
        } finally {
            executors.shutdown();
        }
    }

    @Test
    void keepsIndependentNavigationHistoryPerAccount(@TempDir Path tempDir) {
        AppExecutors executors = new AppExecutors();
        try (DatabaseManager db = new DatabaseManager(tempDir.resolve("drive.db"))) {
            SchemaInitializer.initialize(db);
            SqliteDriveRepository repo = new SqliteDriveRepository(db);
            AccountManager manager = new AccountManager(new FakeAuthService(tempDir), new FakeMultiAccountGateway(), repo, new DiffSyncService(new FakeMultiAccountGateway(), repo), executors);

            AccountId alice = new AccountId("alice@gmail.com");
            AccountId bob = new AccountId("bob@gmail.com");
            ItemId a1 = new ItemId("a1");
            ItemId a2 = new ItemId("a2");
            ItemId b1 = new ItemId("b1");

            DriveSession aliceSession = manager.getDriveSession(alice);
            aliceSession.enterFolder(a1);
            aliceSession.enterFolder(a2);
            aliceSession.goBack();

            DriveSession bobSession = manager.getDriveSession(bob);
            bobSession.enterFolder(b1);

            DriveSession aliceAgain = manager.getDriveSession(alice);
            assertEquals(a1, aliceAgain.getCurrentFolderId());
            assertTrue(aliceAgain.canGoBack());
            assertTrue(aliceAgain.canGoForward());

            DriveSession bobAgain = manager.getDriveSession(bob);
            assertEquals(b1, bobAgain.getCurrentFolderId());
            assertTrue(bobAgain.canGoBack());
            assertFalse(bobAgain.canGoForward());
        } finally {
            executors.shutdown();
        }
    }

    @Test
    void removesAccountWithoutAffectingOtherAccounts(@TempDir Path tempDir) {
        AppExecutors executors = new AppExecutors();
        try (DatabaseManager db = new DatabaseManager(tempDir.resolve("drive.db"))) {
            SchemaInitializer.initialize(db);
            SqliteDriveRepository repo = new SqliteDriveRepository(db);
            FakeAuthService auth = new FakeAuthService(tempDir);
            FakeMultiAccountGateway gateway = new FakeMultiAccountGateway();
            DiffSyncService syncService = new DiffSyncService(gateway, repo);
            AccountManager manager = new AccountManager(auth, gateway, repo, syncService, executors);

            AccountId alice = new AccountId("alice@gmail.com");
            AccountId bob = new AccountId("bob@gmail.com");
            Instant now = Instant.parse("2026-12-29T15:00:00Z");
            gateway.profiles.put(alice, new AccountProfile(alice, "alice@gmail.com", "Alice", null, new StorageQuota(ByteSize.ofBytes(10), ByteSize.ofBytes(100)), now));
            gateway.profiles.put(bob, new AccountProfile(bob, "bob@gmail.com", "Bob", null, new StorageQuota(ByteSize.ofBytes(20), ByteSize.ofBytes(200)), now));
            gateway.tokens.put(alice, "tok-a");
            gateway.tokens.put(bob, "tok-b");
            gateway.items.put(alice, List.of(new DriveFolder(ItemId.root(), alice, "Dysk Alicji", FOLDER_MIME, null, now, false, false)));
            gateway.items.put(bob, List.of(new DriveFolder(ItemId.root(), bob, "Dysk Boba", FOLDER_MIME, null, now, false, false)));

            manager.addAccountAsync(alice).join();
            manager.addAccountAsync(bob).join();
            manager.getDriveSession(alice).enterFolder(new ItemId("sub-a"));

            manager.removeAccount(alice);

            assertEquals(List.of(alice), auth.revokedAccounts);
            assertEquals(List.of(bob), repo.findAllAccounts().stream().map(AccountProfile::id).toList());
            assertTrue(repo.findById(alice, ItemId.root()).isEmpty());
            assertEquals("Dysk Boba", repo.findById(bob, ItemId.root()).map(DriveItem::name).orElse(""));
            assertEquals(ItemId.root(), manager.getDriveSession(alice).getCurrentFolderId());
        } finally {
            executors.shutdown();
        }
    }

    @Test
    void syncsMultipleAccountsInParallel(@TempDir Path tempDir) {
        AppExecutors executors = new AppExecutors();
        try (DatabaseManager db = new DatabaseManager(tempDir.resolve("drive.db"))) {
            SchemaInitializer.initialize(db);
            SqliteDriveRepository repo = new SqliteDriveRepository(db);
            FakeMultiAccountGateway gateway = new FakeMultiAccountGateway();
            DiffSyncService syncService = new DiffSyncService(gateway, repo);

            AccountId alice = new AccountId("alice@gmail.com");
            AccountId bob = new AccountId("bob@gmail.com");
            Instant now = Instant.parse("2026-12-29T15:00:00Z");
            gateway.tokens.put(alice, "tok-a");
            gateway.tokens.put(bob, "tok-b");
            gateway.items.put(alice, List.of(new CloudFile(new ItemId("fa"), alice, "A.txt", TEXT_MIME, ItemId.root(), now, false, false, ByteSize.ofBytes(1), "m1")));
            gateway.items.put(bob, List.of(new CloudFile(new ItemId("fb"), bob, "B.txt", TEXT_MIME, ItemId.root(), now, false, false, ByteSize.ofBytes(2), "m2")));

            syncService.syncAll(List.of(alice, bob), executors.getExecutorService()).join();

            assertEquals(Optional.of("tok-a"), repo.findStartPageToken(alice));
            assertEquals(Optional.of("tok-b"), repo.findStartPageToken(bob));
            assertTrue(repo.findById(alice, new ItemId("fa")).isPresent());
            assertTrue(repo.findById(bob, new ItemId("fb")).isPresent());
        } finally {
            executors.shutdown();
        }
    }

    private static class FakeAuthService extends GoogleAuthService {
        private final List<AccountId> authorizedAccounts = Collections.synchronizedList(new ArrayList<>());
        private final List<AccountId> revokedAccounts = Collections.synchronizedList(new ArrayList<>());

        private FakeAuthService(Path tempDir) {
            super("gui.gle-drive-test", tempDir.resolve("missing.json"), tempDir.resolve("tokens"), DEFAULT_SCOPES);
        }

        @Override
        public synchronized Credential authorize(AccountId accountId) {
            authorizedAccounts.add(accountId);
            return null;
        }

        @Override
        public synchronized void revokeLocalToken(AccountId accountId) {
            revokedAccounts.add(accountId);
        }
    }

    private static class FakeMultiAccountGateway implements DriveGateway {
        private final Map<AccountId, AccountProfile> profiles = new HashMap<>();
        private final Map<AccountId, String> tokens = new HashMap<>();
        private final Map<AccountId, List<DriveItem>> items = new HashMap<>();

        @Override
        public AccountProfile fetchProfile(AccountId accountId) {
            return profiles.get(accountId);
        }

        @Override
        public List<DriveItem> fetchAllMetadata(AccountId accountId) {
            return items.getOrDefault(accountId, List.of());
        }

        @Override
        public DriveItem createFolder(AccountId accountId, ItemId parentId, String name) {
            throw new UnsupportedOperationException();
        }

        @Override
        public DriveItem rename(AccountId accountId, ItemId itemId, String newName) {
            throw new UnsupportedOperationException();
        }

        @Override
        public void moveToTrash(AccountId accountId, ItemId itemId) {
            throw new UnsupportedOperationException();
        }

        @Override
        public String fetchStartPageToken(AccountId accountId) {
            return tokens.get(accountId);
        }

        @Override
        public PageChanges fetchChanges(AccountId accountId, String pageToken) {
            throw new UnsupportedOperationException();
        }
    }
}
