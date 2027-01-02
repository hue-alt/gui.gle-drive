package com.example.google;

import com.example.model.AccountId;
import com.example.model.AccountProfile;
import com.example.model.ByteSize;
import com.example.model.CloudFile;
import com.example.model.DriveFolder;
import com.example.model.DriveItem;
import com.example.model.GoogleWorkspaceDoc;
import com.example.model.ItemId;
import com.google.api.client.util.DateTime;
import com.google.api.services.drive.model.About;
import com.google.api.services.drive.model.File;
import com.google.api.services.drive.model.User;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertTrue;

class GoogleDriveMapperTest {

    private final AccountId accountId = new AccountId("personal");

    @Test
    void mapsFolderFile() {
        File apiFile = new File()
                .setId("folder-1")
                .setName("Dokumenty")
                .setMimeType(GoogleDriveMapper.FOLDER_MIME_TYPE)
                .setParents(List.of("parent-1"))
                .setModifiedTime(new DateTime(1_700_000_000_000L))
                .setStarred(true)
                .setTrashed(false);

        DriveItem item = GoogleDriveMapper.toDriveItem(accountId, apiFile);

        DriveFolder folder = assertInstanceOf(DriveFolder.class, item);
        assertEquals(new ItemId("folder-1"), folder.id());
        assertEquals(accountId, folder.accountId());
        assertEquals("Dokumenty", folder.name());
        assertEquals(new ItemId("parent-1"), folder.parentId());
        assertEquals(Instant.ofEpochMilli(1_700_000_000_000L), folder.modifiedTime());
        assertTrue(folder.starred());
        assertFalse(folder.trashed());
    }

    @Test
    void mapsCloudFileWithKnownSizeAndChecksum() {
        File apiFile = new File()
                .setId("file-1")
                .setName("raport.pdf")
                .setMimeType("application/pdf")
                .setSize(2048L)
                .setMd5Checksum("abc123")
                .setTrashed(false)
                .setStarred(false);

        DriveItem item = GoogleDriveMapper.toDriveItem(accountId, apiFile);

        CloudFile cloudFile = assertInstanceOf(CloudFile.class, item);
        assertEquals(new ItemId("root"), cloudFile.parentId());
        assertEquals(ByteSize.ofBytes(2048L), cloudFile.size());
        assertEquals("abc123", cloudFile.md5Checksum());
        assertEquals(Instant.EPOCH, cloudFile.modifiedTime());
    }

    @Test
    void mapsCloudFileWithUnknownSize() {
        File apiFile = new File()
                .setId("file-2")
                .setName("bez-rozmiaru.bin")
                .setMimeType("application/octet-stream");

        CloudFile cloudFile = assertInstanceOf(CloudFile.class, GoogleDriveMapper.toDriveItem(accountId, apiFile));
        assertFalse(cloudFile.size().isKnown());
    }

    @Test
    void mapsGoogleWorkspaceDoc() {
        File apiFile = new File()
                .setId("doc-1")
                .setName("Notatki")
                .setMimeType("application/vnd.google-apps.document");

        DriveItem item = GoogleDriveMapper.toDriveItem(accountId, apiFile);
        GoogleWorkspaceDoc doc = assertInstanceOf(GoogleWorkspaceDoc.class, item);
        assertEquals("Notatki", doc.name());
        assertTrue(doc.mimeType().isGoogleWorkspace());
    }

    @Test
    void mapsAccountProfileAndQuota() {
        Instant syncedAt = Instant.parse("2026-12-27T19:00:00Z");
        About about = new About()
                .setUser(new User()
                        .setEmailAddress("jan@example.com")
                        .setDisplayName("Jan Kowalski")
                        .setPhotoLink("https://example.com/avatar.png"))
                .setStorageQuota(new About.StorageQuota()
                        .setUsage(1024L)
                        .setLimit(10240L));

        AccountProfile profile = GoogleDriveMapper.toAccountProfile(accountId, about, syncedAt);

        assertEquals(accountId, profile.id());
        assertEquals("jan@example.com", profile.email());
        assertEquals("Jan Kowalski", profile.displayName());
        assertEquals("https://example.com/avatar.png", profile.avatarUrl());
        assertEquals(ByteSize.ofBytes(1024L), profile.quota().used());
        assertEquals(ByteSize.ofBytes(10240L), profile.quota().limit());
        assertEquals(syncedAt, profile.lastSyncedAt());
    }

    @Test
    void mapsSharedWithMeFlagFromSharedWithMeTimeOrOwnedByMeFalse() {
        File sharedByTime = new File()
                .setId("shared-1")
                .setName("Udostepniony.pdf")
                .setMimeType("application/pdf")
                .setSharedWithMeTime(new DateTime(1_700_000_000_000L));
        File sharedByOwnership = new File()
                .setId("shared-2")
                .setName("FolderZespolu")
                .setMimeType(GoogleDriveMapper.FOLDER_MIME_TYPE)
                .setOwnedByMe(false);
        File ownedFile = new File()
                .setId("own-1")
                .setName("MojPlik.pdf")
                .setMimeType("application/pdf")
                .setOwnedByMe(true);

        assertTrue(GoogleDriveMapper.toDriveItem(accountId, sharedByTime).sharedWithMe());
        assertTrue(GoogleDriveMapper.toDriveItem(accountId, sharedByOwnership).sharedWithMe());
        assertFalse(GoogleDriveMapper.toDriveItem(accountId, ownedFile).sharedWithMe());
    }
}
