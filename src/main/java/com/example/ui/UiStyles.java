package com.example.ui;

import com.example.model.DriveFolder;
import com.example.model.DriveItem;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.input.DataFormat;
import javafx.scene.input.Dragboard;
import javafx.scene.paint.Color;

import java.io.File;
import java.nio.file.Path;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.List;

public final class UiStyles {
    public static final DataFormat DRAG_ITEM_FORMAT = new DataFormat("application/x-guigle-drive-item-id");

    public static final String CARD_BASE_STYLE =
            "-fx-background-color: #ffffff; -fx-border-color: #e2e8f0; -fx-border-width: 1; -fx-border-radius: 10; -fx-background-radius: 10; -fx-cursor: hand;";
    public static final String CARD_HOVER_STYLE =
            "-fx-background-color: #f8fafc; -fx-border-color: #94a3b8; -fx-border-width: 1; -fx-border-radius: 10; -fx-background-radius: 10; -fx-cursor: hand;";
    public static final String CARD_SELECTED_STYLE =
            "-fx-background-color: #eff6ff; -fx-border-color: #2563eb; -fx-border-width: 1; -fx-border-radius: 10; -fx-background-radius: 10; -fx-cursor: hand; -fx-effect: dropshadow(gaussian, rgba(37,99,235,0.16), 6, 0, 0, 1);";
    public static final String CARD_DROP_TARGET_STYLE =
            "-fx-background-color: #dbeafe; -fx-border-color: #2563eb; -fx-border-width: 2; -fx-border-style: dashed; -fx-border-radius: 10; -fx-background-radius: 10; -fx-cursor: hand; -fx-effect: dropshadow(gaussian, rgba(37,99,235,0.30), 10, 0, 0, 2);";
    public static final String CARD_CUT_STYLE =
            "-fx-background-color: #f8fafc; -fx-border-color: #94a3b8; -fx-border-width: 1; -fx-border-style: dashed; -fx-border-radius: 10; -fx-background-radius: 10; -fx-cursor: hand;";
    public static final String CARD_CUT_SELECTED_STYLE =
            "-fx-background-color: #eff6ff; -fx-border-color: #2563eb; -fx-border-width: 1; -fx-border-style: dashed; -fx-border-radius: 10; -fx-background-radius: 10; -fx-cursor: hand;";
    public static final String BREADCRUMB_DROP_TARGET_STYLE =
            "-fx-background-color: #dbeafe; -fx-text-fill: #1d4ed8; -fx-border-color: #2563eb; -fx-border-width: 1.5; -fx-border-style: dashed; -fx-border-radius: 6; -fx-background-radius: 6; -fx-font-weight: 700; -fx-font-size: 13px; -fx-padding: 3 7 3 7;";

    public record FolderColorChoice(String label, String hex) {
    }

    public static final List<FolderColorChoice> FOLDER_COLOR_PALETTE = List.of(
            new FolderColorChoice("Szary (domyślny)", "#5f6368"),
            new FolderColorChoice("Czerwony", "#f83a22"),
            new FolderColorChoice("Pomarańczowy", "#ff7537"),
            new FolderColorChoice("Żółty", "#fad165"),
            new FolderColorChoice("Zielony", "#16a765"),
            new FolderColorChoice("Miętowy", "#42d692"),
            new FolderColorChoice("Niebieski", "#4986e7"),
            new FolderColorChoice("Fioletowy", "#a47ae2"),
            new FolderColorChoice("Różowy", "#f691b2"));

    private static final DateTimeFormatter DATE_FORMATTER = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm")
            .withZone(ZoneId.systemDefault());

    private UiStyles() {
    }

    public static boolean hasExternalFiles(Dragboard db) {
        return db != null && !db.hasContent(DRAG_ITEM_FORMAT) && db.hasFiles();
    }

    public static List<Path> extractExternalPaths(Dragboard db) {
        if (!hasExternalFiles(db)) {
            return List.of();
        }
        List<File> files = db.getFiles();
        if (files == null || files.isEmpty()) {
            return List.of();
        }
        return files.stream().map(File::toPath).toList();
    }

    public static void styleModernButton(Button button, String baseStyle, String hoverStyle) {
        button.setFocusTraversable(false);
        button.setStyle(baseStyle);
        button.setOnMouseEntered(e -> {
            if (!button.isDisabled()) {
                button.setStyle(hoverStyle);
            }
        });
        button.setOnMouseExited(e -> button.setStyle(baseStyle));
    }

    public static LucideIcon iconFor(DriveItem item) {
        if (item.mimeType().isShortcut()) {
            return LucideIcon.LINK;
        }
        return switch (item.mimeType().category()) {
            case FOLDER -> LucideIcon.FOLDER;
            case GOOGLE_DOC, TEXT, PDF -> LucideIcon.FILE_TEXT;
            case GOOGLE_SHEET -> LucideIcon.SHEET;
            case GOOGLE_SLIDE -> LucideIcon.PRESENTATION;
            case IMAGE -> LucideIcon.IMAGE;
            case VIDEO -> LucideIcon.VIDEO;
            case AUDIO -> LucideIcon.MUSIC;
            case ARCHIVE -> LucideIcon.FILE_ARCHIVE;
            case OTHER -> LucideIcon.FILE;
        };
    }

    public static Color iconColorFor(DriveItem item) {
        if (item instanceof DriveFolder folder
                && folder.folderColorRgb() != null
                && !folder.folderColorRgb().isBlank()) {
            try {
                return Color.web(folder.folderColorRgb());
            } catch (IllegalArgumentException ignored) {
            }
        }
        if (item.mimeType().isShortcut()) {
            return Color.web("#0284c7");
        }
        return switch (item.mimeType().category()) {
            case FOLDER -> Color.web("#2563eb");
            case GOOGLE_DOC -> Color.web("#1d4ed8");
            case GOOGLE_SHEET -> Color.web("#16a34a");
            case GOOGLE_SLIDE -> Color.web("#ea580c");
            case PDF -> Color.web("#dc2626");
            case IMAGE -> Color.web("#9333ea");
            case VIDEO -> Color.web("#e11d48");
            case AUDIO -> Color.web("#0891b2");
            case TEXT -> Color.web("#475569");
            case ARCHIVE -> Color.web("#ca8a04");
            case OTHER -> Color.web("#64748b");
        };
    }

    public static Node createItemIcon(DriveItem item, double size, double strokeWidth) {
        Color color = iconColorFor(item);
        if (item instanceof DriveFolder folder
                && folder.folderColorRgb() != null
                && !folder.folderColorRgb().isBlank()) {
            Color fill = Color.color(color.getRed(), color.getGreen(), color.getBlue(), 0.24);
            return LucideIcon.FOLDER.createFilled(size, fill, color, strokeWidth);
        }
        return iconFor(item).create(size, color, strokeWidth);
    }

    public static String formatType(DriveItem item) {
        if (item.mimeType().isShortcut()) {
            return "Skrót";
        }
        return switch (item.mimeType().category()) {
            case FOLDER -> "Folder";
            case GOOGLE_DOC -> "Dokument Google";
            case GOOGLE_SHEET -> "Arkusz Google";
            case GOOGLE_SLIDE -> "Prezentacja Google";
            case PDF -> "PDF";
            case IMAGE -> "Obraz";
            case VIDEO -> "Wideo";
            case AUDIO -> "Audio";
            case TEXT -> "Tekst";
            case ARCHIVE -> "Archiwum";
            case OTHER -> "Plik";
        };
    }

    public static String formatDate(Instant instant) {
        if (instant == null || instant.equals(Instant.EPOCH)) {
            return "-";
        }
        return DATE_FORMATTER.format(instant);
    }
}
