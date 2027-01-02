package com.example.core;

import com.example.core.exception.ChecksumMismatchException;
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
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class FolderZipDownloadServiceTest {
    private static final AccountId ACCOUNT = new AccountId("default");
    private static final Instant NOW = Instant.parse("2027-01-02T12:00:00Z");
    private static final MimeType FOLDER_MIME = new MimeType("application/vnd.google-apps.folder");
    private static final MimeType TEXT_MIME = new MimeType("text/plain");
    private static final MimeType DOC_MIME = new MimeType("application/vnd.google-apps.document");
    private static final MimeType FORM_MIME = new MimeType("application/vnd.google-apps.form");
    private static final byte[] HELLO_BYTES = "hello world".getBytes(StandardCharsets.UTF_8);
    private static final String HELLO_MD5 = "5eb63bbbe01eeed093cb22bb8f5acdc3";

    @TempDir
    Path tempDir;

    @Test
    void zipsNestedFoldersBinaryFilesWorkspaceDocsAndSkipsTrashedAndUnsupported() throws IOException {
        DriveFolder root = folder("dir-root", ItemId.root(), "Projekt:2027", false);
        DriveFolder sub = folder("dir-sub", root.id(), "Dokumenty", false);
        DriveFolder emptySub = folder("dir-empty", root.id(), "Pusty", false);
        DriveFolder trashedSub = folder("dir-trash", root.id(), "Usuniety", true);

        CloudFile file1 = new CloudFile(
                new ItemId("f1"), ACCOUNT, "readme.txt", TEXT_MIME, root.id(), NOW,
                false, false, ByteSize.ofBytes(HELLO_BYTES.length), HELLO_MD5);
        CloudFile fileInSub = new CloudFile(
                new ItemId("f2"), ACCOUNT, "dane.txt", TEXT_MIME, sub.id(), NOW,
                false, false, ByteSize.ofBytes(HELLO_BYTES.length), HELLO_MD5);
        CloudFile trashedFile = new CloudFile(
                new ItemId("f-trash"), ACCOUNT, "stary.txt", TEXT_MIME, root.id(), NOW,
                true, false, ByteSize.ofBytes(4), null);
        GoogleWorkspaceDoc doc = new GoogleWorkspaceDoc(
                new ItemId("d1"), ACCOUNT, "Notatki", DOC_MIME, sub.id(), NOW, false, false);
        GoogleWorkspaceDoc form = new GoogleWorkspaceDoc(
                new ItemId("d-form"), ACCOUNT, "Ankieta", FORM_MIME, root.id(), NOW, false, false);

        Map<ItemId, DriveItem> items = mapOf(root, sub, emptySub, trashedSub, file1, fileInSub, trashedFile, doc, form);
        FakeZipGateway gateway = new FakeZipGateway();
        gateway.binaryPayloads.put(file1.id(), HELLO_BYTES);
        gateway.binaryPayloads.put(fileInSub.id(), HELLO_BYTES);
        gateway.exportPayloads.put(doc.id(), "exported-docx-content".getBytes(StandardCharsets.UTF_8));

        FolderZipDownloadService service = new FolderZipDownloadService(gateway);
        Path targetZip = tempDir.resolve("Projekt.zip");
        List<int[]> progressSnapshots = new ArrayList<>();

        FolderZipDownloadService.FolderZipResult result = service.downloadFolderAsZip(
                ACCOUNT,
                root,
                items,
                targetZip,
                (completed, total, name, bytes, totalBytes) -> progressSnapshots.add(new int[]{completed, total}));

        assertEquals(3, result.packedFiles());
        assertEquals(3, result.packedFolders());
        assertEquals(2, result.verifiedMd5Files());
        assertEquals(List.of("Ankieta"), result.skippedItems());
        assertTrue(result.zipSizeBytes() > 0);
        assertFalse(progressSnapshots.isEmpty());
        assertEquals(3, progressSnapshots.getLast()[0]);
        assertEquals(3, progressSnapshots.getLast()[1]);

        Map<String, String> entries = readZipEntries(targetZip);
        assertTrue(entries.containsKey("Projekt_2027/"));
        assertTrue(entries.containsKey("Projekt_2027/Dokumenty/"));
        assertTrue(entries.containsKey("Projekt_2027/Pusty/"));
        assertFalse(entries.containsKey("Projekt_2027/Usuniety/"));
        assertFalse(entries.containsKey("Projekt_2027/stary.txt"));
        assertEquals("hello world", entries.get("Projekt_2027/readme.txt"));
        assertEquals("hello world", entries.get("Projekt_2027/Dokumenty/dane.txt"));
        assertEquals("exported-docx-content", entries.get("Projekt_2027/Dokumenty/Notatki.docx"));
        assertNoTempLeftovers(tempDir);
    }

    @Test
    void deduplicatesIdenticalFileAndFolderNamesInSameDirectory() throws IOException {
        DriveFolder root = folder("dir-root", ItemId.root(), "Duplikaty", false);
        CloudFile first = new CloudFile(
                new ItemId("f1"), ACCOUNT, "raport.txt", TEXT_MIME, root.id(), NOW,
                false, false, ByteSize.ofBytes(HELLO_BYTES.length), HELLO_MD5);
        CloudFile second = new CloudFile(
                new ItemId("f2"), ACCOUNT, "Raport.txt", TEXT_MIME, root.id(), NOW,
                false, false, ByteSize.ofBytes(HELLO_BYTES.length), HELLO_MD5);
        DriveFolder sub1 = folder("s1", root.id(), "Sub", false);
        DriveFolder sub2 = folder("s2", root.id(), "sub", false);

        Map<ItemId, DriveItem> items = mapOf(root, first, second, sub1, sub2);
        FakeZipGateway gateway = new FakeZipGateway();
        gateway.binaryPayloads.put(first.id(), HELLO_BYTES);
        gateway.binaryPayloads.put(second.id(), HELLO_BYTES);

        FolderZipDownloadService service = new FolderZipDownloadService(gateway);
        Path targetZip = tempDir.resolve("duplikaty.zip");

        FolderZipDownloadService.FolderZipResult result = service.downloadFolderAsZip(
                ACCOUNT, root, items, targetZip, null);

        assertEquals(2, result.packedFiles());
        assertEquals(3, result.packedFolders());

        Map<String, String> entries = readZipEntries(targetZip);
        assertTrue(entries.containsKey("Duplikaty/Sub/"));
        assertTrue(entries.containsKey("Duplikaty/sub (2)/"));
        assertEquals("hello world", entries.get("Duplikaty/raport.txt"));
        assertEquals("hello world", entries.get("Duplikaty/Raport (2).txt"));
        assertNoTempLeftovers(tempDir);
    }

    @Test
    void createsValidZipForEmptyFolder() throws IOException {
        DriveFolder empty = folder("dir-empty", ItemId.root(), "PustyFolder", false);
        FolderZipDownloadService service = new FolderZipDownloadService(new FakeZipGateway());
        Path targetZip = tempDir.resolve("pusty.zip");

        FolderZipDownloadService.FolderZipResult result = service.downloadFolderAsZip(
                ACCOUNT, empty, mapOf(empty), targetZip, null);

        assertEquals(0, result.packedFiles());
        assertEquals(1, result.packedFolders());
        assertTrue(Files.isRegularFile(targetZip));
        Map<String, String> entries = readZipEntries(targetZip);
        assertTrue(entries.containsKey("PustyFolder/"));
        assertNoTempLeftovers(tempDir);
    }

    @Test
    void abortsAndCleansUpWhenBinaryFileFailsMd5Verification() throws IOException {
        DriveFolder root = folder("dir-root", ItemId.root(), "Uszkodzony", false);
        CloudFile badFile = new CloudFile(
                new ItemId("f-bad"), ACCOUNT, "uszkodzony.bin", TEXT_MIME, root.id(), NOW,
                false, false, ByteSize.ofBytes(HELLO_BYTES.length), "00000000000000000000000000000000");

        FakeZipGateway gateway = new FakeZipGateway();
        gateway.binaryPayloads.put(badFile.id(), HELLO_BYTES);

        FolderZipDownloadService service = new FolderZipDownloadService(gateway);
        Path targetZip = tempDir.resolve("uszkodzony.zip");

        ChecksumMismatchException ex = assertThrows(
                ChecksumMismatchException.class,
                () -> service.downloadFolderAsZip(ACCOUNT, root, mapOf(root, badFile), targetZip, null));

        assertEquals("uszkodzony.bin", ex.fileName());
        assertFalse(Files.exists(targetZip));
        assertNoTempLeftovers(tempDir);
    }

    private static DriveFolder folder(String id, ItemId parentId, String name, boolean trashed) {
        return new DriveFolder(new ItemId(id), ACCOUNT, name, FOLDER_MIME, parentId, NOW, trashed, false);
    }

    private static Map<ItemId, DriveItem> mapOf(DriveItem... items) {
        Map<ItemId, DriveItem> map = new LinkedHashMap<>();
        for (DriveItem item : items) {
            map.put(item.id(), item);
        }
        return map;
    }

    private static Map<String, String> readZipEntries(Path zipPath) throws IOException {
        Map<String, String> result = new LinkedHashMap<>();
        try (ZipFile zip = new ZipFile(zipPath.toFile(), StandardCharsets.UTF_8)) {
            var entries = zip.entries();
            while (entries.hasMoreElements()) {
                ZipEntry entry = entries.nextElement();
                if (entry.isDirectory()) {
                    result.put(entry.getName(), "");
                } else {
                    try (var in = zip.getInputStream(entry)) {
                        result.put(entry.getName(), new String(in.readAllBytes(), StandardCharsets.UTF_8));
                    }
                }
            }
        }
        return result;
    }

    private static void assertNoTempLeftovers(Path dir) throws IOException {
        try (Stream<Path> stream = Files.list(dir)) {
            List<Path> leftovers = stream
                    .filter(p -> {
                        String name = p.getFileName().toString();
                        return name.startsWith(".gui-gle-") || name.endsWith(".tmp") || name.endsWith(".part");
                    })
                    .toList();
            assertTrue(leftovers.isEmpty(), "Unexpected leftover temp entries: " + leftovers);
        }
    }

    private static final class FakeZipGateway implements DriveGateway {
        private final Map<ItemId, byte[]> binaryPayloads = new HashMap<>();
        private final Map<ItemId, byte[]> exportPayloads = new HashMap<>();

        @Override
        public AccountProfile fetchProfile(AccountId accountId) {
            throw new UnsupportedOperationException();
        }

        @Override
        public List<DriveItem> fetchAllMetadata(AccountId accountId) {
            throw new UnsupportedOperationException();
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
            throw new UnsupportedOperationException();
        }

        @Override
        public PageChanges fetchChanges(AccountId accountId, String pageToken) {
            throw new UnsupportedOperationException();
        }

        @Override
        public void downloadFile(
                AccountId accountId,
                ItemId itemId,
                Path targetPath,
                long expectedTotalBytes,
                DownloadProgressListener progressListener) {
            byte[] data = binaryPayloads.getOrDefault(itemId, new byte[0]);
            if (progressListener != null) {
                progressListener.onProgress(0L, expectedTotalBytes);
            }
            try {
                Files.write(targetPath, data);
            } catch (IOException e) {
                throw new RuntimeException(e);
            }
            if (progressListener != null) {
                progressListener.onProgress(data.length, expectedTotalBytes);
            }
        }

        @Override
        public void exportFile(AccountId accountId, ItemId itemId, MimeType exportMimeType, Path targetPath) {
            byte[] data = exportPayloads.getOrDefault(itemId, new byte[0]);
            try {
                Files.write(targetPath, data);
            } catch (IOException e) {
                throw new RuntimeException(e);
            }
        }
    }
}
