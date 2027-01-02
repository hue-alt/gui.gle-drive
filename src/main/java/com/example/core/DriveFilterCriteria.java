package com.example.core;

import com.example.model.DriveItem;
import com.example.model.FileCategory;
import com.example.model.ItemId;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

//Pure filtering, searching, sorting, and live-suggestion logic for Drive items

public final class DriveFilterCriteria {

    public enum SearchScope {
        CURRENT_FOLDER("Ten folder"),
        GLOBAL("Cały dysk");

        private final String label;

        SearchScope(String label) {
            this.label = label;
        }

        public String label() {
            return label;
        }
    }

    public enum TypeFilter {
        ALL("Wszystkie typy"),
        FOLDERS("Foldery"),
        DOCUMENTS("Dokumenty"),
        SHEETS("Arkusze"),
        SLIDES("Prezentacje"),
        PDF("PDF"),
        IMAGES("Obrazy"),
        VIDEO("Wideo"),
        AUDIO("Audio"),
        ARCHIVES("Archiwa");

        private final String label;

        TypeFilter(String label) {
            this.label = label;
        }

        public String label() {
            return label;
        }

        public boolean matches(DriveItem item) {
            if (item == null) {
                return false;
            }
            FileCategory cat = item.mimeType().category();
            return switch (this) {
                case ALL -> true;
                case FOLDERS -> cat == FileCategory.FOLDER;
                case DOCUMENTS -> cat == FileCategory.GOOGLE_DOC || cat == FileCategory.TEXT;
                case SHEETS -> cat == FileCategory.GOOGLE_SHEET;
                case SLIDES -> cat == FileCategory.GOOGLE_SLIDE;
                case PDF -> cat == FileCategory.PDF;
                case IMAGES -> cat == FileCategory.IMAGE;
                case VIDEO -> cat == FileCategory.VIDEO;
                case AUDIO -> cat == FileCategory.AUDIO;
                case ARCHIVES -> cat == FileCategory.ARCHIVE;
            };
        }
    }

    private DriveFilterCriteria() {
    }

    public static List<DriveItem> filterAndSort(
            Collection<DriveItem> allItems,
            ItemId currentFolderId,
            Set<ItemId> knownFolderIds,
            String searchText,
            SearchScope scope,
            TypeFilter typeFilter,
            SortOptions sortField,
            SortDirection sortDirection) {
        String normalizedQuery = normalize(searchText);
        String[] tokens = normalizedQuery.isEmpty() ? new String[0] : normalizedQuery.split("\\s+");
        SearchScope effectiveScope = scope != null ? scope : SearchScope.CURRENT_FOLDER;
        TypeFilter effectiveType = typeFilter != null ? typeFilter : TypeFilter.ALL;
        SortOptions effectiveSort = sortField != null ? sortField : SortOptions.NAME;
        SortDirection effectiveDirection = sortDirection != null ? sortDirection : SortDirection.ASC;

        List<DriveItem> result = new ArrayList<>();
        for (DriveItem item : allItems) {
            if (item == null || item.trashed() || item.sharedWithMe()) {
                continue;
            }
            if (effectiveScope == SearchScope.CURRENT_FOLDER
                    && !DriveHierarchy.isInFolder(item, currentFolderId, knownFolderIds)) {
                continue;
            }
            if (!effectiveType.matches(item)) {
                continue;
            }
            if (tokens.length > 0 && !matchesAllTokens(item.name(), tokens)) {
                continue;
            }
            result.add(item);
        }

        result.sort(DriveItemComparators.compare(effectiveSort, effectiveDirection));
        return result;
    }

    public static List<DriveItem> suggestItems(
            Collection<DriveItem> allItems,
            ItemId currentFolderId,
            Set<ItemId> knownFolderIds,
            String searchText,
            SearchScope scope,
            TypeFilter typeFilter,
            int maxSuggestions) {
        String normalizedQuery = normalize(searchText);
        if (normalizedQuery.isEmpty() || maxSuggestions <= 0) {
            return List.of();
        }
        String[] tokens = normalizedQuery.split("\\s+");
        SearchScope effectiveScope = scope != null ? scope : SearchScope.CURRENT_FOLDER;
        TypeFilter effectiveType = typeFilter != null ? typeFilter : TypeFilter.ALL;

        List<DriveItem> matches = new ArrayList<>();
        for (DriveItem item : allItems) {
            if (item == null || item.trashed() || item.sharedWithMe()) {
                continue;
            }
            if (effectiveScope == SearchScope.CURRENT_FOLDER
                    && !DriveHierarchy.isInFolder(item, currentFolderId, knownFolderIds)) {
                continue;
            }
            if (!effectiveType.matches(item)) {
                continue;
            }
            if (matchesAllTokens(item.name(), tokens)) {
                matches.add(item);
            }
        }

        matches.sort(Comparator
                .comparing((DriveItem item) -> !item.name().toLowerCase(Locale.ROOT).startsWith(normalizedQuery))
                .thenComparing((DriveItem item) -> !item.isNavigable())
                .thenComparing(DriveItem::name, String.CASE_INSENSITIVE_ORDER));

        if (matches.size() > maxSuggestions) {
            return new ArrayList<>(matches.subList(0, maxSuggestions));
        }
        return matches;
    }

    public static List<DriveItem> filterAndSortTrash(
            Map<ItemId, DriveItem> allItemsById,
            String searchText,
            TypeFilter typeFilter,
            SortOptions sortField,
            SortDirection sortDirection) {
        if (allItemsById == null || allItemsById.isEmpty()) {
            return List.of();
        }
        String normalizedQuery = normalize(searchText);
        String[] tokens = normalizedQuery.isEmpty() ? new String[0] : normalizedQuery.split("\\s+");
        TypeFilter effectiveType = typeFilter != null ? typeFilter : TypeFilter.ALL;
        SortOptions effectiveSort = sortField != null ? sortField : SortOptions.NAME;
        SortDirection effectiveDirection = sortDirection != null ? sortDirection : SortDirection.ASC;

        List<DriveItem> result = new ArrayList<>();
        for (DriveItem item : allItemsById.values()) {
            if (!DriveHierarchy.isTopLevelTrashed(item, allItemsById)) {
                continue;
            }
            if (!effectiveType.matches(item)) {
                continue;
            }
            if (tokens.length > 0 && !matchesAllTokens(item.name(), tokens)) {
                continue;
            }
            result.add(item);
        }

        result.sort(DriveItemComparators.compare(effectiveSort, effectiveDirection));
        return result;
    }

    public static List<DriveItem> suggestTrashItems(
            Map<ItemId, DriveItem> allItemsById,
            String searchText,
            TypeFilter typeFilter,
            int maxSuggestions) {
        String normalizedQuery = normalize(searchText);
        if (normalizedQuery.isEmpty() || maxSuggestions <= 0 || allItemsById == null || allItemsById.isEmpty()) {
            return List.of();
        }
        String[] tokens = normalizedQuery.split("\\s+");
        TypeFilter effectiveType = typeFilter != null ? typeFilter : TypeFilter.ALL;

        List<DriveItem> matches = new ArrayList<>();
        for (DriveItem item : allItemsById.values()) {
            if (!DriveHierarchy.isTopLevelTrashed(item, allItemsById)) {
                continue;
            }
            if (!effectiveType.matches(item)) {
                continue;
            }
            if (matchesAllTokens(item.name(), tokens)) {
                matches.add(item);
            }
        }

        matches.sort(Comparator
                .comparing((DriveItem item) -> !item.name().toLowerCase(Locale.ROOT).startsWith(normalizedQuery))
                .thenComparing((DriveItem item) -> !item.isNavigable())
                .thenComparing(DriveItem::name, String.CASE_INSENSITIVE_ORDER));

        if (matches.size() > maxSuggestions) {
            return new ArrayList<>(matches.subList(0, maxSuggestions));
        }
        return matches;
    }

    public static List<DriveItem> filterAndSortStarred(
            Collection<DriveItem> allItems,
            String searchText,
            TypeFilter typeFilter,
            SortOptions sortField,
            SortDirection sortDirection) {
        if (allItems == null || allItems.isEmpty()) {
            return List.of();
        }
        String normalizedQuery = normalize(searchText);
        String[] tokens = normalizedQuery.isEmpty() ? new String[0] : normalizedQuery.split("\\s+");
        TypeFilter effectiveType = typeFilter != null ? typeFilter : TypeFilter.ALL;
        SortOptions effectiveSort = sortField != null ? sortField : SortOptions.NAME;
        SortDirection effectiveDirection = sortDirection != null ? sortDirection : SortDirection.ASC;

        List<DriveItem> result = new ArrayList<>();
        for (DriveItem item : allItems) {
            if (item == null || item.trashed() || !item.starred()) {
                continue;
            }
            if (!effectiveType.matches(item)) {
                continue;
            }
            if (tokens.length > 0 && !matchesAllTokens(item.name(), tokens)) {
                continue;
            }
            result.add(item);
        }

        result.sort(DriveItemComparators.compare(effectiveSort, effectiveDirection));
        return result;
    }

    public static List<DriveItem> suggestStarredItems(
            Collection<DriveItem> allItems,
            String searchText,
            TypeFilter typeFilter,
            int maxSuggestions) {
        String normalizedQuery = normalize(searchText);
        if (normalizedQuery.isEmpty() || maxSuggestions <= 0 || allItems == null || allItems.isEmpty()) {
            return List.of();
        }
        String[] tokens = normalizedQuery.split("\\s+");
        TypeFilter effectiveType = typeFilter != null ? typeFilter : TypeFilter.ALL;

        List<DriveItem> matches = new ArrayList<>();
        for (DriveItem item : allItems) {
            if (item == null || item.trashed() || !item.starred()) {
                continue;
            }
            if (!effectiveType.matches(item)) {
                continue;
            }
            if (matchesAllTokens(item.name(), tokens)) {
                matches.add(item);
            }
        }

        matches.sort(Comparator
                .comparing((DriveItem item) -> !item.name().toLowerCase(Locale.ROOT).startsWith(normalizedQuery))
                .thenComparing((DriveItem item) -> !item.isNavigable())
                .thenComparing(DriveItem::name, String.CASE_INSENSITIVE_ORDER));

        if (matches.size() > maxSuggestions) {
            return new ArrayList<>(matches.subList(0, maxSuggestions));
        }
        return matches;
    }

    public static List<DriveItem> filterAndSortShared(
            Map<ItemId, DriveItem> allItemsById,
            ItemId currentSharedFolderId,
            Set<ItemId> knownFolderIds,
            String searchText,
            TypeFilter typeFilter,
            SortOptions sortField,
            SortDirection sortDirection) {
        if (allItemsById == null || allItemsById.isEmpty()) {
            return List.of();
        }
        String normalizedQuery = normalize(searchText);
        String[] tokens = normalizedQuery.isEmpty() ? new String[0] : normalizedQuery.split("\\s+");
        TypeFilter effectiveType = typeFilter != null ? typeFilter : TypeFilter.ALL;
        SortOptions effectiveSort = sortField != null ? sortField : SortOptions.NAME;
        SortDirection effectiveDirection = sortDirection != null ? sortDirection : SortDirection.ASC;
        boolean atSharedRoot = currentSharedFolderId == null || currentSharedFolderId.equals(ItemId.root());

        List<DriveItem> result = new ArrayList<>();
        for (DriveItem item : allItemsById.values()) {
            if (item == null || item.trashed() || !item.sharedWithMe()) {
                continue;
            }
            if (atSharedRoot) {
                if (tokens.length == 0 && !DriveHierarchy.isTopLevelShared(item, allItemsById)) {
                    continue;
                }
            } else if (!DriveHierarchy.isInFolder(item, currentSharedFolderId, knownFolderIds)) {
                continue;
            }
            if (!effectiveType.matches(item)) {
                continue;
            }
            if (tokens.length > 0 && !matchesAllTokens(item.name(), tokens)) {
                continue;
            }
            result.add(item);
        }

        result.sort(DriveItemComparators.compare(effectiveSort, effectiveDirection));
        return result;
    }

    public static List<DriveItem> suggestSharedItems(
            Map<ItemId, DriveItem> allItemsById,
            String searchText,
            TypeFilter typeFilter,
            int maxSuggestions) {
        String normalizedQuery = normalize(searchText);
        if (normalizedQuery.isEmpty() || maxSuggestions <= 0 || allItemsById == null || allItemsById.isEmpty()) {
            return List.of();
        }
        String[] tokens = normalizedQuery.split("\\s+");
        TypeFilter effectiveType = typeFilter != null ? typeFilter : TypeFilter.ALL;

        List<DriveItem> matches = new ArrayList<>();
        for (DriveItem item : allItemsById.values()) {
            if (item == null || item.trashed() || !item.sharedWithMe()) {
                continue;
            }
            if (!effectiveType.matches(item)) {
                continue;
            }
            if (matchesAllTokens(item.name(), tokens)) {
                matches.add(item);
            }
        }

        matches.sort(Comparator
                .comparing((DriveItem item) -> !item.name().toLowerCase(Locale.ROOT).startsWith(normalizedQuery))
                .thenComparing((DriveItem item) -> !item.isNavigable())
                .thenComparing(DriveItem::name, String.CASE_INSENSITIVE_ORDER));

        if (matches.size() > maxSuggestions) {
            return new ArrayList<>(matches.subList(0, maxSuggestions));
        }
        return matches;
    }

    private static String normalize(String text) {
        return text == null ? "" : text.trim().toLowerCase(Locale.ROOT);
    }

    private static boolean matchesAllTokens(String name, String[] tokens) {
        String lower = name.toLowerCase(Locale.ROOT);
        for (String token : tokens) {
            if (!lower.contains(token)) {
                return false;
            }
        }
        return true;
    }
}
