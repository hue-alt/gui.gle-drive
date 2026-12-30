package com.example.ui;

import com.example.model.DriveItem;
import com.example.model.ItemId;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.ContextMenu;
import javafx.scene.control.Label;
import javafx.scene.control.MenuItem;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.SeparatorMenuItem;
import javafx.scene.control.Tooltip;
import javafx.scene.input.MouseButton;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.TilePane;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;

import java.util.ArrayList;
import java.util.List;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;

public final class DriveGridView {
    private static final double CARD_WIDTH = 185.0;
    private static final double GRID_GAP = 12.0;
    private static final double GRID_PADDING = 16.0;

    private final StackPane root;
    private final TilePane gridPane;
    private final ScrollPane gridScrollPane;
    private final Label emptyLabel;
    private final ObservableList<DriveItem> items = FXCollections.observableArrayList();
    private final List<VBox> cardNodes = new ArrayList<>();
    private final ContextMenu gridContextMenu;

    private final Consumer<ItemId> onEnterFolder;
    private final Runnable onNewFolder;
    private final Consumer<DriveItem> onRename;
    private final Consumer<DriveItem> onMoveToTrash;
    private final Consumer<Boolean> onSelectionChanged;
    private final BooleanSupplier canInteract;

    private int selectedIndex = -1;

    public DriveGridView(
            Consumer<ItemId> onEnterFolder,
            Runnable onNewFolder,
            Consumer<DriveItem> onRename,
            Consumer<DriveItem> onMoveToTrash,
            Consumer<Boolean> onSelectionChanged,
            BooleanSupplier canInteract) {
        this.onEnterFolder = onEnterFolder;
        this.onNewFolder = onNewFolder;
        this.onRename = onRename;
        this.onMoveToTrash = onMoveToTrash;
        this.onSelectionChanged = onSelectionChanged;
        this.canInteract = canInteract;

        gridPane = new TilePane();
        gridPane.setHgap(GRID_GAP);
        gridPane.setVgap(GRID_GAP);
        gridPane.setPadding(new Insets(GRID_PADDING));
        gridPane.setPrefColumns(4);
        gridPane.setAlignment(Pos.TOP_LEFT);

        gridContextMenu = new ContextMenu();
        MenuItem newFolderItem = new MenuItem(
                "Nowy folder",
                LucideIcon.FOLDER_PLUS.create(14, Color.web("#2563eb"), 1.7));
        newFolderItem.setOnAction(ev -> onNewFolder.run());
        gridContextMenu.getItems().add(newFolderItem);

        gridPane.setOnMouseClicked(e -> {
            gridContextMenu.hide();
            if (e.getTarget() == gridPane && e.getButton() == MouseButton.PRIMARY) {
                clearSelection();
            }
        });
        gridPane.setOnContextMenuRequested(e -> {
            if (!canInteract.getAsBoolean() || e.getTarget() != gridPane) {
                return;
            }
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

    public void render(List<DriveItem> visibleItems, boolean isLoggedIn) {
        items.setAll(visibleItems);
        gridPane.getChildren().clear();
        cardNodes.clear();
        emptyLabel.setText(isLoggedIn
                ? "Ten folder jest pusty."
                : "Zaloguj się przez Google, aby wyświetlić pliki z Dysku.");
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
            cardNodes.get(i).setStyle(i == selectedIndex ? UiStyles.CARD_SELECTED_STYLE : UiStyles.CARD_BASE_STYLE);
        }
        onSelectionChanged.accept(hasSelection());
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

    private VBox createItemCard(DriveItem item, int index) {
        Node icon = UiStyles.iconFor(item).create(28, UiStyles.iconColorFor(item), 1.0);

        Label nameLabel = new Label(item.name());
        nameLabel.setWrapText(true);
        nameLabel.setMaxHeight(38);
        nameLabel.setStyle("-fx-font-weight: 600; -fx-font-size: 13px; -fx-text-fill: #0f172a;");

        String sizeText = item.displaySize().isKnown() ? " • " + item.displaySize().formatted() : "";
        Label metaLabel = new Label(UiStyles.formatType(item) + sizeText);
        metaLabel.setStyle("-fx-font-size: 11px; -fx-text-fill: #475569;");

        Label dateLabel = new Label(UiStyles.formatDate(item.modifiedTime()));
        dateLabel.setStyle("-fx-font-size: 10px; -fx-text-fill: #94a3b8;");

        VBox card = new VBox(8, icon, nameLabel, metaLabel, dateLabel);
        card.setPrefWidth(CARD_WIDTH);
        card.setMinWidth(CARD_WIDTH);
        card.setMaxWidth(CARD_WIDTH);
        card.setPrefHeight(135);
        card.setPadding(new Insets(12));
        card.setAlignment(Pos.TOP_LEFT);

        card.setStyle(index == selectedIndex ? UiStyles.CARD_SELECTED_STYLE : UiStyles.CARD_BASE_STYLE);
        card.setOnMouseEntered(e -> {
            if (index != selectedIndex) {
                card.setStyle(UiStyles.CARD_HOVER_STYLE);
            }
        });
        card.setOnMouseExited(e -> card.setStyle(
                index == selectedIndex ? UiStyles.CARD_SELECTED_STYLE : UiStyles.CARD_BASE_STYLE));

        String hint = item.isNavigable() ? "\nKliknij lub naciśnij Enter, aby otworzyć" : "";
        card.setOnMouseClicked(e -> {
            gridContextMenu.hide();
            if (e.getButton() != MouseButton.PRIMARY || e.getClickCount() != 1) {
                return;
            }
            if (item.isNavigable()) {
                onEnterFolder.accept(item.id());
            } else {
                selectCard(index);
            }
        });

        ContextMenu cardMenu = createCardContextMenu(item);
        card.setOnContextMenuRequested(e -> {
            if (!canInteract.getAsBoolean()) {
                return;
            }
            selectCard(index);
            gridContextMenu.hide();
            cardMenu.show(card, e.getScreenX(), e.getScreenY());
            e.consume();
        });

        Tooltip.install(
                card,
                new Tooltip(item.name() + "\n" + UiStyles.formatType(item) + sizeText + "\n"
                        + UiStyles.formatDate(item.modifiedTime()) + hint));
        return card;
    }

    private ContextMenu createCardContextMenu(DriveItem item) {
        ContextMenu menu = new ContextMenu();
        if (item.isNavigable()) {
            MenuItem openItem = new MenuItem("Otwórz", LucideIcon.FOLDER.create(14, Color.web("#2563eb"), 1.6));
            openItem.setOnAction(e -> onEnterFolder.accept(item.id()));
            menu.getItems().addAll(openItem, new SeparatorMenuItem());
        }
        MenuItem renameItem = new MenuItem("Zmień nazwę", LucideIcon.PENCIL.create(14, Color.web("#334155"), 1.6));
        renameItem.setOnAction(e -> onRename.accept(item));

        MenuItem trashItem = new MenuItem(
                "Przenieś do kosza",
                LucideIcon.TRASH_2.create(14, Color.web("#dc2626"), 1.6));
        trashItem.setOnAction(e -> onMoveToTrash.accept(item));

        menu.getItems().addAll(renameItem, trashItem);
        return menu;
    }
}
