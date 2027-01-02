package com.example.ui;

import com.example.core.FileDownloadService;
import com.example.model.CloudFile;
import com.example.model.DriveFolder;
import com.example.model.DriveItem;
import com.example.model.GoogleWorkspaceDoc;
import com.example.model.ItemId;
import com.example.model.MimeType;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.SnapshotParameters;
import javafx.scene.control.Button;
import javafx.scene.control.ContextMenu;
import javafx.scene.control.Label;
import javafx.scene.control.Menu;
import javafx.scene.control.MenuItem;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.SeparatorMenuItem;
import javafx.scene.control.Tooltip;
import javafx.scene.image.WritableImage;
import javafx.scene.input.ClipboardContent;
import javafx.scene.input.Dragboard;
import javafx.scene.input.MouseButton;
import javafx.scene.input.TransferMode;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.TilePane;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;
import javafx.scene.shape.Circle;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.function.BiConsumer;
import java.util.function.BiPredicate;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.Function;

public final class DriveGridView implements DriveItemsView {
    private static final double CARD_WIDTH = 185.0;
    private static final double GRID_GAP = 12.0;
    private static final double GRID_PADDING = 16.0;
    private static final String CHECK_BASE_STYLE = "-fx-background-color: #ffffff; -fx-border-color: #cbd5e1; -fx-border-width: 1.0; -fx-background-radius: 999; -fx-border-radius: 999; -fx-padding: 0; -fx-cursor: hand;";
    private static final String CHECK_HOVER_STYLE = "-fx-background-color: #eff6ff; -fx-border-color: #93c5fd; -fx-border-width: 1.0; -fx-background-radius: 999; -fx-border-radius: 999; -fx-padding: 0; -fx-cursor: hand;";
    private static final String CHECK_SELECTED_STYLE = "-fx-background-color: #2563eb; -fx-border-color: #2563eb; -fx-border-width: 1.0; -fx-background-radius: 999; -fx-border-radius: 999; -fx-padding: 0; -fx-cursor: hand;";

    private final StackPane root;
    private final TilePane gridPane;
    private final ScrollPane gridScrollPane;
    private final Label emptyLabel;
    private final ObservableList<DriveItem> items = FXCollections.observableArrayList();
    private final List<VBox> cardNodes = new ArrayList<>();
    private final List<Button> checkButtons = new ArrayList<>();
    private final ContextMenu gridContextMenu;
    private final MenuItem pasteHereItem;
    private final ContextMenu trashContextMenu;
    private final MenuItem emptyTrashBackgroundItem;

    private final Consumer<ItemId> onEnterFolder;
    private final Consumer<DriveItem> onOpenFile;
    private final Consumer<DriveItem> onDownload;
    private final BiConsumer<GoogleWorkspaceDoc, MimeType> onExportWorkspaceDoc;
    private final Runnable onNewFolder;
    private final Consumer<DriveItem> onMove;
    private final Consumer<DriveItem> onCreateShortcut;
    private final Consumer<DriveItem> onCopyLink;
    private final Consumer<DriveItem> onCopyDownloadLink;
    private final Consumer<DriveItem> onManagePermissions;
    private final Consumer<DriveItem> onShowDetails;
    private final Consumer<DriveItem> onCopy;
    private final Consumer<DriveItem> onDuplicate;
    private final Consumer<DriveItem> onCut;
    private final Runnable onPasteHere;
    private final BooleanSupplier canPasteHere;
    private final Consumer<DriveItem> onRename;
    private final Consumer<DriveItem> onEditDescription;
    private final Consumer<DriveItem> onMoveToTrash;
    private final Consumer<DriveItem> onRestoreFromTrash;
    private final Consumer<DriveItem> onDeletePermanently;
    private final Consumer<DriveItem> onToggleStarred;
    private final BiConsumer<DriveItem, String> onChangeFolderColor;
    private final BooleanSupplier isTrashView;
    private final BooleanSupplier isMyDriveView;
    private final BooleanSupplier canEmptyTrash;
    private final BiPredicate<ItemId, ItemId> canDropItemToFolder;
    private final BiConsumer<ItemId, ItemId> onDropItemToFolder;
    private final BiConsumer<List<Path>, ItemId> onUploadFilesToFolder;
    private final Runnable onExternalDragOverFolder;
    private final Consumer<Boolean> onSelectionChanged;
    private final BooleanSupplier canInteract;

    private int selectedIndex = -1;
    private ItemId cutItemId = null;
    private Function<DriveItem, String> locationProvider = item -> null;

    public DriveGridView(
            Consumer<ItemId> onEnterFolder,
            Consumer<DriveItem> onOpenFile,
            Consumer<DriveItem> onDownload,
            BiConsumer<GoogleWorkspaceDoc, MimeType> onExportWorkspaceDoc,
            Runnable onUploadFiles,
            Runnable onUploadFolder,
            Runnable onNewFolder,
            Consumer<DriveItem> onMove,
            Consumer<DriveItem> onCreateShortcut,
            Consumer<DriveItem> onCopyLink,
            Consumer<DriveItem> onCopyDownloadLink,
            Consumer<DriveItem> onManagePermissions,
            Consumer<DriveItem> onShowDetails,
            Consumer<DriveItem> onCopy,
            Consumer<DriveItem> onDuplicate,
            Consumer<DriveItem> onCut,
            Runnable onPasteHere,
            BooleanSupplier canPasteHere,
            Consumer<DriveItem> onRename,
            Consumer<DriveItem> onEditDescription,
            Consumer<DriveItem> onMoveToTrash,
            Consumer<DriveItem> onRestoreFromTrash,
            Consumer<DriveItem> onDeletePermanently,
            Runnable onEmptyTrash,
            Consumer<DriveItem> onToggleStarred,
            BiConsumer<DriveItem, String> onChangeFolderColor,
            BooleanSupplier isTrashView,
            BooleanSupplier isMyDriveView,
            BooleanSupplier canEmptyTrash,
            BiPredicate<ItemId, ItemId> canDropItemToFolder,
            BiConsumer<ItemId, ItemId> onDropItemToFolder,
            BiConsumer<List<Path>, ItemId> onUploadFilesToFolder,
            Runnable onExternalDragOverFolder,
            Consumer<Boolean> onSelectionChanged,
            BooleanSupplier canInteract) {
        this.onEnterFolder = onEnterFolder;
        this.onOpenFile = onOpenFile;
        this.onDownload = onDownload;
        this.onExportWorkspaceDoc = onExportWorkspaceDoc;
        this.onNewFolder = onNewFolder;
        this.onMove = onMove;
        this.onCreateShortcut = onCreateShortcut;
        this.onCopyLink = onCopyLink;
        this.onCopyDownloadLink = onCopyDownloadLink;
        this.onManagePermissions = onManagePermissions;
        this.onShowDetails = onShowDetails;
        this.onCopy = onCopy;
        this.onDuplicate = onDuplicate;
        this.onCut = onCut;
        this.onPasteHere = onPasteHere;
        this.canPasteHere = canPasteHere;
        this.onRename = onRename;
        this.onEditDescription = onEditDescription;
        this.onMoveToTrash = onMoveToTrash;
        this.onRestoreFromTrash = onRestoreFromTrash;
        this.onDeletePermanently = onDeletePermanently;
        this.onToggleStarred = onToggleStarred;
        this.onChangeFolderColor = onChangeFolderColor;
        this.isTrashView = isTrashView;
        this.isMyDriveView = isMyDriveView;
        this.canEmptyTrash = canEmptyTrash;
        this.canDropItemToFolder = canDropItemToFolder;
        this.onDropItemToFolder = onDropItemToFolder;
        this.onUploadFilesToFolder = onUploadFilesToFolder;
        this.onExternalDragOverFolder = onExternalDragOverFolder;
        this.onSelectionChanged = onSelectionChanged;
        this.canInteract = canInteract;

        gridPane = new TilePane();
        gridPane.setHgap(GRID_GAP);
        gridPane.setVgap(GRID_GAP);
        gridPane.setPadding(new Insets(GRID_PADDING));
        gridPane.setPrefColumns(4);
        gridPane.setAlignment(Pos.TOP_LEFT);

        gridContextMenu = new ContextMenu();
        MenuItem uploadFilesItem = new MenuItem(
                "Wyślij pliki... (Ctrl+U)",
                LucideIcon.UPLOAD.create(14, Color.web("#2563eb"), 1.7));
        uploadFilesItem.setOnAction(ev -> onUploadFiles.run());

        MenuItem uploadFolderItem = new MenuItem(
                "Wyślij folder... (Ctrl+Shift+U)",
                LucideIcon.FOLDER_PLUS.create(14, Color.web("#2563eb"), 1.7));
        uploadFolderItem.setOnAction(ev -> onUploadFolder.run());

        MenuItem newFolderItem = new MenuItem(
                "Nowy folder",
                LucideIcon.FOLDER_PLUS.create(14, Color.web("#2563eb"), 1.7));
        newFolderItem.setOnAction(ev -> onNewFolder.run());

        pasteHereItem = new MenuItem(
                "Wklej tutaj (Ctrl+V)",
                LucideIcon.CLIPBOARD_PASTE.create(14, Color.web("#2563eb"), 1.7));
        pasteHereItem.setOnAction(ev -> onPasteHere.run());

        gridContextMenu.getItems().addAll(uploadFilesItem, uploadFolderItem, new SeparatorMenuItem(), newFolderItem,
                pasteHereItem);

        trashContextMenu = new ContextMenu();
        emptyTrashBackgroundItem = new MenuItem(
                "Opróżnij kosz",
                LucideIcon.TRASH_2.create(14, Color.web("#dc2626"), 1.7));
        emptyTrashBackgroundItem.setOnAction(ev -> onEmptyTrash.run());
        trashContextMenu.getItems().add(emptyTrashBackgroundItem);

        gridPane.setOnMouseClicked(e -> {
            gridContextMenu.hide();
            trashContextMenu.hide();
            if (e.getTarget() == gridPane && e.getButton() == MouseButton.PRIMARY) {
                clearSelection();
            }
        });
        gridPane.setOnContextMenuRequested(e -> {
            if (!canInteract.getAsBoolean() || e.getTarget() != gridPane) {
                return;
            }
            if (isTrashView.getAsBoolean()) {
                emptyTrashBackgroundItem.setDisable(!canEmptyTrash.getAsBoolean());
                trashContextMenu.show(gridPane, e.getScreenX(), e.getScreenY());
                e.consume();
                return;
            }
            if (!isMyDriveView.getAsBoolean()) {
                return;
            }
            boolean pasteAvailable = canPasteHere.getAsBoolean();
            pasteHereItem.setVisible(pasteAvailable);
            pasteHereItem.setDisable(!pasteAvailable);
            gridContextMenu.show(gridPane, e.getScreenX(), e.getScreenY());
            e.consume();
        });

        gridScrollPane = new ScrollPane(gridPane);
        gridScrollPane.setFitToWidth(true);
        gridScrollPane.setHbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
        gridScrollPane.setStyle("-fx-background-color: transparent; -fx-background: transparent;");

        emptyLabel = new Label("Zaloguj się przez Google, aby wyświetlić pliki z Dysku.");
        emptyLabel.setStyle("-fx-text-fill: #64748b; -fx-font-size: 13px;");

        root = new StackPane(gridScrollPane, emptyLabel);
    }

    public StackPane getRoot() {
        return root;
    }

    public int getItemCount() {
        return items.size();
    }

    public boolean hasSelection() {
        return selectedIndex >= 0 && selectedIndex < items.size();
    }

    public DriveItem getSelectedItem() {
        return hasSelection() ? items.get(selectedIndex) : null;
    }

    public void setCutItemId(ItemId cutItemId) {
        this.cutItemId = cutItemId;
        updateCardSelectionStyles();
    }

    @Override
    public void render(
            List<DriveItem> visibleItems,
            boolean isLoggedIn,
            String emptyMessage,
            Function<DriveItem, String> locationProvider) {
        this.locationProvider = locationProvider != null ? locationProvider : item -> null;
        items.setAll(visibleItems);
        gridPane.getChildren().clear();
        cardNodes.clear();
        checkButtons.clear();
        emptyLabel.setText(emptyMessage);
        emptyLabel.setVisible(items.isEmpty());
        for (int i = 0; i < items.size(); i++) {
            VBox card = createItemCard(items.get(i), i);
            cardNodes.add(card);
            gridPane.getChildren().add(card);
        }
        selectedIndex = -1;
        updateCardSelectionStyles();
        gridScrollPane.setVvalue(0);
    }

    public void selectItemById(ItemId itemId) {
        for (int i = 0; i < items.size(); i++) {
            if (items.get(i).id().equals(itemId)) {
                selectCard(i);
                return;
            }
        }
    }

    public void clearSelection() {
        selectedIndex = -1;
        updateCardSelectionStyles();
    }

    public void moveSelectionRight() {
        if (!items.isEmpty()) {
            int next = selectedIndex < 0 ? 0 : Math.min(items.size() - 1, selectedIndex + 1);
            selectCard(next);
        }
    }

    public void moveSelectionLeft() {
        if (!items.isEmpty()) {
            int next = selectedIndex < 0 ? 0 : Math.max(0, selectedIndex - 1);
            selectCard(next);
        }
    }

    public void moveSelectionDown() {
        if (!items.isEmpty()) {
            int cols = calculateGridColumns();
            int next = selectedIndex < 0 ? 0 : Math.min(items.size() - 1, selectedIndex + cols);
            selectCard(next);
        }
    }

    public void moveSelectionUp() {
        if (!items.isEmpty()) {
            int cols = calculateGridColumns();
            int next = selectedIndex < 0 ? 0 : Math.max(0, selectedIndex - cols);
            selectCard(next);
        }
    }

    private void selectCard(int index) {
        if (index < 0 || index >= cardNodes.size()) {
            return;
        }
        selectedIndex = index;
        updateCardSelectionStyles();
        ensureCardVisible(index);
    }

    private void updateCardSelectionStyles() {
        for (int i = 0; i < cardNodes.size(); i++) {
            VBox card = cardNodes.get(i);
            DriveItem item = items.get(i);
            boolean selected = (i == selectedIndex);
            boolean cut = Objects.equals(cutItemId, item.id());
            card.setStyle(cardStyleFor(selected, cut));
            card.setOpacity(cut ? 0.55 : 1.0);
            if (i < checkButtons.size() && checkButtons.get(i) != null) {
                updateCheckButtonStyle(checkButtons.get(i), selected);
            }
        }
        onSelectionChanged.accept(hasSelection());
    }

    private Button createFolderCheckButton(int index) {
        Button checkBtn = new Button();
        checkBtn.setFocusTraversable(false);
        checkBtn.setMinSize(22, 22);
        checkBtn.setPrefSize(22, 22);
        checkBtn.setMaxSize(22, 22);
        checkBtn.setTooltip(new Tooltip("Zaznacz folder"));
        updateCheckButtonStyle(checkBtn, index == selectedIndex);
        checkBtn.setOnMouseEntered(e -> {
            if (index != selectedIndex) {
                checkBtn.setStyle(CHECK_HOVER_STYLE);
            }
        });
        checkBtn.setOnMouseExited(e -> updateCheckButtonStyle(checkBtn, index == selectedIndex));
        checkBtn.setOnMouseClicked(e -> {
            if (e.getButton() == MouseButton.PRIMARY) {
                if (selectedIndex == index) {
                    clearSelection();
                } else {
                    selectCard(index);
                }
            }
            e.consume();
        });
        checkBtn.setOnAction(e -> e.consume());
        return checkBtn;
    }

    private void updateCheckButtonStyle(Button checkBtn, boolean selected) {
        if (selected) {
            checkBtn.setStyle(CHECK_SELECTED_STYLE);
            checkBtn.setGraphic(LucideIcon.CHECK.create(12, Color.WHITE, 2.4));
        } else {
            checkBtn.setStyle(CHECK_BASE_STYLE);
            checkBtn.setGraphic(null);
        }
    }

    private String cardStyleFor(boolean selected, boolean cut) {
        if (cut) {
            return selected ? UiStyles.CARD_CUT_SELECTED_STYLE : UiStyles.CARD_CUT_STYLE;
        }
        return selected ? UiStyles.CARD_SELECTED_STYLE : UiStyles.CARD_BASE_STYLE;
    }

    private int calculateGridColumns() {
        if (cardNodes.size() <= 1) {
            return 1;
        }
        double firstRowY = cardNodes.getFirst().getLayoutY();
        int count = 0;
        for (VBox card : cardNodes) {
            if (Math.abs(card.getLayoutY() - firstRowY) < 1.0) {
                count++;
            } else {
                break;
            }
        }
        if (count > 0) {
            return count;
        }
        double available = Math.max(CARD_WIDTH, gridPane.getWidth() - (GRID_PADDING * 2));
        return Math.max(1, (int) ((available + GRID_GAP) / (CARD_WIDTH + GRID_GAP)));
    }

    private void ensureCardVisible(int index) {
        if (index < 0 || index >= cardNodes.size()) {
            return;
        }
        double contentHeight = gridPane.getBoundsInLocal().getHeight();
        double viewportHeight = gridScrollPane.getViewportBounds().getHeight();
        double maxScroll = contentHeight - viewportHeight;
        if (maxScroll <= 0) {
            return;
        }
        VBox card = cardNodes.get(index);
        double cardTop = card.getBoundsInParent().getMinY();
        double cardBottom = card.getBoundsInParent().getMaxY();
        double currentTop = gridScrollPane.getVvalue() * maxScroll;
        double currentBottom = currentTop + viewportHeight;

        if (cardTop < currentTop) {
            gridScrollPane.setVvalue(Math.max(0.0, (cardTop - GRID_PADDING) / maxScroll));
        } else if (cardBottom > currentBottom) {
            gridScrollPane.setVvalue(Math.min(1.0, (cardBottom - viewportHeight + GRID_PADDING) / maxScroll));
        }
    }

    private Button createStarButton(DriveItem item) {
        Button starBtn = new Button();
        starBtn.setFocusTraversable(false);
        starBtn.setMinSize(22, 22);
        starBtn.setPrefSize(22, 22);
        starBtn.setMaxSize(22, 22);
        starBtn.setStyle("-fx-background-color: transparent; -fx-padding: 0; -fx-cursor: hand;");
        starBtn.setTooltip(new Tooltip(item.starred() ? "Usuń gwiazdkę" : "Dodaj gwiazdkę"));
        starBtn.setGraphic(item.starred()
                ? LucideIcon.STAR.createFilled(15, Color.web("#f59e0b"), Color.web("#d97706"), 1.7)
                : LucideIcon.STAR.create(15, Color.web("#cbd5e1"), 1.7));
        starBtn.setOnMouseEntered(e -> {
            if (!item.starred()) {
                starBtn.setGraphic(LucideIcon.STAR.create(15, Color.web("#f59e0b"), 1.7));
            }
        });
        starBtn.setOnMouseExited(e -> starBtn.setGraphic(item.starred()
                ? LucideIcon.STAR.createFilled(15, Color.web("#f59e0b"), Color.web("#d97706"), 1.7)
                : LucideIcon.STAR.create(15, Color.web("#cbd5e1"), 1.7)));
        starBtn.setOnMouseClicked(e -> {
            if (e.getButton() == MouseButton.PRIMARY && canInteract.getAsBoolean()) {
                onToggleStarred.accept(item);
            }
            e.consume();
        });
        starBtn.setOnAction(e -> e.consume());
        return starBtn;
    }

    private VBox createItemCard(DriveItem item, int index) {
        boolean inTrash = isTrashView.getAsBoolean();
        Node icon = UiStyles.createItemIcon(item, 28, 1.0);
        Node topNode;
        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);
        if (item.isNavigable()) {
            Button checkBtn = createFolderCheckButton(index);
            checkButtons.add(checkBtn);
            HBox topRow = inTrash
                    ? new HBox(4, icon, spacer, checkBtn)
                    : new HBox(4, icon, spacer, createStarButton(item), checkBtn);
            topRow.setAlignment(Pos.TOP_LEFT);
            topNode = topRow;
        } else {
            checkButtons.add(null);
            if (inTrash) {
                topNode = icon;
            } else {
                HBox topRow = new HBox(4, icon, spacer, createStarButton(item));
                topRow.setAlignment(Pos.TOP_LEFT);
                topNode = topRow;
            }
        }

        Label nameLabel = new Label(item.name());
        nameLabel.setWrapText(true);
        nameLabel.setMaxHeight(38);
        nameLabel.setStyle("-fx-font-weight: 600; -fx-font-size: 13px; -fx-text-fill: #0f172a;");

        String sizeText = item.displaySize().isKnown() ? " • " + item.displaySize().formatted() : "";
        Label metaLabel = new Label(UiStyles.formatType(item) + sizeText);
        metaLabel.setStyle("-fx-font-size: 11px; -fx-text-fill: #475569;");

        Label dateLabel = new Label(UiStyles.formatDate(item.modifiedTime()));
        dateLabel.setStyle("-fx-font-size: 10px; -fx-text-fill: #94a3b8;");

        String location = locationProvider.apply(item);
        VBox card;
        if (location != null && !location.isBlank()) {
            Label pathLabel = new Label(location);
            pathLabel.setStyle("-fx-font-size: 10px; -fx-text-fill: #2563eb;");
            card = new VBox(6, topNode, nameLabel, metaLabel, pathLabel, dateLabel);
        } else {
            card = new VBox(8, topNode, nameLabel, metaLabel, dateLabel);
        }
        card.setPrefWidth(CARD_WIDTH);
        card.setMinWidth(CARD_WIDTH);
        card.setMaxWidth(CARD_WIDTH);
        card.setPrefHeight(location != null && !location.isBlank() ? 148 : 135);
        card.setPadding(new Insets(12));
        card.setAlignment(Pos.TOP_LEFT);

        boolean initialCut = Objects.equals(cutItemId, item.id());
        card.setStyle(cardStyleFor(index == selectedIndex, initialCut));
        card.setOpacity(initialCut ? 0.55 : 1.0);

        card.setOnMouseEntered(e -> {
            if (index != selectedIndex && !Objects.equals(cutItemId, item.id())) {
                card.setStyle(UiStyles.CARD_HOVER_STYLE);
            }
        });
        card.setOnMouseExited(e -> card.setStyle(
                cardStyleFor(index == selectedIndex, Objects.equals(cutItemId, item.id()))));

        String hint = inTrash
                ? "\nElement w koszu • Kliknij PPM, aby przywrócić lub usunąć trwale"
                : (item.isNavigable()
                        ? "\nKliknij lub naciśnij Enter, aby otworzyć • Przeciągnij, aby przenieść"
                        : "\nKliknij dwukrotnie lub naciśnij Enter, aby otworzyć • Przeciągnij, aby przenieść");
        card.setOnMouseClicked(e -> {
            gridContextMenu.hide();
            trashContextMenu.hide();
            if (e.getButton() != MouseButton.PRIMARY || !e.isStillSincePress()) {
                return;
            }
            if (inTrash) {
                selectCard(index);
                return;
            }
            if (item.isNavigable()) {
                if (e.getClickCount() == 1) {
                    onEnterFolder.accept(item.id());
                }
            } else if (e.getClickCount() == 1) {
                selectCard(index);
            } else if (e.getClickCount() == 2) {
                selectCard(index);
                onOpenFile.accept(item);
            }
        });

        // Drag source (any file or folder can be dragged to move)
        card.setOnDragDetected(e -> {
            if (!canInteract.getAsBoolean() || isTrashView.getAsBoolean()) {
                return;
            }
            Dragboard db = card.startDragAndDrop(TransferMode.MOVE);
            ClipboardContent content = new ClipboardContent();
            content.put(UiStyles.DRAG_ITEM_FORMAT, item.id().value());
            content.putString(item.name());
            db.setContent(content);

            SnapshotParameters params = new SnapshotParameters();
            params.setFill(Color.TRANSPARENT);
            WritableImage snapshot = card.snapshot(params, null);
            db.setDragView(snapshot, snapshot.getWidth() / 2.0, snapshot.getHeight() / 2.0);
            card.setOpacity(0.45);
            e.consume();
        });
        card.setOnDragDone(e -> {
            boolean isCut = Objects.equals(cutItemId, item.id());
            card.setOpacity(isCut ? 0.55 : 1.0);
            e.consume();
        });

        // Drop target (folder cards accept dragged Drive items or external
        // files/folders)
        if (item.isNavigable() && !inTrash) {
            card.setOnDragOver(e -> {
                Dragboard db = e.getDragboard();
                if (db.hasContent(UiStyles.DRAG_ITEM_FORMAT)) {
                    ItemId draggedId = new ItemId(String.valueOf(db.getContent(UiStyles.DRAG_ITEM_FORMAT)));
                    if (canDropItemToFolder.test(draggedId, item.id())) {
                        e.acceptTransferModes(TransferMode.MOVE);
                        card.setStyle(UiStyles.CARD_DROP_TARGET_STYLE);
                    }
                    e.consume();
                } else if (UiStyles.hasExternalFiles(db) && canInteract.getAsBoolean()) {
                    onExternalDragOverFolder.run();
                    e.acceptTransferModes(TransferMode.COPY);
                    card.setStyle(UiStyles.CARD_DROP_TARGET_STYLE);
                    e.consume();
                }
            });
            card.setOnDragExited(e -> {
                card.setStyle(cardStyleFor(index == selectedIndex, Objects.equals(cutItemId, item.id())));
                e.consume();
            });
            card.setOnDragDropped(e -> {
                Dragboard db = e.getDragboard();
                boolean success = false;
                if (db.hasContent(UiStyles.DRAG_ITEM_FORMAT)) {
                    ItemId draggedId = new ItemId(String.valueOf(db.getContent(UiStyles.DRAG_ITEM_FORMAT)));
                    if (canDropItemToFolder.test(draggedId, item.id())) {
                        onDropItemToFolder.accept(draggedId, item.id());
                        success = true;
                    }
                    card.setStyle(cardStyleFor(index == selectedIndex, Objects.equals(cutItemId, item.id())));
                    e.setDropCompleted(success);
                    e.consume();
                } else if (UiStyles.hasExternalFiles(db) && canInteract.getAsBoolean()) {
                    onExternalDragOverFolder.run();
                    List<Path> paths = UiStyles.extractExternalPaths(db);
                    if (!paths.isEmpty()) {
                        onUploadFilesToFolder.accept(paths, item.id());
                        success = true;
                    }
                    card.setStyle(cardStyleFor(index == selectedIndex, Objects.equals(cutItemId, item.id())));
                    e.setDropCompleted(success);
                    e.consume();
                }
            });
        }

        ContextMenu cardMenu = inTrash ? createTrashCardContextMenu(item) : createCardContextMenu(item);
        card.setOnContextMenuRequested(e -> {
            if (!canInteract.getAsBoolean()) {
                return;
            }
            selectCard(index);
            gridContextMenu.hide();
            trashContextMenu.hide();
            cardMenu.show(card, e.getScreenX(), e.getScreenY());
            e.consume();
        });

        String descriptionLine = (item.description() != null && !item.description().isBlank())
                ? "\nOpis: " + item.description()
                : "";
        Tooltip.install(
                card,
                new Tooltip(item.name() + "\n" + UiStyles.formatType(item) + sizeText + "\n"
                        + UiStyles.formatDate(item.modifiedTime()) + descriptionLine + hint));
        return card;
    }

    private ContextMenu createCardContextMenu(DriveItem item) {
        ContextMenu menu = new ContextMenu();
        if (item.isNavigable()) {
            MenuItem openItem = new MenuItem("Otwórz", LucideIcon.FOLDER.create(14, Color.web("#2563eb"), 1.6));
            openItem.setOnAction(e -> onEnterFolder.accept(item.id()));
            MenuItem downloadZipItem = new MenuItem(
                    "Pobierz jako ZIP... (Ctrl+Shift+D)",
                    LucideIcon.DOWNLOAD.create(14, Color.web("#2563eb"), 1.6));
            downloadZipItem.setOnAction(e -> onDownload.accept(item));
            menu.getItems().addAll(openItem, downloadZipItem, new SeparatorMenuItem());
        } else {
            MenuItem openItem = new MenuItem("Otwórz", LucideIcon.FILE.create(14, Color.web("#2563eb"), 1.6));
            openItem.setOnAction(e -> onOpenFile.accept(item));
            menu.getItems().add(openItem);
            if (item.isSupportingDownloads()) {
                MenuItem downloadItem = new MenuItem(
                        "Pobierz... (Ctrl+Shift+D)",
                        LucideIcon.DOWNLOAD.create(14, Color.web("#2563eb"), 1.6));
                downloadItem.setOnAction(e -> onDownload.accept(item));
                menu.getItems().add(downloadItem);
            } else if (item instanceof GoogleWorkspaceDoc doc) {
                List<FileDownloadService.ExportOption> options = FileDownloadService.supportedExportOptions(doc);
                if (!options.isEmpty()) {
                    Menu exportMenu = new Menu(
                            "Eksportuj jako",
                            LucideIcon.DOWNLOAD.create(14, Color.web("#2563eb"), 1.6));
                    for (FileDownloadService.ExportOption option : options) {
                        MenuItem formatItem = new MenuItem(option.label());
                        formatItem.setOnAction(e -> onExportWorkspaceDoc.accept(doc, option.mimeType()));
                        exportMenu.getItems().add(formatItem);
                    }
                    menu.getItems().add(exportMenu);
                }
            }
            menu.getItems().add(new SeparatorMenuItem());
        }
        MenuItem starItem = new MenuItem(
                item.starred() ? "Usuń gwiazdkę (Ctrl+S)" : "Dodaj gwiazdkę (Ctrl+S)",
                item.starred()
                        ? LucideIcon.STAR.createFilled(14, Color.web("#f59e0b"), Color.web("#d97706"), 1.6)
                        : LucideIcon.STAR.create(14, Color.web("#d97706"), 1.6));
        starItem.setOnAction(e -> onToggleStarred.accept(item));

        MenuItem moveItem = new MenuItem("Przenieś do...",
                LucideIcon.FOLDER_INPUT.create(14, Color.web("#2563eb"), 1.6));
        moveItem.setOnAction(e -> onMove.accept(item));

        MenuItem shortcutItem = new MenuItem("Utwórz skrót w...",
                LucideIcon.LINK.create(14, Color.web("#0284c7"), 1.6));
        shortcutItem.setOnAction(e -> onCreateShortcut.accept(item));

        MenuItem copyLinkItem = new MenuItem("Kopiuj link",
                LucideIcon.LINK.create(14, Color.web("#2563eb"), 1.6));
        copyLinkItem.setOnAction(e -> onCopyLink.accept(item));

        MenuItem shareItem = new MenuItem("Udostępnij...",
                LucideIcon.USERS.create(14, Color.web("#4f46e5"), 1.6));
        shareItem.setOnAction(e -> onManagePermissions.accept(item));

        if (!item.isNavigable()) {
            MenuItem copyItem = new MenuItem("Kopiuj (Ctrl+C)", LucideIcon.COPY.create(14, Color.web("#334155"), 1.6));
            copyItem.setOnAction(e -> onCopy.accept(item));

            MenuItem duplicateItem = new MenuItem("Duplikuj (Ctrl+D)",
                    LucideIcon.COPY.create(14, Color.web("#2563eb"), 1.6));
            duplicateItem.setOnAction(e -> onDuplicate.accept(item));

            menu.getItems().addAll(starItem, shareItem, copyLinkItem);
            if (item instanceof CloudFile) {
                MenuItem copyDownloadLinkItem = new MenuItem("Kopiuj link do pobrania",
                        LucideIcon.DOWNLOAD.create(14, Color.web("#0f766e"), 1.6));
                copyDownloadLinkItem.setOnAction(e -> onCopyDownloadLink.accept(item));
                menu.getItems().add(copyDownloadLinkItem);
            }
            menu.getItems().addAll(new SeparatorMenuItem(), moveItem, shortcutItem, copyItem, duplicateItem);
        } else {
            Menu colorMenu = createFolderColorMenu(item);
            menu.getItems().addAll(starItem, shareItem, copyLinkItem, colorMenu, new SeparatorMenuItem(), moveItem, shortcutItem);
        }

        MenuItem cutItem = new MenuItem("Wytnij (Ctrl+X)", LucideIcon.SCISSORS.create(14, Color.web("#334155"), 1.6));
        cutItem.setOnAction(e -> onCut.accept(item));

        MenuItem renameItem = new MenuItem("Zmień nazwę", LucideIcon.PENCIL.create(14, Color.web("#334155"), 1.6));
        renameItem.setOnAction(e -> onRename.accept(item));

        boolean hasDescription = item.description() != null && !item.description().isBlank();
        MenuItem descriptionItem = new MenuItem(
                hasDescription ? "Edytuj opis..." : "Dodaj opis...",
                LucideIcon.STICKY_NOTE.create(14, Color.web("#0f766e"), 1.6));
        descriptionItem.setOnAction(e -> onEditDescription.accept(item));

        MenuItem detailsItem = new MenuItem(
                "Szczegóły",
                LucideIcon.INFO.create(14, Color.web("#2563eb"), 1.6));
        detailsItem.setOnAction(e -> onShowDetails.accept(item));

        MenuItem trashItem = new MenuItem(
                "Przenieś do kosza (Delete)",
                LucideIcon.TRASH_2.create(14, Color.web("#dc2626"), 1.6));
        trashItem.setOnAction(e -> onMoveToTrash.accept(item));

        MenuItem deletePermanentlyItem = new MenuItem(
                "Usuń trwale (Shift+Delete)",
                LucideIcon.TRASH_2.create(14, Color.web("#991b1b"), 1.6));
        deletePermanentlyItem.setOnAction(e -> onDeletePermanently.accept(item));

        menu.getItems().addAll(
                cutItem, renameItem, descriptionItem, detailsItem, new SeparatorMenuItem(), trashItem, deletePermanentlyItem);
        return menu;
    }

    private Menu createFolderColorMenu(DriveItem item) {
        String currentHex = (item instanceof DriveFolder folder) ? folder.folderColorRgb() : null;
        Menu colorMenu = new Menu("Kolor folderu", LucideIcon.PALETTE.create(14, UiStyles.iconColorFor(item), 1.6));
        for (UiStyles.FolderColorChoice choice : UiStyles.FOLDER_COLOR_PALETTE) {
            boolean isCurrent = currentHex != null && currentHex.equalsIgnoreCase(choice.hex());
            Circle swatch = new Circle(6, Color.web(choice.hex()));
            swatch.setStroke(Color.web("#cbd5e1"));
            swatch.setStrokeWidth(0.8);
            MenuItem colorItem = new MenuItem(isCurrent ? choice.label() + " ✓" : choice.label(), swatch);
            colorItem.setOnAction(e -> onChangeFolderColor.accept(item, choice.hex()));
            colorMenu.getItems().add(colorItem);
        }
        return colorMenu;
    }

    private ContextMenu createTrashCardContextMenu(DriveItem item) {
        ContextMenu menu = new ContextMenu();
        MenuItem restoreItem = new MenuItem(
                "Przywróć z kosza",
                LucideIcon.ROTATE_CCW.create(14, Color.web("#2563eb"), 1.6));
        restoreItem.setOnAction(e -> onRestoreFromTrash.accept(item));

        MenuItem detailsItem = new MenuItem(
                "Szczegóły",
                LucideIcon.INFO.create(14, Color.web("#2563eb"), 1.6));
        detailsItem.setOnAction(e -> onShowDetails.accept(item));

        MenuItem deletePermanentlyItem = new MenuItem(
                "Usuń trwale (Delete)",
                LucideIcon.TRASH_2.create(14, Color.web("#dc2626"), 1.6));
        deletePermanentlyItem.setOnAction(e -> onDeletePermanently.accept(item));

        menu.getItems().addAll(restoreItem, detailsItem, new SeparatorMenuItem(), deletePermanentlyItem);
        return menu;
    }
}
