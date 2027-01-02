package com.example.core;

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
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertTrue;

class DriveHierarchyTest {
    private static final AccountId ACCOUNT = new AccountId("default");
    private static final MimeType FOLDER_MIME = new MimeType(GoogleDriveMapper.FOLDER_MIME_TYPE);
    private static final MimeType PDF_MIME = new MimeType("application/pdf");
    private static final MimeType DOC_MIME = new MimeType("application/vnd.google-apps.document");

    private DriveFolder folder(String id, String name, ItemId parentId, boolean trashed) {
        return new DriveFolder(new ItemId(id), ACCOUNT, name, FOLDER_MIME, parentId, Instant.EPOCH, trashed, false);
    }

    private CloudFile file(String id, String name, ItemId parentId) {
        return new CloudFile(new ItemId(id), ACCOUNT, name, PDF_MIME, parentId, Instant.EPOCH, false, false,
                ByteSize.ofBytes(100), "md5");
    }

    @Test
    void detectsEffectiveRootForRealGoogleDriveRootId() {
        ItemId realDriveRoot = new ItemId("0A_REAL_ROOT_ID");
        DriveFolder docs = folder("f1", "Dokumenty", realDriveRoot, false);
        DriveFolder sub = folder("f2", "2026", docs.id(), false);

        Set<ItemId> folderIds = Set.of(docs.id(), sub.id());

        assertEquals(ItemId.root(), DriveHierarchy.effectiveParentId(docs, folderIds));
        assertEquals(docs.id(), DriveHierarchy.effectiveParentId(sub, folderIds));
        assertTrue(DriveHierarchy.isInFolder(docs, ItemId.root(), folderIds));
        assertTrue(DriveHierarchy.isInFolder(sub, docs.id(), folderIds));
    }

    @Test
    void blocksSelfMoveSameParentAndCycles() {
        ItemId realDriveRoot = new ItemId("0A_REAL_ROOT_ID");
        DriveFolder f1 = folder("f1", "Praca", realDriveRoot, false);
        DriveFolder f2 = folder("f2", "Projekty", f1.id(), false);
        DriveFolder f3 = folder("f3", "Arch", f2.id(), false);
        DriveFolder fOther = folder("f4", "Prywatne", realDriveRoot, false);
        DriveFolder fTrashed = folder("f5", "Usunięty", realDriveRoot, true);
        CloudFile report = file("c1", "raport.pdf", f1.id());

        Map<ItemId, DriveItem> all = new HashMap<>();
        for (DriveItem item : List.of(f1, f2, f3, fOther, fTrashed, report)) {
            all.put(item.id(), item);
        }
        Set<ItemId> folderIds = new HashSet<>(Set.of(f1.id(), f2.id(), f3.id(), fOther.id()));

        // Moving folder into itself
        assertFalse(DriveHierarchy.canMove(f1, f1.id(), all, folderIds));
        // Moving folder into its direct child or deeper descendant (cycle)
        assertFalse(DriveHierarchy.canMove(f1, f2.id(), all, folderIds));
        assertFalse(DriveHierarchy.canMove(f1, f3.id(), all, folderIds));
        // Moving item to its current folder (including root when real root ID is unknown)
        assertFalse(DriveHierarchy.canMove(f1, ItemId.root(), all, folderIds));
        assertFalse(DriveHierarchy.canMove(report, f1.id(), all, folderIds));
        // Moving into a trashed or non-folder item
        assertFalse(DriveHierarchy.canMove(report, fTrashed.id(), all, folderIds));
        assertFalse(DriveHierarchy.canMove(fOther, report.id(), all, folderIds));

        // Valid moves
        assertTrue(DriveHierarchy.canMove(f1, fOther.id(), all, folderIds));
        assertTrue(DriveHierarchy.canMove(f3, ItemId.root(), all, folderIds));
        assertTrue(DriveHierarchy.canMove(f3, f1.id(), all, folderIds));
        assertTrue(DriveHierarchy.canMove(report, ItemId.root(), all, folderIds));
        assertTrue(DriveHierarchy.canMove(report, f2.id(), all, folderIds));
        assertTrue(DriveHierarchy.canMove(report, fOther.id(), all, folderIds));
    }

    @Test
    void formatsNestedPathsCorrectly() {
        DriveFolder f1 = folder("f1", "Praca", ItemId.root(), false);
        DriveFolder f2 = folder("f2", "Projekty", f1.id(), false);
        Map<ItemId, DriveItem> all = Map.of(f1.id(), f1, f2.id(), f2);

        assertEquals("Mój dysk", DriveHierarchy.formatFolderPath(ItemId.root(), all));
        assertEquals("Mój dysk / Praca", DriveHierarchy.formatFolderPath(f1.id(), all));
        assertEquals("Mój dysk / Praca / Projekty", DriveHierarchy.formatFolderPath(f2.id(), all));
    }

    @Test
    void withParentPreservesItemTypeAndMetadata() {
        ItemId newParent = new ItemId("target-folder");

        DriveFolder f = folder("f1", "Folder", ItemId.root(), false);
        DriveItem movedFolder = DriveHierarchy.withParent(f, newParent);
        assertInstanceOf(DriveFolder.class, movedFolder);
        assertEquals(newParent, movedFolder.parentId());
        assertEquals("Folder", movedFolder.name());

        CloudFile c = file("c1", "plik.pdf", ItemId.root());
        DriveItem movedFile = DriveHierarchy.withParent(c, newParent);
        CloudFile movedCloud = assertInstanceOf(CloudFile.class, movedFile);
        assertEquals(newParent, movedCloud.parentId());
        assertEquals(ByteSize.ofBytes(100), movedCloud.size());
        assertEquals("md5", movedCloud.md5Checksum());

        GoogleWorkspaceDoc d = new GoogleWorkspaceDoc(new ItemId("d1"), ACCOUNT, "Doc", DOC_MIME, ItemId.root(),
                Instant.EPOCH, false, true);
        DriveItem movedDoc = DriveHierarchy.withParent(d, newParent);
        assertInstanceOf(GoogleWorkspaceDoc.class, movedDoc);
        assertEquals(newParent, movedDoc.parentId());
        assertTrue(movedDoc.starred());
    }

    @Test
    void suggestsCopyNamesWithExtensionAndCollisionHandling() {
        DriveFolder target = folder("f-target", "Docelowy", ItemId.root(), false);
        CloudFile report = file("c1", "raport.pdf", ItemId.root());
        CloudFile reportCopy = file("c2", "raport (kopia).pdf", ItemId.root());
        CloudFile notes = file("c3", "Notatki", ItemId.root());
        CloudFile dotFile = file("c4", ".env", ItemId.root());

        Map<ItemId, DriveItem> all = new HashMap<>();
        for (DriveItem item : List.of(target, report, reportCopy, notes, dotFile)) {
            all.put(item.id(), item);
        }
        Set<ItemId> folderIds = Set.of(target.id());

        // Duplicate in same folder increments suffix past existing copy
        assertEquals("raport (kopia 2).pdf",
                DriveHierarchy.suggestCopyName("raport.pdf", ItemId.root(), all, folderIds, true));
        // File without extension
        assertEquals("Notatki (kopia)",
                DriveHierarchy.suggestCopyName("Notatki", ItemId.root(), all, folderIds, true));
        // Dotfile treated as name without extension
        assertEquals(".env (kopia)",
                DriveHierarchy.suggestCopyName(".env", ItemId.root(), all, folderIds, true));
        // Copy to empty folder preserves original name
        assertEquals("raport.pdf",
                DriveHierarchy.suggestCopyName("raport.pdf", target.id(), all, folderIds, false));
        // Copy into folder where name already exists appends (kopia)
        all.put(new ItemId("c5"), file("c5", "RAPORT.PDF", target.id()));
        assertEquals("raport (kopia).pdf",
                DriveHierarchy.suggestCopyName("raport.pdf", target.id(), all, folderIds, false));
    }

    @Test
    void handlesWithTrashedDescendantsAndTopLevelTrashDetection() {
        DriveFolder rootFolder = folder("f1", "Projekt", ItemId.root(), true);
        DriveFolder subFolder = folder("f2", "Podfolder", rootFolder.id(), true);
        CloudFile nestedFile = new CloudFile(new ItemId("c1"), ACCOUNT, "plik.pdf", PDF_MIME, subFolder.id(),
                Instant.EPOCH, true, false, ByteSize.ofBytes(50), "md5");
        DriveFolder activeFolder = folder("f3", "Aktywny", ItemId.root(), false);
        CloudFile trashedInActive = new CloudFile(new ItemId("c2"), ACCOUNT, "usuniety.pdf", PDF_MIME,
                activeFolder.id(), Instant.EPOCH, true, false, ByteSize.ofBytes(80), "md5");

        Map<ItemId, DriveItem> all = Map.of(
                rootFolder.id(), rootFolder,
                subFolder.id(), subFolder,
                nestedFile.id(), nestedFile,
                activeFolder.id(), activeFolder,
                trashedInActive.id(), trashedInActive);

        assertEquals(Set.of(subFolder.id(), nestedFile.id()),
                DriveHierarchy.collectDescendantIds(rootFolder.id(), all.values()));
        assertTrue(DriveHierarchy.isTopLevelTrashed(rootFolder, all));
        assertFalse(DriveHierarchy.isTopLevelTrashed(subFolder, all));
        assertFalse(DriveHierarchy.isTopLevelTrashed(nestedFile, all));
        assertFalse(DriveHierarchy.isTopLevelTrashed(activeFolder, all));
        assertTrue(DriveHierarchy.isTopLevelTrashed(trashedInActive, all));
        assertEquals(2, DriveHierarchy.countTopLevelTrashed(all));

        DriveItem restored = DriveHierarchy.withTrashed(trashedInActive, false);
        assertFalse(restored.trashed());
        assertEquals(trashedInActive.name(), restored.name());
        assertEquals(trashedInActive.parentId(), restored.parentId());
    }

    @Test
    void handlesWithStarredAndCountsOnlyActiveStarredItems() {
        DriveFolder starredFolder = new DriveFolder(
                new ItemId("sf1"), ACCOUNT, "Ważne", FOLDER_MIME, ItemId.root(), Instant.EPOCH, false, true);
        CloudFile normalFile = file("c1", "notatka.pdf", ItemId.root());
        DriveItem starredFile = DriveHierarchy.withStarred(normalFile, true);
        CloudFile trashedStarred = new CloudFile(
                new ItemId("c2"), ACCOUNT, "stary.pdf", PDF_MIME, ItemId.root(), Instant.EPOCH, true, true,
                ByteSize.ofBytes(20), "md5");

        assertTrue(starredFile.starred());
        assertFalse(DriveHierarchy.withStarred(starredFile, false).starred());
        assertEquals(2, DriveHierarchy.countStarred(List.of(starredFolder, starredFile, normalFile, trashedStarred)));
    }

    @Test
    void detectsTopLevelSharedItemsAndFormatsSharedPaths() {
        DriveFolder sharedFolder = new DriveFolder(
                new ItemId("shf1"), ACCOUNT, "Zespół", FOLDER_MIME, ItemId.root(), Instant.EPOCH, false, false, true);
        CloudFile nestedSharedFile = new CloudFile(
                new ItemId("shc1"), ACCOUNT, "plan.pdf", PDF_MIME, sharedFolder.id(), Instant.EPOCH, false, false,
                ByteSize.ofBytes(120), "md5", true);
        CloudFile topLevelSharedFile = new CloudFile(
                new ItemId("shc2"), ACCOUNT, "prezentacja.pdf", PDF_MIME, ItemId.root(), Instant.EPOCH, false, false,
                ByteSize.ofBytes(240), "md5", true);
        CloudFile ownFile = file("own1", "moje.pdf", ItemId.root());

        Map<ItemId, DriveItem> all = Map.of(
                sharedFolder.id(), sharedFolder,
                nestedSharedFile.id(), nestedSharedFile,
                topLevelSharedFile.id(), topLevelSharedFile,
                ownFile.id(), ownFile);

        assertTrue(DriveHierarchy.isTopLevelShared(sharedFolder, all));
        assertFalse(DriveHierarchy.isTopLevelShared(nestedSharedFile, all));
        assertTrue(DriveHierarchy.isTopLevelShared(topLevelSharedFile, all));
        assertFalse(DriveHierarchy.isTopLevelShared(ownFile, all));
        assertEquals(2, DriveHierarchy.countTopLevelShared(all));
        assertEquals("Udostępnione / Zespół", DriveHierarchy.formatFolderPath(sharedFolder.id(), all));
        assertTrue(DriveHierarchy.withStarred(topLevelSharedFile, true).sharedWithMe());
    }
}
