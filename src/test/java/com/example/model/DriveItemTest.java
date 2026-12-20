package com.example.model;

import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class DriveItemTest {
    private static final AccountId ACCOUNT = new AccountId("user@gmail.com");
    private static final Instant NOW = Instant.now();

    @Test
    void folderBehavesAsNavigableWithoutBinarySize() {
        DriveFolder folder = new DriveFolder(new ItemId("dir-1"), ACCOUNT, "Projekty", new MimeType("application/vnd.google-apps.folder"), ItemId.root(), NOW, false, true);

        assertTrue(folder.isNavigable());
        assertFalse(folder.isSupportingDownloads());
        assertFalse(folder.displaySize().isKnown());
        assertEquals("Otwórz folder", folder.defaultAction());
    }

    @Test
    void cloudFileSupportsDownloadAndExposesBinarySize() {
        ByteSize fileSize = ByteSize.ofBytes(2048);
        CloudFile pdf = new CloudFile(new ItemId("file-1"), ACCOUNT, "CV.pdf", new MimeType("application/pdf"), ItemId.root(), NOW, false, false, fileSize, "abc123");
        CloudFile unknownSizeFile = new CloudFile(new ItemId("file-2"), ACCOUNT, "Empty.bin", new MimeType("application/octet-stream"), ItemId.root(), NOW, false, false, null, null);

        assertFalse(pdf.isNavigable());
        assertTrue(pdf.isSupportingDownloads());
        assertEquals(fileSize, pdf.displaySize());
        assertEquals("Otwórz", pdf.defaultAction());
        assertFalse(unknownSizeFile.displaySize().isKnown());
    }

    @Test
    void googleWorkspaceDocProvidesSupportedExportFormatsForEachApp() {
        GoogleWorkspaceDoc doc = new GoogleWorkspaceDoc(new ItemId("doc-1"), ACCOUNT, "Notatki", new MimeType("application/vnd.google-apps.document"), ItemId.root(), NOW, false, false);
        GoogleWorkspaceDoc sheet = new GoogleWorkspaceDoc(new ItemId("doc-2"), ACCOUNT, "Budżet", new MimeType("application/vnd.google-apps.spreadsheet"), ItemId.root(), NOW, false, false);
        GoogleWorkspaceDoc slide = new GoogleWorkspaceDoc(new ItemId("doc-3"), ACCOUNT, "Prezentacja", new MimeType("application/vnd.google-apps.presentation"), ItemId.root(), NOW, false, false);
        GoogleWorkspaceDoc other = new GoogleWorkspaceDoc(new ItemId("doc-4"), ACCOUNT, "Formularz", new MimeType("application/vnd.google-apps.form"), ItemId.root(), NOW, false, false);

        assertFalse(doc.isNavigable());
        assertFalse(doc.isSupportingDownloads());
        assertFalse(doc.displaySize().isKnown());
        assertEquals("Otwórz w przeglądarce", doc.defaultAction());

        assertEquals(List.of(new MimeType("application/vnd.openxmlformats-officedocument.wordprocessingml.document"), new MimeType("application/pdf")), doc.supportedExportFormats());
        assertEquals(List.of(new MimeType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"), new MimeType("application/pdf")), sheet.supportedExportFormats());
        assertEquals(List.of(new MimeType("application/vnd.openxmlformats-officedocument.presentationml.presentation"), new MimeType("application/pdf")), slide.supportedExportFormats());
        assertTrue(other.supportedExportFormats().isEmpty());
    }

    @Test
    void sealedHierarchyDispatchesPolymorphicallyWithoutDefaultBranch() {
        List<DriveItem> items = List.of(
                new DriveFolder(new ItemId("1"), ACCOUNT, "Folder", new MimeType("application/vnd.google-apps.folder"), ItemId.root(), NOW, false, false),
                new CloudFile(new ItemId("2"), ACCOUNT, "Obraz.png", new MimeType("image/png"), ItemId.root(), NOW, false, false, ByteSize.ofBytes(512), "md5"),
                new GoogleWorkspaceDoc(new ItemId("3"), ACCOUNT, "Dokument", new MimeType("application/vnd.google-apps.document"), ItemId.root(), NOW, false, false)
        );

        List<String> labels = items.stream().map(item -> switch (item) {
            case DriveFolder f -> "DIR:" + f.name();
            case CloudFile c -> "FILE:" + c.displaySize().formatted();
            case GoogleWorkspaceDoc d -> "DOC:" + d.supportedExportFormats().size();
        }).toList();

        assertEquals(List.of("DIR:Folder", "FILE:512 B", "DOC:2"), labels);
    }
}
