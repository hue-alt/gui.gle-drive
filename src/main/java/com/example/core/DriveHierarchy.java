package com.example.core;

import com.example.model.CloudFile;
import com.example.model.DriveFolder;
import com.example.model.DriveItem;
import com.example.model.GoogleWorkspaceDoc;
import com.example.model.ItemId;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

//Pure domain helpers for folder hierarchy navigation, move validation, and optimistic updates

public final class DriveHierarchy {
    public static final String ROOT_LABEL = "Mój dysk";
    public static final String SHARED_LABEL = "Udostępnione";
    public static final String STARRED_LABEL = "Oznaczone gwiazdką";
    public static final String TRASH_LABEL = "Kosz";

    private DriveHierarchy() {
    }

    public static ItemId effectiveParentId(DriveItem item, Set<ItemId> knownFolderIds) {
        if (item == null) {
            return ItemId.root();
        }
        ItemId parentId = item.parentId();
        if (parentId == null || parentId.equals(ItemId.root()) || !knownFolderIds.contains(parentId)) {
            return ItemId.root();
        }
        return parentId;
    }

    public static boolean isInFolder(DriveItem item, ItemId folderId, Set<ItemId> knownFolderIds) {
        if (item == null || item.trashed() || folderId == null) {
            return false;
        }
        return effectiveParentId(item, knownFolderIds).equals(folderId);
    }

    public static boolean isDescendant(ItemId candidateId, ItemId ancestorId, Map<ItemId, DriveItem> allItemsById) {
        if (candidateId == null || ancestorId == null || candidateId.equals(ItemId.root())) {
            return false;
        }
        Set<ItemId> visited = new HashSet<>();
        ItemId cursor = candidateId;
        while (cursor != null && !cursor.equals(ItemId.root()) && visited.add(cursor)) {
            if (cursor.equals(ancestorId)) {
                return true;
            }
            DriveItem node = allItemsById.get(cursor);
            if (node == null) {
                break;
            }
            cursor = node.parentId();
        }
        return false;
    }

    public static boolean canMove(
            DriveItem item,
            ItemId targetFolderId,
            Map<ItemId, DriveItem> allItemsById,
            Set<ItemId> knownFolderIds) {
        if (item == null || targetFolderId == null || item.trashed()) {
            return false;
        }
        if (item.id().equals(targetFolderId)) {
            return false;
        }
        boolean targetIsRoot = targetFolderId.equals(ItemId.root());
        if (!targetIsRoot) {
            if (!knownFolderIds.contains(targetFolderId)) {
                return false;
            }
            DriveItem target = allItemsById.get(targetFolderId);
            if (target == null || !target.isNavigable() || target.trashed()) {
                return false;
            }
        }
        if (effectiveParentId(item, knownFolderIds).equals(targetFolderId)) {
            return false;
        }
        if (item.isNavigable() && isDescendant(targetFolderId, item.id(), allItemsById)) {
            return false;
        }
        return true;
    }

    public static List<DriveItem> buildFolderPath(ItemId folderId, Map<ItemId, DriveItem> allItemsById) {
        LinkedList<DriveItem> path = new LinkedList<>();
        Set<ItemId> visited = new HashSet<>();
        ItemId cursor = folderId;
        while (cursor != null && !cursor.equals(ItemId.root()) && visited.add(cursor)) {
            DriveItem folder = allItemsById.get(cursor);
            if (folder == null) {
                break;
            }
            path.addFirst(folder);
            cursor = folder.parentId();
        }
        return path;
    }

    public static String formatFolderPath(ItemId folderId, Map<ItemId, DriveItem> allItemsById) {
        if (folderId == null || folderId.equals(ItemId.root())) {
            return ROOT_LABEL;
        }
        List<DriveItem> path = buildFolderPath(folderId, allItemsById);
        if (path.isEmpty()) {
            return ROOT_LABEL;
        }
        String rootLabel = path.getFirst().sharedWithMe() ? SHARED_LABEL : ROOT_LABEL;
        StringBuilder sb = new StringBuilder(rootLabel);
        for (DriveItem folder : path) {
            sb.append(" / ").append(folder.name());
        }
        return sb.toString();
    }

    public static String folderDisplayName(ItemId folderId, Map<ItemId, DriveItem> allItemsById) {
        if (folderId == null || folderId.equals(ItemId.root())) {
            return ROOT_LABEL;
        }
        DriveItem folder = allItemsById.get(folderId);
        return folder != null ? folder.name() : ROOT_LABEL;
    }

    public static Map<ItemId, List<DriveItem>> buildChildFoldersMap(
            Map<ItemId, DriveItem> allItemsById,
            Set<ItemId> knownFolderIds) {
        Map<ItemId, List<DriveItem>> childrenByParent = new HashMap<>();
        for (DriveItem item : allItemsById.values()) {
            if (!item.isNavigable() || item.trashed() || item.sharedWithMe()) {
                continue;
            }
            ItemId parent = effectiveParentId(item, knownFolderIds);
            childrenByParent.computeIfAbsent(parent, k -> new ArrayList<>()).add(item);
        }
        Comparator<DriveItem> byName = Comparator.comparing(DriveItem::name, String.CASE_INSENSITIVE_ORDER);
        for (List<DriveItem> list : childrenByParent.values()) {
            list.sort(byName);
        }
        return childrenByParent;
    }

    public static DriveItem withParent(DriveItem item, ItemId newParentId) {
        return switch (item) {
            case DriveFolder f -> new DriveFolder(
                    f.id(), f.accountId(), f.name(), f.mimeType(), newParentId,
                    f.modifiedTime(), f.trashed(), f.starred(), f.sharedWithMe(), f.folderColorRgb(), f.description(),
                    f.webViewLink());
            case CloudFile c -> new CloudFile(
                    c.id(), c.accountId(), c.name(), c.mimeType(), newParentId,
                    c.modifiedTime(), c.trashed(), c.starred(), c.size(), c.md5Checksum(), c.sharedWithMe(), c.description(),
                    c.webViewLink(), c.webContentLink());
            case GoogleWorkspaceDoc d -> new GoogleWorkspaceDoc(
                    d.id(), d.accountId(), d.name(), d.mimeType(), newParentId,
                    d.modifiedTime(), d.trashed(), d.starred(), d.sharedWithMe(), d.description(), d.webViewLink());
        };
    }

    public static DriveItem withTrashed(DriveItem item, boolean trashed) {
        return switch (item) {
            case DriveFolder f -> new DriveFolder(
                    f.id(), f.accountId(), f.name(), f.mimeType(), f.parentId(),
                    f.modifiedTime(), trashed, f.starred(), f.sharedWithMe(), f.folderColorRgb(), f.description(),
                    f.webViewLink());
            case CloudFile c -> new CloudFile(
                    c.id(), c.accountId(), c.name(), c.mimeType(), c.parentId(),
                    c.modifiedTime(), trashed, c.starred(), c.size(), c.md5Checksum(), c.sharedWithMe(), c.description(),
                    c.webViewLink(), c.webContentLink());
            case GoogleWorkspaceDoc d -> new GoogleWorkspaceDoc(
                    d.id(), d.accountId(), d.name(), d.mimeType(), d.parentId(),
                    d.modifiedTime(), trashed, d.starred(), d.sharedWithMe(), d.description(), d.webViewLink());
        };
    }

    public static DriveItem withStarred(DriveItem item, boolean starred) {
        return switch (item) {
            case DriveFolder f -> new DriveFolder(
                    f.id(), f.accountId(), f.name(), f.mimeType(), f.parentId(),
                    f.modifiedTime(), f.trashed(), starred, f.sharedWithMe(), f.folderColorRgb(), f.description(),
                    f.webViewLink());
            case CloudFile c -> new CloudFile(
                    c.id(), c.accountId(), c.name(), c.mimeType(), c.parentId(),
                    c.modifiedTime(), c.trashed(), starred, c.size(), c.md5Checksum(), c.sharedWithMe(), c.description(),
                    c.webViewLink(), c.webContentLink());
            case GoogleWorkspaceDoc d -> new GoogleWorkspaceDoc(
                    d.id(), d.accountId(), d.name(), d.mimeType(), d.parentId(),
                    d.modifiedTime(), d.trashed(), starred, d.sharedWithMe(), d.description(), d.webViewLink());
        };
    }

    public static DriveFolder withFolderColor(DriveFolder folder, String folderColorRgb) {
        return new DriveFolder(
                folder.id(), folder.accountId(), folder.name(), folder.mimeType(), folder.parentId(),
                folder.modifiedTime(), folder.trashed(), folder.starred(), folder.sharedWithMe(),
                folderColorRgb, folder.description(), folder.webViewLink());
    }

    public static DriveItem withDescription(DriveItem item, String description) {
        String normalized = (description != null && !description.isBlank()) ? description.trim() : null;
        return switch (item) {
            case DriveFolder f -> new DriveFolder(
                    f.id(), f.accountId(), f.name(), f.mimeType(), f.parentId(),
                    f.modifiedTime(), f.trashed(), f.starred(), f.sharedWithMe(), f.folderColorRgb(), normalized,
                    f.webViewLink());
            case CloudFile c -> new CloudFile(
                    c.id(), c.accountId(), c.name(), c.mimeType(), c.parentId(),
                    c.modifiedTime(), c.trashed(), c.starred(), c.size(), c.md5Checksum(), c.sharedWithMe(), normalized,
                    c.webViewLink(), c.webContentLink());
            case GoogleWorkspaceDoc d -> new GoogleWorkspaceDoc(
                    d.id(), d.accountId(), d.name(), d.mimeType(), d.parentId(),
                    d.modifiedTime(), d.trashed(), d.starred(), d.sharedWithMe(), normalized, d.webViewLink());
        };
    }

    public static boolean isTopLevelShared(DriveItem item, Map<ItemId, DriveItem> allItemsById) {
        if (item == null || item.trashed() || !item.sharedWithMe()) {
            return false;
        }
        if (allItemsById == null || allItemsById.isEmpty()) {
            return true;
        }
        Set<ItemId> visited = new HashSet<>();
        visited.add(item.id());
        ItemId cursor = item.parentId();
        while (cursor != null && !cursor.equals(ItemId.root()) && visited.add(cursor)) {
            DriveItem parent = allItemsById.get(cursor);
            if (parent == null) {
                break;
            }
            if (!parent.trashed() && parent.sharedWithMe()) {
                return false;
            }
            cursor = parent.parentId();
        }
        return true;
    }

    public static int countTopLevelShared(Map<ItemId, DriveItem> allItemsById) {
        if (allItemsById == null || allItemsById.isEmpty()) {
            return 0;
        }
        int count = 0;
        for (DriveItem item : allItemsById.values()) {
            if (isTopLevelShared(item, allItemsById)) {
                count++;
            }
        }
        return count;
    }

    public static int countStarred(Collection<DriveItem> allItems) {
        if (allItems == null || allItems.isEmpty()) {
            return 0;
        }
        int count = 0;
        for (DriveItem item : allItems) {
            if (item != null && !item.trashed() && item.starred()) {
                count++;
            }
        }
        return count;
    }

    public static Set<ItemId> collectDescendantIds(ItemId folderId, Collection<DriveItem> allItems) {
        if (folderId == null || allItems == null || allItems.isEmpty()) {
            return Set.of();
        }
        Map<ItemId, List<ItemId>> childrenByParent = new HashMap<>();
        for (DriveItem item : allItems) {
            if (item == null || item.parentId() == null) {
                continue;
            }
            childrenByParent.computeIfAbsent(item.parentId(), k -> new ArrayList<>()).add(item.id());
        }
        Set<ItemId> descendants = new HashSet<>();
        Deque<ItemId> queue = new ArrayDeque<>();
        queue.add(folderId);
        Set<ItemId> visited = new HashSet<>();
        visited.add(folderId);
        while (!queue.isEmpty()) {
            ItemId current = queue.poll();
            List<ItemId> children = childrenByParent.get(current);
            if (children == null) {
                continue;
            }
            for (ItemId childId : children) {
                if (visited.add(childId)) {
                    descendants.add(childId);
                    queue.add(childId);
                }
            }
        }
        return descendants;
    }

    public static boolean isTopLevelTrashed(DriveItem item, Map<ItemId, DriveItem> allItemsById) {
        if (item == null || !item.trashed()) {
            return false;
        }
        if (allItemsById == null || allItemsById.isEmpty()) {
            return true;
        }
        Set<ItemId> visited = new HashSet<>();
        visited.add(item.id());
        ItemId cursor = item.parentId();
        while (cursor != null && !cursor.equals(ItemId.root()) && visited.add(cursor)) {
            DriveItem parent = allItemsById.get(cursor);
            if (parent == null) {
                break;
            }
            if (parent.trashed()) {
                return false;
            }
            cursor = parent.parentId();
        }
        return true;
    }

    public static int countTopLevelTrashed(Map<ItemId, DriveItem> allItemsById) {
        if (allItemsById == null || allItemsById.isEmpty()) {
            return 0;
        }
        int count = 0;
        for (DriveItem item : allItemsById.values()) {
            if (isTopLevelTrashed(item, allItemsById)) {
                count++;
            }
        }
        return count;
    }

    public static String suggestCopyName(
            String originalName,
            ItemId targetFolderId,
            Map<ItemId, DriveItem> allItemsById,
            Set<ItemId> knownFolderIds,
            boolean alwaysAppendCopySuffix) {
        Set<String> existingNames = new HashSet<>();
        for (DriveItem item : allItemsById.values()) {
            if (isInFolder(item, targetFolderId, knownFolderIds)) {
                existingNames.add(item.name().toLowerCase(Locale.ROOT));
            }
        }
        if (!alwaysAppendCopySuffix && !existingNames.contains(originalName.toLowerCase(Locale.ROOT))) {
            return originalName;
        }
        int dotIndex = originalName.lastIndexOf('.');
        String baseName = dotIndex > 0 ? originalName.substring(0, dotIndex) : originalName;
        String extension = dotIndex > 0 ? originalName.substring(dotIndex) : "";

        String firstCandidate = baseName + " (kopia)" + extension;
        if (!existingNames.contains(firstCandidate.toLowerCase(Locale.ROOT))) {
            return firstCandidate;
        }
        int counter = 2;
        while (true) {
            String candidate = baseName + " (kopia " + counter + ")" + extension;
            if (!existingNames.contains(candidate.toLowerCase(Locale.ROOT))) {
                return candidate;
            }
            counter++;
        }
    }
}
