package com.example.ui;

import com.example.core.FileDownloadService;
import com.example.model.DriveItem;
import com.example.model.GoogleWorkspaceDoc;
import javafx.application.Platform;
import javafx.geometry.Insets;
import javafx.scene.Node;
import javafx.scene.control.Alert;
import javafx.scene.control.ButtonBar;
import javafx.scene.control.ButtonType;
import javafx.scene.control.ChoiceDialog;
import javafx.scene.control.Dialog;
import javafx.scene.control.Label;
import javafx.scene.control.TextArea;
import javafx.scene.control.TextInputDialog;
import javafx.scene.layout.VBox;
import javafx.stage.DirectoryChooser;
import javafx.stage.FileChooser;
import javafx.stage.Window;

import java.io.File;
import java.net.URL;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;

public final class DriveDialogs {
    private DriveDialogs() {
    }

    private static void applyStylesheet(Dialog<?> dialog) {
        URL stylesheet = DriveDialogs.class.getResource("/styles/app.css");
        if (stylesheet != null) {
            dialog.getDialogPane().getStylesheets().add(stylesheet.toExternalForm());
        }
    }

    public static Optional<String> showCreateFolderDialog() {
        TextInputDialog dialog = new TextInputDialog("Nowy folder");
        applyStylesheet(dialog);
        dialog.setTitle("Nowy folder");
        dialog.setHeaderText("Utwórz nowy folder");
        dialog.setContentText("Nazwa folderu:");

        Node okButton = dialog.getDialogPane().lookupButton(ButtonType.OK);
        if (okButton != null) {
            okButton.disableProperty().bind(dialog.getEditor().textProperty().map(String::isBlank));
        }

        return dialog.showAndWait()
                .map(String::trim)
                .filter(name -> !name.isEmpty());
    }

    public static Optional<String> showRenameDialog(DriveItem item) {
        TextInputDialog dialog = new TextInputDialog(item.name());
        applyStylesheet(dialog);
        dialog.setTitle("Zmień nazwę");
        dialog.setHeaderText("Zmiana nazwy: " + item.name());
        dialog.setContentText("Nowa nazwa:");

        Node okButton = dialog.getDialogPane().lookupButton(ButtonType.OK);
        if (okButton != null) {
            okButton.disableProperty().bind(
                    dialog.getEditor().textProperty().map(text -> text.isBlank() || text.trim().equals(item.name())));
        }

        return dialog.showAndWait()
                .map(String::trim)
                .filter(newName -> !newName.isEmpty() && !newName.equals(item.name()));
    }

    public static Optional<String> showDescriptionDialog(DriveItem item) {
        String existing = item.description() != null ? item.description() : "";
        Dialog<String> dialog = new Dialog<>();
        applyStylesheet(dialog);
        dialog.setTitle(existing.isBlank() ? "Dodaj opis" : "Edytuj opis");
        dialog.setHeaderText("Opis / notatka: " + item.name());
        dialog.setResizable(true);

        ButtonType saveButton = new ButtonType("Zapisz", ButtonBar.ButtonData.OK_DONE);
        ButtonType cancelButton = new ButtonType("Anuluj", ButtonBar.ButtonData.CANCEL_CLOSE);
        dialog.getDialogPane().getButtonTypes().addAll(saveButton, cancelButton);
        dialog.getDialogPane().setPrefWidth(420);

        TextArea textArea = new TextArea(existing);
        textArea.setPromptText("Wpisz opis lub notatkę dla tego elementu...");
        textArea.setWrapText(true);
        textArea.setPrefRowCount(5);

        Label hint = new Label("Pozostaw puste pole, aby usunąć opis.");
        hint.setStyle("-fx-font-size: 11px; -fx-text-fill: #64748b;");

        VBox content = new VBox(8, textArea, hint);
        content.setPadding(new Insets(10, 4, 4, 4));
        dialog.getDialogPane().setContent(content);

        dialog.setResultConverter(button -> button == saveButton ? textArea.getText().trim() : null);
        dialog.setOnShown(e -> Platform.runLater(() -> {
            textArea.requestFocus();
            textArea.positionCaret(textArea.getText().length());
        }));

        return dialog.showAndWait()
                .filter(newText -> !newText.equals(existing.trim()));
    }

    public static boolean confirmMoveToTrash(DriveItem item) {
        ButtonType trashConfirm = new ButtonType("Przenieś do kosza", ButtonBar.ButtonData.OK_DONE);
        ButtonType cancel = new ButtonType("Anuluj", ButtonBar.ButtonData.CANCEL_CLOSE);

        Alert alert = new Alert(Alert.AlertType.CONFIRMATION, "", trashConfirm, cancel);
        applyStylesheet(alert);
        alert.setTitle("Przenieś do kosza");
        alert.setHeaderText("Przenieść \"" + item.name() + "\" do kosza?");
        String detail = item.isNavigable()
                ? "Folder wraz z zawartością zostanie przeniesiony do kosza na Dysku Google."
                : "Plik zostanie przeniesiony do kosza na Dysku Google.";
        alert.setContentText(detail);

        return alert.showAndWait().filter(response -> response == trashConfirm).isPresent();
    }

    public static boolean confirmDeletePermanently(DriveItem item) {
        ButtonType deleteConfirm = new ButtonType("Usuń trwale", ButtonBar.ButtonData.OK_DONE);
        ButtonType cancel = new ButtonType("Anuluj", ButtonBar.ButtonData.CANCEL_CLOSE);

        Alert alert = new Alert(Alert.AlertType.WARNING, "", deleteConfirm, cancel);
        applyStylesheet(alert);
        alert.setTitle("Usuń trwale");
        alert.setHeaderText("Usunąć trwale \"" + item.name() + "\"?");
        String detail = item.isNavigable()
                ? "Tej operacji nie można cofnąć. Folder wraz z całą zawartością zostanie bezpowrotnie usunięty z Dysku Google."
                : "Tej operacji nie można cofnąć. Plik zostanie bezpowrotnie usunięty z Dysku Google.";
        alert.setContentText(detail);

        return alert.showAndWait().filter(response -> response == deleteConfirm).isPresent();
    }

    public static boolean confirmEmptyTrash(int trashItemCount) {
        ButtonType emptyConfirm = new ButtonType("Opróżnij kosz", ButtonBar.ButtonData.OK_DONE);
        ButtonType cancel = new ButtonType("Anuluj", ButtonBar.ButtonData.CANCEL_CLOSE);

        Alert alert = new Alert(Alert.AlertType.WARNING, "", emptyConfirm, cancel);
        applyStylesheet(alert);
        alert.setTitle("Opróżnij kosz");
        alert.setHeaderText("Opróżnić cały kosz?");
        alert.setContentText(
                "Wszystkie elementy w koszu (" + trashItemCount
                        + ") zostaną bezpowrotnie usunięte z Dysku Google. Tej operacji nie można cofnąć.");

        return alert.showAndWait().filter(response -> response == emptyConfirm).isPresent();
    }

    public static List<Path> showUploadFilesDialog(Window owner, Path initialDirectory) {
        FileChooser chooser = new FileChooser();
        chooser.setTitle("Wybierz pliki do wysłania");
        if (initialDirectory != null && Files.isDirectory(initialDirectory)) {
            chooser.setInitialDirectory(initialDirectory.toFile());
        }
        List<File> selected = chooser.showOpenMultipleDialog(owner);
        if (selected == null || selected.isEmpty()) {
            return List.of();
        }
        return selected.stream().map(File::toPath).toList();
    }

    public static Optional<Path> showUploadFolderDialog(Window owner, Path initialDirectory) {
        DirectoryChooser chooser = new DirectoryChooser();
        chooser.setTitle("Wybierz folder do wysłania");
        if (initialDirectory != null && Files.isDirectory(initialDirectory)) {
            chooser.setInitialDirectory(initialDirectory.toFile());
        }
        File selected = chooser.showDialog(owner);
        return selected != null ? Optional.of(selected.toPath()) : Optional.empty();
    }

    public static Optional<Path> showSaveFileDialog(Window owner, Path initialDirectory, String suggestedFileName) {
        FileChooser chooser = new FileChooser();
        chooser.setTitle("Zapisz plik jako...");
        Path resolvedInitialDir = resolveInitialDownloadDirectory(initialDirectory);
        if (resolvedInitialDir != null) {
            chooser.setInitialDirectory(resolvedInitialDir.toFile());
        }
        String safeFileName = sanitizeFileName(suggestedFileName);
        chooser.setInitialFileName(safeFileName);

        int dotIndex = safeFileName.lastIndexOf('.');
        if (dotIndex > 0 && dotIndex < safeFileName.length() - 1) {
            String ext = safeFileName.substring(dotIndex + 1);
            chooser.getExtensionFilters().add(
                    new FileChooser.ExtensionFilter("Plik " + ext.toUpperCase() + " (*." + ext + ")", "*." + ext));
        }
        chooser.getExtensionFilters().add(new FileChooser.ExtensionFilter("Wszystkie pliki (*.*)", "*.*"));

        File selected = chooser.showSaveDialog(owner);
        return selected != null ? Optional.of(selected.toPath()) : Optional.empty();
    }

    public static Optional<FileDownloadService.ExportOption> showExportFormatDialog(
            GoogleWorkspaceDoc doc,
            List<FileDownloadService.ExportOption> options) {
        if (options == null || options.isEmpty()) {
            return Optional.empty();
        }
        ChoiceDialog<FileDownloadService.ExportOption> dialog = new ChoiceDialog<>(options.getFirst(), options);
        applyStylesheet(dialog);
        dialog.setTitle("Eksportuj dokument Google");
        dialog.setHeaderText("Wybierz format eksportu dla: " + doc.name());
        dialog.setContentText("Format pliku:");
        return dialog.showAndWait();
    }

    public static void showChecksumMismatchError(String fileName, String expectedMd5, String actualMd5) {
        Alert alert = new Alert(Alert.AlertType.ERROR);
        applyStylesheet(alert);
        alert.setTitle("Błąd weryfikacji MD5");
        alert.setHeaderText("Suma kontrolna MD5 pliku \"" + fileName + "\" nie zgadza się.");
        alert.setContentText(
                "Pobrany plik mógł ulec uszkodzeniu podczas transferu i nie został zapisany.\n\n"
                        + "Oczekiwane MD5 (Google Drive): " + expectedMd5 + "\n"
                        + "Obliczone MD5 (lokalnie): " + actualMd5);
        alert.showAndWait();
    }

    private static Path resolveInitialDownloadDirectory(Path initialDirectory) {
        if (initialDirectory != null && Files.isDirectory(initialDirectory)) {
            return initialDirectory;
        }
        String userHome = System.getProperty("user.home");
        if (userHome != null && !userHome.isBlank()) {
            Path downloads = Path.of(userHome, "Downloads");
            if (Files.isDirectory(downloads)) {
                return downloads;
            }
            Path home = Path.of(userHome);
            if (Files.isDirectory(home)) {
                return home;
            }
        }
        return null;
    }

    private static String sanitizeFileName(String name) {
        if (name == null || name.isBlank()) {
            return "plik";
        }
        String sanitized = name.replaceAll("[\\\\/:*?\"<>|]", "_").trim();
        return sanitized.isEmpty() ? "plik" : sanitized;
    }
}
