package com.example.ui;

import com.example.core.DriveFilterCriteria;
import com.example.core.DriveFilterCriteria.SearchScope;
import com.example.core.DriveHierarchy;
import com.example.core.DriveSession;
import com.example.core.port.DriveGateway;
import com.example.google.GoogleAuthService;
import com.example.model.AccountId;
import com.example.model.AccountProfile;
import com.example.model.ByteSize;
import com.example.model.DriveItem;
import com.example.model.ItemId;
import javafx.application.Platform;
import javafx.scene.control.ProgressBar;
import javafx.scene.layout.StackPane;
import javafx.stage.Window;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.Function;

//Coordinates Drive state, navigation, search/filter/sort, view switching, clipboard, dialogs, and background gateway operations

public final class DriveBrowserController {
    private static final int MAX_LIVE_SUGGESTIONS = 8;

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
    private Path lastUploadDirectory;
    private boolean isLoggedIn = false;
    private boolean isBusy = false;

    private TopBarView topBarView;
    private PathBarView pathBarView;
    private FilterToolbarView filterToolbarView;
    private DriveGridView gridView;
    private DriveListView listView;
    private StackPane contentHost;
    private DriveItemsView activeView;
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
            FilterToolbarView filterToolbarView,
            DriveGridView gridView,
            DriveListView listView,
            StackPane contentHost,
            StatusBarView statusBarView) {
        this.topBarView = topBarView;
        this.pathBarView = pathBarView;
        this.filterToolbarView = filterToolbarView;
        this.gridView = gridView;
        this.listView = listView;
        this.contentHost = contentHost;
        this.activeView = gridView;
        this.statusBarView = statusBarView;

        contentHost.getChildren().setAll(gridView.getRoot());
        filterToolbarView.setControlsDisabled(true);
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

    public DriveItemsView getActiveView() {
        return activeView;
    }

    public DriveItem getSelectedItem() {
        return activeView != null ? activeView.getSelectedItem() : null;
    }

    public void focusSearch() {
        if (filterToolbarView != null && isLoggedIn) {
            filterToolbarView.focusSearch();
        }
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
        filterToolbarView.hideSuggestions();
        if (folderId.equals(session.getCurrentFolderId())) {
            if (filterToolbarView.getSearchScope() == SearchScope.GLOBAL) {
                filterToolbarView.resetFilters();
                refreshCurrentView();
            }
            return;
        }
        session.enterFolder(folderId);
        if (filterToolbarView.getSearchScope() == SearchScope.GLOBAL) {
            filterToolbarView.resetFilters();
        }
        refreshCurrentView();
    }

    public boolean navigateBack() {
        filterToolbarView.hideSuggestions();
        if (session.goBack()) {
            refreshCurrentView();
            return true;
        }
        return false;
    }

    public void navigateForward() {
        filterToolbarView.hideSuggestions();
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
        if (filterToolbarView.isAnyFilterActive()) {
            filterToolbarView.resetFilters();
            refreshCurrentView();
            return true;
        }
        return navigateBack();
    }

    public void switchViewMode(FilterToolbarView.ViewMode mode) {
        DriveItemsView target = (mode == FilterToolbarView.ViewMode.LIST) ? listView : gridView;
        if (target == activeView) {
            return;
        }
        DriveItem selected = activeView.getSelectedItem();
        activeView = target;
        contentHost.getChildren().setAll(activeView.getRoot());
        activeView.setCutItemId(clipboard.getCutItemId());
        refreshCurrentView();
        if (selected != null) {
            activeView.selectItemById(selected.id());
        }
    }

    public List<DriveItem> getLiveSuggestions() {
        if (!isLoggedIn) {
            return List.of();
        }
        return DriveFilterCriteria.suggestItems(
                allItemsById.values(),
                session.getCurrentFolderId(),
                folderIds,
                filterToolbarView.getSearchText(),
                filterToolbarView.getSearchScope(),
                filterToolbarView.getTypeFilter(),
                MAX_LIVE_SUGGESTIONS);
    }

    public String formatItemParentPath(DriveItem item) {
        if (item == null) {
            return "";
        }
        ItemId parentId = DriveHierarchy.effectiveParentId(item, folderIds);
        return DriveHierarchy.formatFolderPath(parentId, allItemsById);
    }

    public void handleSuggestionSelected(DriveItem item) {
        if (item == null || !isLoggedIn) {
            return;
        }
        filterToolbarView.resetFilters();
        if (item.isNavigable()) {
            session.enterFolder(item.id());
            refreshCurrentView();
        } else {
            ItemId parentId = DriveHierarchy.effectiveParentId(item, folderIds);
            if (!parentId.equals(session.getCurrentFolderId())) {
                session.enterFolder(parentId);
            }
            refreshCurrentView();
            activeView.selectItemById(item.id());
        }
    }

    public void onFilterCriteriaChanged() {
        if (isLoggedIn) {
            refreshCurrentView();
        }
    }

    public void updateActionButtonsState() {
        DriveItem selected = isLoggedIn ? getSelectedItem() : null;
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
        syncCutHighlight();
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
        copyItem(item.id(), DriveHierarchy.effectiveParentId(item, folderIds), true);
    }

    public void cutItem(DriveItem item) {
        if (!canInteract() || item == null) {
            return;
        }
        clipboard.cut(item.id());
        syncCutHighlight();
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
            activeView.selectItemById(itemId);
        }
        statusBarView.setBusy(true, "Przenoszenie \"" + original.name() + "\" do \"" + targetName + "\"...");

        executor.submit(() -> {
            try {
                DriveItem updated = driveGateway.move(accountId, itemId, previousParentId, targetFolderId);
                Platform.runLater(() -> {
                    inFlightMoves.remove(itemId);
                    allItemsById.put(updated.id(), updated);
                    refreshCurrentView();
                    activeView.selectItemById(updated.id());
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

    public void promptUploadFile() {
        if (!canInteract()) {
            return;
        }
        Window owner = contentHost != null && contentHost.getScene() != null
                ? contentHost.getScene().getWindow()
                : null;
        DriveDialogs.showUploadFileDialog(owner, lastUploadDirectory).ifPresent(selected -> {
            Path parentDir = selected.getParent();
            if (parentDir != null) {
                lastUploadDirectory = parentDir;
            }
            uploadFile(selected);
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
                    filterToolbarView.setControlsDisabled(false);
                    refreshCurrentView();
                    String userText = profile.displayName().isBlank() ? profile.email()
                            : profile.displayName() + " (" + profile.email() + ")";
                    topBarView.setAccountText(userText);
                    topBarView.updateQuota(profile);
                    topBarView.setAuthenticated(true);
                    updateActionButtonsState();
                    setBusy(false,
                            "Załadowano " + driveItems.size() + " elementów (widocznych: "
                                    + activeView.getItemCount() + ")");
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
                    filterToolbarView.resetFilters();
                    filterToolbarView.setControlsDisabled(true);
                    session = new DriveSession(accountId);
                    isLoggedIn = false;
                    renderBreadcrumbs();
                    activeView.render(
                            List.of(),
                            false,
                            "Zaloguj się przez Google, aby wyświetlić pliki z Dysku.",
                            item -> null);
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
                    activeView.selectItemById(copied.id());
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

    private void uploadFile(Path localFile) {
        if (!canInteract() || localFile == null) {
            return;
        }
        String fileName = localFile.getFileName().toString();
        long totalBytes;
        try {
            totalBytes = Files.size(localFile);
        } catch (IOException e) {
            statusBarView.setStatus("Nie można odczytać pliku \"" + fileName + "\": " + e.getMessage());
            return;
        }

        ItemId parentId = session.getCurrentFolderId();
        String totalFormatted = ByteSize.ofBytes(totalBytes).formatted();
        double initialProgress = totalBytes == 0 ? ProgressBar.INDETERMINATE_PROGRESS : 0.0;
        String initialMessage = totalBytes == 0
                ? "Wysyłanie \"" + fileName + "\" (" + totalFormatted + ")..."
                : "Wysyłanie \"" + fileName + "\" (0 B / " + totalFormatted + ")...";

        setBusy(true, initialMessage);
        statusBarView.setUploadProgress(initialProgress, initialMessage);

        AtomicInteger lastPercent = new AtomicInteger(-1);
        AtomicLong lastUpdateNanos = new AtomicLong(0L);

        executor.submit(() -> {
            try {
                DriveItem uploaded = driveGateway.uploadFile(accountId, parentId, localFile, (uploadedBytes, total) -> {
                    if (total <= 0) {
                        return;
                    }
                    double ratio = Math.max(0.0, Math.min(1.0, (double) uploadedBytes / total));
                    int percent = (int) Math.round(ratio * 100.0);
                    long now = System.nanoTime();
                    boolean isFinal = uploadedBytes >= total;
                    boolean percentChanged = percent != lastPercent.get();
                    boolean enoughTimePassed = (now - lastUpdateNanos.get()) >= 50_000_000L;
                    if (!isFinal && (!percentChanged || !enoughTimePassed)) {
                        return;
                    }
                    lastPercent.set(percent);
                    lastUpdateNanos.set(now);
                    String uploadedFormatted = ByteSize.ofBytes(Math.min(uploadedBytes, total)).formatted();
                    String progressMessage = "Wysyłanie \"" + fileName + "\" (" + uploadedFormatted + " / " + totalFormatted + ")...";
                    Platform.runLater(() -> statusBarView.setUploadProgress(ratio, progressMessage));
                });
                Platform.runLater(() -> {
                    allItemsById.put(uploaded.id(), uploaded);
                    refreshCurrentView();
                    activeView.selectItemById(uploaded.id());
                    statusBarView.hideUploadProgress();
                    setBusy(false, "Wysłano plik: \"" + uploaded.name() + "\" (" + totalFormatted + ")");
                });
            } catch (RuntimeException e) {
                Platform.runLater(() -> {
                    statusBarView.hideUploadProgress();
                    setBusy(false, "Błąd podczas wysyłania pliku \"" + fileName + "\": " + e.getMessage());
                });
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
                    activeView.selectItemById(created.id());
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
                    activeView.selectItemById(updated.id());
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
        List<DriveItem> visible = DriveFilterCriteria.filterAndSort(
                allItemsById.values(),
                session.getCurrentFolderId(),
                folderIds,
                filterToolbarView.getSearchText(),
                filterToolbarView.getSearchScope(),
                filterToolbarView.getTypeFilter(),
                filterToolbarView.getSortField(),
                filterToolbarView.getSortDirection());

        boolean globalMode = filterToolbarView.getSearchScope() == SearchScope.GLOBAL;
        Function<DriveItem, String> locationProvider = globalMode ? this::formatItemParentPath : item -> null;
        String emptyMessage = !isLoggedIn
                ? "Zaloguj się przez Google, aby wyświetlić pliki z Dysku."
                : (filterToolbarView.isAnyFilterActive()
                        ? "Brak elementów spełniających kryteria wyszukiwania lub filtrowania."
                        : "Ten folder jest pusty.");

        renderBreadcrumbs();
        activeView.render(visible, isLoggedIn, emptyMessage, locationProvider);

        if (isLoggedIn && inFlightMoves.isEmpty()) {
            String status = filterToolbarView.isAnyFilterActive()
                    ? "Znaleziono elementów: " + visible.size() + (globalMode ? " (cały dysk)" : " (ten folder)")
                    : "Elementów w tym folderze: " + visible.size();
            statusBarView.setStatus(status);
        }
    }

    private DriveClipboard.Mode clearClipboard() {
        DriveClipboard.Mode previous = clipboard.clear();
        syncCutHighlight();
        return previous;
    }

    private void syncCutHighlight() {
        ItemId cutId = clipboard.getCutItemId();
        if (gridView != null) {
            gridView.setCutItemId(cutId);
        }
        if (listView != null) {
            listView.setCutItemId(cutId);
        }
    }

    private void setBusy(boolean busy, String message) {
        this.isBusy = busy;
        statusBarView.setBusy(busy || !inFlightMoves.isEmpty(), message);
        topBarView.setBusy(busy);
        updateActionButtonsState();
    }
}
