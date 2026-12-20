package com.example.repository;

import com.example.cli.ConsoleSyncDisplay;
import com.example.core.DriveQuery;
import com.example.core.SortDirection;
import com.example.core.SortOptions;
import com.example.core.SyncChanges;
import com.example.core.exception.AccountNotAuthorizedException;
import com.example.core.exception.DriveException;
import com.example.core.exception.DriveItemNotFoundException;
import com.example.core.exception.DriveSyncException;
import com.example.core.exception.UnsupportedOpenModeException;
import com.example.core.exception.WorkspaceExportException;
import com.example.core.port.DriveChangeListener;
import com.example.model.AccountId;
import com.example.model.ByteSize;
import com.example.model.CloudFile;
import com.example.model.DriveItem;
import com.example.model.ItemId;
import com.example.model.MimeType;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ObserverAndSyncTest {
    private static final MimeType TEXT_MIME = new MimeType("text/plain");

    @Test
    void appliesSyncChangesAndNotifiesRegisteredObservers() {
        InMemoryDriveRepository repository = new InMemoryDriveRepository();
        ConsoleSyncDisplay display = new ConsoleSyncDisplay();
        RecordingListener recorder = new RecordingListener();
        repository.addListener(display);
        repository.addListener(recorder);

        AccountId account = new AccountId("user@gmail.com");
        Instant now = Instant.now();
        DriveItem file1 = new CloudFile(new ItemId("f1"), account, "Plan.txt", TEXT_MIME, ItemId.root(), now, false, false, ByteSize.ofBytes(100), "md5-1");
        DriveItem file2 = new CloudFile(new ItemId("f2"), account, "Stary.txt", TEXT_MIME, ItemId.root(), now, false, false, ByteSize.ofBytes(200), "md5-2");
        repository.driveSync(account, new SyncChanges(List.of(file1, file2), List.of()));

        DriveItem updatedFile1 = new CloudFile(new ItemId("f1"), account, "Plan-v2.txt", TEXT_MIME, ItemId.root(), now, false, true, ByteSize.ofBytes(150), "md5-1b");
        repository.driveSync(account, new SyncChanges(List.of(updatedFile1), List.of(new ItemId("f2"), new ItemId("missing"))));

        assertEquals(2, display.getNumOfChanges());
        assertEquals(List.of("user@gmail.com|Drive Sync Complete (2 changes)", "user@gmail.com|Drive Sync Complete (2 changes)"), recorder.messages);
        assertEquals(List.of(updatedFile1), repository.listContent(account, ItemId.root()));
        assertNull(repository.findById(account, new ItemId("f2")));
    }

    @Test
    void stopsNotifyingListenerAfterRemoval() {
        InMemoryDriveRepository repository = new InMemoryDriveRepository();
        ConsoleSyncDisplay display = new ConsoleSyncDisplay();
        repository.addListener(display);

        AccountId account = new AccountId("user@gmail.com");
        DriveItem file1 = new CloudFile(new ItemId("f1"), account, "A.txt", TEXT_MIME, ItemId.root(), Instant.now(), false, false, ByteSize.ofBytes(50), "md5-a");
        DriveItem file2 = new CloudFile(new ItemId("f2"), account, "B.txt", TEXT_MIME, ItemId.root(), Instant.now(), false, false, ByteSize.ofBytes(60), "md5-b");

        repository.driveSync(account, new SyncChanges(List.of(file1), List.of()));
        repository.removeListener(display);
        repository.driveSync(account, new SyncChanges(List.of(file2), List.of()));

        assertEquals(1, display.getNumOfChanges());
        assertEquals(2, repository.listContent(account, ItemId.root()).size());
    }

    @Test
    void rejectsNullArgumentsInDriveSyncWithoutNotifyingListeners() {
        InMemoryDriveRepository repository = new InMemoryDriveRepository();
        ConsoleSyncDisplay display = new ConsoleSyncDisplay();
        repository.addListener(display);
        AccountId account = new AccountId("user@gmail.com");
        SyncChanges emptyChanges = new SyncChanges(List.of(), List.of());

        assertThrows(NullPointerException.class, () -> repository.driveSync(null, emptyChanges));
        assertThrows(NullPointerException.class, () -> repository.driveSync(account, null));
        assertEquals(0, display.getNumOfChanges());
    }

    @Test
    void ignoresRemovedIdsSafelyWhenAccountHasNoSavedItems() {
        InMemoryDriveRepository repository = new InMemoryDriveRepository();
        RecordingListener recorder = new RecordingListener();
        repository.addListener(recorder);
        AccountId emptyAccount = new AccountId("empty@gmail.com");

        repository.driveSync(emptyAccount, new SyncChanges(List.of(), List.of(new ItemId("ghost"))));

        assertEquals(List.of("empty@gmail.com|Drive Sync Complete (0 changes)"), recorder.messages);
        assertTrue(repository.listContent(emptyAccount, ItemId.root()).isEmpty());
    }

    @Test
    void buildsCheckedAndUncheckedExceptionHierarchy() {
        ItemId missingId = new ItemId("missing-42");
        Throwable cause = new IllegalStateException("root cause");

        DriveItemNotFoundException notFound = new DriveItemNotFoundException(missingId);
        AccountNotAuthorizedException unauthorized = new AccountNotAuthorizedException("Brak dostępu", cause);
        DriveSyncException syncFailed = new DriveSyncException("Błąd synchronizacji", cause);
        UnsupportedOpenModeException openFailed = new UnsupportedOpenModeException("Nieobsługiwany tryb", cause);
        WorkspaceExportException exportFailed = new WorkspaceExportException("Błąd eksportu", cause);

        assertEquals(missingId, notFound.itemId());
        assertTrue(notFound.getMessage().contains("missing-42"));
        assertTrue(notFound instanceof DriveException);
        assertTrue(unauthorized instanceof RuntimeException);
        assertSame(cause, unauthorized.getCause());
        assertSame(cause, syncFailed.getCause());
        assertFalse(RuntimeException.class.isAssignableFrom(UnsupportedOpenModeException.class));
        assertFalse(RuntimeException.class.isAssignableFrom(WorkspaceExportException.class));
        assertEquals("Nieobsługiwany tryb", openFailed.getMessage());
        assertEquals("Błąd eksportu", exportFailed.getMessage());
    }

    @Test
    void storesDriveQueryFilterAndSortOptions() {
        AccountId account = new AccountId("user@gmail.com");
        DriveQuery query = new DriveQuery(account, ItemId.root(), "raport", false, true, SortOptions.MODIFICATION_DATE, SortDirection.DESC);

        assertEquals(account, query.accountId());
        assertEquals("raport", query.searchText());
        assertFalse(query.includeTrashed());
        assertTrue(query.starredOnly());
        assertEquals(SortOptions.MODIFICATION_DATE, query.sortField());
        assertEquals(SortDirection.DESC, query.sortDirection());
    }

    private static class RecordingListener implements DriveChangeListener {
        private final List<String> messages = new ArrayList<>();

        @Override
        public void changedFilesOnDrive(AccountId accountId, String message) {
            messages.add(accountId.value() + "|" + message);
        }
    }
}
