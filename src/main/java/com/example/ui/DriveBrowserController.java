package com.example.ui;

import com.example.core.DriveFilterCriteria;
import com.example.core.DriveFilterCriteria.SearchScope;
import com.example.core.DriveHierarchy;
import com.example.core.DriveSection;
import com.example.core.DriveSession;
import com.example.core.FileDownloadService;
import com.example.core.FolderZipDownloadService;
import com.example.core.LocalUploadPlanner;
import com.example.core.LocalUploadPlanner.PlannedFile;
import com.example.core.LocalUploadPlanner.PlannedFolder;
import com.example.core.LocalUploadPlanner.UploadPlan;
import com.example.core.exception.ChecksumMismatchException;
import com.example.core.exception.DriveException;
import com.example.core.exception.WorkspaceExportException;
import com.example.core.port.DriveGateway;
import com.example.google.GoogleAuthService;
import com.example.model.AccountId;
import com.example.model.AccountProfile;
import com.example.model.ByteSize;
import com.example.model.CloudFile;
import com.example.model.DriveFolder;
import com.example.model.DriveItem;
import com.example.model.DriveItemDetails;
import com.example.model.GoogleWorkspaceDoc;
import com.example.model.ItemId;
import com.example.model.ItemLinks;
import com.example.model.MimeType;
import com.example.opener.ExternalAppLauncher;
import com.example.opener.LocalFileMaterializer;
import javafx.application.Platform;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.control.Label;
import javafx.scene.control.ProgressBar;
import javafx.scene.input.Clipboard;
import javafx.scene.input.ClipboardContent;
import javafx.scene.layout.HBox;
import javafx.scene.layout.StackPane;
import javafx.scene.paint.Color;
import javafx.stage.Window;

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
    private final LocalFileMaterializer fileMaterializer;
    private final FileDownloadService fileDownloadService;
    private final FolderZipDownloadService folderZipDownloadService;
    private final ExternalAppLauncher appLauncher;

    private DriveSession session;
    private DriveSession sharedSession;
    private Path lastUploadDirectory;
    private Path lastDownloadDirectory;
    private boolean isLoggedIn = false;
    private boolean isBusy = false;

    private TopBarView topBarView;
    private PathBarView pathBarView;
    private FilterToolbarView filterToolbarView;
    private DriveGridView gridView;
    private DriveListView listView;
    private StackPane contentHost;
    private StackPane dropOverlay;
    private Label dropOverlayLabel;
    private DriveItemsView activeView;
    private StatusBarView statusBarView;
    private ItemDetailsPanel detailsPanel;
    private ItemId detailsItemId;

    public DriveBrowserController(AccountId accountId, GoogleAuthService authService, DriveGateway driveGateway) {
        this.accountId = accountId;
        this.authService = authService;
        this.driveGateway = driveGateway;
        this.session = new DriveSession(accountId);
        this.sharedSession = new DriveSession(accountId);
        this.fileMaterializer = new LocalFileMaterializer(driveGateway, Path.of(".cache", "opened"));
        this.fileDownloadService = new FileDownloadService(driveGateway);
        this.folderZipDownloadService = new FolderZipDownloadService(driveGateway, this.fileDownloadService);
        this.appLauncher = new ExternalAppLauncher();
    }

    public void attachViews(
            TopBarView topBarView,
            PathBarView pathBarView,
            FilterToolbarView filterToolbarView,
            DriveGridView gridView,
            DriveListView listView,
            StackPane contentHost,
            StatusBarView statusBarView,
            ItemDetailsPanel detailsPanel) {
        this.topBarView = topBarView;
        this.pathBarView = pathBarView;
        this.filterToolbarView = filterToolbarView;
        this.gridView = gridView;
        this.listView = listView;
        this.contentHost = contentHost;
        this.activeView = gridView;
        this.statusBarView = statusBarView;
        this.detailsPanel = detailsPanel;

        dropOverlayLabel = new Label("");
        dropOverlayLabel.setStyle("-fx-font-size: 14px; -fx-font-weight: 700; -fx-text-fill: #1d4ed8;");
        HBox dropBadge = new HBox(10, LucideIcon.UPLOAD.create(20, Color.web("#2563eb"), 1.9), dropOverlayLabel);
        dropBadge.setAlignment(Pos.CENTER);
        dropBadge.setPadding(new Insets(14, 22, 14, 22));
        dropBadge.setMaxWidth(HBox.USE_PREF_SIZE);
        dropBadge.setMaxHeight(HBox.USE_PREF_SIZE);
        dropBadge.setStyle(
                "-fx-background-color: #ffffff; -fx-border-color: #93c5fd; -fx-border-width: 1.5; -fx-border-radius: 12; -fx-background-radius: 12; -fx-effect: dropshadow(gaussian, rgba(37,99,235,0.22), 16, 0, 0, 4);");

        dropOverlay = new StackPane(dropBadge);
        dropOverlay.setMouseTransparent(true);
        dropOverlay.setVisible(false);
        dropOverlay.setStyle(
                "-fx-background-color: rgba(37, 99, 235, 0.07); -fx-border-color: #2563eb; -fx-border-width: 2; -fx-border-style: dashed; -fx-border-radius: 10; -fx-background-radius: 10;");
        StackPane.setMargin(dropOverlay, new Insets(8));

        contentHost.getChildren().setAll(gridView.getRoot(), dropOverlay);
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

    public boolean isInTrash() {
        return session.getActiveSection() == DriveSection.TRASH;
    }

    public boolean isInStarred() {
        return session.getActiveSection() == DriveSection.STARRED;
    }

    public boolean isInSharedWithMe() {
        return session.getActiveSection() == DriveSection.SHARED_WITH_ME;
    }

    public boolean isInMyDrive() {
        return session.getActiveSection() == DriveSection.MYSECTION;
    }

    public boolean canAcceptExternalDrop() {
        return canInteract() && isInMyDrive();
    }

    public int getSharedItemCount() {
        return DriveHierarchy.countTopLevelShared(allItemsById);
    }

    public int getStarredItemCount() {
        return DriveHierarchy.countStarred(allItemsById.values());
    }

    public int getTrashItemCount() {
        return DriveHierarchy.countTopLevelTrashed(allItemsById);
    }

    public boolean hasTrashItems() {
        return getTrashItemCount() > 0;
    }

    public void switchSection(DriveSection section) {
        if (!isLoggedIn || section == null) {
            return;
        }
        if (session.getActiveSection() == section) {
            return;
        }
        session.switchSection(section);
        if (section == DriveSection.TRASH && !clipboard.isEmpty()) {
            clearClipboard();
        }
        filterToolbarView.resetFilters();
        filterToolbarView.setSection(section);
        topBarView.setActiveSection(section);
        refreshCurrentView();
        updateActionButtonsState();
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
        if (isInTrash()) {
            pathBarView.renderTrashHeader();
            return;
        }
        if (isInStarred()) {
            pathBarView.renderStarredHeader();
            return;
        }
        if (isInSharedWithMe()) {
            ItemId currentSharedId = sharedSession.getCurrentFolderId();
            pathBarView.renderSharedBreadcrumbs(
                    currentSharedId,
                    DriveHierarchy.buildFolderPath(currentSharedId, allItemsById),
                    sharedSession.canGoBack(),
                    sharedSession.canGoForward());
            return;
        }
        ItemId currentId = session.getCurrentFolderId();
        pathBarView.renderBreadcrumbs(
                currentId,
                DriveHierarchy.buildFolderPath(currentId, allItemsById),
                session.canGoBack(),
                session.canGoForward());
    }

    public void enterFolder(ItemId folderId) {
        if (isInTrash()) {
            return;
        }
        filterToolbarView.hideSuggestions();
        if (isInSharedWithMe()) {
            if (folderId.equals(sharedSession.getCurrentFolderId())) {
                return;
            }
            sharedSession.enterFolder(folderId);
            refreshCurrentView();
            return;
        }
        if (isInStarred()) {
            DriveItem target = allItemsById.get(folderId);
            DriveSection targetSection = (target != null && target.sharedWithMe())
                    ? DriveSection.SHARED_WITH_ME
                    : DriveSection.MYSECTION;
            session.switchSection(targetSection);
            filterToolbarView.resetFilters();
            filterToolbarView.setSection(targetSection);
            topBarView.setActiveSection(targetSection);
            if (targetSection == DriveSection.SHARED_WITH_ME) {
                sharedSession.enterFolder(folderId);
            } else {
                session.enterFolder(folderId);
            }
            refreshCurrentView();
            updateActionButtonsState();
            return;
        }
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

    public void openItem(DriveItem item) {
        if (!canInteract() || isInTrash() || item == null) {
            return;
        }
        if (item.isNavigable()) {
            enterFolder(item.id());
            return;
        }
        statusBarView.setStatus("Otwieranie \"" + item.name() + "\"...");
        Runnable task = new Runnable() {
            @Override
            public void run() {
                try {
                    Path localFile = fileMaterializer.materialize(accountId, item);
                    appLauncher.open(localFile);
                    Platform.runLater(new Runnable() {
                        @Override
                        public void run() {
                            statusBarView.setStatus("Otwarto \"" + item.name() + "\"");
                        }
                    });
                } catch (WorkspaceExportException | DriveException e) {
                    Platform.runLater(new Runnable() {
                        @Override
                        public void run() {
                            statusBarView.setStatus("Nie udało się otworzyć \"" + item.name() + "\": " + e.getMessage());
                        }
                    });
                }
            }
        };
        executor.submit(task);
    }

    public boolean navigateBack() {
        filterToolbarView.hideSuggestions();
        if (isInSharedWithMe()) {
            if (sharedSession.goBack()) {
                refreshCurrentView();
                return true;
            }
            return false;
        }
        if (!isInMyDrive()) {
            return false;
        }
        if (session.goBack()) {
            refreshCurrentView();
            return true;
        }
        return false;
    }

    public void navigateForward() {
        filterToolbarView.hideSuggestions();
        if (isInSharedWithMe()) {
            if (sharedSession.goForward()) {
                refreshCurrentView();
            }
            return;
        }
        if (!isInMyDrive()) {
            return;
        }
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
        if (isInSharedWithMe() && sharedSession.goBack()) {
            refreshCurrentView();
            return true;
        }
        if (!isInMyDrive()) {
            switchSection(DriveSection.MYSECTION);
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
        contentHost.getChildren().setAll(activeView.getRoot(), dropOverlay);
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
        if (isInTrash()) {
            return DriveFilterCriteria.suggestTrashItems(
                    allItemsById,
                    filterToolbarView.getSearchText(),
                    filterToolbarView.getTypeFilter(),
                    MAX_LIVE_SUGGESTIONS);
        }
        if (isInStarred()) {
            return DriveFilterCriteria.suggestStarredItems(
                    allItemsById.values(),
                    filterToolbarView.getSearchText(),
                    filterToolbarView.getTypeFilter(),
                    MAX_LIVE_SUGGESTIONS);
        }
        if (isInSharedWithMe()) {
            return DriveFilterCriteria.suggestSharedItems(
                    allItemsById,
                    filterToolbarView.getSearchText(),
                    filterToolbarView.getTypeFilter(),
                    MAX_LIVE_SUGGESTIONS);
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
        if (item.sharedWithMe() && parentId.equals(ItemId.root())) {
            return DriveHierarchy.SHARED_LABEL;
        }
        return DriveHierarchy.formatFolderPath(parentId, allItemsById);
    }

    public void handleSuggestionSelected(DriveItem item) {
        if (item == null || !isLoggedIn) {
            return;
        }
        filterToolbarView.resetFilters();
        if (isInTrash()) {
            refreshCurrentView();
            activeView.selectItemById(item.id());
            return;
        }
        if (isInStarred()) {
            if (item.isNavigable()) {
                enterFolder(item.id());
            } else {
                refreshCurrentView();
                activeView.selectItemById(item.id());
            }
            return;
        }
        if (isInSharedWithMe()) {
            if (item.isNavigable()) {
                sharedSession.enterFolder(item.id());
                refreshCurrentView();
            } else {
                ItemId parentId = DriveHierarchy.effectiveParentId(item, folderIds);
                if (!parentId.equals(sharedSession.getCurrentFolderId())) {
                    sharedSession.enterFolder(parentId);
                }
                refreshCurrentView();
                activeView.selectItemById(item.id());
            }
            return;
        }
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
        DriveSection section = session.getActiveSection();
        boolean selectedStarred = hasSelection && selected.starred();
        boolean selectedFolder = hasSelection && selected.isNavigable();
        boolean selectedExportableDoc = hasSelection
                && selected instanceof GoogleWorkspaceDoc doc
                && !doc.supportedExportFormats().isEmpty();
        boolean canDownload = section != DriveSection.TRASH && hasSelection && !selected.trashed()
                && (selected.isSupportingDownloads() || selectedFolder || selectedExportableDoc);
        boolean canDuplicate = section != DriveSection.TRASH && hasSelection && !selected.isNavigable()
                && !selected.trashed();
        pathBarView.updateActionButtonsState(
                isLoggedIn, section, hasSelection, selectedStarred, canDownload, selectedFolder,
                selectedExportableDoc, canDuplicate, hasTrashItems(), isBusy);
        if (detailsPanel != null && detailsPanel.isVisible()) {
            if (!isLoggedIn || selected == null) {
                detailsItemId = null;
                detailsPanel.showEmpty();
            } else if (!selected.id().equals(detailsItemId)) {
                loadItemDetailsIntoPanel(selected);
            }
        }
    }

    public void toggleDetailsPanel() {
        if (!isLoggedIn || detailsPanel == null) {
            return;
        }
        if (detailsPanel.isVisible()) {
            closeDetailsPanel();
        } else {
            showItemDetails(getSelectedItem());
        }
    }

    public void showItemDetails(DriveItem item) {
        if (!isLoggedIn || detailsPanel == null) {
            return;
        }
        detailsPanel.setVisible(true);
        pathBarView.setDetailsPanelOpen(true);
        if (item == null) {
            detailsItemId = null;
            detailsPanel.showEmpty();
            return;
        }
        loadItemDetailsIntoPanel(item);
    }

    public void closeDetailsPanel() {
        if (detailsPanel == null) {
            return;
        }
        detailsPanel.setVisible(false);
        detailsItemId = null;
        if (pathBarView != null) {
            pathBarView.setDetailsPanelOpen(false);
        }
    }

    private void loadItemDetailsIntoPanel(DriveItem item) {
        DriveItem current = allItemsById.getOrDefault(item.id(), item);
        detailsItemId = current.id();
        String parentPath = formatItemParentPath(current);
        String fullPath = (parentPath != null && !parentPath.isBlank())
                ? parentPath + " / " + current.name()
                : current.name();
        detailsPanel.showItemPreview(current, fullPath);

        ItemId requestedId = current.id();
        executor.submit(() -> {
            try {
                DriveItemDetails details = driveGateway.fetchItemDetails(accountId, requestedId);
                Platform.runLater(() -> {
                    if (detailsPanel != null && detailsPanel.isVisible() && requestedId.equals(detailsItemId)) {
                        detailsPanel.applyDetails(current, details);
                    }
                });
            } catch (RuntimeException e) {
                Platform.runLater(() -> {
                    if (detailsPanel != null && detailsPanel.isVisible() && requestedId.equals(detailsItemId)) {
                        detailsPanel.showDetailsError(current, e.getMessage());
                    }
                });
            }
        });
    }

    public boolean canMoveById(ItemId itemId, ItemId targetFolderId) {
        if (!canInteract() || isInTrash() || itemId == null || inFlightMoves.contains(itemId)) {
            return false;
        }
        DriveItem item = allItemsById.get(itemId);
        return DriveHierarchy.canMove(item, targetFolderId, allItemsById, folderIds);
    }

    public void promptMove(DriveItem item) {
        if (!canInteract() || isInTrash() || item == null) {
            return;
        }
        MoveItemDialog.show(item, allItemsById, folderIds)
                .ifPresent(targetFolderId -> moveItem(item.id(), targetFolderId));
    }

    public void promptCreateShortcut(DriveItem item) {
        if (!canInteract() || isInTrash() || item == null || item.trashed()) {
            return;
        }
        MoveItemDialog.showForShortcut(item, allItemsById, folderIds)
                .ifPresent(targetFolderId -> createShortcut(item, targetFolderId));
    }

    private void createShortcut(DriveItem targetItem, ItemId targetFolderId) {
        String targetName = DriveHierarchy.folderDisplayName(targetFolderId, allItemsById);
        setBusy(true, "Tworzenie skrótu \"" + targetItem.name() + "\" w \"" + targetName + "\"...");
        executor.submit(() -> {
            try {
                DriveItem shortcut = driveGateway.createShortcut(
                        accountId, targetItem.id(), targetFolderId, targetItem.name());
                Platform.runLater(() -> {
                    allItemsById.put(shortcut.id(), shortcut);
                    refreshCurrentView();
                    if (isInMyDrive() && targetFolderId.equals(session.getCurrentFolderId())) {
                        activeView.selectItemById(shortcut.id());
                    }
                    setBusy(false, "Utworzono skrót \"" + shortcut.name() + "\" w \"" + targetName + "\"");
                });
            } catch (RuntimeException e) {
                Platform.runLater(() -> setBusy(
                        false, "Błąd podczas tworzenia skrótu \"" + targetItem.name() + "\": " + e.getMessage()));
            }
        });
    }

    public void promptManagePermissions(DriveItem item) {
        if (!canInteract() || isInTrash() || item == null || item.trashed()) {
            return;
        }
        DriveItem current = allItemsById.getOrDefault(item.id(), item);
        Window owner = contentHost != null && contentHost.getScene() != null
                ? contentHost.getScene().getWindow()
                : null;
        SharePermissionsDialog.show(
                owner,
                accountId,
                current,
                driveGateway,
                executor,
                () -> copyItemLink(current));
        if (detailsPanel != null && detailsPanel.isVisible() && current.id().equals(detailsItemId)) {
            loadItemDetailsIntoPanel(current);
        }
    }

    public void copyItemLink(DriveItem item) {
        if (!canInteract() || item == null) {
            return;
        }
        DriveItem current = allItemsById.getOrDefault(item.id(), item);
        String cachedLink = current.webViewLink();
        if (cachedLink != null && !cachedLink.isBlank()) {
            putLinkInSystemClipboard(cachedLink);
            statusBarView.setStatus("Skopiowano link do schowka: \"" + current.name() + "\"");
            return;
        }
        statusBarView.setBusy(true, "Pobieranie linku dla \"" + current.name() + "\"...");
        executor.submit(() -> {
            try {
                ItemLinks links = driveGateway.fetchItemLinks(accountId, current.id());
                String resolved = links.hasWebViewLink()
                        ? links.webViewLink()
                        : fallbackWebViewLink(current);
                Platform.runLater(() -> {
                    putLinkInSystemClipboard(resolved);
                    statusBarView.setBusy(!inFlightMoves.isEmpty() || isBusy,
                            "Skopiowano link do schowka: \"" + current.name() + "\"");
                });
            } catch (RuntimeException e) {
                String fallback = fallbackWebViewLink(current);
                Platform.runLater(() -> {
                    putLinkInSystemClipboard(fallback);
                    statusBarView.setBusy(!inFlightMoves.isEmpty() || isBusy,
                            "Skopiowano link do schowka: \"" + current.name() + "\"");
                });
            }
        });
    }

    public void copyItemDownloadLink(DriveItem item) {
        if (!canInteract() || item == null) {
            return;
        }
        DriveItem current = allItemsById.getOrDefault(item.id(), item);
        String cachedLink = current.webContentLink();
        if (cachedLink != null && !cachedLink.isBlank()) {
            putLinkInSystemClipboard(cachedLink);
            statusBarView.setStatus("Skopiowano link do pobrania: \"" + current.name() + "\"");
            return;
        }
        statusBarView.setBusy(true, "Pobieranie linku do pobrania dla \"" + current.name() + "\"...");
        executor.submit(() -> {
            try {
                ItemLinks links = driveGateway.fetchItemLinks(accountId, current.id());
                Platform.runLater(() -> {
                    if (links.hasWebContentLink()) {
                        putLinkInSystemClipboard(links.webContentLink());
                        statusBarView.setBusy(!inFlightMoves.isEmpty() || isBusy,
                                "Skopiowano link do pobrania: \"" + current.name() + "\"");
                    } else {
                        statusBarView.setBusy(!inFlightMoves.isEmpty() || isBusy,
                                "Ten element nie udostępnia bezpośredniego linku do pobrania.");
                    }
                });
            } catch (RuntimeException e) {
                Platform.runLater(() -> statusBarView.setBusy(!inFlightMoves.isEmpty() || isBusy,
                        "Nie udało się pobrać linku do pobrania: " + e.getMessage()));
            }
        });
    }

    private static void putLinkInSystemClipboard(String url) {
        ClipboardContent content = new ClipboardContent();
        content.putString(url);
        content.putUrl(url);
        Clipboard.getSystemClipboard().setContent(content);
    }

    private static String fallbackWebViewLink(DriveItem item) {
        if (item.isNavigable()) {
            return "https://drive.google.com/drive/folders/" + item.id().value();
        }
        return "https://drive.google.com/file/d/" + item.id().value() + "/view";
    }

    public void copyItemToClipboard(DriveItem item) {
        if (!canInteract() || isInTrash() || item == null) {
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
        if (!canInteract() || isInTrash() || item == null) {
            return;
        }
        if (item.isNavigable()) {
            statusBarView.setStatus("Duplikowanie folderów nie jest obsługiwane.");
            return;
        }
        copyItem(item.id(), DriveHierarchy.effectiveParentId(item, folderIds), true);
    }

    public void cutItem(DriveItem item) {
        if (!canInteract() || isInTrash() || item == null) {
            return;
        }
        clipboard.cut(item.id());
        syncCutHighlight();
        statusBarView.setStatus(
                "Wycięto \"" + item.name() + "\" — przejdź do folderu docelowego i naciśnij Ctrl+V (Esc anuluje)");
    }

    public boolean canPasteIntoCurrentFolder() {
        DriveClipboard.Entry entry = clipboard.getEntry();
        if (entry == null || !canInteract() || !isInMyDrive()) {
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

    public void promptUploadFiles() {
        if (!canInteract() || !isInMyDrive()) {
            return;
        }
        Window owner = contentHost != null && contentHost.getScene() != null
                ? contentHost.getScene().getWindow()
                : null;
        List<Path> selected = DriveDialogs.showUploadFilesDialog(owner, lastUploadDirectory);
        if (selected.isEmpty()) {
            return;
        }
        Path parentDir = selected.getFirst().getParent();
        if (parentDir != null) {
            lastUploadDirectory = parentDir;
        }
        uploadPaths(selected);
    }

    public void promptUploadFolder() {
        if (!canInteract() || !isInMyDrive()) {
            return;
        }
        Window owner = contentHost != null && contentHost.getScene() != null
                ? contentHost.getScene().getWindow()
                : null;
        DriveDialogs.showUploadFolderDialog(owner, lastUploadDirectory).ifPresent(selected -> {
            Path parentDir = selected.getParent();
            if (parentDir != null) {
                lastUploadDirectory = parentDir;
            }
            uploadPaths(List.of(selected));
        });
    }

    public void promptDownload(DriveItem item) {
        if (!canInteract() || isInTrash() || item == null || item.trashed()) {
            return;
        }
        Window owner = contentHost != null && contentHost.getScene() != null
                ? contentHost.getScene().getWindow()
                : null;
        if (item instanceof CloudFile cloudFile) {
            DriveDialogs.showSaveFileDialog(owner, lastDownloadDirectory, cloudFile.name()).ifPresent(targetPath -> {
                Path parentDir = targetPath.getParent();
                if (parentDir != null) {
                    lastDownloadDirectory = parentDir;
                }
                downloadCloudFile(cloudFile, targetPath);
            });
            return;
        }
        if (item instanceof DriveFolder folder) {
            DriveDialogs.showSaveFileDialog(owner, lastDownloadDirectory, folder.name() + ".zip")
                    .ifPresent(targetZipPath -> {
                        Path parentDir = targetZipPath.getParent();
                        if (parentDir != null) {
                            lastDownloadDirectory = parentDir;
                        }
                        downloadFolderAsZip(folder, targetZipPath);
                    });
            return;
        }
        if (item instanceof GoogleWorkspaceDoc doc) {
            List<FileDownloadService.ExportOption> options = FileDownloadService.supportedExportOptions(doc);
            if (options.isEmpty()) {
                statusBarView.setStatus("Eksport nie jest obsługiwany dla tego typu dokumentu Google.");
                return;
            }
            DriveDialogs.showExportFormatDialog(doc, options)
                    .ifPresent(option -> promptExportWorkspaceDoc(doc, option.mimeType()));
            return;
        }
        statusBarView.setStatus("Pobieranie nie jest obsługiwane dla tego typu elementu.");
    }

    public void promptExportWorkspaceDoc(GoogleWorkspaceDoc doc, MimeType exportMimeType) {
        if (!canInteract() || isInTrash() || doc == null || doc.trashed() || exportMimeType == null) {
            return;
        }
        if (!doc.supportedExportFormats().contains(exportMimeType)) {
            statusBarView.setStatus("Wybrany format eksportu nie jest obsługiwany dla \"" + doc.name() + "\".");
            return;
        }
        FileDownloadService.ExportOption option = FileDownloadService.exportOptionFor(exportMimeType);
        String suggestedFileName = FileDownloadService.suggestedExportFileName(doc.name(), option);
        Window owner = contentHost != null && contentHost.getScene() != null
                ? contentHost.getScene().getWindow()
                : null;
        DriveDialogs.showSaveFileDialog(owner, lastDownloadDirectory, suggestedFileName)
                .ifPresent(targetPath -> {
                    Path parentDir = targetPath.getParent();
                    if (parentDir != null) {
                        lastDownloadDirectory = parentDir;
                    }
                    exportWorkspaceDoc(doc, option, targetPath);
                });
    }

    private void exportWorkspaceDoc(
            GoogleWorkspaceDoc doc,
            FileDownloadService.ExportOption option,
            Path targetPath) {
        String startMessage = "Eksportowanie \"" + doc.name() + "\" jako " + option.shortName() + "...";
        setBusy(true, startMessage);
        statusBarView.setUploadProgress(ProgressBar.INDETERMINATE_PROGRESS, startMessage);

        AtomicLong lastUpdateNanos = new AtomicLong(0L);

        executor.submit(() -> {
            try {
                FileDownloadService.ExportResult result = fileDownloadService.exportWorkspaceDoc(
                        accountId,
                        doc,
                        option.mimeType(),
                        targetPath,
                        (exportedBytes, totalBytes) -> {
                            if (exportedBytes <= 0) {
                                return;
                            }
                            long now = System.nanoTime();
                            if ((now - lastUpdateNanos.get()) < 50_000_000L) {
                                return;
                            }
                            lastUpdateNanos.set(now);
                            String msg = "Eksportowanie \"" + doc.name() + "\" jako " + option.shortName()
                                    + " (" + ByteSize.ofBytes(exportedBytes).formatted() + ")...";
                            Platform.runLater(() -> statusBarView.setUploadProgress(
                                    ProgressBar.INDETERMINATE_PROGRESS, msg));
                        });

                String sizeFormatted = ByteSize.ofBytes(result.bytesExported()).formatted();
                String summary = "Wyeksportowano \"" + doc.name() + "\" (" + result.format().shortName()
                        + ", " + sizeFormatted + ") → " + result.targetPath().getFileName();
                Platform.runLater(() -> {
                    statusBarView.hideUploadProgress();
                    setBusy(false, summary);
                });
            } catch (WorkspaceExportException | RuntimeException e) {
                Platform.runLater(() -> {
                    statusBarView.hideUploadProgress();
                    setBusy(false, "Błąd podczas eksportu \"" + doc.name() + "\": " + e.getMessage());
                });
            }
        });
    }

    private void downloadFolderAsZip(DriveFolder folder, Path targetZipPath) {
        Map<ItemId, DriveItem> itemsSnapshot = Map.copyOf(allItemsById);
        String startMessage = "Przygotowywanie archiwum ZIP dla folderu \"" + folder.name() + "\"...";
        setBusy(true, startMessage);
        statusBarView.setUploadProgress(ProgressBar.INDETERMINATE_PROGRESS, startMessage);

        AtomicInteger lastPercent = new AtomicInteger(-1);
        AtomicLong lastUpdateNanos = new AtomicLong(0L);

        executor.submit(() -> {
            try {
                FolderZipDownloadService.FolderZipResult result = folderZipDownloadService.downloadFolderAsZip(
                        accountId,
                        folder,
                        itemsSnapshot,
                        targetZipPath,
                        (completedFiles, totalFiles, currentFileName, downloadedBytes, totalKnownBytes) -> {
                            long now = System.nanoTime();
                            boolean enoughTimePassed = (now - lastUpdateNanos.get()) >= 50_000_000L;
                            double ratio;
                            if (totalKnownBytes > 0) {
                                ratio = Math.max(0.0, Math.min(1.0, (double) downloadedBytes / totalKnownBytes));
                            } else if (totalFiles > 0) {
                                ratio = Math.max(0.0, Math.min(1.0, (double) completedFiles / totalFiles));
                            } else {
                                ratio = ProgressBar.INDETERMINATE_PROGRESS;
                            }
                            int percent = ratio >= 0.0 ? (int) Math.round(ratio * 100.0) : -1;
                            boolean isFinal = totalFiles > 0 && completedFiles >= totalFiles;
                            boolean percentChanged = percent != lastPercent.get();
                            if (!isFinal && (!percentChanged || !enoughTimePassed)) {
                                return;
                            }
                            lastPercent.set(percent);
                            lastUpdateNanos.set(now);

                            int currentNumber = Math.min(completedFiles + 1, Math.max(1, totalFiles));
                            String msg;
                            if (totalFiles == 0) {
                                msg = "Pakowanie pustego folderu \"" + folder.name() + "\"...";
                            } else if (isFinal) {
                                msg = "Finalizowanie archiwum ZIP \"" + targetZipPath.getFileName() + "\"...";
                            } else {
                                msg = "Pobieranie i pakowanie (" + currentNumber + "/" + totalFiles + "): \""
                                        + currentFileName + "\"...";
                            }
                            Platform.runLater(() -> statusBarView.setUploadProgress(ratio, msg));
                        });

                String zipSize = ByteSize.ofBytes(result.zipSizeBytes()).formatted();
                String skippedNote = result.skippedItems().isEmpty()
                        ? ""
                        : ", pominięto: " + result.skippedItems().size();
                String summary;
                if (result.packedFiles() == 0) {
                    summary = "Pobrano folder \"" + folder.name() + "\" jako ZIP ("
                            + formatPolishCount(result.packedFolders(), "folder", "foldery", "folderów")
                            + ", " + zipSize + skippedNote + ") → " + result.targetZipPath().getFileName();
                } else {
                    summary = "Pobrano folder \"" + folder.name() + "\" jako ZIP ("
                            + formatPolishCount(result.packedFiles(), "plik", "pliki", "plików")
                            + ", " + zipSize + skippedNote + ") → " + result.targetZipPath().getFileName();
                }
                Platform.runLater(() -> {
                    statusBarView.hideUploadProgress();
                    setBusy(false, summary);
                });
            } catch (ChecksumMismatchException e) {
                Platform.runLater(() -> {
                    statusBarView.hideUploadProgress();
                    setBusy(false, "Błąd weryfikacji MD5 dla \"" + e.fileName() + "\" — archiwum ZIP nie zostało zapisane.");
                    DriveDialogs.showChecksumMismatchError(e.fileName(), e.expectedMd5(), e.actualMd5());
                });
            } catch (RuntimeException e) {
                Platform.runLater(() -> {
                    statusBarView.hideUploadProgress();
                    setBusy(false, "Błąd podczas pobierania folderu \"" + folder.name() + "\": " + e.getMessage());
                });
            }
        });
    }

    private void downloadCloudFile(CloudFile file, Path targetPath) {
        long knownTotalBytes = file.displaySize().isKnown() ? file.displaySize().bytes() : -1L;
        String totalFormatted = knownTotalBytes >= 0 ? ByteSize.ofBytes(knownTotalBytes).formatted() : null;
        String startMessage = knownTotalBytes >= 0
                ? "Pobieranie \"" + file.name() + "\" (0 B / " + totalFormatted + ")..."
                : "Pobieranie \"" + file.name() + "\"...";
        setBusy(true, startMessage);
        statusBarView.setUploadProgress(
                knownTotalBytes > 0 ? 0.0 : ProgressBar.INDETERMINATE_PROGRESS,
                startMessage);

        AtomicInteger lastPercent = new AtomicInteger(-1);
        AtomicLong lastUpdateNanos = new AtomicLong(0L);

        executor.submit(() -> {
            try {
                FileDownloadService.DownloadResult result = fileDownloadService.downloadBinaryFile(
                        accountId,
                        file,
                        targetPath,
                        (downloadedBytes, totalBytes) -> {
                            long now = System.nanoTime();
                            boolean enoughTimePassed = (now - lastUpdateNanos.get()) >= 50_000_000L;
                            if (totalBytes > 0) {
                                long clamped = Math.min(downloadedBytes, totalBytes);
                                double ratio = Math.max(0.0, Math.min(1.0, (double) clamped / totalBytes));
                                int percent = (int) Math.round(ratio * 100.0);
                                boolean isFinal = clamped >= totalBytes;
                                boolean percentChanged = percent != lastPercent.get();
                                if (!isFinal && (!percentChanged || !enoughTimePassed)) {
                                    return;
                                }
                                lastPercent.set(percent);
                                lastUpdateNanos.set(now);
                                String downloadedFormatted = ByteSize.ofBytes(clamped).formatted();
                                String totalFmt = ByteSize.ofBytes(totalBytes).formatted();
                                String msg = isFinal
                                        ? "Weryfikacja sumy MD5 dla \"" + file.name() + "\"..."
                                        : "Pobieranie \"" + file.name() + "\" (" + downloadedFormatted + " / " + totalFmt + ")...";
                                Platform.runLater(() -> statusBarView.setUploadProgress(ratio, msg));
                            } else {
                                if (!enoughTimePassed) {
                                    return;
                                }
                                lastUpdateNanos.set(now);
                                String msg = downloadedBytes > 0
                                        ? "Pobieranie \"" + file.name() + "\" (" + ByteSize.ofBytes(downloadedBytes).formatted() + ")..."
                                        : "Pobieranie \"" + file.name() + "\"...";
                                Platform.runLater(() -> statusBarView.setUploadProgress(ProgressBar.INDETERMINATE_PROGRESS, msg));
                            }
                        });

                String sizeFormatted = ByteSize.ofBytes(result.bytesDownloaded()).formatted();
                String verificationNote = result.isVerified()
                        ? "MD5 zweryfikowano"
                        : "brak sumy MD5 na serwerze";
                String summary = "Pobrano \"" + file.name() + "\" (" + sizeFormatted + ", "
                        + verificationNote + ") → " + result.targetPath().getFileName();
                Platform.runLater(() -> {
                    statusBarView.hideUploadProgress();
                    setBusy(false, summary);
                });
            } catch (ChecksumMismatchException e) {
                Platform.runLater(() -> {
                    statusBarView.hideUploadProgress();
                    setBusy(false, "Błąd weryfikacji MD5 dla \"" + file.name() + "\" — plik nie został zapisany.");
                    DriveDialogs.showChecksumMismatchError(file.name(), e.expectedMd5(), e.actualMd5());
                });
            } catch (RuntimeException e) {
                Platform.runLater(() -> {
                    statusBarView.hideUploadProgress();
                    setBusy(false, "Błąd podczas pobierania \"" + file.name() + "\": " + e.getMessage());
                });
            }
        });
    }

    public void promptCreateFolder() {
        if (!canInteract() || !isInMyDrive()) {
            return;
        }
        DriveDialogs.showCreateFolderDialog().ifPresent(this::createFolder);
    }

    public void toggleStarred(DriveItem item) {
        if (!canInteract() || isInTrash() || item == null || item.trashed()) {
            return;
        }
        DriveItem current = allItemsById.getOrDefault(item.id(), item);
        boolean newStarred = !current.starred();

        // Optimistic UI update with rollback on error.
        allItemsById.put(current.id(), DriveHierarchy.withStarred(current, newStarred));
        updateSectionBadges();
        refreshCurrentView();
        if (!isInStarred() || newStarred) {
            activeView.selectItemById(current.id());
        }
        updateActionButtonsState();
        statusBarView.setBusy(true, newStarred
                ? "Dodawanie gwiazdki do \"" + current.name() + "\"..."
                : "Usuwanie gwiazdki z \"" + current.name() + "\"...");

        executor.submit(() -> {
            try {
                DriveItem updated = driveGateway.setStarred(accountId, current.id(), newStarred);
                Platform.runLater(() -> {
                    allItemsById.put(updated.id(), updated);
                    updateSectionBadges();
                    refreshCurrentView();
                    if (!isInStarred() || updated.starred()) {
                        activeView.selectItemById(updated.id());
                    }
                    updateActionButtonsState();
                    String msg = updated.starred()
                            ? "Dodano gwiazdkę: " + updated.name()
                            : "Usunięto gwiazdkę: " + updated.name();
                    statusBarView.setBusy(!inFlightMoves.isEmpty() || isBusy, msg);
                });
            } catch (RuntimeException e) {
                Platform.runLater(() -> {
                    allItemsById.put(current.id(), current);
                    updateSectionBadges();
                    refreshCurrentView();
                    activeView.selectItemById(current.id());
                    updateActionButtonsState();
                    statusBarView.setBusy(
                            !inFlightMoves.isEmpty() || isBusy,
                            "Błąd podczas aktualizacji gwiazdki \"" + current.name() + "\": " + e.getMessage());
                });
            }
        });
    }

    public void changeFolderColor(DriveItem item, String folderColorRgb) {
        if (!canInteract() || isInTrash() || !(item instanceof DriveFolder original) || original.trashed()) {
            return;
        }
        DriveItem stored = allItemsById.getOrDefault(original.id(), original);
        DriveFolder current = (stored instanceof DriveFolder f) ? f : original;

        allItemsById.put(current.id(), DriveHierarchy.withFolderColor(current, folderColorRgb));
        refreshCurrentView();
        activeView.selectItemById(current.id());
        statusBarView.setBusy(true, "Zmienianie koloru folderu \"" + current.name() + "\"...");

        executor.submit(() -> {
            try {
                DriveItem updated = driveGateway.setFolderColor(accountId, current.id(), folderColorRgb);
                Platform.runLater(() -> {
                    allItemsById.put(updated.id(), updated);
                    refreshCurrentView();
                    activeView.selectItemById(updated.id());
                    statusBarView.setBusy(
                            !inFlightMoves.isEmpty() || isBusy,
                            "Zmieniono kolor folderu: " + updated.name());
                });
            } catch (RuntimeException e) {
                Platform.runLater(() -> {
                    allItemsById.put(current.id(), current);
                    refreshCurrentView();
                    activeView.selectItemById(current.id());
                    statusBarView.setBusy(
                            !inFlightMoves.isEmpty() || isBusy,
                            "Błąd podczas zmiany koloru folderu \"" + current.name() + "\": " + e.getMessage());
                });
            }
        });
    }

    public void promptRename(DriveItem item) {
        if (!canInteract() || isInTrash() || item == null) {
            return;
        }
        DriveDialogs.showRenameDialog(item).ifPresent(newName -> renameItem(item, newName));
    }

    public void promptEditDescription(DriveItem item) {
        if (!canInteract() || isInTrash() || item == null || item.trashed()) {
            return;
        }
        DriveItem current = allItemsById.getOrDefault(item.id(), item);
        DriveDialogs.showDescriptionDialog(current)
                .ifPresent(newDescription -> updateItemDescription(current, newDescription));
    }

    private void updateItemDescription(DriveItem current, String newDescription) {
        String normalized = newDescription == null ? "" : newDescription.trim();
        allItemsById.put(current.id(), DriveHierarchy.withDescription(current, normalized));
        refreshCurrentView();
        activeView.selectItemById(current.id());
        statusBarView.setBusy(true, "Zapisywanie opisu dla \"" + current.name() + "\"...");

        executor.submit(() -> {
            try {
                DriveItem updated = driveGateway.updateDescription(accountId, current.id(), normalized);
                Platform.runLater(() -> {
                    allItemsById.put(updated.id(), updated);
                    refreshCurrentView();
                    activeView.selectItemById(updated.id());
                    String msg = normalized.isEmpty()
                            ? "Usunięto opis: " + updated.name()
                            : "Zapisano opis: " + updated.name();
                    statusBarView.setBusy(!inFlightMoves.isEmpty() || isBusy, msg);
                });
            } catch (RuntimeException e) {
                Platform.runLater(() -> {
                    allItemsById.put(current.id(), current);
                    refreshCurrentView();
                    activeView.selectItemById(current.id());
                    statusBarView.setBusy(
                            !inFlightMoves.isEmpty() || isBusy,
                            "Błąd podczas zapisywania opisu \"" + current.name() + "\": " + e.getMessage());
                });
            }
        });
    }

    public void promptMoveToTrash(DriveItem item) {
        if (!canInteract() || isInTrash() || item == null) {
            return;
        }
        if (DriveDialogs.confirmMoveToTrash(item)) {
            moveItemToTrash(item);
        }
    }

    public void promptRestoreFromTrash(DriveItem item) {
        if (!canInteract() || item == null || !item.trashed()) {
            return;
        }
        restoreItemFromTrash(item);
    }

    public void promptDeletePermanently(DriveItem item) {
        if (!canInteract() || item == null) {
            return;
        }
        if (DriveDialogs.confirmDeletePermanently(item)) {
            deleteItemPermanently(item);
        }
    }

    public void promptEmptyTrash() {
        if (!canInteract()) {
            return;
        }
        int trashCount = getTrashItemCount();
        if (trashCount <= 0) {
            statusBarView.setStatus("Kosz jest już pusty.");
            return;
        }
        if (DriveDialogs.confirmEmptyTrash(trashCount)) {
            emptyTrash();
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
                        DriveSection currentSection = session.getActiveSection();
                        session = new DriveSession(accountId);
                        session.switchSection(currentSection);
                    }
                    if (!sharedSession.getCurrentFolderId().equals(ItemId.root())
                            && !folderIds.contains(sharedSession.getCurrentFolderId())) {
                        sharedSession = new DriveSession(accountId);
                    }
                    isLoggedIn = true;
                    filterToolbarView.setControlsDisabled(false);
                    filterToolbarView.setSection(session.getActiveSection());
                    topBarView.setActiveSection(session.getActiveSection());
                    updateSectionBadges();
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
                    filterToolbarView.setSection(DriveSection.MYSECTION);
                    filterToolbarView.setControlsDisabled(true);
                    session = new DriveSession(accountId);
                    sharedSession = new DriveSession(accountId);
                    isLoggedIn = false;
                    topBarView.setActiveSection(DriveSection.MYSECTION);
                    topBarView.setSharedCount(0);
                    topBarView.setStarredCount(0);
                    topBarView.setTrashCount(0);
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

    public void showCurrentFolderDropOverlay() {
        if (!canAcceptExternalDrop() || dropOverlay == null) {
            return;
        }
        String folderName = DriveHierarchy.folderDisplayName(session.getCurrentFolderId(), allItemsById);
        dropOverlayLabel.setText("Upuść pliki lub foldery, aby wysłać do: \"" + folderName + "\"");
        dropOverlay.setVisible(true);
    }

    public void hideExternalDropOverlay() {
        if (dropOverlay != null && dropOverlay.isVisible()) {
            dropOverlay.setVisible(false);
        }
    }

    public void uploadDroppedPathsToCurrentFolder(List<Path> paths) {
        hideExternalDropOverlay();
        uploadPaths(paths, session.getCurrentFolderId());
    }

    public void uploadPathsToFolder(List<Path> paths, ItemId targetFolderId) {
        hideExternalDropOverlay();
        uploadPaths(paths, targetFolderId);
    }

    private void uploadPaths(List<Path> selectedPaths) {
        uploadPaths(selectedPaths, session.getCurrentFolderId());
    }

    private void uploadPaths(List<Path> selectedPaths, ItemId targetParentId) {
        if (!canAcceptExternalDrop() || selectedPaths == null || selectedPaths.isEmpty() || targetParentId == null) {
            return;
        }
        boolean targetIsRoot = targetParentId.equals(ItemId.root());
        if (!targetIsRoot && !folderIds.contains(targetParentId)) {
            statusBarView.setStatus("Nie można wysłać plików do wybranego folderu.");
            return;
        }
        String targetFolderName = DriveHierarchy.folderDisplayName(targetParentId, allItemsById);
        boolean appendTargetSuffix = !targetParentId.equals(session.getCurrentFolderId());
        String scanMessage = "Skanowanie plików do wysłania...";
        setBusy(true, scanMessage);
        statusBarView.setUploadProgress(ProgressBar.INDETERMINATE_PROGRESS, scanMessage);

        executor.submit(() -> {
            UploadPlan plan = LocalUploadPlanner.plan(selectedPaths);
            if (plan.isEmpty()) {
                String message = plan.scanErrors().isEmpty()
                        ? "Brak plików ani folderów do wysłania."
                        : "Nie można wysłać zaznaczonych elementów: " + plan.scanErrors().getFirst();
                Platform.runLater(() -> {
                    statusBarView.hideUploadProgress();
                    setBusy(false, message);
                });
                return;
            }

            int totalFolders = plan.folders().size();
            int totalFiles = plan.files().size();
            int totalOps = plan.totalItems();
            long totalBytes = plan.totalBytes();
            boolean singleFileOnly = totalFiles == 1 && totalFolders == 0;
            String totalFormatted = ByteSize.ofBytes(totalBytes).formatted();

            Map<Path, ItemId> remoteFolderIds = new HashMap<>();
            Set<Path> failedFolderPaths = new HashSet<>();
            int createdFolders = 0;
            int uploadedFiles = 0;
            int failedItems = plan.scanErrors().size();
            String lastError = plan.scanErrors().isEmpty() ? null : plan.scanErrors().getLast();
            long completedBytes = 0L;
            int completedOps = 0;
            ItemId lastTopLevelItemId = null;
            DriveItem lastUploadedItem = null;

            AtomicInteger lastPercent = new AtomicInteger(-1);
            AtomicLong lastUpdateNanos = new AtomicLong(0L);

            // Phase 1: create folders top-down so every child resolves its remote parentId.
            for (int i = 0; i < totalFolders; i++) {
                PlannedFolder folder = plan.folders().get(i);
                if (folder.parentLocalPath() != null && failedFolderPaths.contains(folder.parentLocalPath())) {
                    failedFolderPaths.add(folder.localPath());
                    failedItems++;
                    completedOps++;
                    continue;
                }

                ItemId parentRemoteId = folder.parentLocalPath() == null
                        ? targetParentId
                        : remoteFolderIds.get(folder.parentLocalPath());
                double progress = totalBytes > 0
                        ? 0.0
                        : (double) completedOps / Math.max(1, totalOps);
                String folderMessage = "Tworzenie folderu (" + (i + 1) + "/" + totalFolders + "): \""
                        + folder.name() + "\"...";
                Platform.runLater(() -> statusBarView.setUploadProgress(progress, folderMessage));

                try {
                    DriveItem created = driveGateway.createFolder(accountId, parentRemoteId, folder.name());
                    remoteFolderIds.put(folder.localPath(), created.id());
                    createdFolders++;
                    if (folder.parentLocalPath() == null) {
                        lastTopLevelItemId = created.id();
                    }
                    Platform.runLater(() -> {
                        allItemsById.put(created.id(), created);
                        if (created.isNavigable() && !created.trashed()) {
                            folderIds.add(created.id());
                        }
                    });
                } catch (RuntimeException e) {
                    failedFolderPaths.add(folder.localPath());
                    failedItems++;
                    lastError = e.getMessage();
                }
                completedOps++;
            }

            // Phase 2: upload files with continuous byte progress across the entire batch.
            for (int i = 0; i < totalFiles; i++) {
                PlannedFile file = plan.files().get(i);
                if (file.parentLocalPath() != null && failedFolderPaths.contains(file.parentLocalPath())) {
                    failedItems++;
                    completedBytes += file.sizeBytes();
                    completedOps++;
                    continue;
                }

                ItemId parentRemoteId = file.parentLocalPath() == null
                        ? targetParentId
                        : remoteFolderIds.get(file.parentLocalPath());
                int fileNumber = i + 1;
                long baseBytes = completedBytes;
                int baseOps = completedOps;

                double fileStartProgress = totalBytes > 0
                        ? Math.max(0.0, Math.min(1.0, (double) baseBytes / totalBytes))
                        : (double) baseOps / Math.max(1, totalOps);
                String fileStartMessage = formatUploadProgressMessage(
                        singleFileOnly, fileNumber, totalFiles, file.name(), baseBytes, totalBytes, totalFormatted);
                Platform.runLater(() -> statusBarView.setUploadProgress(
                        totalBytes == 0 && singleFileOnly ? ProgressBar.INDETERMINATE_PROGRESS : fileStartProgress,
                        fileStartMessage));

                try {
                    DriveItem uploaded = driveGateway.uploadFile(
                            accountId,
                            parentRemoteId,
                            file.localPath(),
                            (uploadedBytes, fileTotalBytes) -> {
                                if (totalBytes <= 0) {
                                    return;
                                }
                                long safeUploaded = Math.min(uploadedBytes, file.sizeBytes());
                                long overallUploaded = Math.min(totalBytes, baseBytes + safeUploaded);
                                double ratio = Math.max(0.0, Math.min(1.0, (double) overallUploaded / totalBytes));
                                int percent = (int) Math.round(ratio * 100.0);
                                long now = System.nanoTime();
                                boolean isFinal = overallUploaded >= totalBytes;
                                boolean percentChanged = percent != lastPercent.get();
                                boolean enoughTimePassed = (now - lastUpdateNanos.get()) >= 50_000_000L;
                                if (!isFinal && (!percentChanged || !enoughTimePassed)) {
                                    return;
                                }
                                lastPercent.set(percent);
                                lastUpdateNanos.set(now);
                                String progressMessage = formatUploadProgressMessage(
                                        singleFileOnly, fileNumber, totalFiles, file.name(),
                                        overallUploaded, totalBytes, totalFormatted);
                                Platform.runLater(() -> statusBarView.setUploadProgress(ratio, progressMessage));
                            });
                    uploadedFiles++;
                    lastUploadedItem = uploaded;
                    if (file.parentLocalPath() == null) {
                        lastTopLevelItemId = uploaded.id();
                    }
                    Platform.runLater(() -> allItemsById.put(uploaded.id(), uploaded));
                } catch (RuntimeException e) {
                    failedItems++;
                    lastError = e.getMessage();
                }

                completedBytes += file.sizeBytes();
                completedOps++;
            }

            String summary = buildUploadSummary(
                    singleFileOnly, lastUploadedItem, createdFolders, uploadedFiles,
                    failedItems, lastError, totalFormatted, appendTargetSuffix ? targetFolderName : null);
            ItemId selectId = !appendTargetSuffix ? lastTopLevelItemId : null;
            Platform.runLater(() -> {
                refreshCurrentView();
                if (selectId != null) {
                    activeView.selectItemById(selectId);
                }
                statusBarView.hideUploadProgress();
                setBusy(false, summary);
            });
        });
    }

    private static String formatUploadProgressMessage(
            boolean singleFileOnly,
            int fileNumber,
            int totalFiles,
            String fileName,
            long overallUploaded,
            long totalBytes,
            String totalFormatted) {
        if (totalBytes <= 0) {
            return singleFileOnly
                    ? "Wysyłanie \"" + fileName + "\" (" + totalFormatted + ")..."
                    : "Wysyłanie (" + fileNumber + "/" + totalFiles + ") \"" + fileName + "\"...";
        }
        String uploadedFormatted = ByteSize.ofBytes(Math.min(overallUploaded, totalBytes)).formatted();
        if (singleFileOnly) {
            return "Wysyłanie \"" + fileName + "\" (" + uploadedFormatted + " / " + totalFormatted + ")...";
        }
        return "Wysyłanie (" + fileNumber + "/" + totalFiles + ") \"" + fileName + "\" ("
                + uploadedFormatted + " / " + totalFormatted + ")...";
    }

    private static String buildUploadSummary(
            boolean singleFileOnly,
            DriveItem lastUploadedItem,
            int createdFolders,
            int uploadedFiles,
            int failedItems,
            String lastError,
            String totalFormatted,
            String targetFolderName) {
        String targetSuffix = (targetFolderName != null && !targetFolderName.isBlank())
                ? " → \"" + targetFolderName + "\""
                : "";
        if (createdFolders == 0 && uploadedFiles == 0) {
            return "Błąd podczas wysyłania" + (lastError != null ? ": " + lastError : ".");
        }
        if (failedItems == 0) {
            if (singleFileOnly && lastUploadedItem != null) {
                return "Wysłano plik: \"" + lastUploadedItem.name() + "\" (" + totalFormatted + ")" + targetSuffix;
            }
            if (createdFolders == 0) {
                return "Wysłano " + formatPolishCount(uploadedFiles, "plik", "pliki", "plików")
                        + " (" + totalFormatted + ")" + targetSuffix;
            }
            if (uploadedFiles == 0) {
                return "Utworzono " + formatPolishCount(createdFolders, "folder", "foldery", "folderów")
                        + targetSuffix;
            }
            return "Wysłano " + formatPolishCount(uploadedFiles, "plik", "pliki", "plików")
                    + " i " + formatPolishCount(createdFolders, "folder", "foldery", "folderów")
                    + " (" + totalFormatted + ")" + targetSuffix;
        }
        StringBuilder sb = new StringBuilder("Zakończono z błędami: ");
        if (uploadedFiles > 0) {
            sb.append("wysłano ").append(formatPolishCount(uploadedFiles, "plik", "pliki", "plików"));
        }
        if (createdFolders > 0) {
            if (uploadedFiles > 0) {
                sb.append(", ");
            }
            sb.append("utworzono ").append(formatPolishCount(createdFolders, "folder", "foldery", "folderów"));
        }
        sb.append(targetSuffix);
        sb.append(" (niepowodzenia: ").append(failedItems).append(")");
        if (lastError != null && !lastError.isBlank()) {
            sb.append(" — ").append(lastError);
        }
        return sb.toString();
    }

    private static String formatPolishCount(int count, String singular, String few, String many) {
        int abs = Math.abs(count);
        int mod10 = abs % 10;
        int mod100 = abs % 100;
        String noun;
        if (abs == 1) {
            noun = singular;
        } else if (mod10 >= 2 && mod10 <= 4 && (mod100 < 12 || mod100 > 14)) {
            noun = few;
        } else {
            noun = many;
        }
        return count + " " + noun;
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
                    Set<ItemId> affectedIds = new HashSet<>();
                    affectedIds.add(item.id());
                    if (item.isNavigable()) {
                        affectedIds.addAll(DriveHierarchy.collectDescendantIds(item.id(), allItemsById.values()));
                    }
                    for (ItemId id : affectedIds) {
                        if (clipboard.contains(id)) {
                            clearClipboard();
                        }
                        DriveItem existing = allItemsById.get(id);
                        if (existing != null) {
                            allItemsById.put(id, DriveHierarchy.withTrashed(existing, true));
                        }
                        folderIds.remove(id);
                    }
                    if (affectedIds.contains(session.getCurrentFolderId())) {
                        session = new DriveSession(accountId);
                    }
                    updateSectionBadges();
                    refreshCurrentView();
                    setBusy(false, "Przeniesiono do kosza: " + item.name());
                });
            } catch (RuntimeException e) {
                Platform.runLater(() -> setBusy(false, "Błąd podczas przenoszenia do kosza: " + e.getMessage()));
            }
        });
    }

    private void restoreItemFromTrash(DriveItem item) {
        setBusy(true, "Przywracanie \"" + item.name() + "\" z kosza...");
        executor.submit(() -> {
            try {
                DriveItem restored = driveGateway.restoreFromTrash(accountId, item.id());
                Platform.runLater(() -> {
                    allItemsById.put(restored.id(), restored);
                    if (restored.isNavigable() && !restored.trashed()) {
                        folderIds.add(restored.id());
                        Set<ItemId> descendantIds = DriveHierarchy.collectDescendantIds(
                                restored.id(), allItemsById.values());
                        for (ItemId descId : descendantIds) {
                            DriveItem desc = allItemsById.get(descId);
                            if (desc != null && desc.trashed()) {
                                DriveItem restoredDesc = DriveHierarchy.withTrashed(desc, false);
                                allItemsById.put(descId, restoredDesc);
                                if (restoredDesc.isNavigable()) {
                                    folderIds.add(descId);
                                }
                            }
                        }
                    }
                    updateSectionBadges();
                    refreshCurrentView();
                    setBusy(false, "Przywrócono z kosza: " + restored.name());
                });
            } catch (RuntimeException e) {
                Platform.runLater(() -> setBusy(false, "Błąd podczas przywracania z kosza: " + e.getMessage()));
            }
        });
    }

    private void deleteItemPermanently(DriveItem item) {
        setBusy(true, "Trwałe usuwanie \"" + item.name() + "\"...");
        executor.submit(() -> {
            try {
                driveGateway.deletePermanently(accountId, item.id());
                Platform.runLater(() -> {
                    Set<ItemId> removedIds = new HashSet<>();
                    removedIds.add(item.id());
                    if (item.isNavigable()) {
                        removedIds.addAll(DriveHierarchy.collectDescendantIds(item.id(), allItemsById.values()));
                    }
                    for (ItemId id : removedIds) {
                        if (clipboard.contains(id)) {
                            clearClipboard();
                        }
                        allItemsById.remove(id);
                        folderIds.remove(id);
                    }
                    if (!isInTrash() && removedIds.contains(session.getCurrentFolderId())) {
                        session = new DriveSession(accountId);
                    }
                    updateSectionBadges();
                    refreshCurrentView();
                    setBusy(false, "Trwale usunięto: " + item.name());
                });
            } catch (RuntimeException e) {
                Platform.runLater(() -> setBusy(false, "Błąd podczas trwałego usuwania: " + e.getMessage()));
            }
        });
    }

    private void emptyTrash() {
        setBusy(true, "Opróżnianie kosza...");
        executor.submit(() -> {
            try {
                driveGateway.emptyTrash(accountId);
                Platform.runLater(() -> {
                    List<ItemId> trashedIds = allItemsById.values().stream()
                            .filter(DriveItem::trashed)
                            .map(DriveItem::id)
                            .toList();
                    for (ItemId id : trashedIds) {
                        if (clipboard.contains(id)) {
                            clearClipboard();
                        }
                        allItemsById.remove(id);
                        folderIds.remove(id);
                    }
                    updateSectionBadges();
                    refreshCurrentView();
                    setBusy(false, "Opróżniono kosz.");
                });
            } catch (RuntimeException e) {
                Platform.runLater(() -> setBusy(false, "Błąd podczas opróżniania kosza: " + e.getMessage()));
            }
        });
    }

    private void updateSectionBadges() {
        if (topBarView != null) {
            topBarView.setSharedCount(getSharedItemCount());
            topBarView.setStarredCount(getStarredItemCount());
            topBarView.setTrashCount(getTrashItemCount());
        }
    }

    private void refreshCurrentView() {
        DriveSection section = session.getActiveSection();
        boolean inTrash = section == DriveSection.TRASH;
        boolean inStarred = section == DriveSection.STARRED;
        boolean inShared = section == DriveSection.SHARED_WITH_ME;
        List<DriveItem> visible = switch (section) {
            case TRASH -> DriveFilterCriteria.filterAndSortTrash(
                    allItemsById,
                    filterToolbarView.getSearchText(),
                    filterToolbarView.getTypeFilter(),
                    filterToolbarView.getSortField(),
                    filterToolbarView.getSortDirection());
            case STARRED -> DriveFilterCriteria.filterAndSortStarred(
                    allItemsById.values(),
                    filterToolbarView.getSearchText(),
                    filterToolbarView.getTypeFilter(),
                    filterToolbarView.getSortField(),
                    filterToolbarView.getSortDirection());
            case SHARED_WITH_ME -> DriveFilterCriteria.filterAndSortShared(
                    allItemsById,
                    sharedSession.getCurrentFolderId(),
                    folderIds,
                    filterToolbarView.getSearchText(),
                    filterToolbarView.getTypeFilter(),
                    filterToolbarView.getSortField(),
                    filterToolbarView.getSortDirection());
            case MYSECTION -> DriveFilterCriteria.filterAndSort(
                    allItemsById.values(),
                    session.getCurrentFolderId(),
                    folderIds,
                    filterToolbarView.getSearchText(),
                    filterToolbarView.getSearchScope(),
                    filterToolbarView.getTypeFilter(),
                    filterToolbarView.getSortField(),
                    filterToolbarView.getSortDirection());
        };

        boolean globalMode = section == DriveSection.MYSECTION
                && filterToolbarView.getSearchScope() == SearchScope.GLOBAL;
        boolean sharedSearchAtRoot = inShared
                && sharedSession.getCurrentFolderId().equals(ItemId.root())
                && !filterToolbarView.getSearchText().isBlank();
        Function<DriveItem, String> locationProvider = (globalMode || inTrash || inStarred || sharedSearchAtRoot)
                ? this::formatItemParentPath
                : item -> null;
        String emptyMessage;
        if (!isLoggedIn) {
            emptyMessage = "Zaloguj się przez Google, aby wyświetlić pliki z Dysku.";
        } else if (filterToolbarView.isAnyFilterActive()) {
            emptyMessage = switch (section) {
                case TRASH -> "Brak elementów w koszu spełniających kryteria wyszukiwania lub filtrowania.";
                case STARRED -> "Brak oznaczonych gwiazdką elementów spełniających kryteria wyszukiwania lub filtrowania.";
                case SHARED_WITH_ME -> "Brak udostępnionych elementów spełniających kryteria wyszukiwania lub filtrowania.";
                case MYSECTION -> "Brak elementów spełniających kryteria wyszukiwania lub filtrowania.";
            };
        } else {
            emptyMessage = switch (section) {
                case TRASH -> "Kosz jest pusty.";
                case STARRED -> "Brak elementów oznaczonych gwiazdką.";
                case SHARED_WITH_ME -> sharedSession.getCurrentFolderId().equals(ItemId.root())
                        ? "Brak elementów udostępnionych dla Ciebie."
                        : "Ten udostępniony folder jest pusty.";
                case MYSECTION -> "Ten folder jest pusty.";
            };
        }

        renderBreadcrumbs();
        activeView.render(visible, isLoggedIn, emptyMessage, locationProvider);

        if (isLoggedIn && !isBusy && inFlightMoves.isEmpty()) {
            String status = switch (section) {
                case TRASH -> filterToolbarView.isAnyFilterActive()
                        ? "Znaleziono w koszu: " + visible.size()
                        : "Elementów w koszu: " + visible.size();
                case STARRED -> filterToolbarView.isAnyFilterActive()
                        ? "Znaleziono w oznaczonych gwiazdką: " + visible.size()
                        : "Oznaczonych gwiazdką: " + visible.size();
                case SHARED_WITH_ME -> filterToolbarView.isAnyFilterActive()
                        ? "Znaleziono w udostępnionych: " + visible.size()
                        : "Udostępnionych elementów: " + visible.size();
                case MYSECTION -> filterToolbarView.isAnyFilterActive()
                        ? "Znaleziono elementów: " + visible.size() + (globalMode ? " (cały dysk)" : " (ten folder)")
                        : "Elementów w tym folderze: " + visible.size();
            };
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
