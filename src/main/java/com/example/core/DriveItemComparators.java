package com.example.core;

import com.example.model.DriveItem;

import java.util.Comparator;

public class DriveItemComparators {
    public static Comparator<DriveItem> compare(SortOptions sortOptions, SortDirection sortOrder) {
        Comparator<DriveItem> foldersFirst = Comparator.comparing(DriveItem::isNavigable).reversed();
        Comparator<DriveItem> byOption = switch (sortOptions) {
            case NAME -> Comparator.comparing(DriveItem::name, String.CASE_INSENSITIVE_ORDER);
            case MODIFICATION_DATE -> Comparator.comparing(DriveItem::modifiedTime);
            case SIZE -> Comparator.comparing(DriveItem::displaySize);
            case TYPE -> Comparator.comparing(
                    (DriveItem item) -> item.mimeType().category().name(),
                    String.CASE_INSENSITIVE_ORDER);
        };
        if (sortOrder == SortDirection.DESC) {
            byOption = byOption.reversed();
        }
        return foldersFirst
                .thenComparing(byOption)
                .thenComparing(DriveItem::name, String.CASE_INSENSITIVE_ORDER);
    }
}
