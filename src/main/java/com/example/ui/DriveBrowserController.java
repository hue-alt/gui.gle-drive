package com.example.ui;

import com.example.core.DriveHierarchy;
import com.example.core.DriveSession;
import com.example.core.port.DriveGateway;
import com.example.google.GoogleAuthService;
import com.example.model.AccountId;
import com.example.model.AccountProfile;
import com.example.model.DriveItem;
import com.example.model.ItemId;
import javafx.application.Platform;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

//Coordinates Drive state, navigation, clipboard, dialogs, and background gateway operations

public final class DriveBrowserController {
    private final AccountId accountId;
    private final GoogleAuthService authService;
    private final DriveGateway driveGateway;
    private final ExecutorService executor = Executors.newSingleThreadExecutor(r -> {
        Thread thread = new Thread(r, "drive-worker");
        thread.setDaemon(true);
        return thread;
    });

    private final Map<ItemId, DriveItem> allItemsById = new HashMap<>();
    private final Set<ItemId> folderIds = new HashSet<>();
    private final Set<ItemId> inFlightMoves = new HashSet<>();
    private final DriveClipboard clipboard = new DriveClipboard();

    private DriveSession session;
    private boolean isLoggedIn = false;
    private boolean isBusy = false;

    private TopBarView topBarView;
    private PathBarView pathBarView;
    private DriveGridView gridView;
    private StatusBarView statusBarView;

    public DriveBrowserController(AccountId accountId, GoogleAuthService authService, DriveGateway driveGateway) {
        this.accountId = accountId;
        this.authService = authService;
        this.driveGateway = driveGateway;
        this.session = new DriveSession(accountId);
    }

    public void attachViews(
            TopBarView topBarView,
            PathBarView pathBarView,
            DriveGridView gridView,
            StatusBarView statusBarView) {
        this.topBarView = topBarView;
        this.pathBarView = pathBarView;
        this.gridView = gridView;
        this.statusBarView = statusBarView;
    }

    public void shutdown() {
        executor.shutdownNow();
    }

    public boolean isLoggedIn() {
        return isLoggedIn;
    }

    public boolean canInteract() {
        return isLoggedIn && !isBusy;
    }

    public void renderBreadcrumbs() {
        ItemId currentId = session.getCurrentFolderId();
        pathBarView.renderBreadcrumbs(
                currentId,
                DriveHierarchy.buildFolderPath(currentId, allItemsById),
                session.canGoBack(),
                session.canGoForward());
    }

    public void enterFolder(ItemId folderId) {
        if (folderId.equals(session.getCurrentFolderId())) {
            return;
        }
        session.enterFolder(folderId);
        refreshCurrentView();
    }

    public boolean navigateBack() {
        if (session.goBack()) {
            refreshCurrentView();
            return true;
        }
        return false;
    }

    public void navigateForward() {
        if (session.goForward()) {
            refreshCurrentView();
        }
    }

    public boolean handleEscape() {
        if (!clipboard.isEmpty()) {
            DriveClipboard.Mode previous = clearClipboard();
            statusBarView.setStatus(previous == DriveClipboard.Mode.CUT
                    ? "Anulowano wycinanie."
                    : "Anulowano kopiowanie.");
            return true;
        }
        return navigateBack();
    }

    public void updateActionButtonsState() {
        DriveItem selected = isLoggedIn ? gridView.getSelectedItem() : null;
        boolean hasSelection = selected != null;
        boolean canDuplicate = hasSelection && !selected.isNavigable() && !selected.trashed();
        pathBarView.updateActionButtonsState(isLoggedIn, hasSelection, canDuplicate, isBusy);
    }

    public boolean canMoveById(ItemId itemId, ItemId targetFolderId) {
        if (!canInteract() || itemId == null || inFlightMoves.contains(itemId)) {
            return false;
        }
        DriveItem item = allItemsById.get(itemId);
        return DriveHierarchy.canMove(item, targetFolderId, allItemsById, folderIds);
    }

    public void promptMove(DriveItem item) {
        if (!canInteract() || item == null) {
            return;
        }
        MoveItemDialog.show(item, allItemsById, folderIds)
                .ifPresent(targetFolderId -> moveItem(item.id(), targetFolderId));
    }

    public void copyItemToClipboard(DriveItem item) {
        if (!canInteract() || item == null) {
            return;
        }
        if (item.isNavigable()) {
            statusBarView.setStatus("Kopiowanie folderów nie jest obsługiwane — użyj Wytnij (Ctrl+X).");
            return;
        }
        clipboard.copy(item.id());
        gridView.setCutItemId(null);
        statusBarView.setStatus(
                "Skopiowano \"" + item.name() + "\" — przejdź do folderu docelowego i naciśnij Ctrl+V (Esc anuluje)");
    }

    public void duplicateItem(DriveItem item) {
        if (!canInteract() || item == null) {
            return;
        }
        if (item.isNavigable()) {
            statusBarView.setStatus("Duplikowanie folderów nie jest obsługiwane.");
            return;
        }
        copyItem(item.id(), session.getCurrentFolderId(), true);
    }

    public void cutItem(DriveItem item) {
        if (!canInteract() || item == null) {
            return;
        }
        clipboard.cut(item.id());
        gridView.setCutItemId(item.id());
        statusBarView.setStatus(
                "Wycięto \"" + item.name() + "\" — przejdź do folderu docelowego i naciśnij Ctrl+V (Esc anuluje)");
    }

    public boolean canPasteIntoCurrentFolder() {
        DriveClipboard.Entry entry = clipboard.getEntry();
        if (entry == null || !canInteract()) {
            return false;
        }
        if (entry.mode() == DriveClipboard.Mode.CUT) {
            return canMoveById(entry.itemId(), session.getCurrentFolderId());
        }
        DriveItem source = allItemsById.get(entry.itemId());
        return source != null && !source.isNavigable() && !source.trashed();
    }

    public void pasteClipboardIntoCurrentFolder() {
        DriveClipboard.Entry entry = clipboard.getEntry();
        if (!canPasteIntoCurrentFolder() || entry == null) {
            return;
        }
        if (entry.mode() == DriveClipboard.Mode.CUT) {
            clearClipboard();
            moveItem(entry.itemId(), session.getCurrentFolderId());
        } else {
            copyItem(entry.itemId(), session.getCurrentFolderId(), false);
        }
    }

    public void moveItem(ItemId itemId, ItemId targetFolderId) {
        DriveItem original = allItemsById.get(itemId);
        if (!canMoveById(itemId, targetFolderId) || original == null) {
            return;
        }
        if (clipboard.isCut(itemId)) {
            clearClipboard();
        }

        ItemId previousParentId = original.parentId();
        String targetName = DriveHierarchy.folderDisplayName(targetFolderId, allItemsById);

        // Optimistic UI update: move takes effect immediately, with rollback on
        // failure.
        inFlightMoves.add(itemId);
        allItemsById.put(itemId, DriveHierarchy.withParent(original, targetFolderId));
        refreshCurrentView();
        if (targetFolderId.equals(session.getCurrentFolderId())) {
            gridView.selectItemById(itemId);
        }
        statusBarView.setBusy(true, "Przenoszenie \"" + original.name() + "\" do \"" + targetName + "\"...");

        executor.submit(() -> {
            try {
                DriveItem updated = driveGateway.move(accountId, itemId, previousParentId, targetFolderId);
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

    public void promptCreateFolder() {
        if (!canInteract()) {
            return;
        }
        DriveDialogs.showCreateFolderDialog().ifPresent(this::createFolder);
    }

    public void promptRename(DriveItem item) {
        if (!canInteract() || item == null) {
            return;
        }
        DriveDialogs.showRenameDialog(item).ifPresent(newName -> renameItem(item, newName));
    }

    public void promptMoveToTrash(DriveItem item) {
        if (!canInteract() || item == null) {
            return;
        }
        if (DriveDialogs.confirmMoveToTrash(item)) {
            moveItemToTrash(item);
        }
    }

    public void checkExistingSession() {
        executor.submit(() -> {
            try {
                if (authService.isAuthorized(accountId)) {
                    Platform.runLater(this::loadFromGoogleDrive);
                }
            } catch (RuntimeException e) {
                Platform.runLater(() -> statusBarView.setStatus(
                        "Nie znaleziono credentials.json lub błąd konfiguracji: " + e.getMessage()));
            }
        });
    }

    public void loadFromGoogleDrive() {
        setBusy(true, "Łączenie z Google Drive (jeśli potrzeba, otworzy się przeglądarka)...");
        executor.submit(() -> {
            try {
                AccountProfile profile = driveGateway.fetchProfile(accountId);
                List<DriveItem> driveItems = driveGateway.fetchAllMetadata(accountId);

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
                        session = new DriveSession(accountId);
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

    public void logout() {
        setBusy(true, "Wylogowywanie...");
        executor.submit(() -> {
            try {
                authService.revokeLocalToken(accountId);
                Platform.runLater(() -> {
                    allItemsById.clear();
                    folderIds.clear();
                    inFlightMoves.clear();
                    clearClipboard();
                    session = new DriveSession(accountId);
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

    private void copyItem(ItemId itemId, ItemId targetFolderId, boolean alwaysAppendCopySuffix) {
        DriveItem source = allItemsById.get(itemId);
        if (!canInteract() || source == null || source.isNavigable() || source.trashed()) {
            return;
        }
        String copyName = DriveHierarchy.suggestCopyName(
                source.name(), targetFolderId, allItemsById, folderIds, alwaysAppendCopySuffix);
        String targetName = DriveHierarchy.folderDisplayName(targetFolderId, allItemsById);
        boolean isDuplicate = DriveHierarchy.effectiveParentId(source, folderIds).equals(targetFolderId);

        setBusy(true, (isDuplicate ? "Duplikowanie \"" : "Kopiowanie \"") + source.name() + "\"...");
        executor.submit(() -> {
            try {
                DriveItem copied = driveGateway.copy(accountId, itemId, targetFolderId, copyName);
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

    private void createFolder(String name) {
        ItemId parentId = session.getCurrentFolderId();
        setBusy(true, "Tworzenie folderu \"" + name + "\"...");
        executor.submit(() -> {
            try {
                DriveItem created = driveGateway.createFolder(accountId, parentId, name);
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
                DriveItem updated = driveGateway.rename(accountId, item.id(), newName);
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
                driveGateway.moveToTrash(accountId, item.id());
                Platform.runLater(() -> {
                    if (clipboard.contains(item.id())) {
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

    private DriveClipboard.Mode clearClipboard() {
        DriveClipboard.Mode previous = clipboard.clear();
        if (gridView != null) {
            gridView.setCutItemId(null);
        }
        return previous;
    }

    private void setBusy(boolean busy, String message) {
        this.isBusy = busy;
        statusBarView.setBusy(busy || !inFlightMoves.isEmpty(), message);
        topBarView.setBusy(busy);
        updateActionButtonsState();
    }
}
