package com.example.core;

import com.example.core.exception.ChecksumMismatchException;
import com.example.core.exception.DriveSyncException;
import com.example.core.exception.WorkspaceExportException;
import com.example.core.port.DriveGateway;
import com.example.model.AccountId;
import com.example.model.AccountProfile;
import com.example.model.ByteSize;
import com.example.model.CloudFile;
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
import java.util.List;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class FileDownloadServiceTest {
    private static final AccountId ACCOUNT = new AccountId("default");
    private static final MimeType BIN_MIME = new MimeType("application/octet-stream");
    private static final Instant NOW = Instant.parse("2027-01-02T12:00:00Z");
    private static final byte[] HELLO_BYTES = "hello world".getBytes(StandardCharsets.UTF_8);
    private static final String HELLO_MD5 = "5eb63bbbe01eeed093cb22bb8f5acdc3";
    private static final String EMPTY_MD5 = "d41d8cd98f00b204e9800998ecf8427e";

    @TempDir
    Path tempDir;

    @Test
    void downloadsFileAndVerifiesMatchingMd5ChecksumCaseInsensitively() throws IOException {
        StubGateway gateway = new StubGateway(HELLO_BYTES);
        FileDownloadService service = new FileDownloadService(gateway);
        CloudFile file = new CloudFile(
                new ItemId("f1"), ACCOUNT, "dokument.bin", BIN_MIME, ItemId.root(), NOW,
                false, false, ByteSize.ofBytes(HELLO_BYTES.length), HELLO_MD5.toUpperCase());

        Path target = tempDir.resolve("sub").resolve("dokument.bin");
        List<long[]> progressEvents = new ArrayList<>();

        FileDownloadService.DownloadResult result = service.downloadBinaryFile(
                ACCOUNT, file, target,
                (downloaded, total) -> progressEvents.add(new long[]{downloaded, total}));

        assertTrue(result.isVerified());
        assertEquals(FileDownloadService.VerificationStatus.VERIFIED, result.verificationStatus());
        assertEquals(HELLO_MD5, result.actualMd5());
        assertEquals(HELLO_MD5, result.expectedMd5());
        assertEquals(HELLO_BYTES.length, result.bytesDownloaded());
        assertEquals(target.toAbsolutePath().normalize(), result.targetPath());
        assertArrayEquals(HELLO_BYTES, Files.readAllBytes(target));
        assertFalse(progressEvents.isEmpty());
        assertEquals(HELLO_BYTES.length, progressEvents.getLast()[0]);
        assertNoTempFilesRemaining(target.getParent());
    }

    @Test
    void rejectsMismatchedMd5AndPreservesExistingTargetFile() throws IOException {
        StubGateway gateway = new StubGateway(HELLO_BYTES);
        FileDownloadService service = new FileDownloadService(gateway);
        CloudFile file = new CloudFile(
                new ItemId("f2"), ACCOUNT, "raport.pdf", BIN_MIME, ItemId.root(), NOW,
                false, false, ByteSize.ofBytes(HELLO_BYTES.length), "00000000000000000000000000000000");

        Path existingTarget = tempDir.resolve("raport.pdf");
        Files.writeString(existingTarget, "original-local-content", StandardCharsets.UTF_8);

        ChecksumMismatchException ex = assertThrows(
                ChecksumMismatchException.class,
                () -> service.downloadBinaryFile(ACCOUNT, file, existingTarget, null));

        assertEquals("raport.pdf", ex.fileName());
        assertEquals("00000000000000000000000000000000", ex.expectedMd5());
        assertEquals(HELLO_MD5, ex.actualMd5());
        assertEquals("original-local-content", Files.readString(existingTarget, StandardCharsets.UTF_8));
        assertNoTempFilesRemaining(tempDir);
    }

    @Test
    void doesNotCreateTargetFileWhenMd5MismatchOccursOnNewPath() throws IOException {
        StubGateway gateway = new StubGateway(HELLO_BYTES);
        FileDownloadService service = new FileDownloadService(gateway);
        CloudFile file = new CloudFile(
                new ItemId("f3"), ACCOUNT, "archiwum.zip", BIN_MIME, ItemId.root(), NOW,
                false, false, ByteSize.ofBytes(HELLO_BYTES.length), "ffffffffffffffffffffffffffffffff");

        Path newTarget = tempDir.resolve("archiwum.zip");

        assertThrows(
                ChecksumMismatchException.class,
                () -> service.downloadBinaryFile(ACCOUNT, file, newTarget, null));

        assertFalse(Files.exists(newTarget));
        assertNoTempFilesRemaining(tempDir);
    }

    @Test
    void succeedsWithSkippedVerificationWhenRemoteMd5IsMissing() throws IOException {
        StubGateway gateway = new StubGateway(HELLO_BYTES);
        FileDownloadService service = new FileDownloadService(gateway);
        CloudFile file = new CloudFile(
                new ItemId("f4"), ACCOUNT, "bez-md5.bin", BIN_MIME, ItemId.root(), NOW,
                false, false, ByteSize.ofBytes(HELLO_BYTES.length), null);

        Path target = tempDir.resolve("bez-md5.bin");
        FileDownloadService.DownloadResult result = service.downloadBinaryFile(ACCOUNT, file, target, null);

        assertFalse(result.isVerified());
        assertEquals(FileDownloadService.VerificationStatus.SKIPPED_NO_REMOTE_MD5, result.verificationStatus());
        assertEquals(HELLO_MD5, result.actualMd5());
        assertNull(result.expectedMd5());
        assertArrayEquals(HELLO_BYTES, Files.readAllBytes(target));
        assertNoTempFilesRemaining(tempDir);
    }

    @Test
    void cleansUpStagingFileWhenGatewayFails() throws IOException {
        StubGateway gateway = new StubGateway(HELLO_BYTES);
        gateway.failWith = new DriveSyncException("network down");
        FileDownloadService service = new FileDownloadService(gateway);
        CloudFile file = new CloudFile(
                new ItemId("f5"), ACCOUNT, "blad.bin", BIN_MIME, ItemId.root(), NOW,
                false, false, ByteSize.ofBytes(HELLO_BYTES.length), HELLO_MD5);

        Path target = tempDir.resolve("blad.bin");
        assertThrows(
                DriveSyncException.class,
                () -> service.downloadBinaryFile(ACCOUNT, file, target, null));

        assertFalse(Files.exists(target));
        assertNoTempFilesRemaining(tempDir);
    }

    @Test
    void computesStandardMd5VectorsForEmptyAndNonEmptyFiles() throws IOException {
        Path empty = tempDir.resolve("empty.bin");
        Files.createFile(empty);
        assertEquals(EMPTY_MD5, FileDownloadService.computeMd5Hex(empty));

        Path hello = tempDir.resolve("hello.txt");
        Files.write(hello, HELLO_BYTES);
        assertEquals(HELLO_MD5, FileDownloadService.computeMd5Hex(hello));
    }

    @Test
    void exportsGoogleWorkspaceDocToSelectedFormat() throws Exception {
        byte[] pdfBytes = "%PDF-1.7 mock".getBytes(StandardCharsets.UTF_8);
        StubGateway gateway = new StubGateway(pdfBytes);
        FileDownloadService service = new FileDownloadService(gateway);

        GoogleWorkspaceDoc doc = new GoogleWorkspaceDoc(
                new ItemId("doc-1"), ACCOUNT, "Umowa",
                new MimeType("application/vnd.google-apps.document"), ItemId.root(), NOW, false, false);
        MimeType pdfMime = new MimeType("application/pdf");
        Path target = tempDir.resolve("Umowa.pdf");
        List<long[]> progress = new ArrayList<>();

        FileDownloadService.ExportResult result = service.exportWorkspaceDoc(
                ACCOUNT, doc, pdfMime, target,
                (bytes, total) -> progress.add(new long[]{bytes, total}));

        assertEquals(target.toAbsolutePath().normalize(), result.targetPath());
        assertEquals(pdfBytes.length, result.bytesExported());
        assertEquals("PDF", result.format().shortName());
        assertEquals(".pdf", result.format().extension());
        assertEquals(pdfMime, gateway.lastExportMime);
        assertArrayEquals(pdfBytes, Files.readAllBytes(target));
        assertFalse(progress.isEmpty());
        assertNoTempFilesRemaining(tempDir);
    }

    @Test
    void rejectsUnsupportedExportFormatForWorkspaceDoc() throws IOException {
        StubGateway gateway = new StubGateway(HELLO_BYTES);
        FileDownloadService service = new FileDownloadService(gateway);

        GoogleWorkspaceDoc doc = new GoogleWorkspaceDoc(
                new ItemId("doc-2"), ACCOUNT, "Notatka",
                new MimeType("application/vnd.google-apps.document"), ItemId.root(), NOW, false, false);
        MimeType xlsxMime = new MimeType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet");
        Path target = tempDir.resolve("Notatka.xlsx");

        assertThrows(
                WorkspaceExportException.class,
                () -> service.exportWorkspaceDoc(ACCOUNT, doc, xlsxMime, target, null));

        assertFalse(Files.exists(target));
        assertNoTempFilesRemaining(tempDir);
    }

    @Test
    void buildsExportOptionsAndSuggestedFileNamesForDocsSheetsSlides() {
        GoogleWorkspaceDoc doc = new GoogleWorkspaceDoc(
                new ItemId("d1"), ACCOUNT, "Raport",
                new MimeType("application/vnd.google-apps.document"), ItemId.root(), NOW, false, false);
        GoogleWorkspaceDoc sheet = new GoogleWorkspaceDoc(
                new ItemId("d2"), ACCOUNT, "Budzet.xlsx",
                new MimeType("application/vnd.google-apps.spreadsheet"), ItemId.root(), NOW, false, false);
        GoogleWorkspaceDoc slide = new GoogleWorkspaceDoc(
                new ItemId("d3"), ACCOUNT, "Prezentacja",
                new MimeType("application/vnd.google-apps.presentation"), ItemId.root(), NOW, false, false);
        GoogleWorkspaceDoc form = new GoogleWorkspaceDoc(
                new ItemId("d4"), ACCOUNT, "Ankieta",
                new MimeType("application/vnd.google-apps.form"), ItemId.root(), NOW, false, false);

        List<FileDownloadService.ExportOption> docOpts = FileDownloadService.supportedExportOptions(doc);
        assertEquals(List.of("DOCX", "PDF"), docOpts.stream().map(FileDownloadService.ExportOption::shortName).toList());
        assertEquals("Raport.docx", FileDownloadService.suggestedExportFileName(doc.name(), docOpts.get(0)));
        assertEquals("Raport.pdf", FileDownloadService.suggestedExportFileName(doc.name(), docOpts.get(1)));

        List<FileDownloadService.ExportOption> sheetOpts = FileDownloadService.supportedExportOptions(sheet);
        assertEquals(List.of("XLSX", "PDF"), sheetOpts.stream().map(FileDownloadService.ExportOption::shortName).toList());
        assertEquals("Budzet.xlsx", FileDownloadService.suggestedExportFileName(sheet.name(), sheetOpts.get(0)));

        List<FileDownloadService.ExportOption> slideOpts = FileDownloadService.supportedExportOptions(slide);
        assertEquals(List.of("PPTX", "PDF"), slideOpts.stream().map(FileDownloadService.ExportOption::shortName).toList());
        assertEquals("Prezentacja.pptx", FileDownloadService.suggestedExportFileName(slide.name(), slideOpts.get(0)));

        assertTrue(FileDownloadService.supportedExportOptions(form).isEmpty());
    }

    private static void assertNoTempFilesRemaining(Path dir) throws IOException {
        try (Stream<Path> entries = Files.list(dir)) {
            List<Path> leftovers = entries
                    .filter(p -> p.getFileName().toString().endsWith(".tmp")
                            || p.getFileName().toString().endsWith(".part"))
                    .toList();
            assertTrue(leftovers.isEmpty(), "Unexpected leftover temp files: " + leftovers);
        }
    }

    private static final class StubGateway implements DriveGateway {
        private final byte[] payload;
        private RuntimeException failWith;
        private MimeType lastExportMime;

        private StubGateway(byte[] payload) {
            this.payload = payload;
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
        public void downloadFile(
                AccountId accountId,
                ItemId itemId,
                Path targetPath,
                long expectedTotalBytes,
                DownloadProgressListener progressListener) {
            if (failWith != null) {
                throw failWith;
            }
            if (progressListener != null) {
                progressListener.onProgress(0L, expectedTotalBytes);
            }
            try {
                Files.write(targetPath, payload);
            } catch (IOException e) {
                throw new RuntimeException(e);
            }
            if (progressListener != null) {
                progressListener.onProgress(payload.length, expectedTotalBytes);
            }
        }

        @Override
        public void exportFile(
                AccountId accountId,
                ItemId itemId,
                MimeType exportMimeType,
                Path targetPath,
                DownloadProgressListener progressListener) {
            if (failWith != null) {
                throw failWith;
            }
            lastExportMime = exportMimeType;
            if (progressListener != null) {
                progressListener.onProgress(0L, -1L);
            }
            try {
                Files.write(targetPath, payload);
            } catch (IOException e) {
                throw new RuntimeException(e);
            }
            if (progressListener != null) {
                progressListener.onProgress(payload.length, payload.length);
            }
        }
    }
}
