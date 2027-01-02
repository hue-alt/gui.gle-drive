package com.example.ui;

import com.example.core.FileDownloadService;
import com.example.model.CloudFile;
import com.example.model.DriveFolder;
import com.example.model.DriveItem;
import com.example.model.GoogleWorkspaceDoc;
import com.example.model.ItemId;
import com.example.model.MimeType;
import javafx.beans.property.ReadOnlyObjectWrapper;
import javafx.beans.property.ReadOnlyStringWrapper;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.SnapshotParameters;
import javafx.scene.control.Button;
import javafx.scene.control.ContextMenu;
import javafx.scene.control.Label;
import javafx.scene.control.Menu;
import javafx.scene.control.MenuItem;
import javafx.scene.control.SeparatorMenuItem;
import javafx.scene.control.TableCell;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableRow;
import javafx.scene.control.TableView;
import javafx.scene.control.Tooltip;
import javafx.scene.image.WritableImage;
import javafx.scene.input.ClipboardContent;
import javafx.scene.input.Dragboard;
import javafx.scene.input.MouseButton;
import javafx.scene.input.TransferMode;
import javafx.scene.layout.HBox;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;
import javafx.scene.shape.Circle;

import java.nio.file.Path;
import java.util.List;
import java.util.Objects;
import java.util.function.BiConsumer;
import java.util.function.BiPredicate;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.Function;

//Table/list view for Drive items, supporting full selection, drag-and-drop, and context menus

public final class DriveListView implements DriveItemsView {
    private static final String ROW_DROP_TARGET_STYLE = "-fx-background-color: #dbeafe; -fx-border-color: #2563eb; -fx-border-width: 1.5; -fx-border-style: dashed;";

    private final StackPane root;
    private final TableView<DriveItem> tableView;
    private final Label emptyLabel;
    private final ObservableList<DriveItem> items = FXCollections.observableArrayList();
    private final ContextMenu backgroundContextMenu;
    private final MenuItem pasteHereItem;
    private final ContextMenu trashBackgroundContextMenu;
    private final MenuItem emptyTrashBackgroundItem;

    private final Consumer<ItemId> onEnterFolder;
    private final Consumer<DriveItem> onOpenFile;
    private final Consumer<DriveItem> onDownload;
    private final BiConsumer<GoogleWorkspaceDoc, MimeType> onExportWorkspaceDoc;
    private final Consumer<DriveItem> onMove;
    private final Consumer<DriveItem> onCreateShortcut;
    private final Consumer<DriveItem> onCopyLink;
    private final Consumer<DriveItem> onCopyDownloadLink;
    private final Consumer<DriveItem> onManagePermissions;
    private final Consumer<DriveItem> onShowDetails;
    private final Consumer<DriveItem> onCopy;
    private final Consumer<DriveItem> onDuplicate;
    private final Consumer<DriveItem> onCut;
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

    private ItemId cutItemId = null;
    private Function<DriveItem, String> locationProvider = item -> null;

    public DriveListView(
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
        this.onMove = onMove;
        this.onCreateShortcut = onCreateShortcut;
        this.onCopyLink = onCopyLink;
        this.onCopyDownloadLink = onCopyDownloadLink;
        this.onManagePermissions = onManagePermissions;
        this.onShowDetails = onShowDetails;
        this.onCopy = onCopy;
        this.onDuplicate = onDuplicate;
        this.onCut = onCut;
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

        backgroundContextMenu = new ContextMenu();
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
        backgroundContextMenu.getItems().addAll(uploadFilesItem, uploadFolderItem, new SeparatorMenuItem(), newFolderItem, pasteHereItem);

        trashBackgroundContextMenu = new ContextMenu();
        emptyTrashBackgroundItem = new MenuItem(
                "Opróżnij kosz",
                LucideIcon.TRASH_2.create(14, Color.web("#dc2626"), 1.7));
        emptyTrashBackgroundItem.setOnAction(ev -> onEmptyTrash.run());
        trashBackgroundContextMenu.getItems().add(emptyTrashBackgroundItem);

        tableView = new TableView<>(items);
        tableView.getStyleClass().add("drive-table");
        tableView.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_FLEX_LAST_COLUMN);
        tableView.setFocusTraversable(false);

        emptyLabel = new Label("Zaloguj się przez Google, aby wyświetlić pliki z Dysku.");
        emptyLabel.setStyle("-fx-text-fill: #64748b; -fx-font-size: 13px; -fx-font-family: 'Plus Jakarta Sans';");
        tableView.setPlaceholder(emptyLabel);

        TableColumn<DriveItem, DriveItem> nameCol = createNameColumn();
        TableColumn<DriveItem, String> typeCol = createTypeColumn();
        TableColumn<DriveItem, String> sizeCol = createSizeColumn();
        TableColumn<DriveItem, String> dateCol = createDateColumn();

        tableView.getColumns().addAll(List.of(nameCol, typeCol, sizeCol, dateCol));
        tableView.getSelectionModel().selectedItemProperty().addListener(
                (obs, oldItem, newItem) -> onSelectionChanged.accept(newItem != null));

        tableView.setRowFactory(this::createRow);
        tableView.setOnContextMenuRequested(e -> {
            if (!canInteract.getAsBoolean()) {
                return;
            }
            if (isTrashView.getAsBoolean()) {
                emptyTrashBackgroundItem.setDisable(!canEmptyTrash.getAsBoolean());
                trashBackgroundContextMenu.show(tableView, e.getScreenX(), e.getScreenY());
                e.consume();
                return;
            }
            if (!isMyDriveView.getAsBoolean()) {
                return;
            }
            boolean pasteAvailable = canPasteHere.getAsBoolean();
            pasteHereItem.setVisible(pasteAvailable);
            pasteHereItem.setDisable(!pasteAvailable);
            backgroundContextMenu.show(tableView, e.getScreenX(), e.getScreenY());
            e.consume();
        });

        root = new StackPane(tableView);
    }

    @Override
    public Node getRoot() {
        return root;
    }

    @Override
    public int getItemCount() {
        return items.size();
    }

    @Override
    public boolean hasSelection() {
        return tableView.getSelectionModel().getSelectedItem() != null;
    }

    @Override
    public DriveItem getSelectedItem() {
        return tableView.getSelectionModel().getSelectedItem();
    }

    @Override
    public void setCutItemId(ItemId cutItemId) {
        this.cutItemId = cutItemId;
        tableView.refresh();
    }

    @Override
    public void render(
            List<DriveItem> visibleItems,
            boolean isLoggedIn,
            String emptyMessage,
            Function<DriveItem, String> locationProvider) {
        this.locationProvider = locationProvider != null ? locationProvider : item -> null;
        emptyLabel.setText(emptyMessage);
        items.setAll(visibleItems);
        tableView.getSelectionModel().clearSelection();
        tableView.refresh();
        onSelectionChanged.accept(false);
    }

    @Override
    public void selectItemById(ItemId itemId) {
        for (int i = 0; i < items.size(); i++) {
            if (items.get(i).id().equals(itemId)) {
                tableView.getSelectionModel().select(i);
                tableView.scrollTo(i);
                return;
            }
        }
    }

    @Override
    public void clearSelection() {
        tableView.getSelectionModel().clearSelection();
    }

    @Override
    public void moveSelectionRight() {
        moveSelectionDown();
    }

    @Override
    public void moveSelectionLeft() {
        moveSelectionUp();
    }

    @Override
    public void moveSelectionDown() {
        if (items.isEmpty()) {
            return;
        }
        int current = tableView.getSelectionModel().getSelectedIndex();
        int next = current < 0 ? 0 : Math.min(items.size() - 1, current + 1);
        tableView.getSelectionModel().select(next);
        tableView.scrollTo(next);
    }

    @Override
    public void moveSelectionUp() {
        if (items.isEmpty()) {
            return;
        }
        int current = tableView.getSelectionModel().getSelectedIndex();
        int next = current < 0 ? 0 : Math.max(0, current - 1);
        tableView.getSelectionModel().select(next);
        tableView.scrollTo(next);
    }

    private TableColumn<DriveItem, DriveItem> createNameColumn() {
        TableColumn<DriveItem, DriveItem> col = new TableColumn<>("Nazwa");
        col.setSortable(false);
        col.setMinWidth(260);
        col.setPrefWidth(400);
        col.setCellValueFactory(data -> new ReadOnlyObjectWrapper<>(data.getValue()));
        col.setCellFactory(tc -> new TableCell<>() {
            @Override
            protected void updateItem(DriveItem item, boolean empty) {
                super.updateItem(item, empty);
                if (empty || item == null) {
                    setGraphic(null);
                    setText(null);
                    return;
                }
                Node icon = UiStyles.createItemIcon(item, 18, 1.4);
                Label nameLabel = new Label(item.name());
                nameLabel.setStyle(
                        "-fx-font-weight: 600; -fx-font-size: 13px; -fx-text-fill: #0f172a; -fx-font-family: 'Plus Jakarta Sans';");

                String location = locationProvider.apply(item);
                Node textNode;
                if (location != null && !location.isBlank()) {
                    Label pathLabel = new Label(location);
                    pathLabel.setStyle(
                            "-fx-font-size: 10.5px; -fx-text-fill: #64748b; -fx-font-family: 'Plus Jakarta Sans';");
                    textNode = new VBox(1, nameLabel, pathLabel);
                } else {
                    textNode = nameLabel;
                }
                HBox box;
                if (isTrashView.getAsBoolean()) {
                    box = new HBox(10, icon, textNode);
                } else {
                    Button starBtn = new Button();
                    starBtn.setFocusTraversable(false);
                    starBtn.setMinSize(22, 22);
                    starBtn.setPrefSize(22, 22);
                    starBtn.setMaxSize(22, 22);
                    starBtn.setStyle("-fx-background-color: transparent; -fx-padding: 0; -fx-cursor: hand;");
                    starBtn.setTooltip(new Tooltip(item.starred() ? "Usuń gwiazdkę" : "Dodaj gwiazdkę"));
                    starBtn.setGraphic(item.starred()
                            ? LucideIcon.STAR.createFilled(14, Color.web("#f59e0b"), Color.web("#d97706"), 1.7)
                            : LucideIcon.STAR.create(14, Color.web("#cbd5e1"), 1.7));
                    starBtn.setOnMouseEntered(ev -> {
                        if (!item.starred()) {
                            starBtn.setGraphic(LucideIcon.STAR.create(14, Color.web("#f59e0b"), 1.7));
                        }
                    });
                    starBtn.setOnMouseExited(ev -> starBtn.setGraphic(item.starred()
                            ? LucideIcon.STAR.createFilled(14, Color.web("#f59e0b"), Color.web("#d97706"), 1.7)
                            : LucideIcon.STAR.create(14, Color.web("#cbd5e1"), 1.7)));
                    starBtn.setOnMouseClicked(ev -> {
                        if (ev.getButton() == MouseButton.PRIMARY && canInteract.getAsBoolean()) {
                            onToggleStarred.accept(item);
                        }
                        ev.consume();
                    });
                    starBtn.setOnAction(ev -> ev.consume());
                    box = new HBox(8, starBtn, icon, textNode);
                }
                box.setAlignment(Pos.CENTER_LEFT);
                setGraphic(box);
                setText(null);
            }
        });
        return col;
    }

    private TableColumn<DriveItem, String> createTypeColumn() {
        TableColumn<DriveItem, String> col = new TableColumn<>("Typ");
        col.setSortable(false);
        col.setMinWidth(115);
        col.setPrefWidth(145);
        col.setMaxWidth(190);
        col.setCellValueFactory(data -> new ReadOnlyStringWrapper(UiStyles.formatType(data.getValue())));
        return col;
    }

    private TableColumn<DriveItem, String> createSizeColumn() {
        TableColumn<DriveItem, String> col = new TableColumn<>("Rozmiar");
        col.setSortable(false);
        col.setMinWidth(85);
        col.setPrefWidth(105);
        col.setMaxWidth(130);
        col.setCellValueFactory(data -> new ReadOnlyStringWrapper(
                data.getValue().displaySize().isKnown() ? data.getValue().displaySize().formatted() : "—"));
        return col;
    }

    private TableColumn<DriveItem, String> createDateColumn() {
        TableColumn<DriveItem, String> col = new TableColumn<>("Zmodyfikowano");
        col.setSortable(false);
        col.setMinWidth(135);
        col.setPrefWidth(155);
        col.setMaxWidth(185);
        col.setCellValueFactory(data -> new ReadOnlyStringWrapper(UiStyles.formatDate(data.getValue().modifiedTime())));
        return col;
    }

    private TableRow<DriveItem> createRow(TableView<DriveItem> tv) {
        TableRow<DriveItem> row = new TableRow<>() {
            @Override
            protected void updateItem(DriveItem item, boolean empty) {
                super.updateItem(item, empty);
                setStyle("");
                if (empty || item == null) {
                    setOpacity(1.0);
                    setTooltip(null);
                    setContextMenu(null);
                } else {
                    boolean cut = Objects.equals(cutItemId, item.id());
                    setOpacity(cut ? 0.55 : 1.0);
                    String sizeText = item.displaySize().isKnown() ? " • " + item.displaySize().formatted() : "";
                    String hint = isTrashView.getAsBoolean()
                            ? "\nElement w koszu • Kliknij PPM, aby przywrócić lub usunąć trwale"
                            : (item.isNavigable() ? "\nKliknij dwukrotnie lub naciśnij Enter, aby otworzyć" : "");
                    String descriptionLine = (item.description() != null && !item.description().isBlank())
                            ? "\nOpis: " + item.description()
                            : "";
                    setTooltip(new Tooltip(item.name() + "\n" + UiStyles.formatType(item) + sizeText + "\n"
                            + UiStyles.formatDate(item.modifiedTime()) + descriptionLine + hint));
                }
            }
        };

        row.setOnMouseClicked(e -> {
            backgroundContextMenu.hide();
            trashBackgroundContextMenu.hide();
            if (row.isEmpty()) {
                if (e.getButton() == MouseButton.PRIMARY) {
                    clearSelection();
                }
                return;
            }
            if (isTrashView.getAsBoolean()) {
                return;
            }
            DriveItem item = row.getItem();
            if (e.getButton() == MouseButton.PRIMARY && e.getClickCount() == 2) {
                if (item.isNavigable()) {
                    onEnterFolder.accept(item.id());
                } else {
                    onOpenFile.accept(item);
                }
            }
        });

        row.setOnContextMenuRequested(e -> {
            if (!canInteract.getAsBoolean() || row.isEmpty()) {
                return;
            }
            DriveItem item = row.getItem();
            tableView.getSelectionModel().select(row.getIndex());
            backgroundContextMenu.hide();
            trashBackgroundContextMenu.hide();
            ContextMenu menu = isTrashView.getAsBoolean()
                    ? createTrashRowContextMenu(item)
                    : createRowContextMenu(item);
            menu.show(row, e.getScreenX(), e.getScreenY());
            e.consume();
        });

        row.setOnDragDetected(e -> {
            if (!canInteract.getAsBoolean() || isTrashView.getAsBoolean() || row.isEmpty()) {
                return;
            }
            DriveItem item = row.getItem();
            Dragboard db = row.startDragAndDrop(TransferMode.MOVE);
            ClipboardContent content = new ClipboardContent();
            content.put(UiStyles.DRAG_ITEM_FORMAT, item.id().value());
            content.putString(item.name());
            db.setContent(content);

            SnapshotParameters params = new SnapshotParameters();
            params.setFill(Color.TRANSPARENT);
            WritableImage snapshot = row.snapshot(params, null);
            db.setDragView(snapshot, Math.min(80.0, snapshot.getWidth() / 2.0), snapshot.getHeight() / 2.0);
            row.setOpacity(0.45);
            e.consume();
        });

        row.setOnDragDone(e -> {
            if (!row.isEmpty()) {
                row.setOpacity(Objects.equals(cutItemId, row.getItem().id()) ? 0.55 : 1.0);
            }
            e.consume();
        });

        row.setOnDragOver(e -> {
            if (isTrashView.getAsBoolean() || row.isEmpty() || !row.getItem().isNavigable()) {
                return;
            }
            Dragboard db = e.getDragboard();
            if (db.hasContent(UiStyles.DRAG_ITEM_FORMAT)) {
                ItemId draggedId = new ItemId(String.valueOf(db.getContent(UiStyles.DRAG_ITEM_FORMAT)));
                if (canDropItemToFolder.test(draggedId, row.getItem().id())) {
                    e.acceptTransferModes(TransferMode.MOVE);
                    row.setStyle(ROW_DROP_TARGET_STYLE);
                }
                e.consume();
            } else if (UiStyles.hasExternalFiles(db) && canInteract.getAsBoolean()) {
                onExternalDragOverFolder.run();
                e.acceptTransferModes(TransferMode.COPY);
                row.setStyle(ROW_DROP_TARGET_STYLE);
                e.consume();
            }
        });

        row.setOnDragExited(e -> {
            row.setStyle("");
            e.consume();
        });

        row.setOnDragDropped(e -> {
            boolean success = false;
            if (!isTrashView.getAsBoolean() && !row.isEmpty() && row.getItem().isNavigable()) {
                Dragboard db = e.getDragboard();
                if (db.hasContent(UiStyles.DRAG_ITEM_FORMAT)) {
                    ItemId draggedId = new ItemId(String.valueOf(db.getContent(UiStyles.DRAG_ITEM_FORMAT)));
                    if (canDropItemToFolder.test(draggedId, row.getItem().id())) {
                        onDropItemToFolder.accept(draggedId, row.getItem().id());
                        success = true;
                    }
                    row.setStyle("");
                    e.setDropCompleted(success);
                    e.consume();
                } else if (UiStyles.hasExternalFiles(db) && canInteract.getAsBoolean()) {
                    onExternalDragOverFolder.run();
                    List<Path> paths = UiStyles.extractExternalPaths(db);
                    if (!paths.isEmpty()) {
                        onUploadFilesToFolder.accept(paths, row.getItem().id());
                        success = true;
                    }
                    row.setStyle("");
                    e.setDropCompleted(success);
                    e.consume();
                }
            }
        });

        return row;
    }

    private ContextMenu createRowContextMenu(DriveItem item) {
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

    private ContextMenu createTrashRowContextMenu(DriveItem item) {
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
