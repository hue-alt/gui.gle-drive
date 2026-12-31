package com.example.opener;

import com.example.core.PageChanges;
import com.example.core.exception.DriveException;
import com.example.core.exception.WorkspaceExportException;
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
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class LocalFileMaterializerTest {
    private static final MimeType TEXT_MIME = new MimeType("text/plain");
    private static final MimeType FOLDER_MIME = new MimeType("application/vnd.google-apps.folder");
    private static final MimeType DOC_MIME = new MimeType("application/vnd.google-apps.document");
    private static final MimeType DOCX_MIME = new MimeType("application/vnd.openxmlformats-officedocument.wordprocessingml.document");

    @Test
    void downloadsCloudFileOnceAndReusesCachedVersion(@TempDir Path tempDir) throws Exception {
        FakeDownloadGateway gateway = new FakeDownloadGateway("v1");
        LocalFileMaterializer materializer = new LocalFileMaterializer(gateway, tempDir);
        AccountId account = new AccountId("user@gmail.com");
        Instant now = Instant.parse("2026-12-31T10:00:00Z");
        CloudFile file = new CloudFile(new ItemId("f1"), account, "raport:2026.txt", TEXT_MIME, ItemId.root(), now, false, false, ByteSize.ofBytes(2), "md5-1");

        Path first = materializer.materialize(account, file);
        Path second = materializer.materialize(account, file);

        assertEquals(first, second);
        assertEquals(1, gateway.downloadCalls);
        assertEquals("v1", Files.readString(first, StandardCharsets.UTF_8));
        assertTrue(first.getFileName().toString().equals("raport_2026.txt"));

        gateway.content = "v2";
        CloudFile updated = new CloudFile(new ItemId("f1"), account, "raport:2026.txt", TEXT_MIME, ItemId.root(), now, false, false, ByteSize.ofBytes(2), "md5-2");
        Path third = materializer.materialize(account, updated);

        assertEquals(2, gateway.downloadCalls);
        assertEquals("v2", Files.readString(third, StandardCharsets.UTF_8));
    }

    @Test
    void exportsGoogleDocWithDocxExtensionAndCachesIt(@TempDir Path tempDir) throws Exception {
        FakeDownloadGateway gateway = new FakeDownloadGateway("docx-bytes");
        LocalFileMaterializer materializer = new LocalFileMaterializer(gateway, tempDir);
        AccountId account = new AccountId("user@gmail.com");
        Instant now = Instant.parse("2026-12-31T10:00:00Z");
        GoogleWorkspaceDoc doc = new GoogleWorkspaceDoc(new ItemId("d1"), account, "Notatki", DOC_MIME, ItemId.root(), now, false, false);

        Path exported = materializer.materialize(account, doc);
        Path cached = materializer.materialize(account, doc);

        assertEquals(exported, cached);
        assertEquals(1, gateway.exportCalls);
        assertEquals(DOCX_MIME, gateway.lastExportMime);
        assertEquals("Notatki.docx", exported.getFileName().toString());
        assertEquals("docx-bytes", Files.readString(exported, StandardCharsets.UTF_8));
    }

    @Test
    void rejectsFolderAndUnsupportedWorkspaceDoc(@TempDir Path tempDir) {
        FakeDownloadGateway gateway = new FakeDownloadGateway("x");
        LocalFileMaterializer materializer = new LocalFileMaterializer(gateway, tempDir);
        AccountId account = new AccountId("user@gmail.com");
        Instant now = Instant.parse("2026-12-31T10:00:00Z");
        DriveFolder folder = new DriveFolder(new ItemId("dir1"), account, "Folder", FOLDER_MIME, ItemId.root(), now, false, false);
        GoogleWorkspaceDoc unknownDoc = new GoogleWorkspaceDoc(new ItemId("d2"), account, "Formularz", new MimeType("application/vnd.google-apps.form"), ItemId.root(), now, false, false);

        assertThrows(DriveException.class, () -> materializer.materialize(account, folder));
        assertThrows(WorkspaceExportException.class, () -> materializer.materialize(account, unknownDoc));
    }

    private static class FakeDownloadGateway implements DriveGateway {
        private String content;
        private int downloadCalls = 0;
        private int exportCalls = 0;
        private MimeType lastExportMime;

        private FakeDownloadGateway(String content) {
            this.content = content;
        }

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
        public void downloadFile(AccountId accountId, ItemId itemId, Path targetPath) {
            downloadCalls++;
            writeContent(targetPath);
        }

        @Override
        public void exportFile(AccountId accountId, ItemId itemId, MimeType exportMimeType, Path targetPath) {
            exportCalls++;
            lastExportMime = exportMimeType;
            writeContent(targetPath);
        }

        private void writeContent(Path targetPath) {
            try {
                Files.writeString(targetPath, content, StandardCharsets.UTF_8);
            } catch (IOException e) {
                throw new DriveException("Failed to write fake file", e);
            }
        }
    }
}
