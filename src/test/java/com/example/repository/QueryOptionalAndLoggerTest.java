package com.example.repository;

import com.example.cli.FileSyncLogger;
import com.example.core.DriveItemComparators;
import com.example.core.DriveQuery;
import com.example.core.SortDirection;
import com.example.core.SortOptions;
import com.example.core.SyncChanges;
import com.example.core.exception.DriveItemNotFoundException;
import com.example.core.exception.DriveSyncException;
import com.example.model.AccountId;
import com.example.model.ByteSize;
import com.example.model.CloudFile;
import com.example.model.DriveFolder;
import com.example.model.DriveItem;
import com.example.model.ItemId;
import com.example.model.MimeType;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class QueryOptionalAndLoggerTest {
    private static final MimeType FOLDER_MIME = new MimeType("application/vnd.google-apps.folder");
    private static final MimeType TEXT_MIME = new MimeType("text/plain");

    @Test
    void keepsFoldersBeforeFilesForBothSortDirections() {
        AccountId account = new AccountId("user@gmail.com");
        Instant t1 = Instant.parse("2026-01-01T10:00:00Z");
        Instant t2 = Instant.parse("2026-01-02T10:00:00Z");
        Instant t3 = Instant.parse("2026-01-03T10:00:00Z");
        DriveItem folderZ = new DriveFolder(new ItemId("d1"), account, "Zeta", FOLDER_MIME, ItemId.root(), t1, false, false);
        DriveItem folderA = new DriveFolder(new ItemId("d2"), account, "alpha", FOLDER_MIME, ItemId.root(), t2, false, false);
        DriveItem fileB = new CloudFile(new ItemId("f1"), account, "Beta.txt", TEXT_MIME, ItemId.root(), t3, false, false, ByteSize.ofBytes(500), "md5-1");
        DriveItem fileA = new CloudFile(new ItemId("f2"), account, "aaa.txt", TEXT_MIME, ItemId.root(), t1, false, false, ByteSize.ofBytes(100), "md5-2");

        List<DriveItem> byNameAsc = new ArrayList<>(List.of(fileB, folderZ, fileA, folderA));
        byNameAsc.sort(DriveItemComparators.compare(SortOptions.NAME, SortDirection.ASC));
        assertEquals(List.of(folderA, folderZ, fileA, fileB), byNameAsc);

        List<DriveItem> byNameDesc = new ArrayList<>(List.of(fileB, folderZ, fileA, folderA));
        byNameDesc.sort(DriveItemComparators.compare(SortOptions.NAME, SortDirection.DESC));
        assertEquals(List.of(folderZ, folderA, fileB, fileA), byNameDesc);

        List<DriveItem> byDateDesc = new ArrayList<>(List.of(fileB, folderZ, fileA, folderA));
        byDateDesc.sort(DriveItemComparators.compare(SortOptions.MODIFICATION_DATE, SortDirection.DESC));
        assertEquals(List.of(folderA, folderZ, fileB, fileA), byDateDesc);

        List<DriveItem> bySizeDesc = new ArrayList<>(List.of(fileB, folderZ, fileA, folderA));
        bySizeDesc.sort(DriveItemComparators.compare(SortOptions.SIZE, SortDirection.DESC));
        assertEquals(List.of(fileB, fileA), bySizeDesc.subList(2, 4));
        assertTrue(bySizeDesc.get(0).isNavigable());
        assertTrue(bySizeDesc.get(1).isNavigable());
    }

    @Test
    void filtersByFolderTrashStarAndSearchTextInQuery() {
        InMemoryDriveRepository repository = new InMemoryDriveRepository();
        AccountId account = new AccountId("user@gmail.com");
        Instant now = Instant.now();
        ItemId docs = new ItemId("docs");
        DriveItem folder = new DriveFolder(docs, account, "Dokumenty", FOLDER_MIME, ItemId.root(), now, false, true);
        DriveItem report = new CloudFile(new ItemId("f1"), account, "Raport_2026.txt", TEXT_MIME, docs, now, false, true, ByteSize.ofBytes(200), "md5-1");
        DriveItem trashed = new CloudFile(new ItemId("f2"), account, "Raport_stary.txt", TEXT_MIME, docs, now, true, true, ByteSize.ofBytes(100), "md5-2");
        DriveItem other = new CloudFile(new ItemId("f3"), account, "Notatki.txt", TEXT_MIME, ItemId.root(), now, false, false, ByteSize.ofBytes(50), "md5-3");
        repository.saveAll(account, List.of(folder, report, trashed, other));

        List<DriveItem> scoped = repository.query(new DriveQuery(account, docs, "raport", false, false, SortOptions.NAME, SortDirection.ASC));
        List<DriveItem> withTrash = repository.query(new DriveQuery(account, docs, "raport", true, false, SortOptions.SIZE, SortDirection.ASC));
        List<DriveItem> globalStarred = repository.query(new DriveQuery(account, null, "   ", false, true, SortOptions.NAME, SortDirection.ASC));
        List<DriveItem> missingAccount = repository.query(new DriveQuery(new AccountId("missing@gmail.com"), null, null, true, false, SortOptions.NAME, SortDirection.ASC));

        assertEquals(List.of(report), scoped);
        assertEquals(List.of(trashed, report), withTrash);
        assertEquals(List.of(folder, report), globalStarred);
        assertTrue(missingAccount.isEmpty());
    }

    @Test
    void returnsOptionalFromFindByIdWithoutNull() {
        InMemoryDriveRepository repository = new InMemoryDriveRepository();
        AccountId account = new AccountId("user@gmail.com");
        DriveItem file = new CloudFile(new ItemId("f1"), account, "Plik.txt", TEXT_MIME, ItemId.root(), Instant.now(), false, false, ByteSize.ofBytes(10), "md5-1");
        repository.saveAll(account, List.of(file));

        Optional<DriveItem> found = repository.findById(account, new ItemId("f1"));
        Optional<DriveItem> missingItem = repository.findById(account, new ItemId("missing"));
        Optional<DriveItem> missingAccount = repository.findById(new AccountId("unknown@gmail.com"), new ItemId("f1"));

        assertTrue(found.isPresent());
        assertEquals("Plik.txt", found.map(DriveItem::name).orElse(""));
        assertTrue(missingItem.isEmpty());
        assertTrue(missingAccount.isEmpty());
        ItemId missingId = new ItemId("missing");
        DriveItemNotFoundException ex = assertThrows(DriveItemNotFoundException.class, () -> missingItem.orElseThrow(() -> new DriveItemNotFoundException(missingId)));
        assertEquals(missingId, ex.itemId());
    }

    @Test
    void appendsSyncLogsPerAccountInTempDirectory(@TempDir Path tempDir) throws IOException {
        InMemoryDriveRepository repository = new InMemoryDriveRepository();
        FileSyncLogger logger = new FileSyncLogger(tempDir);
        repository.addListener(logger);

        AccountId accountA = new AccountId("alice@gmail.com");
        AccountId accountB = new AccountId("bob@gmail.com");
        DriveItem fileA = new CloudFile(new ItemId("f1"), accountA, "A.txt", TEXT_MIME, ItemId.root(), Instant.now(), false, false, ByteSize.ofBytes(10), "md5-a");
        DriveItem fileB = new CloudFile(new ItemId("f2"), accountB, "B.txt", TEXT_MIME, ItemId.root(), Instant.now(), false, false, ByteSize.ofBytes(20), "md5-b");

        repository.driveSync(accountA, new SyncChanges(List.of(fileA), List.of()));
        repository.driveSync(accountA, new SyncChanges(List.of(), List.of(new ItemId("f1"))));
        repository.driveSync(accountB, new SyncChanges(List.of(fileB), List.of()));

        Path logA = tempDir.resolve("alice@gmail.com.log");
        Path logB = tempDir.resolve("bob@gmail.com.log");
        List<String> linesA = Files.readAllLines(logA);
        List<String> linesB = Files.readAllLines(logB);

        assertEquals(2, linesA.size());
        assertTrue(linesA.get(0).startsWith("alice@gmail.com: Drive Sync Complete (1 changes) "));
        assertTrue(linesA.get(1).startsWith("alice@gmail.com: Drive Sync Complete (1 changes) "));
        assertEquals(1, linesB.size());
        assertTrue(linesB.get(0).startsWith("bob@gmail.com: Drive Sync Complete (1 changes) "));
    }

    @Test
    void wrapsIoExceptionInDriveSyncExceptionWhenLogDirIsAFile(@TempDir Path tempDir) throws IOException {
        Path notADir = tempDir.resolve("not-a-directory");
        Files.createFile(notADir);
        FileSyncLogger logger = new FileSyncLogger(notADir);
        AccountId account = new AccountId("user@gmail.com");

        DriveSyncException ex = assertThrows(DriveSyncException.class, () -> logger.changedFilesOnDrive(account, "msg"));
        assertInstanceOf(IOException.class, ex.getCause());
    }
}
