package com.example.repository;

import com.example.cli.ConsoleTreePrinter;
import com.example.model.AccountId;
import com.example.model.ByteSize;
import com.example.model.CloudFile;
import com.example.model.DriveFolder;
import com.example.model.DriveItem;
import com.example.model.ItemId;
import com.example.model.MimeType;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class InMemoryDriveRepositoryTest {
    private static final MimeType FOLDER_MIME = new MimeType("application/vnd.google-apps.folder");
    private static final MimeType TEXT_MIME = new MimeType("text/plain");

    @Test
    void isolatesDataBetweenAccounts() {
        InMemoryDriveRepository repository = new InMemoryDriveRepository();
        AccountId accountA = new AccountId("a@gmail.com");
        AccountId accountB = new AccountId("b@gmail.com");
        DriveItem fileA = new CloudFile(new ItemId("f1"), accountA, "Notatki.txt", TEXT_MIME, ItemId.root(), Instant.now(), false, false, ByteSize.ofBytes(128), "md5-a");
        DriveItem fileB = new CloudFile(new ItemId("f2"), accountB, "Sekret.txt", TEXT_MIME, ItemId.root(), Instant.now(), false, false, ByteSize.ofBytes(256), "md5-b");

        repository.saveAll(accountA, List.of(fileA));
        repository.saveAll(accountB, List.of(fileB));

        assertEquals(List.of(fileA), repository.listContent(accountA, ItemId.root()));
        assertEquals(List.of(fileB), repository.listContent(accountB, ItemId.root()));
        assertNull(repository.findById(accountA, new ItemId("f2")));
        assertTrue(repository.listContent(new AccountId("unknown@gmail.com"), ItemId.root()).isEmpty());
    }

    @Test
    void buildsFolderPathAndFormatsConsoleTree() {
        InMemoryDriveRepository repository = new InMemoryDriveRepository();
        ConsoleTreePrinter printer = new ConsoleTreePrinter();
        AccountId account = new AccountId("user@gmail.com");
        Instant now = Instant.now();
        DriveItem root = new DriveFolder(ItemId.root(), account, "Mój dysk", FOLDER_MIME, null, now, false, false);
        DriveItem projects = new DriveFolder(new ItemId("p1"), account, "Projekty", FOLDER_MIME, ItemId.root(), now, false, false);
        DriveItem java = new DriveFolder(new ItemId("p2"), account, "Java", FOLDER_MIME, new ItemId("p1"), now, false, false);
        DriveItem readme = new CloudFile(new ItemId("f1"), account, "README.txt", TEXT_MIME, new ItemId("p2"), now, false, true, ByteSize.ofBytes(512), "md5-readme");
        repository.saveAll(account, List.of(root, projects, java, readme));

        List<DriveItem> path = repository.folderPath(account, new ItemId("p2"));
        List<DriveItem> content = repository.listContent(account, new ItemId("p2"));
        String output = printer.print(path, content);

        assertEquals(List.of(root, projects, java), path);
        assertEquals(List.of(readme), content);
        assertTrue(output.startsWith("Mój dysk > Projekty > Java\n"));
        assertTrue(output.contains("[FILE] README.txt*  {TEXT }"));
    }

    @Test
    void stopsFolderPathSafelyOnCyclicParentIds() {
        InMemoryDriveRepository repository = new InMemoryDriveRepository();
        AccountId account = new AccountId("user@gmail.com");
        Instant now = Instant.now();
        ItemId idA = new ItemId("cycle-a");
        ItemId idB = new ItemId("cycle-b");
        DriveItem folderA = new DriveFolder(idA, account, "Folder A", FOLDER_MIME, idB, now, false, false);
        DriveItem folderB = new DriveFolder(idB, account, "Folder B", FOLDER_MIME, idA, now, false, false);
        repository.saveAll(account, List.of(folderA, folderB));

        List<DriveItem> path = repository.folderPath(account, idA);

        assertEquals(List.of(folderB, folderA), path);
    }

    @Test
    void excludesTrashedItemsAndDeletesByIds() {
        InMemoryDriveRepository repository = new InMemoryDriveRepository();
        AccountId account = new AccountId("user@gmail.com");
        Instant now = Instant.now();
        DriveItem active = new CloudFile(new ItemId("1"), account, "Aktywny.txt", TEXT_MIME, ItemId.root(), now, false, false, ByteSize.ofBytes(64), "md5-1");
        DriveItem trashed = new CloudFile(new ItemId("2"), account, "Kosz.txt", TEXT_MIME, ItemId.root(), now, true, false, ByteSize.ofBytes(64), "md5-2");
        repository.saveAll(account, List.of(active, trashed));

        List<DriveItem> visibleBeforeDelete = repository.listContent(account, ItemId.root());
        repository.deleteByIds(account, List.of(new ItemId("1")));

        assertEquals(List.of(active), visibleBeforeDelete);
        assertNull(repository.findById(account, new ItemId("1")));
        assertTrue(repository.listContent(account, ItemId.root()).isEmpty());
        assertThrows(IllegalArgumentException.class, () -> repository.deleteByIds(new AccountId("missing@gmail.com"), List.of(new ItemId("1"))));
    }
}
