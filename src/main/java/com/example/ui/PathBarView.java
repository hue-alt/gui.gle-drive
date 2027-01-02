package com.example.ui;

import com.example.core.DriveHierarchy;
import com.example.core.DriveSection;
import com.example.model.DriveItem;
import com.example.model.ItemId;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.MenuButton;
import javafx.scene.control.MenuItem;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.Tooltip;
import javafx.scene.input.Dragboard;
import javafx.scene.input.TransferMode;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.paint.Color;

import java.nio.file.Path;
import java.util.List;
import java.util.function.BiConsumer;
import java.util.function.BiPredicate;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;

public final class PathBarView {
    private final HBox root;
    private final Button backButton;
    private final Button forwardButton;
    private final HBox breadcrumbBox;
    private final MenuButton uploadMenuButton;
    private final Button newFolderButton;
    private final Button downloadButton;
    private final Button starButton;
    private final Button duplicateButton;
    private final Button moveButton;
    private final Button renameButton;
    private final Button detailsButton;
    private final Button trashButton;
    private final Button restoreButton;
    private final Button deletePermanentlyButton;
    private final Button emptyTrashButton;
    private final Consumer<ItemId> onEnterFolder;
    private final BiPredicate<ItemId, ItemId> canDropItemToFolder;
    private final BiConsumer<ItemId, ItemId> onDropItemToFolder;
    private final BooleanSupplier canUploadExternal;
    private final BiConsumer<List<Path>, ItemId> onUploadFilesToFolder;
    private final Runnable onExternalDragOverFolder;

    public PathBarView(
            Runnable onBack,
            Runnable onForward,
            Consumer<ItemId> onEnterFolder,
            Runnable onUploadFiles,
            Runnable onUploadFolder,
            Runnable onNewFolder,
            Runnable onDownload,
            Runnable onToggleStarred,
            Runnable onDuplicate,
            Runnable onMove,
            Runnable onRename,
            Runnable onToggleDetails,
            Runnable onMoveToTrash,
            Runnable onRestoreFromTrash,
            Runnable onDeletePermanently,
            Runnable onEmptyTrash,
            BiPredicate<ItemId, ItemId> canDropItemToFolder,
            BiConsumer<ItemId, ItemId> onDropItemToFolder,
            BooleanSupplier canUploadExternal,
            BiConsumer<List<Path>, ItemId> onUploadFilesToFolder,
            Runnable onExternalDragOverFolder) {
        this.onEnterFolder = onEnterFolder;
        this.canDropItemToFolder = canDropItemToFolder;
        this.onDropItemToFolder = onDropItemToFolder;
        this.canUploadExternal = canUploadExternal;
        this.onUploadFilesToFolder = onUploadFilesToFolder;
        this.onExternalDragOverFolder = onExternalDragOverFolder;

        backButton = new Button("", LucideIcon.ARROW_LEFT.create(15, Color.web("#334155"), 1.6));
        backButton.setTooltip(new Tooltip("Wstecz"));
        backButton.setDisable(true);
        backButton.setStyle(
                "-fx-background-color: transparent; -fx-cursor: hand; -fx-padding: 5 7 5 7; -fx-background-radius: 6;");
        backButton.setOnAction(e -> onBack.run());

        forwardButton = new Button("", LucideIcon.ARROW_RIGHT.create(15, Color.web("#334155"), 1.6));
        forwardButton.setTooltip(new Tooltip("Dalej"));
        forwardButton.setDisable(true);
        forwardButton.setStyle(
                "-fx-background-color: transparent; -fx-cursor: hand; -fx-padding: 5 7 5 7; -fx-background-radius: 6;");
        forwardButton.setOnAction(e -> onForward.run());

        breadcrumbBox = new HBox(4);
        breadcrumbBox.setAlignment(Pos.CENTER_LEFT);
        HBox.setHgrow(breadcrumbBox, Priority.ALWAYS);

        ScrollPane pathScroll = new ScrollPane(breadcrumbBox);
        pathScroll.setFitToHeight(true);
        pathScroll.setVbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
        pathScroll.setHbarPolicy(ScrollPane.ScrollBarPolicy.AS_NEEDED);
        pathScroll.setStyle("-fx-background-color: transparent; -fx-background: transparent; -fx-padding: 0;");
        HBox.setHgrow(pathScroll, Priority.ALWAYS);

        uploadMenuButton = new MenuButton("", LucideIcon.UPLOAD.create(15, Color.WHITE, 1.8));
        uploadMenuButton.getStyleClass().add("upload-menu-button");
        uploadMenuButton.setFocusTraversable(false);
        uploadMenuButton.setTooltip(new Tooltip("Wyślij pliki (Ctrl+U) lub cały folder (Ctrl+Shift+U)"));

        MenuItem uploadFilesMenuItem = new MenuItem(
                "Wyślij pliki... (Ctrl+U)",
                LucideIcon.UPLOAD.create(14, Color.web("#2563eb"), 1.7));
        uploadFilesMenuItem.setOnAction(e -> onUploadFiles.run());

        MenuItem uploadFolderMenuItem = new MenuItem(
                "Wyślij folder... (Ctrl+Shift+U)",
                LucideIcon.FOLDER_PLUS.create(14, Color.web("#2563eb"), 1.7));
        uploadFolderMenuItem.setOnAction(e -> onUploadFolder.run());

        uploadMenuButton.getItems().addAll(uploadFilesMenuItem, uploadFolderMenuItem);

        newFolderButton = new Button("", LucideIcon.FOLDER_PLUS.create(15, Color.web("#2563eb"), 1.7));
        newFolderButton.setTooltip(new Tooltip("Utwórz nowy folder w bieżącym katalogu"));
        UiStyles.styleModernButton(
                newFolderButton,
                "-fx-background-color: #ffffff; -fx-border-color: #cbd5e1; -fx-border-width: 1; -fx-padding: 6 8 6 8; -fx-background-radius: 7; -fx-border-radius: 7; -fx-cursor: hand;",
                "-fx-background-color: #eff6ff; -fx-border-color: #93c5fd; -fx-border-width: 1; -fx-padding: 6 8 6 8; -fx-background-radius: 7; -fx-border-radius: 7; -fx-cursor: hand;");
        newFolderButton.setOnAction(e -> onNewFolder.run());

        downloadButton = new Button("", LucideIcon.DOWNLOAD.create(15, Color.web("#2563eb"), 1.7));
        downloadButton.setTooltip(new Tooltip("Pobierz zaznaczony plik na dysk (Ctrl+Shift+D)"));
        UiStyles.styleModernButton(
                downloadButton,
                "-fx-background-color: #ffffff; -fx-border-color: #cbd5e1; -fx-border-width: 1; -fx-padding: 6 8 6 8; -fx-background-radius: 7; -fx-border-radius: 7; -fx-cursor: hand;",
                "-fx-background-color: #eff6ff; -fx-border-color: #93c5fd; -fx-border-width: 1; -fx-padding: 6 8 6 8; -fx-background-radius: 7; -fx-border-radius: 7; -fx-cursor: hand;");
        downloadButton.setOnAction(e -> onDownload.run());

        starButton = new Button("", LucideIcon.STAR.create(15, Color.web("#334155"), 1.7));
        starButton.setTooltip(new Tooltip("Dodaj lub usuń gwiazdkę (Ctrl+S)"));
        UiStyles.styleModernButton(
                starButton,
                "-fx-background-color: #ffffff; -fx-border-color: #cbd5e1; -fx-border-width: 1; -fx-padding: 6 8 6 8; -fx-background-radius: 7; -fx-border-radius: 7; -fx-cursor: hand;",
                "-fx-background-color: #fffbeb; -fx-border-color: #fcd34d; -fx-border-width: 1; -fx-padding: 6 8 6 8; -fx-background-radius: 7; -fx-border-radius: 7; -fx-cursor: hand;");
        starButton.setOnAction(e -> onToggleStarred.run());

        moveButton = new Button("", LucideIcon.FOLDER_INPUT.create(15, Color.web("#334155"), 1.7));
        moveButton.setTooltip(new Tooltip("Przenieś zaznaczony element do innego folderu (Ctrl+M)"));
        UiStyles.styleModernButton(
                moveButton,
                "-fx-background-color: #ffffff; -fx-border-color: #cbd5e1; -fx-border-width: 1; -fx-padding: 6 8 6 8; -fx-background-radius: 7; -fx-border-radius: 7; -fx-cursor: hand;",
                "-fx-background-color: #eff6ff; -fx-border-color: #93c5fd; -fx-border-width: 1; -fx-padding: 6 8 6 8; -fx-background-radius: 7; -fx-border-radius: 7; -fx-cursor: hand;");
        moveButton.setOnAction(e -> onMove.run());

        duplicateButton = new Button("", LucideIcon.COPY.create(15, Color.web("#334155"), 1.7));
        duplicateButton.setTooltip(new Tooltip("Utwórz kopię zaznaczonego pliku w bieżącym folderze (Ctrl+D)"));
        UiStyles.styleModernButton(
                duplicateButton,
                "-fx-background-color: #ffffff; -fx-border-color: #cbd5e1; -fx-border-width: 1; -fx-padding: 6 8 6 8; -fx-background-radius: 7; -fx-border-radius: 7; -fx-cursor: hand;",
                "-fx-background-color: #eff6ff; -fx-border-color: #93c5fd; -fx-border-width: 1; -fx-padding: 6 8 6 8; -fx-background-radius: 7; -fx-border-radius: 7; -fx-cursor: hand;");
        duplicateButton.setOnAction(e -> onDuplicate.run());

        renameButton = new Button("", LucideIcon.PENCIL.create(15, Color.web("#334155"), 1.7));
        renameButton.setTooltip(new Tooltip("Zmień nazwę zaznaczonego elementu"));
        UiStyles.styleModernButton(
                renameButton,
                "-fx-background-color: #ffffff; -fx-border-color: #cbd5e1; -fx-border-width: 1; -fx-padding: 6 8 6 8; -fx-background-radius: 7; -fx-border-radius: 7; -fx-cursor: hand;",
                "-fx-background-color: #f1f5f9; -fx-border-color: #94a3b8; -fx-border-width: 1; -fx-padding: 6 8 6 8; -fx-background-radius: 7; -fx-border-radius: 7; -fx-cursor: hand;");
        renameButton.setOnAction(e -> onRename.run());

        detailsButton = new Button("", LucideIcon.INFO.create(15, Color.web("#334155"), 1.7));
        detailsButton.setTooltip(new Tooltip("Pokaż lub ukryj panel szczegółów"));
        UiStyles.styleModernButton(
                detailsButton,
                "-fx-background-color: #ffffff; -fx-border-color: #cbd5e1; -fx-border-width: 1; -fx-padding: 6 8 6 8; -fx-background-radius: 7; -fx-border-radius: 7; -fx-cursor: hand;",
                "-fx-background-color: #eff6ff; -fx-border-color: #93c5fd; -fx-border-width: 1; -fx-padding: 6 8 6 8; -fx-background-radius: 7; -fx-border-radius: 7; -fx-cursor: hand;");
        detailsButton.setOnAction(e -> onToggleDetails.run());

        trashButton = new Button("", LucideIcon.TRASH_2.create(15, Color.web("#dc2626"), 1.7));
        trashButton.setTooltip(new Tooltip("Przenieś zaznaczony element do kosza"));
        UiStyles.styleModernButton(
                trashButton,
                "-fx-background-color: #ffffff; -fx-border-color: #fecaca; -fx-border-width: 1; -fx-padding: 6 8 6 8; -fx-background-radius: 7; -fx-border-radius: 7; -fx-cursor: hand;",
                "-fx-background-color: #fef2f2; -fx-border-color: #f87171; -fx-border-width: 1; -fx-padding: 6 8 6 8; -fx-background-radius: 7; -fx-border-radius: 7; -fx-cursor: hand;");
        trashButton.setOnAction(e -> onMoveToTrash.run());

        restoreButton = new Button("Przywróć", LucideIcon.ROTATE_CCW.create(14, Color.web("#2563eb"), 1.7));
        restoreButton.setGraphicTextGap(6);
        restoreButton.setTooltip(new Tooltip("Przywróć zaznaczony element z kosza"));
        UiStyles.styleModernButton(
                restoreButton,
                "-fx-background-color: #ffffff; -fx-text-fill: #1d4ed8; -fx-border-color: #93c5fd; -fx-border-width: 1; -fx-font-size: 12.5px; -fx-font-weight: 600; -fx-padding: 5 10 5 10; -fx-background-radius: 7; -fx-border-radius: 7; -fx-cursor: hand;",
                "-fx-background-color: #eff6ff; -fx-text-fill: #1d4ed8; -fx-border-color: #2563eb; -fx-border-width: 1; -fx-font-size: 12.5px; -fx-font-weight: 600; -fx-padding: 5 10 5 10; -fx-background-radius: 7; -fx-border-radius: 7; -fx-cursor: hand;");
        restoreButton.setOnAction(e -> onRestoreFromTrash.run());

        deletePermanentlyButton = new Button("Usuń trwale", LucideIcon.TRASH_2.create(14, Color.web("#dc2626"), 1.7));
        deletePermanentlyButton.setGraphicTextGap(6);
        deletePermanentlyButton.setTooltip(new Tooltip("Trwale usuń zaznaczony element (Delete)"));
        UiStyles.styleModernButton(
                deletePermanentlyButton,
                "-fx-background-color: #ffffff; -fx-text-fill: #dc2626; -fx-border-color: #fecaca; -fx-border-width: 1; -fx-font-size: 12.5px; -fx-font-weight: 600; -fx-padding: 5 10 5 10; -fx-background-radius: 7; -fx-border-radius: 7; -fx-cursor: hand;",
                "-fx-background-color: #fef2f2; -fx-text-fill: #b91c1c; -fx-border-color: #f87171; -fx-border-width: 1; -fx-font-size: 12.5px; -fx-font-weight: 600; -fx-padding: 5 10 5 10; -fx-background-radius: 7; -fx-border-radius: 7; -fx-cursor: hand;");
        deletePermanentlyButton.setOnAction(e -> onDeletePermanently.run());

        emptyTrashButton = new Button("Opróżnij kosz", LucideIcon.TRASH_2.create(14, Color.WHITE, 1.7));
        emptyTrashButton.setGraphicTextGap(6);
        emptyTrashButton.setTooltip(new Tooltip("Trwale usuń wszystkie elementy z kosza"));
        UiStyles.styleModernButton(
                emptyTrashButton,
                "-fx-background-color: #dc2626; -fx-text-fill: #ffffff; -fx-font-size: 12.5px; -fx-font-weight: 600; -fx-padding: 6 11 6 11; -fx-background-radius: 7; -fx-cursor: hand;",
                "-fx-background-color: #b91c1c; -fx-text-fill: #ffffff; -fx-font-size: 12.5px; -fx-font-weight: 600; -fx-padding: 6 11 6 11; -fx-background-radius: 7; -fx-cursor: hand;");
        emptyTrashButton.setOnAction(e -> onEmptyTrash.run());

        setNodeVisible(restoreButton, false);
        setNodeVisible(deletePermanentlyButton, false);
        setNodeVisible(emptyTrashButton, false);

        HBox actionsBar = new HBox(
                6,
                uploadMenuButton, newFolderButton, downloadButton, starButton, duplicateButton, moveButton, renameButton, trashButton,
                restoreButton, deletePermanentlyButton, emptyTrashButton, detailsButton);
        actionsBar.setAlignment(Pos.CENTER_RIGHT);
        actionsBar.setMinWidth(Region.USE_PREF_SIZE);

        root = new HBox(6, backButton, forwardButton, pathScroll, actionsBar);
        root.setAlignment(Pos.CENTER_LEFT);
        root.setPadding(new Insets(6, 16, 8, 16));
        root.setStyle(
                "-fx-border-color: transparent transparent #e2e8f0 transparent; -fx-border-width: 0 0 1 0; -fx-background-color: #f8fafc;");
    }

    public HBox getRoot() {
        return root;
    }

    public void renderBreadcrumbs(ItemId currentId, List<DriveItem> path, boolean canGoBack, boolean canGoForward) {
        breadcrumbBox.getChildren().clear();
        boolean atRoot = currentId.equals(ItemId.root());

        Button rootButton = createBreadcrumbButton(
                DriveHierarchy.ROOT_LABEL,
                LucideIcon.HOME.create(14, Color.web("#475569"), 1.6),
                ItemId.root(),
                atRoot);
        rootButton.setOnAction(e -> onEnterFolder.accept(ItemId.root()));
        breadcrumbBox.getChildren().add(rootButton);

        for (int i = 0; i < path.size(); i++) {
            DriveItem folder = path.get(i);
            boolean isCurrent = (i == path.size() - 1);

            breadcrumbBox.getChildren().add(LucideIcon.CHEVRON_RIGHT.create(14, Color.web("#94a3b8"), 1.6));

            Button crumb = createBreadcrumbButton(folder.name(), null, folder.id(), isCurrent);
            if (!isCurrent) {
                ItemId targetId = folder.id();
                crumb.setOnAction(e -> onEnterFolder.accept(targetId));
            }
            breadcrumbBox.getChildren().add(crumb);
        }

        backButton.setDisable(!canGoBack);
        forwardButton.setDisable(!canGoForward);
    }

    public void renderSharedBreadcrumbs(
            ItemId currentSharedFolderId,
            List<DriveItem> path,
            boolean canGoBack,
            boolean canGoForward) {
        breadcrumbBox.getChildren().clear();
        boolean atRoot = currentSharedFolderId == null || currentSharedFolderId.equals(ItemId.root());

        Button rootButton = createPlainBreadcrumbButton(
                DriveHierarchy.SHARED_LABEL,
                LucideIcon.USERS.create(14, Color.web("#4f46e5"), 1.7),
                atRoot);
        rootButton.setOnAction(e -> onEnterFolder.accept(ItemId.root()));
        breadcrumbBox.getChildren().add(rootButton);

        for (int i = 0; i < path.size(); i++) {
            DriveItem folder = path.get(i);
            boolean isCurrent = (i == path.size() - 1);

            breadcrumbBox.getChildren().add(LucideIcon.CHEVRON_RIGHT.create(14, Color.web("#94a3b8"), 1.6));

            Button crumb = createPlainBreadcrumbButton(folder.name(), null, isCurrent);
            if (!isCurrent) {
                ItemId targetId = folder.id();
                crumb.setOnAction(e -> onEnterFolder.accept(targetId));
            }
            breadcrumbBox.getChildren().add(crumb);
        }

        backButton.setDisable(!canGoBack);
        forwardButton.setDisable(!canGoForward);
    }

    private Button createPlainBreadcrumbButton(String label, Node graphic, boolean isCurrent) {
        Button button = graphic != null ? new Button(label, graphic) : new Button(label);
        button.setGraphicTextGap(6);
        button.setFocusTraversable(false);
        if (isCurrent) {
            button.setStyle(
                    "-fx-background-color: transparent; -fx-text-fill: #0f172a; -fx-font-weight: 700; -fx-font-size: 13px; -fx-padding: 4 8 4 8;");
        } else {
            String baseStyle = "-fx-background-color: transparent; -fx-text-fill: #475569; -fx-font-weight: 500; -fx-font-size: 13px; -fx-padding: 4 8 4 8; -fx-background-radius: 6; -fx-cursor: hand;";
            String hoverStyle = "-fx-background-color: #e2e8f0; -fx-text-fill: #0f172a; -fx-font-weight: 500; -fx-font-size: 13px; -fx-padding: 4 8 4 8; -fx-background-radius: 6; -fx-cursor: hand;";
            button.setStyle(baseStyle);
            button.setOnMouseEntered(e -> button.setStyle(hoverStyle));
            button.setOnMouseExited(e -> button.setStyle(baseStyle));
        }
        return button;
    }

    public void renderStarredHeader() {
        breadcrumbBox.getChildren().clear();
        Node icon = LucideIcon.STAR.createFilled(15, Color.web("#f59e0b"), Color.web("#d97706"), 1.7);
        Label title = new Label(DriveHierarchy.STARRED_LABEL);
        title.setStyle("-fx-text-fill: #0f172a; -fx-font-weight: 700; -fx-font-size: 13px; -fx-padding: 4 4 4 2;");
        HBox header = new HBox(6, icon, title);
        header.setAlignment(Pos.CENTER_LEFT);
        breadcrumbBox.getChildren().add(header);

        backButton.setDisable(true);
        forwardButton.setDisable(true);
    }

    public void renderTrashHeader() {
        breadcrumbBox.getChildren().clear();
        Node icon = LucideIcon.TRASH_2.create(15, Color.web("#dc2626"), 1.7);
        Label title = new Label(DriveHierarchy.TRASH_LABEL);
        title.setStyle("-fx-text-fill: #0f172a; -fx-font-weight: 700; -fx-font-size: 13px; -fx-padding: 4 4 4 2;");
        HBox header = new HBox(6, icon, title);
        header.setAlignment(Pos.CENTER_LEFT);
        breadcrumbBox.getChildren().add(header);

        backButton.setDisable(true);
        forwardButton.setDisable(true);
    }

    public void updateActionButtonsState(
            boolean isLoggedIn,
            DriveSection section,
            boolean hasSelection,
            boolean selectedStarred,
            boolean canDownload,
            boolean selectedFolder,
            boolean selectedWorkspaceDoc,
            boolean canDuplicate,
            boolean hasTrashItems,
            boolean isBusy) {
        boolean inMyDrive = section == DriveSection.MYSECTION;
        boolean inTrash = section == DriveSection.TRASH;

        setNodeVisible(uploadMenuButton, inMyDrive);
        setNodeVisible(newFolderButton, inMyDrive);
        setNodeVisible(downloadButton, !inTrash);
        setNodeVisible(starButton, !inTrash);
        setNodeVisible(duplicateButton, !inTrash);
        setNodeVisible(moveButton, !inTrash);
        setNodeVisible(renameButton, !inTrash);
        setNodeVisible(trashButton, !inTrash);

        setNodeVisible(restoreButton, inTrash);
        setNodeVisible(deletePermanentlyButton, inTrash);
        setNodeVisible(emptyTrashButton, inTrash);

        uploadMenuButton.setDisable(!isLoggedIn || !inMyDrive || isBusy);
        newFolderButton.setDisable(!isLoggedIn || !inMyDrive || isBusy);
        downloadButton.setDisable(!canDownload || inTrash || isBusy);
        String downloadTooltip;
        if (selectedFolder) {
            downloadTooltip = "Pobierz zaznaczony folder jako ZIP (Ctrl+Shift+D)";
        } else if (selectedWorkspaceDoc) {
            downloadTooltip = "Eksportuj dokument Google... (Ctrl+Shift+D)";
        } else {
            downloadTooltip = "Pobierz zaznaczony plik na dysk (Ctrl+Shift+D)";
        }
        downloadButton.setTooltip(new Tooltip(downloadTooltip));
        starButton.setDisable(!hasSelection || inTrash || isBusy);
        starButton.setGraphic(hasSelection && selectedStarred
                ? LucideIcon.STAR.createFilled(15, Color.web("#f59e0b"), Color.web("#d97706"), 1.7)
                : LucideIcon.STAR.create(15, Color.web("#334155"), 1.7));
        starButton.setTooltip(new Tooltip(hasSelection && selectedStarred
                ? "Usuń gwiazdkę z zaznaczonego elementu (Ctrl+S)"
                : "Dodaj gwiazdkę do zaznaczonego elementu (Ctrl+S)"));

        duplicateButton.setDisable(!canDuplicate || inTrash || isBusy);
        moveButton.setDisable(!hasSelection || inTrash || isBusy);
        renameButton.setDisable(!hasSelection || inTrash || isBusy);
        trashButton.setDisable(!hasSelection || inTrash || isBusy);

        restoreButton.setDisable(!isLoggedIn || !inTrash || !hasSelection || isBusy);
        deletePermanentlyButton.setDisable(!isLoggedIn || !inTrash || !hasSelection || isBusy);
        emptyTrashButton.setDisable(!isLoggedIn || !inTrash || !hasTrashItems || isBusy);
        detailsButton.setDisable(!isLoggedIn);
    }

    public void setDetailsPanelOpen(boolean open) {
        detailsButton.setGraphic(LucideIcon.INFO.create(
                15, Color.web(open ? "#1d4ed8" : "#334155"), open ? 2.0 : 1.7));
        UiStyles.styleModernButton(
                detailsButton,
                open
                        ? "-fx-background-color: #eff6ff; -fx-border-color: #93c5fd; -fx-border-width: 1; -fx-padding: 6 8 6 8; -fx-background-radius: 7; -fx-border-radius: 7; -fx-cursor: hand;"
                        : "-fx-background-color: #ffffff; -fx-border-color: #cbd5e1; -fx-border-width: 1; -fx-padding: 6 8 6 8; -fx-background-radius: 7; -fx-border-radius: 7; -fx-cursor: hand;",
                "-fx-background-color: #dbeafe; -fx-border-color: #60a5fa; -fx-border-width: 1; -fx-padding: 6 8 6 8; -fx-background-radius: 7; -fx-border-radius: 7; -fx-cursor: hand;");
    }

    private static void setNodeVisible(Node node, boolean visible) {
        node.setVisible(visible);
        node.setManaged(visible);
    }

    private Button createBreadcrumbButton(String label, Node graphic, ItemId folderId, boolean isCurrent) {
        Button button = graphic != null ? new Button(label, graphic) : new Button(label);
        button.setGraphicTextGap(6);
        button.setFocusTraversable(false);
        String baseStyle;
        if (isCurrent) {
            baseStyle = "-fx-background-color: transparent; -fx-text-fill: #0f172a; -fx-font-weight: 700; -fx-font-size: 13px; -fx-padding: 4 8 4 8;";
            button.setStyle(baseStyle);
            button.setDisable(false);
        } else {
            baseStyle = "-fx-background-color: transparent; -fx-text-fill: #475569; -fx-font-weight: 500; -fx-font-size: 13px; -fx-padding: 4 8 4 8; -fx-background-radius: 6; -fx-cursor: hand;";
            String hoverStyle = "-fx-background-color: #e2e8f0; -fx-text-fill: #0f172a; -fx-font-weight: 500; -fx-font-size: 13px; -fx-padding: 4 8 4 8; -fx-background-radius: 6; -fx-cursor: hand;";
            button.setStyle(baseStyle);
            button.setOnMouseEntered(e -> button.setStyle(hoverStyle));
            button.setOnMouseExited(e -> button.setStyle(baseStyle));
        }
        installDropTarget(button, folderId, baseStyle);
        return button;
    }

    private void installDropTarget(Button button, ItemId targetFolderId, String baseStyle) {
        button.setOnDragOver(e -> {
            Dragboard db = e.getDragboard();
            if (db.hasContent(UiStyles.DRAG_ITEM_FORMAT)) {
                ItemId draggedId = new ItemId(String.valueOf(db.getContent(UiStyles.DRAG_ITEM_FORMAT)));
                if (canDropItemToFolder.test(draggedId, targetFolderId)) {
                    e.acceptTransferModes(TransferMode.MOVE);
                    button.setStyle(UiStyles.BREADCRUMB_DROP_TARGET_STYLE);
                }
                e.consume();
            } else if (UiStyles.hasExternalFiles(db) && canUploadExternal.getAsBoolean()) {
                onExternalDragOverFolder.run();
                e.acceptTransferModes(TransferMode.COPY);
                button.setStyle(UiStyles.BREADCRUMB_DROP_TARGET_STYLE);
                e.consume();
            }
        });
        button.setOnDragExited(e -> {
            button.setStyle(baseStyle);
            e.consume();
        });
        button.setOnDragDropped(e -> {
            Dragboard db = e.getDragboard();
            boolean success = false;
            if (db.hasContent(UiStyles.DRAG_ITEM_FORMAT)) {
                ItemId draggedId = new ItemId(String.valueOf(db.getContent(UiStyles.DRAG_ITEM_FORMAT)));
                if (canDropItemToFolder.test(draggedId, targetFolderId)) {
                    onDropItemToFolder.accept(draggedId, targetFolderId);
                    success = true;
                }
                button.setStyle(baseStyle);
                e.setDropCompleted(success);
                e.consume();
            } else if (UiStyles.hasExternalFiles(db) && canUploadExternal.getAsBoolean()) {
                onExternalDragOverFolder.run();
                List<Path> paths = UiStyles.extractExternalPaths(db);
                if (!paths.isEmpty()) {
                    onUploadFilesToFolder.accept(paths, targetFolderId);
                    success = true;
                }
                button.setStyle(baseStyle);
                e.setDropCompleted(success);
                e.consume();
            }
        });
    }
}
