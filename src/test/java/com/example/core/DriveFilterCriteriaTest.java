package com.example.core;

import com.example.core.DriveFilterCriteria.SearchScope;
import com.example.core.DriveFilterCriteria.TypeFilter;
import com.example.google.GoogleDriveMapper;
import com.example.model.AccountId;
import com.example.model.ByteSize;
import com.example.model.CloudFile;
import com.example.model.DriveFolder;
import com.example.model.DriveItem;
import com.example.model.GoogleWorkspaceDoc;
import com.example.model.ItemId;
import com.example.model.MimeType;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class DriveFilterCriteriaTest {
    private static final AccountId ACCOUNT = new AccountId("default");

    private DriveFolder folder(String id, String name, ItemId parentId, Instant modified) {
        return new DriveFolder(
                new ItemId(id), ACCOUNT, name, new MimeType(GoogleDriveMapper.FOLDER_MIME_TYPE),
                parentId, modified, false, false);
    }

    private CloudFile file(String id, String name, String mime, ItemId parentId, long bytes, Instant modified) {
        return new CloudFile(
                new ItemId(id), ACCOUNT, name, new MimeType(mime), parentId,
                modified, false, false, ByteSize.ofBytes(bytes), null);
    }

    private GoogleWorkspaceDoc doc(String id, String name, String mime, ItemId parentId, Instant modified) {
        return new GoogleWorkspaceDoc(
                new ItemId(id), ACCOUNT, name, new MimeType(mime), parentId, modified, false, false);
    }

    @Test
    void filtersByCurrentFolderVsGlobalScopeAndMultiTokenQuery() {
        DriveFolder work = folder("f1", "Praca", ItemId.root(), Instant.ofEpochSecond(100));
        CloudFile rootPdf = file("c1", "Raport 2026.pdf", "application/pdf", ItemId.root(), 500, Instant.ofEpochSecond(200));
        CloudFile nestedPdf = file("c2", "Raport kwartalny 2026.pdf", "application/pdf", work.id(), 900, Instant.ofEpochSecond(300));
        CloudFile trashed = new CloudFile(new ItemId("c3"), ACCOUNT, "Raport 2026 stary.pdf",
                new MimeType("application/pdf"), ItemId.root(), Instant.ofEpochSecond(400), true, false,
                ByteSize.ofBytes(100), null);

        List<DriveItem> all = List.of(work, rootPdf, nestedPdf, trashed);
        Set<ItemId> folderIds = Set.of(work.id());

        List<DriveItem> localMatches = DriveFilterCriteria.filterAndSort(
                all, ItemId.root(), folderIds, "2026 raport", SearchScope.CURRENT_FOLDER,
                TypeFilter.ALL, SortOptions.NAME, SortDirection.ASC);
        assertEquals(List.of(rootPdf), localMatches);

        List<DriveItem> globalMatches = DriveFilterCriteria.filterAndSort(
                all, ItemId.root(), folderIds, "2026 raport", SearchScope.GLOBAL,
                TypeFilter.ALL, SortOptions.NAME, SortDirection.ASC);
        assertEquals(List.of(rootPdf, nestedPdf), globalMatches);
    }

    @Test
    void filtersByAllSupportedFileTypes() {
        DriveFolder f = folder("f1", "Folder", ItemId.root(), Instant.EPOCH);
        GoogleWorkspaceDoc gdoc = doc("d1", "Dok", "application/vnd.google-apps.document", ItemId.root(), Instant.EPOCH);
        CloudFile txt = file("t1", "Notatka.txt", "text/plain", ItemId.root(), 10, Instant.EPOCH);
        GoogleWorkspaceDoc sheet = doc("s1", "Budzet", "application/vnd.google-apps.spreadsheet", ItemId.root(), Instant.EPOCH);
        GoogleWorkspaceDoc slide = doc("p1", "Slajdy", "application/vnd.google-apps.presentation", ItemId.root(), Instant.EPOCH);
        CloudFile pdf = file("pdf1", "Umowa.pdf", "application/pdf", ItemId.root(), 100, Instant.EPOCH);
        CloudFile img = file("i1", "Zdjecie.png", "image/png", ItemId.root(), 200, Instant.EPOCH);
        CloudFile vid = file("v1", "Film.mp4", "video/mp4", ItemId.root(), 300, Instant.EPOCH);
        CloudFile aud = file("a1", "Muzyka.mp3", "audio/mpeg", ItemId.root(), 400, Instant.EPOCH);
        CloudFile zip = file("z1", "Backup.zip", "application/zip", ItemId.root(), 500, Instant.EPOCH);

        List<DriveItem> all = List.of(f, gdoc, txt, sheet, slide, pdf, img, vid, aud, zip);
        Set<ItemId> folderIds = Set.of(f.id());

        assertEquals(List.of(f), DriveFilterCriteria.filterAndSort(all, ItemId.root(), folderIds, "", SearchScope.GLOBAL, TypeFilter.FOLDERS, SortOptions.NAME, SortDirection.ASC));
        assertEquals(List.of(gdoc, txt), DriveFilterCriteria.filterAndSort(all, ItemId.root(), folderIds, "", SearchScope.GLOBAL, TypeFilter.DOCUMENTS, SortOptions.NAME, SortDirection.ASC));
        assertEquals(List.of(sheet), DriveFilterCriteria.filterAndSort(all, ItemId.root(), folderIds, "", SearchScope.GLOBAL, TypeFilter.SHEETS, SortOptions.NAME, SortDirection.ASC));
        assertEquals(List.of(slide), DriveFilterCriteria.filterAndSort(all, ItemId.root(), folderIds, "", SearchScope.GLOBAL, TypeFilter.SLIDES, SortOptions.NAME, SortDirection.ASC));
        assertEquals(List.of(pdf), DriveFilterCriteria.filterAndSort(all, ItemId.root(), folderIds, "", SearchScope.GLOBAL, TypeFilter.PDF, SortOptions.NAME, SortDirection.ASC));
        assertEquals(List.of(img), DriveFilterCriteria.filterAndSort(all, ItemId.root(), folderIds, "", SearchScope.GLOBAL, TypeFilter.IMAGES, SortOptions.NAME, SortDirection.ASC));
        assertEquals(List.of(vid), DriveFilterCriteria.filterAndSort(all, ItemId.root(), folderIds, "", SearchScope.GLOBAL, TypeFilter.VIDEO, SortOptions.NAME, SortDirection.ASC));
        assertEquals(List.of(aud), DriveFilterCriteria.filterAndSort(all, ItemId.root(), folderIds, "", SearchScope.GLOBAL, TypeFilter.AUDIO, SortOptions.NAME, SortDirection.ASC));
        assertEquals(List.of(zip), DriveFilterCriteria.filterAndSort(all, ItemId.root(), folderIds, "", SearchScope.GLOBAL, TypeFilter.ARCHIVES, SortOptions.NAME, SortDirection.ASC));
    }

    @Test
    void sortsAscendingAndDescendingByNameDateSizeAndTypeKeepingFoldersFirst() {
        DriveFolder f = folder("f1", "ZetaFolder", ItemId.root(), Instant.ofEpochSecond(50));
        CloudFile smallOldAudio = file("a1", "b_audio.mp3", "audio/mpeg", ItemId.root(), 100, Instant.ofEpochSecond(100));
        CloudFile largeNewVideo = file("v1", "a_video.mp4", "video/mp4", ItemId.root(), 5000, Instant.ofEpochSecond(500));

        List<DriveItem> all = List.of(smallOldAudio, largeNewVideo, f);
        Set<ItemId> folderIds = Set.of(f.id());

        // Sort by SIZE DESC: folder first, then large video, then small audio
        assertEquals(List.of(f, largeNewVideo, smallOldAudio),
                DriveFilterCriteria.filterAndSort(all, ItemId.root(), folderIds, "", SearchScope.CURRENT_FOLDER,
                        TypeFilter.ALL, SortOptions.SIZE, SortDirection.DESC));

        // Sort by MODIFICATION_DATE ASC: folder first, then old audio, then new video
        assertEquals(List.of(f, smallOldAudio, largeNewVideo),
                DriveFilterCriteria.filterAndSort(all, ItemId.root(), folderIds, "", SearchScope.CURRENT_FOLDER,
                        TypeFilter.ALL, SortOptions.MODIFICATION_DATE, SortDirection.ASC));

        // Sort by TYPE ASC: folder first, then AUDIO, then VIDEO
        assertEquals(List.of(f, smallOldAudio, largeNewVideo),
                DriveFilterCriteria.filterAndSort(all, ItemId.root(), folderIds, "", SearchScope.CURRENT_FOLDER,
                        TypeFilter.ALL, SortOptions.TYPE, SortDirection.ASC));

        // Sort by TYPE DESC: folder first, then VIDEO, then AUDIO
        assertEquals(List.of(f, largeNewVideo, smallOldAudio),
                DriveFilterCriteria.filterAndSort(all, ItemId.root(), folderIds, "", SearchScope.CURRENT_FOLDER,
                        TypeFilter.ALL, SortOptions.TYPE, SortDirection.DESC));
    }

    @Test
    void liveSuggestionsPrioritizePrefixMatchesAndRespectLimit() {
        CloudFile containsMatch = file("c1", "moj_raport.pdf", "application/pdf", ItemId.root(), 10, Instant.EPOCH);
        CloudFile prefixMatch = file("c2", "raport_roczny.pdf", "application/pdf", ItemId.root(), 10, Instant.EPOCH);
        CloudFile other = file("c3", "raport_2025.pdf", "application/pdf", ItemId.root(), 10, Instant.EPOCH);

        List<DriveItem> suggestions = DriveFilterCriteria.suggestItems(
                List.of(containsMatch, prefixMatch, other),
                ItemId.root(),
                Set.of(),
                "raport",
                SearchScope.GLOBAL,
                TypeFilter.ALL,
                2);

        assertEquals(2, suggestions.size());
        assertEquals(other, suggestions.get(0));
        assertEquals(prefixMatch, suggestions.get(1));
        assertTrue(DriveFilterCriteria.suggestItems(
                List.of(containsMatch), ItemId.root(), Set.of(), "   ", SearchScope.GLOBAL, TypeFilter.ALL, 5).isEmpty());
    }

    @Test
    void filtersAndSuggestsOnlyTopLevelTrashedItems() {
        DriveFolder trashedFolder = new DriveFolder(
                new ItemId("tf1"), ACCOUNT, "Archiwum", new MimeType(GoogleDriveMapper.FOLDER_MIME_TYPE),
                ItemId.root(), Instant.ofEpochSecond(100), true, false);
        CloudFile nestedInTrashedFolder = new CloudFile(
                new ItemId("tc1"), ACCOUNT, "Raport_wewnatrz.pdf", new MimeType("application/pdf"),
                trashedFolder.id(), Instant.ofEpochSecond(200), true, false, ByteSize.ofBytes(200), null);
        CloudFile topLevelTrashedFile = new CloudFile(
                new ItemId("tc2"), ACCOUNT, "Raport_usuniety.pdf", new MimeType("application/pdf"),
                ItemId.root(), Instant.ofEpochSecond(300), true, false, ByteSize.ofBytes(500), null);
        CloudFile activeFile = file("a1", "Raport_aktywny.pdf", "application/pdf", ItemId.root(), 100, Instant.ofEpochSecond(400));

        Map<ItemId, DriveItem> allById = Map.of(
                trashedFolder.id(), trashedFolder,
                nestedInTrashedFolder.id(), nestedInTrashedFolder,
                topLevelTrashedFile.id(), topLevelTrashedFile,
                activeFile.id(), activeFile);

        List<DriveItem> allTrashed = DriveFilterCriteria.filterAndSortTrash(
                allById, "", TypeFilter.ALL, SortOptions.NAME, SortDirection.ASC);
        assertEquals(List.of(trashedFolder, topLevelTrashedFile), allTrashed);

        List<DriveItem> pdfsInTrash = DriveFilterCriteria.filterAndSortTrash(
                allById, "raport", TypeFilter.PDF, SortOptions.NAME, SortDirection.ASC);
        assertEquals(List.of(topLevelTrashedFile), pdfsInTrash);

        List<DriveItem> suggestions = DriveFilterCriteria.suggestTrashItems(
                allById, "raport", TypeFilter.ALL, 5);
        assertEquals(List.of(topLevelTrashedFile), suggestions);
    }

    @Test
    void filtersAndSuggestsOnlyNonTrashedStarredItems() {
        DriveFolder starredFolder = new DriveFolder(
                new ItemId("sf1"), ACCOUNT, "Projekt Alpha", new MimeType(GoogleDriveMapper.FOLDER_MIME_TYPE),
                ItemId.root(), Instant.ofEpochSecond(100), false, true);
        CloudFile starredPdf = new CloudFile(
                new ItemId("sc1"), ACCOUNT, "Raport_wazny.pdf", new MimeType("application/pdf"),
                starredFolder.id(), Instant.ofEpochSecond(200), false, true, ByteSize.ofBytes(300), null);
        CloudFile trashedStarredPdf = new CloudFile(
                new ItemId("sc2"), ACCOUNT, "Raport_w_koszu.pdf", new MimeType("application/pdf"),
                ItemId.root(), Instant.ofEpochSecond(300), true, true, ByteSize.ofBytes(400), null);
        CloudFile unstarredPdf = file("u1", "Raport_zwykly.pdf", "application/pdf", ItemId.root(), 100, Instant.ofEpochSecond(400));

        List<DriveItem> all = List.of(starredFolder, starredPdf, trashedStarredPdf, unstarredPdf);

        assertEquals(
                List.of(starredFolder, starredPdf),
                DriveFilterCriteria.filterAndSortStarred(all, "", TypeFilter.ALL, SortOptions.NAME, SortDirection.ASC));
        assertEquals(
                List.of(starredPdf),
                DriveFilterCriteria.filterAndSortStarred(all, "raport", TypeFilter.PDF, SortOptions.NAME, SortDirection.ASC));
        assertEquals(
                List.of(starredPdf),
                DriveFilterCriteria.suggestStarredItems(all, "raport", TypeFilter.ALL, 5));
    }

    @Test
    void filtersSharedWithMeSeparatelyFromMyDriveAndSupportsBrowsingSharedFolders() {
        DriveFolder sharedFolder = new DriveFolder(
                new ItemId("shf1"), ACCOUNT, "Projekt Wspólny", new MimeType(GoogleDriveMapper.FOLDER_MIME_TYPE),
                ItemId.root(), Instant.ofEpochSecond(100), false, false, true);
        CloudFile nestedShared = new CloudFile(
                new ItemId("shc1"), ACCOUNT, "Specyfikacja.pdf", new MimeType("application/pdf"),
                sharedFolder.id(), Instant.ofEpochSecond(200), false, false, ByteSize.ofBytes(200), null, true);
        CloudFile topShared = new CloudFile(
                new ItemId("shc2"), ACCOUNT, "Notatki.pdf", new MimeType("application/pdf"),
                ItemId.root(), Instant.ofEpochSecond(300), false, false, ByteSize.ofBytes(300), null, true);
        CloudFile ownFile = file("own1", "Prywatne.pdf", "application/pdf", ItemId.root(), 100, Instant.ofEpochSecond(400));

        Map<ItemId, DriveItem> allById = Map.of(
                sharedFolder.id(), sharedFolder,
                nestedShared.id(), nestedShared,
                topShared.id(), topShared,
                ownFile.id(), ownFile);
        Set<ItemId> folderIds = Set.of(sharedFolder.id());

        // My Drive excludes shared-with-me items
        assertEquals(
                List.of(ownFile),
                DriveFilterCriteria.filterAndSort(
                        allById.values(), ItemId.root(), folderIds, "", SearchScope.GLOBAL,
                        TypeFilter.ALL, SortOptions.NAME, SortDirection.ASC));

        // Shared root shows top-level shared items
        assertEquals(
                List.of(sharedFolder, topShared),
                DriveFilterCriteria.filterAndSortShared(
                        allById, ItemId.root(), folderIds, "", TypeFilter.ALL, SortOptions.NAME, SortDirection.ASC));

        // Inside a shared folder shows its children
        assertEquals(
                List.of(nestedShared),
                DriveFilterCriteria.filterAndSortShared(
                        allById, sharedFolder.id(), folderIds, "", TypeFilter.ALL, SortOptions.NAME, SortDirection.ASC));

        // Searching at shared root finds nested shared files too
        assertEquals(
                List.of(nestedShared),
                DriveFilterCriteria.filterAndSortShared(
                        allById, ItemId.root(), folderIds, "specyfikacja", TypeFilter.ALL, SortOptions.NAME, SortDirection.ASC));
        assertEquals(
                List.of(nestedShared),
                DriveFilterCriteria.suggestSharedItems(allById, "specyfikacja", TypeFilter.ALL, 5));
    }
}
