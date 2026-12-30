package com.example.storage;

import com.example.core.DriveQuery;
import com.example.core.PageChanges;
import com.example.core.SortDirection;
import com.example.core.SortOptions;
import com.example.core.SyncChanges;
import com.example.core.exception.DriveSyncException;
import com.example.core.port.DriveChangeListener;
import com.example.core.port.DriveGateway;
import com.example.model.AccountId;
import com.example.model.AccountProfile;
import com.example.model.ByteSize;
import com.example.model.CloudFile;
import com.example.model.DriveFolder;
import com.example.model.DriveItem;
import com.example.model.GoogleWorkspaceDoc;
import com.example.model.ItemId;
import com.example.model.MimeType;
import com.example.sync.DiffSyncService;
import com.google.api.client.googleapis.json.GoogleJsonResponseException;
import com.google.api.client.http.HttpHeaders;
import com.google.api.client.http.HttpResponseException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SqliteAndDiffSyncTest {
    private static final MimeType FOLDER_MIME = new MimeType("application/vnd.google-apps.folder");
    private static final MimeType TEXT_MIME = new MimeType("text/plain");
    private static final MimeType DOC_MIME = new MimeType("application/vnd.google-apps.document");

    @Test
    void enablesWalModeAndInitializesSchemaIdempotently(@TempDir Path tempDir) throws SQLException {
        Path dbPath = tempDir.resolve("nested/drive.db");
        try (DatabaseManager db = new DatabaseManager(dbPath)) {
            SchemaInitializer.initialize(db);
            SchemaInitializer.initialize(db);

            try (Connection conn = db.getConnection();
                 Statement stmt = conn.createStatement();
                 ResultSet rs = stmt.executeQuery("PRAGMA journal_mode;")) {
                assertTrue(rs.next());
                assertEquals("wal", rs.getString(1).toLowerCase());
            }
        }
    }

    @Test
    void persistsUpsertsUpdatesDeletesAndIsolatesAccounts(@TempDir Path tempDir) {
        try (DatabaseManager db = new DatabaseManager(tempDir.resolve("drive.db"))) {
            SchemaInitializer.initialize(db);
            SqliteDriveRepository repo = new SqliteDriveRepository(db);
            RecordingListener listener = new RecordingListener();
            repo.addListener(listener);

            AccountId alice = new AccountId("alice@gmail.com");
            AccountId bob = new AccountId("bob@gmail.com");
            Instant now = Instant.parse("2026-12-29T10:00:00Z");

            DriveItem aliceRoot = new DriveFolder(ItemId.root(), alice, "Mój dysk", FOLDER_MIME, null, now, false, false);
            DriveItem bobRoot = new DriveFolder(ItemId.root(), bob, "Dysk Boba", FOLDER_MIME, null, now, false, false);
            DriveItem emptyFile = new CloudFile(new ItemId("f0"), alice, "Pusty.txt", TEXT_MIME, ItemId.root(), now, false, false, ByteSize.ofBytes(0), "md5-0");
            DriveItem unknownFile = new CloudFile(new ItemId("f1"), alice, "Nieznany.bin", TEXT_MIME, ItemId.root(), now, false, true, ByteSize.unknown(), null);
            DriveItem doc = new GoogleWorkspaceDoc(new ItemId("d1"), alice, "Notatki", DOC_MIME, ItemId.root(), now, false, false);
            DriveItem trashed = new CloudFile(new ItemId("f2"), alice, "Kosz.txt", TEXT_MIME, ItemId.root(), now, true, false, ByteSize.ofBytes(50), "md5-2");

            repo.driveSync(alice, new SyncChanges(List.of(aliceRoot, emptyFile, unknownFile, doc, trashed), List.of()));
            repo.saveAll(bob, List.of(bobRoot));

            DriveItem updatedDoc = new GoogleWorkspaceDoc(new ItemId("d1"), alice, "Notatki v2", DOC_MIME, ItemId.root(), now, false, true);
            repo.driveSync(alice, new SyncChanges(List.of(updatedDoc), List.of(new ItemId("f2"), new ItemId("missing"))));

            assertEquals(List.of("alice@gmail.com|Drive Sync Complete (5 changes)", "alice@gmail.com|Drive Sync Complete (2 changes)"), listener.messages);
            assertEquals("Mój dysk", repo.findById(alice, ItemId.root()).map(DriveItem::name).orElse(""));
            assertEquals("Dysk Boba", repo.findById(bob, ItemId.root()).map(DriveItem::name).orElse(""));
            assertEquals(List.of(aliceRoot), repo.listContent(alice, null));
            assertEquals(3, repo.listContent(alice, ItemId.root()).size());

            CloudFile loadedEmpty = assertInstanceOf(CloudFile.class, repo.findById(alice, new ItemId("f0")).orElseThrow());
            assertTrue(loadedEmpty.size().isKnown());
            assertEquals(0L, loadedEmpty.size().bytes());

            CloudFile loadedUnknown = assertInstanceOf(CloudFile.class, repo.findById(alice, new ItemId("f1")).orElseThrow());
            assertFalse(loadedUnknown.size().isKnown());
            assertTrue(loadedUnknown.starred());

            GoogleWorkspaceDoc loadedDoc = assertInstanceOf(GoogleWorkspaceDoc.class, repo.findById(alice, new ItemId("d1")).orElseThrow());
            assertEquals("Notatki v2", loadedDoc.name());
            assertTrue(loadedDoc.starred());

            assertTrue(repo.findById(alice, new ItemId("f2")).isEmpty());
            assertEquals(List.of(aliceRoot, loadedDoc), repo.folderPath(alice, new ItemId("d1")));

            repo.deleteByIds(alice, List.of(new ItemId("f0")));
            assertTrue(repo.findById(alice, new ItemId("f0")).isEmpty());
            assertTrue(repo.findById(bob, ItemId.root()).isPresent());
        }
    }

    @Test
    void filtersAndSortsItemsInQuery(@TempDir Path tempDir) {
        try (DatabaseManager db = new DatabaseManager(tempDir.resolve("drive.db"))) {
            SchemaInitializer.initialize(db);
            SqliteDriveRepository repo = new SqliteDriveRepository(db);
            AccountId account = new AccountId("user@gmail.com");
            Instant t1 = Instant.parse("2026-01-01T10:00:00Z");
            Instant t2 = Instant.parse("2026-01-02T10:00:00Z");
            ItemId docs = new ItemId("docs");

            DriveItem folderZ = new DriveFolder(docs, account, "Zeta", FOLDER_MIME, ItemId.root(), t1, false, true);
            DriveItem report = new CloudFile(new ItemId("f1"), account, "Raport_100%.txt", TEXT_MIME, docs, t2, false, true, ByteSize.ofBytes(200), "md5-1");
            DriveItem plainReport = new CloudFile(new ItemId("f2"), account, "RaportX1000.txt", TEXT_MIME, docs, t1, false, false, ByteSize.ofBytes(100), "md5-2");
            DriveItem trashed = new CloudFile(new ItemId("f3"), account, "Raport_kosz.txt", TEXT_MIME, docs, t1, true, false, ByteSize.ofBytes(50), "md5-3");
            repo.saveAll(account, List.of(folderZ, report, plainReport, trashed));

            List<DriveItem> literalPercent = repo.query(new DriveQuery(account, docs, "100%", false, false, SortOptions.NAME, SortDirection.ASC));
            List<DriveItem> withTrash = repo.query(new DriveQuery(account, docs, "raport", true, false, SortOptions.SIZE, SortDirection.ASC));
            List<DriveItem> globalStarredDesc = repo.query(new DriveQuery(account, null, "   ", false, true, SortOptions.NAME, SortDirection.DESC));

            assertEquals(List.of(report), literalPercent);
            assertEquals(List.of(trashed, plainReport, report), withTrash);
            assertEquals(List.of(folderZ, report), globalStarredDesc);
        }
    }

    @Test
    void runsFullSyncThenMultiPageDiffSync(@TempDir Path tempDir) {
        try (DatabaseManager db = new DatabaseManager(tempDir.resolve("drive.db"))) {
            SchemaInitializer.initialize(db);
            SqliteDriveRepository repo = new SqliteDriveRepository(db);
            FakeSyncGateway gateway = new FakeSyncGateway();
            DiffSyncService service = new DiffSyncService(gateway, repo);

            AccountId account = new AccountId("user@gmail.com");
            Instant now = Instant.parse("2026-12-29T10:00:00Z");
            DriveItem folder = new DriveFolder(new ItemId("d1"), account, "Folder", FOLDER_MIME, ItemId.root(), now, false, false);
            DriveItem file1 = new CloudFile(new ItemId("f1"), account, "One.txt", TEXT_MIME, ItemId.root(), now, false, false, ByteSize.ofBytes(10), "md5-1");
            DriveItem file2 = new CloudFile(new ItemId("f2"), account, "Two.txt", TEXT_MIME, ItemId.root(), now, false, false, ByteSize.ofBytes(20), "md5-2");

            gateway.startPageToken = "t1";
            gateway.allMetadata = List.of(folder, file1, file2);

            service.syncChanges(account);

            assertEquals(1, gateway.fullSyncCalls);
            assertEquals(Optional.of("t1"), repo.findStartPageToken(account));
            assertEquals(3, repo.listContent(account, ItemId.root()).size());

            DriveItem updatedFile1 = new CloudFile(new ItemId("f1"), account, "One-renamed.txt", TEXT_MIME, ItemId.root(), now, false, true, ByteSize.ofBytes(15), "md5-1b");
            gateway.changePages.put("t1", new PageChanges(new SyncChanges(List.of(updatedFile1), List.of()), "p2", null));
            gateway.changePages.put("p2", new PageChanges(new SyncChanges(List.of(), List.of(new ItemId("f2"))), null, "t2"));

            service.syncChanges(account);

            assertEquals(1, gateway.fullSyncCalls);
            assertEquals(Optional.of("t2"), repo.findStartPageToken(account));
            assertEquals("One-renamed.txt", repo.findById(account, new ItemId("f1")).map(DriveItem::name).orElse(""));
            assertTrue(repo.findById(account, new ItemId("f2")).isEmpty());
            assertTrue(repo.findById(account, new ItemId("d1")).isPresent());
        }
    }

    @Test
    void clearsAccountAndRunsFullResyncOnHttp410Gone(@TempDir Path tempDir) {
        try (DatabaseManager db = new DatabaseManager(tempDir.resolve("drive.db"))) {
            SchemaInitializer.initialize(db);
            SqliteDriveRepository repo = new SqliteDriveRepository(db);
            FakeSyncGateway gateway = new FakeSyncGateway();
            DiffSyncService service = new DiffSyncService(gateway, repo);

            AccountId account = new AccountId("user@gmail.com");
            Instant now = Instant.parse("2026-12-29T10:00:00Z");
            DriveItem oldFile = new CloudFile(new ItemId("old"), account, "Stary.txt", TEXT_MIME, ItemId.root(), now, false, false, ByteSize.ofBytes(5), "md5-old");
            DriveItem freshFile = new CloudFile(new ItemId("fresh"), account, "Nowy.txt", TEXT_MIME, ItemId.root(), now, false, false, ByteSize.ofBytes(9), "md5-fresh");

            repo.saveAll(account, List.of(oldFile));
            repo.saveStartPageToken(account, "expired-token");

            GoogleJsonResponseException gone = new GoogleJsonResponseException(new HttpResponseException.Builder(410, "Gone", new HttpHeaders()), null);
            gateway.changesError = new DriveSyncException("Token expired", gone);
            gateway.startPageToken = "fresh-token";
            gateway.allMetadata = List.of(freshFile);

            service.syncChanges(account);

            assertEquals(1, gateway.fullSyncCalls);
            assertTrue(repo.findById(account, new ItemId("old")).isEmpty());
            assertEquals("Nowy.txt", repo.findById(account, new ItemId("fresh")).map(DriveItem::name).orElse(""));
            assertEquals(Optional.of("fresh-token"), repo.findStartPageToken(account));
        }
    }

    private static class RecordingListener implements DriveChangeListener {
        private final List<String> messages = new ArrayList<>();

        @Override
        public void changedFilesOnDrive(AccountId accountId, String message) {
            messages.add(accountId.value() + "|" + message);
        }
    }

    private static class FakeSyncGateway implements DriveGateway {
        private String startPageToken = "t0";
        private List<DriveItem> allMetadata = List.of();
        private final Map<String, PageChanges> changePages = new HashMap<>();
        private DriveSyncException changesError;
        private int fullSyncCalls = 0;

        @Override
        public AccountProfile fetchProfile(AccountId accountId) {
            throw new UnsupportedOperationException();
        }

        @Override
        public List<DriveItem> fetchAllMetadata(AccountId accountId) {
            fullSyncCalls++;
            return allMetadata;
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
        public DriveItem move(AccountId accountId, ItemId itemId, ItemId previousParentId, ItemId targetParentId) {
            throw new UnsupportedOperationException();
        }

        @Override
        public void moveToTrash(AccountId accountId, ItemId itemId) {
            throw new UnsupportedOperationException();
        }

        @Override
        public String fetchStartPageToken(AccountId accountId) {
            return startPageToken;
        }

        @Override
        public PageChanges fetchChanges(AccountId accountId, String pageToken) {
            if (changesError != null) {
                throw changesError;
            }
            return changePages.get(pageToken);
        }
    }
}
