package com.example;

import com.example.core.DriveHierarchy;
import com.example.core.DriveSession;
import com.example.google.GoogleAuthService;
import com.example.google.GoogleDriveGateway;
import com.example.model.AccountId;
import com.example.model.AccountProfile;
import com.example.model.DriveItem;
import com.example.model.ItemId;
import com.example.ui.DriveDialogs;
import com.example.ui.DriveGridView;
import com.example.ui.MoveItemDialog;
import com.example.ui.PathBarView;
import com.example.ui.StatusBarView;
import com.example.ui.TopBarView;
import javafx.application.Application;
import javafx.application.Platform;
import javafx.scene.Scene;
import javafx.scene.control.TextInputControl;
import javafx.scene.image.Image;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;
import javafx.scene.text.Font;
import javafx.stage.Stage;

import java.io.InputStream;
import java.net.URL;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class MainApp extends Application {

    private static final AccountId DEFAULT_ACCOUNT = new AccountId("default");

    private enum ClipboardMode {
        CUT,
        COPY
    }

    private record ClipboardEntry(ItemId itemId, ClipboardMode mode) {
    }

    private final GoogleAuthService authService = new GoogleAuthService();
    private final GoogleDriveGateway driveGateway = new GoogleDriveGateway(authService);
    private final ExecutorService executor = Executors.newSingleThreadExecutor(r -> {
        Thread thread = new Thread(r, "drive-worker");
        thread.setDaemon(true);
        return thread;
    });

    private final Map<ItemId, DriveItem> allItemsById = new HashMap<>();
    private final Set<ItemId> folderIds = new HashSet<>();
    private final Set<ItemId> inFlightMoves = new HashSet<>();
    private DriveSession session = new DriveSession(DEFAULT_ACCOUNT);
    private ClipboardEntry clipboard = null;
    private boolean isLoggedIn = false;
    private boolean isBusy = false;

    private TopBarView topBarView;
    private PathBarView pathBarView;
    private DriveGridView gridView;
    private StatusBarView statusBarView;

    @Override
    public void start(Stage stage) {
        loadFonts();

        stage.setTitle("Gui.gle drive");
        stage.setMinWidth(800);
        stage.setMinHeight(500);

        try (InputStream iconStream = MainApp.class.getResourceAsStream("/images/app-icon.png")) {
            if (iconStream != null) {
                stage.getIcons().add(new Image(iconStream));
            }
        } catch (Exception ignored) {
        }

        topBarView = new TopBarView(this::loadFromGoogleDrive, this::logout);
        pathBarView = new PathBarView(
                this::navigateBack,
                this::navigateForward,
                this::enterFolder,
                this::promptCreateFolder,
                () -> duplicateItem(gridView.getSelectedItem()),
                () -> promptMove(gridView.getSelectedItem()),
                () -> promptRename(gridView.getSelectedItem()),
                () -> promptMoveToTrash(gridView.getSelectedItem()),
                this::canMoveById,
                this::moveItem);
        gridView = new DriveGridView(
                this::enterFolder,
                this::promptCreateFolder,
                this::promptMove,
                this::copyItemToClipboard,
                this::duplicateItem,
                this::cutItem,
                this::pasteClipboardIntoCurrentFolder,
                this::canPasteIntoCurrentFolder,
                this::promptRename,
                this::promptMoveToTrash,
                this::canMoveById,
                this::moveItem,
                hasSelection -> updateActionButtonsState(),
                () -> isLoggedIn && !isBusy);
        statusBarView = new StatusBarView();

        VBox centerArea = new VBox(pathBarView.getRoot(), gridView.getRoot());
        VBox.setVgrow(gridView.getRoot(), Priority.ALWAYS);

        BorderPane root = new BorderPane();
        root.setTop(topBarView.getRoot());
        root.setCenter(centerArea);
        root.setBottom(statusBarView.getRoot());

        renderBreadcrumbs();
        updateActionButtonsState();

        Scene scene = new Scene(root, 960, 600);
        URL stylesheet = MainApp.class.getResource("/styles/app.css");
        if (stylesheet != null) {
            scene.getStylesheets().add(stylesheet.toExternalForm());
        }
        scene.addEventFilter(KeyEvent.KEY_PRESSED, this::handleKeyPressed);
        stage.setScene(scene);
        stage.show();

        checkExistingSession();
    }

    @Override
    public void stop() {
        executor.shutdownNow();
    }

    private void loadFonts() {
        String[] fontFiles = {
                "/fonts/PlusJakartaSans-Regular.ttf",
                "/fonts/PlusJakartaSans-Medium.ttf",
                "/fonts/PlusJakartaSans-SemiBold.ttf",
                "/fonts/PlusJakartaSans-Bold.ttf"
        };
        for (String fontFile : fontFiles) {
            try (InputStream stream = MainApp.class.getResourceAsStream(fontFile)) {
                if (stream != null) {
                    Font.loadFont(stream, 13);
                }
            } catch (Exception ignored) {
            }
        }
    }

    private void handleKeyPressed(KeyEvent event) {
        if (event.getTarget() instanceof TextInputControl) {
            return;
        }
        if (event.isShortcutDown()) {
            if (event.getCode() == KeyCode.M && isLoggedIn && !isBusy) {
                DriveItem selected = gridView.getSelectedItem();
                if (selected != null) {
                    promptMove(selected);
                    event.consume();
                }
                return;
            }
            if (event.getCode() == KeyCode.C && isLoggedIn && !isBusy) {
                DriveItem selected = gridView.getSelectedItem();
                if (selected != null) {
                    copyItemToClipboard(selected);
                    event.consume();
                }
                return;
            }
            if (event.getCode() == KeyCode.D && isLoggedIn && !isBusy) {
                DriveItem selected = gridView.getSelectedItem();
                if (selected != null) {
                    duplicateItem(selected);
                    event.consume();
                }
                return;
            }
            if (event.getCode() == KeyCode.X && isLoggedIn && !isBusy) {
                DriveItem selected = gridView.getSelectedItem();
                if (selected != null) {
                    cutItem(selected);
                    event.consume();
                }
                return;
            }
            if (event.getCode() == KeyCode.V && isLoggedIn && !isBusy) {
                if (canPasteIntoCurrentFolder()) {
                    pasteClipboardIntoCurrentFolder();
                    event.consume();
                }
                return;
            }
        }

        switch (event.getCode()) {
            case ESCAPE -> {
                if (clipboard != null) {
                    ClipboardMode mode = clipboard.mode();
                    clearClipboard();
                    statusBarView.setStatus(mode == ClipboardMode.CUT ? "Anulowano wycinanie." : "Anulowano kopiowanie.");
                    event.consume();
                } else if (isLoggedIn && session.canGoBack()) {
                    navigateBack();
                    event.consume();
                }
            }
            case BACK_SPACE -> {
                if (isLoggedIn && session.canGoBack()) {
                    navigateBack();
                    event.consume();
                }
            }
            case RIGHT -> {
                if (isLoggedIn && gridView.getItemCount() > 0) {
                    gridView.moveSelectionRight();
                    event.consume();
                }
            }
            case LEFT -> {
                if (isLoggedIn && gridView.getItemCount() > 0) {
                    gridView.moveSelectionLeft();
                    event.consume();
                }
            }
            case DOWN -> {
                if (isLoggedIn && gridView.getItemCount() > 0) {
                    gridView.moveSelectionDown();
                    event.consume();
                }
            }
            case UP -> {
                if (isLoggedIn && gridView.getItemCount() > 0) {
                    gridView.moveSelectionUp();
                    event.consume();
                }
            }
            case ENTER -> {
                DriveItem selected = isLoggedIn ? gridView.getSelectedItem() : null;
                if (selected != null && selected.isNavigable()) {
                    enterFolder(selected.id());
                    event.consume();
                }
            }
            default -> {
            }
        }
    }

    private void renderBreadcrumbs() {
        ItemId currentId = session.getCurrentFolderId();
        pathBarView.renderBreadcrumbs(
                currentId,
                DriveHierarchy.buildFolderPath(currentId, allItemsById),
                session.canGoBack(),
                session.canGoForward());
    }

    private void enterFolder(ItemId folderId) {
        if (folderId.equals(session.getCurrentFolderId())) {
            return;
        }
        session.enterFolder(folderId);
        refreshCurrentView();
    }

    private void navigateBack() {
        if (session.goBack()) {
            refreshCurrentView();
        }
    }

    private void navigateForward() {
        if (session.goForward()) {
            refreshCurrentView();
        }
    }

    private void refreshCurrentView() {
        ItemId currentId = session.getCurrentFolderId();
        List<DriveItem> visible = new ArrayList<>();
        for (DriveItem item : allItemsById.values()) {
            if (DriveHierarchy.isInFolder(item, currentId, folderIds)) {
                visible.add(item);
            }
        }

        visible.sort(Comparator
                .comparing((DriveItem item) -> !item.isNavigable())
                .thenComparing(DriveItem::name, String.CASE_INSENSITIVE_ORDER));

        renderBreadcrumbs();
        gridView.render(visible, isLoggedIn);
        if (isLoggedIn && inFlightMoves.isEmpty()) {
            statusBarView.setStatus("Elementów w tym folderze: " + visible.size());
        }
    }

    private boolean canMoveById(ItemId itemId, ItemId targetFolderId) {
        if (!isLoggedIn || isBusy || itemId == null || inFlightMoves.contains(itemId)) {
            return false;
        }
        DriveItem item = allItemsById.get(itemId);
        return DriveHierarchy.canMove(item, targetFolderId, allItemsById, folderIds);
    }

    private void promptMove(DriveItem item) {
        if (!isLoggedIn || isBusy || item == null) {
            return;
        }
        MoveItemDialog.show(item, allItemsById, folderIds)
                .ifPresent(targetFolderId -> moveItem(item.id(), targetFolderId));
    }

    private void copyItemToClipboard(DriveItem item) {
        if (!isLoggedIn || isBusy || item == null) {
            return;
        }
        if (item.isNavigable()) {
            statusBarView.setStatus("Kopiowanie folderów nie jest obsługiwane — użyj Wytnij (Ctrl+X).");
            return;
        }
        clipboard = new ClipboardEntry(item.id(), ClipboardMode.COPY);
        gridView.setCutItemId(null);
        statusBarView.setStatus(
                "Skopiowano \"" + item.name() + "\" — przejdź do folderu docelowego i naciśnij Ctrl+V (Esc anuluje)");
    }

    private void duplicateItem(DriveItem item) {
        if (!isLoggedIn || isBusy || item == null) {
            return;
        }
        if (item.isNavigable()) {
            statusBarView.setStatus("Duplikowanie folderów nie jest obsługiwane.");
            return;
        }
        copyItem(item.id(), session.getCurrentFolderId(), true);
    }

    private void cutItem(DriveItem item) {
        if (!isLoggedIn || isBusy || item == null) {
            return;
        }
        clipboard = new ClipboardEntry(item.id(), ClipboardMode.CUT);
        gridView.setCutItemId(item.id());
        statusBarView.setStatus(
                "Wycięto \"" + item.name() + "\" — przejdź do folderu docelowego i naciśnij Ctrl+V (Esc anuluje)");
    }

    private boolean canPasteIntoCurrentFolder() {
        if (clipboard == null || !isLoggedIn || isBusy) {
            return false;
        }
        if (clipboard.mode() == ClipboardMode.CUT) {
            return canMoveById(clipboard.itemId(), session.getCurrentFolderId());
        }
        DriveItem source = allItemsById.get(clipboard.itemId());
        return source != null && !source.isNavigable() && !source.trashed();
    }

    private void pasteClipboardIntoCurrentFolder() {
        if (!canPasteIntoCurrentFolder() || clipboard == null) {
            return;
        }
        ClipboardEntry entry = clipboard;
        if (entry.mode() == ClipboardMode.CUT) {
            clearClipboard();
            moveItem(entry.itemId(), session.getCurrentFolderId());
        } else {
            copyItem(entry.itemId(), session.getCurrentFolderId(), false);
        }
    }

    private void clearClipboard() {
        clipboard = null;
        if (gridView != null) {
            gridView.setCutItemId(null);
        }
    }

    private void copyItem(ItemId itemId, ItemId targetFolderId, boolean alwaysAppendCopySuffix) {
        DriveItem source = allItemsById.get(itemId);
        if (!isLoggedIn || isBusy || source == null || source.isNavigable() || source.trashed()) {
            return;
        }
        String copyName = DriveHierarchy.suggestCopyName(
                source.name(), targetFolderId, allItemsById, folderIds, alwaysAppendCopySuffix);
        String targetName = DriveHierarchy.folderDisplayName(targetFolderId, allItemsById);
        boolean isDuplicate = DriveHierarchy.effectiveParentId(source, folderIds).equals(targetFolderId);

        setBusy(true, (isDuplicate ? "Duplikowanie \"" : "Kopiowanie \"") + source.name() + "\"...");
        executor.submit(() -> {
            try {
                DriveItem copied = driveGateway.copy(DEFAULT_ACCOUNT, itemId, targetFolderId, copyName);
                Platform.runLater(() -> {
                    allItemsById.put(copied.id(), copied);
                    refreshCurrentView();
                    if (DriveHierarchy.isInFolder(copied, session.getCurrentFolderId(), folderIds)) {
                        gridView.selectItemById(copied.id());
                    }
                    String message = isDuplicate
                            ? "Utworzono kopię: \"" + copied.name() + "\""
                            : "Skopiowano \"" + copied.name() + "\" do \"" + targetName + "\"";
                    setBusy(false, message);
                });
            } catch (RuntimeException e) {
                Platform.runLater(() -> setBusy(false, "Błąd podczas kopiowania pliku: " + e.getMessage()));
            }
        });
    }

    private void moveItem(ItemId itemId, ItemId targetFolderId) {
        DriveItem original = allItemsById.get(itemId);
        if (!canMoveById(itemId, targetFolderId) || original == null) {
            return;
        }

        if (clipboard != null && clipboard.mode() == ClipboardMode.CUT && itemId.equals(clipboard.itemId())) {
            clearClipboard();
        }

        ItemId previousParentId = original.parentId();
        String targetName = DriveHierarchy.folderDisplayName(targetFolderId, allItemsById);

        // Optimistic UI update: move takes effect immediately, with rollback on failure.
        inFlightMoves.add(itemId);
        allItemsById.put(itemId, DriveHierarchy.withParent(original, targetFolderId));
        refreshCurrentView();
        if (targetFolderId.equals(session.getCurrentFolderId())) {
            gridView.selectItemById(itemId);
        }
        statusBarView.setBusy(true, "Przenoszenie \"" + original.name() + "\" do \"" + targetName + "\"...");

        executor.submit(() -> {
            try {
                DriveItem updated = driveGateway.move(DEFAULT_ACCOUNT, itemId, previousParentId, targetFolderId);
                Platform.runLater(() -> {
                    inFlightMoves.remove(itemId);
                    allItemsById.put(updated.id(), updated);
                    refreshCurrentView();
                    if (DriveHierarchy.isInFolder(updated, session.getCurrentFolderId(), folderIds)) {
                        gridView.selectItemById(updated.id());
                    }
                    String message = "Przeniesiono \"" + updated.name() + "\" do \"" + targetName + "\"";
                    statusBarView.setBusy(!inFlightMoves.isEmpty() || isBusy, message);
                });
            } catch (RuntimeException e) {
                Platform.runLater(() -> {
                    inFlightMoves.remove(itemId);
                    allItemsById.put(original.id(), original);
                    refreshCurrentView();
                    statusBarView.setBusy(
                            !inFlightMoves.isEmpty() || isBusy,
                            "Błąd podczas przenoszenia \"" + original.name() + "\": " + e.getMessage());
                });
            }
        });
    }

    private void promptCreateFolder() {
        if (!isLoggedIn || isBusy) {
            return;
        }
        DriveDialogs.showCreateFolderDialog().ifPresent(this::createFolder);
    }

    private void promptRename(DriveItem item) {
        if (!isLoggedIn || isBusy || item == null) {
            return;
        }
        DriveDialogs.showRenameDialog(item).ifPresent(newName -> renameItem(item, newName));
    }

    private void promptMoveToTrash(DriveItem item) {
        if (!isLoggedIn || isBusy || item == null) {
            return;
        }
        if (DriveDialogs.confirmMoveToTrash(item)) {
            moveItemToTrash(item);
        }
    }

    private void createFolder(String name) {
        ItemId parentId = session.getCurrentFolderId();
        setBusy(true, "Tworzenie folderu \"" + name + "\"...");
        executor.submit(() -> {
            try {
                DriveItem created = driveGateway.createFolder(DEFAULT_ACCOUNT, parentId, name);
                Platform.runLater(() -> {
                    allItemsById.put(created.id(), created);
                    if (created.isNavigable() && !created.trashed()) {
                        folderIds.add(created.id());
                    }
                    refreshCurrentView();
                    gridView.selectItemById(created.id());
                    setBusy(false, "Utworzono folder: " + created.name());
                });
            } catch (RuntimeException e) {
                Platform.runLater(() -> setBusy(false, "Błąd podczas tworzenia folderu: " + e.getMessage()));
            }
        });
    }

    private void renameItem(DriveItem item, String newName) {
        setBusy(true, "Zmienianie nazwy \"" + item.name() + "\"...");
        executor.submit(() -> {
            try {
                DriveItem updated = driveGateway.rename(DEFAULT_ACCOUNT, item.id(), newName);
                Platform.runLater(() -> {
                    allItemsById.put(updated.id(), updated);
                    refreshCurrentView();
                    gridView.selectItemById(updated.id());
                    setBusy(false, "Zmieniono nazwę na: " + updated.name());
                });
            } catch (RuntimeException e) {
                Platform.runLater(() -> setBusy(false, "Błąd podczas zmiany nazwy: " + e.getMessage()));
            }
        });
    }

    private void moveItemToTrash(DriveItem item) {
        setBusy(true, "Przenoszenie \"" + item.name() + "\" do kosza...");
        executor.submit(() -> {
            try {
                driveGateway.moveToTrash(DEFAULT_ACCOUNT, item.id());
                Platform.runLater(() -> {
                    if (clipboard != null && item.id().equals(clipboard.itemId())) {
                        clearClipboard();
                    }
                    allItemsById.remove(item.id());
                    folderIds.remove(item.id());
                    refreshCurrentView();
                    setBusy(false, "Przeniesiono do kosza: " + item.name());
                });
            } catch (RuntimeException e) {
                Platform.runLater(() -> setBusy(false, "Błąd podczas przenoszenia do kosza: " + e.getMessage()));
            }
        });
    }

    private void checkExistingSession() {
        executor.submit(() -> {
            try {
                if (authService.isAuthorized(DEFAULT_ACCOUNT)) {
                    Platform.runLater(this::loadFromGoogleDrive);
                }
            } catch (RuntimeException e) {
                Platform.runLater(() -> statusBarView.setStatus(
                        "Nie znaleziono credentials.json lub błąd konfiguracji: " + e.getMessage()));
            }
        });
    }

    private void loadFromGoogleDrive() {
        setBusy(true, "Łączenie z Google Drive (jeśli potrzeba, otworzy się przeglądarka)...");
        executor.submit(() -> {
            try {
                AccountProfile profile = driveGateway.fetchProfile(DEFAULT_ACCOUNT);
                List<DriveItem> driveItems = driveGateway.fetchAllMetadata(DEFAULT_ACCOUNT);

                Platform.runLater(() -> {
                    allItemsById.clear();
                    folderIds.clear();
                    inFlightMoves.clear();
                    clearClipboard();
                    for (DriveItem item : driveItems) {
                        allItemsById.put(item.id(), item);
                        if (item.isNavigable() && !item.trashed()) {
                            folderIds.add(item.id());
                        }
                    }
                    if (!session.getCurrentFolderId().equals(ItemId.root())
                            && !folderIds.contains(session.getCurrentFolderId())) {
                        session = new DriveSession(DEFAULT_ACCOUNT);
                    }
                    isLoggedIn = true;
                    refreshCurrentView();
                    String userText = profile.displayName().isBlank() ? profile.email()
                            : profile.displayName() + " (" + profile.email() + ")";
                    topBarView.setAccountText(userText);
                    topBarView.updateQuota(profile);
                    topBarView.setAuthenticated(true);
                    updateActionButtonsState();
                    setBusy(false,
                            "Załadowano " + driveItems.size() + " elementów (w tym folderze: "
                                    + gridView.getItemCount() + ")");
                });
            } catch (RuntimeException e) {
                Platform.runLater(() -> {
                    topBarView.enableAuthButtons();
                    setBusy(false, "Błąd: " + e.getMessage());
                });
            }
        });
    }

    private void logout() {
        setBusy(true, "Wylogowywanie...");
        executor.submit(() -> {
            try {
                authService.revokeLocalToken(DEFAULT_ACCOUNT);
                Platform.runLater(() -> {
                    allItemsById.clear();
                    folderIds.clear();
                    inFlightMoves.clear();
                    clearClipboard();
                    session = new DriveSession(DEFAULT_ACCOUNT);
                    isLoggedIn = false;
                    renderBreadcrumbs();
                    gridView.render(List.of(), false);
                    topBarView.setAccountText("Nie zalogowano");
                    topBarView.setAuthenticated(false);
                    updateActionButtonsState();
                    setBusy(false, "Usunięto lokalny token OAuth2.");
                });
            } catch (RuntimeException e) {
                Platform.runLater(() -> setBusy(false, "Błąd podczas wylogowywania: " + e.getMessage()));
            }
        });
    }

    private void updateActionButtonsState() {
        DriveItem selected = isLoggedIn ? gridView.getSelectedItem() : null;
        boolean hasSelection = selected != null;
        boolean canDuplicate = hasSelection && !selected.isNavigable() && !selected.trashed();
        pathBarView.updateActionButtonsState(isLoggedIn, hasSelection, canDuplicate, isBusy);
    }

    private void setBusy(boolean busy, String message) {
        this.isBusy = busy;
        statusBarView.setBusy(busy || !inFlightMoves.isEmpty(), message);
        topBarView.setBusy(busy);
        updateActionButtonsState();
    }

    public static void main(String[] args) {
        launch(args);
    }
}
