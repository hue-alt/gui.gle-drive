package com.example.model;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MimeTypeTest {

    @Test
    void normalizesWhitespaceAndCase() {
        MimeType pdf = new MimeType("  Application/PDF  ");
        assertEquals("application/pdf", pdf.mimeType());
        assertEquals(FileCategory.PDF, pdf.category());
    }

    @Test
    void rejectsNullAndBlankValues() {
        assertThrows(IllegalArgumentException.class, () -> new MimeType(null));
        assertThrows(IllegalArgumentException.class, () -> new MimeType(""));
        assertThrows(IllegalArgumentException.class, () -> new MimeType("   "));
    }

    @Test
    void classifiesFolderAndGoogleWorkspaceTypes() {
        MimeType folder = new MimeType("application/vnd.google-apps.folder");
        assertTrue(folder.isFolder());
        assertFalse(folder.isGoogleWorkspace());
        assertEquals(FileCategory.FOLDER, folder.category());

        MimeType doc = new MimeType("application/vnd.google-apps.document");
        MimeType sheet = new MimeType("application/vnd.google-apps.spreadsheet");
        MimeType slide = new MimeType("application/vnd.google-apps.presentation");
        assertTrue(doc.isGoogleWorkspace());
        assertTrue(sheet.isGoogleWorkspace());
        assertTrue(slide.isGoogleWorkspace());
        assertEquals(FileCategory.GOOGLE_DOC, doc.category());
        assertEquals(FileCategory.GOOGLE_SHEET, sheet.category());
        assertEquals(FileCategory.GOOGLE_SLIDE, slide.category());
    }

    @Test
    void classifiesImagesTextArchivesAndFallback() {
        MimeType png = new MimeType("image/png");
        assertTrue(png.isImage());
        assertEquals(FileCategory.IMAGE, png.category());

        MimeType plain = new MimeType("text/plain");
        MimeType json = new MimeType("application/json");
        assertTrue(plain.isTextual());
        assertTrue(json.isTextual());

        assertEquals(FileCategory.VIDEO, new MimeType("video/mp4").category());
        assertEquals(FileCategory.AUDIO, new MimeType("audio/mpeg").category());
        assertEquals(FileCategory.ARCHIVE, new MimeType("application/zip").category());
        assertEquals(FileCategory.OTHER, new MimeType("application/octet-stream").category());
    }
}
