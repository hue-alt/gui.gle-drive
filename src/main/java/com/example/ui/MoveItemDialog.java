package com.example.ui;

import com.example.core.DriveHierarchy;
import com.example.model.DriveItem;
import com.example.model.ItemId;
import javafx.application.Platform;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonBar;
import javafx.scene.control.ButtonType;
import javafx.scene.control.Dialog;
import javafx.scene.control.Label;
import javafx.scene.control.ListCell;
import javafx.scene.control.ListView;
import javafx.scene.control.TextField;
import javafx.scene.control.TreeCell;
import javafx.scene.control.TreeItem;
import javafx.scene.control.TreeView;
import javafx.scene.input.KeyCode;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;

import java.net.URL;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

public final class MoveItemDialog {

    private record FolderChoice(ItemId id, String name, String fullPath, boolean validTarget, boolean isCurrentParent) {
    }

    private MoveItemDialog() {
    }

    public static Optional<ItemId> show(
            DriveItem itemToMove,
            Map<ItemId, DriveItem> allItemsById,
            Set<ItemId> knownFolderIds) {
        return showFolderPicker(
                itemToMove,
                allItemsById,
                knownFolderIds,
                "Przenieś do...",
                "Przenieś: " + itemToMove.name(),
                "Przenieś",
                "Wskazówka: możesz też przeciągać pliki na kafelki folderów lub pasek ścieżki.",
                false);
    }

    public static Optional<ItemId> showForShortcut(
            DriveItem targetItem,
            Map<ItemId, DriveItem> allItemsById,
            Set<ItemId> knownFolderIds) {
        return showFolderPicker(
                targetItem,
                allItemsById,
                knownFolderIds,
                "Utwórz skrót w...",
                "Utwórz skrót do: " + targetItem.name(),
                "Utwórz skrót",
                "Wybierz folder w Moim dysku, w którym zostanie utworzony skrót.",
                true);
    }

    private static Optional<ItemId> showFolderPicker(
            DriveItem itemToMove,
            Map<ItemId, DriveItem> allItemsById,
            Set<ItemId> knownFolderIds,
            String dialogTitle,
            String headerText,
            String confirmButtonLabel,
            String hintText,
            boolean allowAnyFolder) {
        ItemId currentParentId = DriveHierarchy.effectiveParentId(itemToMove, knownFolderIds);
        Map<ItemId, List<DriveItem>> childrenByParent = DriveHierarchy.buildChildFoldersMap(allItemsById,
                knownFolderIds);

        List<FolderChoice> allValidChoices = new ArrayList<>();
        TreeItem<FolderChoice> rootTreeItem = buildTree(
                itemToMove, currentParentId, allItemsById, knownFolderIds, childrenByParent, allValidChoices, allowAnyFolder);
        expandPathTo(rootTreeItem, currentParentId);

        Dialog<ItemId> dialog = new Dialog<>();
        dialog.setTitle(dialogTitle);
        dialog.setResizable(true);
        URL stylesheet = MoveItemDialog.class.getResource("/styles/app.css");
        if (stylesheet != null) {
            dialog.getDialogPane().getStylesheets().add(stylesheet.toExternalForm());
        }

        ButtonType moveButtonType = new ButtonType(confirmButtonLabel, ButtonBar.ButtonData.OK_DONE);
        ButtonType cancelButtonType = new ButtonType("Anuluj", ButtonBar.ButtonData.CANCEL_CLOSE);
        dialog.getDialogPane().getButtonTypes().addAll(moveButtonType, cancelButtonType);
        dialog.getDialogPane().setPrefWidth(460);
        dialog.getDialogPane().setPrefHeight(480);

        // Header showing what is being moved/linked and from where
        Node itemIcon = UiStyles.iconFor(itemToMove).create(20, UiStyles.iconColorFor(itemToMove), 1.4);
        Label titleLabel = new Label(headerText);
        titleLabel.setStyle("-fx-font-size: 14px; -fx-font-weight: 700; -fx-text-fill: #0f172a;");
        Label currentPathLabel = new Label(
                "Obecna lokalizacja: " + DriveHierarchy.formatFolderPath(currentParentId, allItemsById));
        currentPathLabel.setStyle("-fx-font-size: 11.5px; -fx-text-fill: #64748b;");
        // VBox titleBox = new VBox(2, titleLabel, currentPathLabel);
        HBox header = new HBox(10, itemIcon, titleLabel);
        header.setAlignment(Pos.CENTER_LEFT);

        // Instant search box
        TextField searchField = new TextField();
        searchField.setPromptText("Szukaj folderu po nazwie lub ścieżce...");
        searchField.setStyle(
                "-fx-background-color: #ffffff; -fx-border-color: #cbd5e1; -fx-border-width: 1; -fx-border-radius: 7; -fx-background-radius: 7; -fx-padding: 7 10 7 30; -fx-font-size: 13px;");
        Node searchIcon = LucideIcon.SEARCH.create(14, Color.web("#94a3b8"), 1.7);
        StackPane searchBox = new StackPane(searchField, searchIcon);
        StackPane.setAlignment(searchIcon, Pos.CENTER_LEFT);
        StackPane.setMargin(searchIcon, new Insets(0, 0, 0, 10));
        searchIcon.setMouseTransparent(true);

        // TreeView (default hierarchical view)
        TreeView<FolderChoice> treeView = new TreeView<>(rootTreeItem);
        treeView.setShowRoot(true);
        treeView.setStyle(
                "-fx-background-color: #ffffff; -fx-border-color: #e2e8f0; -fx-border-radius: 8; -fx-background-radius: 8;");
        treeView.setCellFactory(tv -> new TreeCell<>() {
            @Override
            protected void updateItem(FolderChoice choice, boolean empty) {
                super.updateItem(choice, empty);
                if (empty || choice == null) {
                    setText(null);
                    setGraphic(null);
                    return;
                }
                Node icon = choice.id().equals(ItemId.root())
                        ? LucideIcon.HOME.create(15, Color.web("#475569"), 1.6)
                        : LucideIcon.FOLDER.create(15,
                                choice.validTarget() ? Color.web("#2563eb") : Color.web("#94a3b8"), 1.6);
                String suffix = choice.isCurrentParent() ? "  (bieżący)" : "";
                setText(choice.name() + suffix);
                setGraphic(icon);
                setStyle(choice.validTarget()
                        ? "-fx-font-size: 13px; -fx-text-fill: #0f172a;"
                        : "-fx-font-size: 13px; -fx-text-fill: #94a3b8;");
            }
        });

        // Flat filtered ListView (shown while searching)
        ObservableList<FolderChoice> filteredItems = FXCollections.observableArrayList();
        ListView<FolderChoice> listView = new ListView<>(filteredItems);
        listView.setVisible(false);
        listView.setManaged(false);
        listView.setPlaceholder(new Label("Brak pasujących folderów docelowych"));
        listView.setStyle(
                "-fx-background-color: #ffffff; -fx-border-color: #e2e8f0; -fx-border-radius: 8; -fx-background-radius: 8;");
        listView.setCellFactory(lv -> new ListCell<>() {
            @Override
            protected void updateItem(FolderChoice choice, boolean empty) {
                super.updateItem(choice, empty);
                if (empty || choice == null) {
                    setText(null);
                    setGraphic(null);
                    return;
                }
                Node icon = choice.id().equals(ItemId.root())
                        ? LucideIcon.HOME.create(15, Color.web("#475569"), 1.6)
                        : LucideIcon.FOLDER.create(15, Color.web("#2563eb"), 1.6);
                Label nameLabel = new Label(choice.name());
                nameLabel.setStyle("-fx-font-size: 13px; -fx-font-weight: 600; -fx-text-fill: #0f172a;");
                Label pathLabel = new Label(choice.fullPath());
                pathLabel.setStyle("-fx-font-size: 11px; -fx-text-fill: #64748b;");
                VBox textBox = new VBox(1, nameLabel, pathLabel);
                HBox row = new HBox(8, icon, textBox);
                row.setAlignment(Pos.CENTER_LEFT);
                row.setPadding(new Insets(3, 4, 3, 4));
                setGraphic(row);
                setText(null);
            }
        });

        StackPane pickerPane = new StackPane(treeView, listView);
        VBox.setVgrow(pickerPane, Priority.ALWAYS);

        Label hintLabel = new Label(hintText);
        hintLabel.setStyle("-fx-font-size: 11px; -fx-text-fill: #64748b;");

        VBox content = new VBox(10, header, searchBox, pickerPane, hintLabel);
        content.setPadding(new Insets(14, 16, 8, 16));
        dialog.getDialogPane().setContent(content);

        Button moveButton = (Button) dialog.getDialogPane().lookupButton(moveButtonType);
        moveButton.setDisable(true);
        moveButton.setStyle(
                "-fx-background-color: #2563eb; -fx-text-fill: #ffffff; -fx-font-weight: 600; -fx-background-radius: 7; -fx-cursor: hand;");

        java.util.function.Supplier<FolderChoice> currentSelection = () -> {
            if (listView.isVisible()) {
                return listView.getSelectionModel().getSelectedItem();
            }
            TreeItem<FolderChoice> selectedTreeItem = treeView.getSelectionModel().getSelectedItem();
            return selectedTreeItem != null ? selectedTreeItem.getValue() : null;
        };

        Runnable updateMoveButton = () -> {
            FolderChoice selected = currentSelection.get();
            moveButton.setDisable(selected == null || !selected.validTarget());
        };

        Runnable confirmIfValid = () -> {
            FolderChoice selected = currentSelection.get();
            if (selected != null && selected.validTarget()) {
                dialog.setResult(selected.id());
                dialog.close();
            }
        };

        treeView.getSelectionModel().selectedItemProperty().addListener((obs, o, n) -> updateMoveButton.run());
        listView.getSelectionModel().selectedItemProperty().addListener((obs, o, n) -> updateMoveButton.run());

        treeView.setOnMouseClicked(e -> {
            if (e.getClickCount() == 2) {
                confirmIfValid.run();
            }
        });
        listView.setOnMouseClicked(e -> {
            if (e.getClickCount() == 2) {
                confirmIfValid.run();
            }
        });

        treeView.setOnKeyPressed(e -> {
            if (e.getCode() == KeyCode.ENTER) {
                confirmIfValid.run();
                e.consume();
            }
        });
        listView.setOnKeyPressed(e -> {
            if (e.getCode() == KeyCode.ENTER) {
                confirmIfValid.run();
                e.consume();
            }
        });

        searchField.textProperty().addListener((obs, oldVal, newVal) -> {
            String query = newVal == null ? "" : newVal.trim().toLowerCase(Locale.ROOT);
            if (query.isEmpty()) {
                listView.setVisible(false);
                listView.setManaged(false);
                treeView.setVisible(true);
                treeView.setManaged(true);
            } else {
                String[] tokens = query.split("\\s+");
                List<FolderChoice> matches = allValidChoices.stream()
                        .filter(choice -> matchesAllTokens(choice, tokens))
                        .toList();
                filteredItems.setAll(matches);
                treeView.setVisible(false);
                treeView.setManaged(false);
                listView.setVisible(true);
                listView.setManaged(true);
                if (!matches.isEmpty()) {
                    listView.getSelectionModel().selectFirst();
                } else {
                    listView.getSelectionModel().clearSelection();
                }
            }
            updateMoveButton.run();
        });

        searchField.setOnKeyPressed(e -> {
            if (e.getCode() == KeyCode.DOWN) {
                if (listView.isVisible()) {
                    int idx = listView.getSelectionModel().getSelectedIndex();
                    if (idx + 1 < filteredItems.size()) {
                        listView.getSelectionModel().select(idx + 1);
                        listView.scrollTo(idx + 1);
                    }
                    listView.requestFocus();
                } else {
                    treeView.requestFocus();
                }
                e.consume();
            } else if (e.getCode() == KeyCode.ENTER) {
                confirmIfValid.run();
                e.consume();
            }
        });

        dialog.setResultConverter(buttonType -> {
            if (buttonType == moveButtonType) {
                FolderChoice selected = currentSelection.get();
                return selected != null && selected.validTarget() ? selected.id() : null;
            }
            return null;
        });

        dialog.setOnShown(e -> Platform.runLater(searchField::requestFocus));

        return dialog.showAndWait();
    }

    private static boolean matchesAllTokens(FolderChoice choice, String[] tokens) {
        String haystack = (choice.name() + " " + choice.fullPath()).toLowerCase(Locale.ROOT);
        for (String token : tokens) {
            if (!haystack.contains(token)) {
                return false;
            }
        }
        return true;
    }

    private static TreeItem<FolderChoice> buildTree(
            DriveItem itemToMove,
            ItemId currentParentId,
            Map<ItemId, DriveItem> allItemsById,
            Set<ItemId> knownFolderIds,
            Map<ItemId, List<DriveItem>> childrenByParent,
            List<FolderChoice> validOut,
            boolean allowAnyFolder) {
        boolean rootValid = allowAnyFolder || DriveHierarchy.canMove(itemToMove, ItemId.root(), allItemsById, knownFolderIds);
        FolderChoice rootChoice = new FolderChoice(
                ItemId.root(),
                DriveHierarchy.ROOT_LABEL,
                DriveHierarchy.ROOT_LABEL,
                rootValid,
                currentParentId.equals(ItemId.root()));
        if (rootValid) {
            validOut.add(rootChoice);
        }
        TreeItem<FolderChoice> rootNode = new TreeItem<>(rootChoice);
        rootNode.setExpanded(true);
        appendChildren(rootNode, ItemId.root(), DriveHierarchy.ROOT_LABEL, itemToMove, currentParentId,
                allItemsById, knownFolderIds, childrenByParent, validOut, allowAnyFolder);
        return rootNode;
    }

    private static void appendChildren(
            TreeItem<FolderChoice> parentNode,
            ItemId parentId,
            String parentPath,
            DriveItem itemToMove,
            ItemId currentParentId,
            Map<ItemId, DriveItem> allItemsById,
            Set<ItemId> knownFolderIds,
            Map<ItemId, List<DriveItem>> childrenByParent,
            List<FolderChoice> validOut,
            boolean allowAnyFolder) {
        List<DriveItem> children = childrenByParent.getOrDefault(parentId, List.of());
        for (DriveItem folder : children) {
            // Skip the folder being moved (and its entire subtree) so cycles cannot be
            // picked.
            if (!allowAnyFolder && itemToMove.isNavigable() && folder.id().equals(itemToMove.id())) {
                continue;
            }
            String fullPath = parentPath + " / " + folder.name();
            boolean valid = allowAnyFolder || DriveHierarchy.canMove(itemToMove, folder.id(), allItemsById, knownFolderIds);
            FolderChoice choice = new FolderChoice(
                    folder.id(),
                    folder.name(),
                    fullPath,
                    valid,
                    currentParentId.equals(folder.id()));
            if (valid) {
                validOut.add(choice);
            }
            TreeItem<FolderChoice> childNode = new TreeItem<>(choice);
            parentNode.getChildren().add(childNode);
            appendChildren(childNode, folder.id(), fullPath, itemToMove, currentParentId,
                    allItemsById, knownFolderIds, childrenByParent, validOut, allowAnyFolder);
        }
    }

    private static boolean expandPathTo(TreeItem<FolderChoice> node, ItemId targetId) {
        if (node.getValue().id().equals(targetId)) {
            node.setExpanded(true);
            return true;
        }
        for (TreeItem<FolderChoice> child : node.getChildren()) {
            if (expandPathTo(child, targetId)) {
                node.setExpanded(true);
                return true;
            }
        }
        return false;
    }
}
