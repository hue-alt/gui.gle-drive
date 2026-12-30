package com.example.ui;

import com.example.model.DriveItem;
import com.example.model.ItemId;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.Tooltip;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.paint.Color;

import java.util.List;
import java.util.function.Consumer;

public final class PathBarView {
    private final HBox root;
    private final Button backButton;
    private final Button forwardButton;
    private final HBox breadcrumbBox;
    private final Button newFolderButton;
    private final Button renameButton;
    private final Button trashButton;
    private final Consumer<ItemId> onEnterFolder;

    public PathBarView(
            Runnable onBack,
            Runnable onForward,
            Consumer<ItemId> onEnterFolder,
            Runnable onNewFolder,
            Runnable onRename,
            Runnable onMoveToTrash) {
        this.onEnterFolder = onEnterFolder;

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

        newFolderButton = new Button("Nowy folder", LucideIcon.FOLDER_PLUS.create(14, Color.web("#2563eb"), 1.7));
        newFolderButton.setGraphicTextGap(6);
        newFolderButton.setTooltip(new Tooltip("Utwórz nowy folder w bieżącym katalogu"));
        UiStyles.styleModernButton(
                newFolderButton,
                "-fx-background-color: #ffffff; -fx-text-fill: #1e293b; -fx-border-color: #cbd5e1; -fx-border-width: 1; -fx-font-size: 12.5px; -fx-font-weight: 600; -fx-padding: 5 11 5 11; -fx-background-radius: 7; -fx-border-radius: 7; -fx-cursor: hand;",
                "-fx-background-color: #eff6ff; -fx-text-fill: #1d4ed8; -fx-border-color: #93c5fd; -fx-border-width: 1; -fx-font-size: 12.5px; -fx-font-weight: 600; -fx-padding: 5 11 5 11; -fx-background-radius: 7; -fx-border-radius: 7; -fx-cursor: hand;");
        newFolderButton.setOnAction(e -> onNewFolder.run());

        renameButton = new Button("Zmień nazwę", LucideIcon.PENCIL.create(14, Color.web("#334155"), 1.7));
        renameButton.setGraphicTextGap(6);
        renameButton.setTooltip(new Tooltip("Zmień nazwę zaznaczonego elementu"));
        UiStyles.styleModernButton(
                renameButton,
                "-fx-background-color: #ffffff; -fx-text-fill: #1e293b; -fx-border-color: #cbd5e1; -fx-border-width: 1; -fx-font-size: 12.5px; -fx-font-weight: 600; -fx-padding: 5 11 5 11; -fx-background-radius: 7; -fx-border-radius: 7; -fx-cursor: hand;",
                "-fx-background-color: #f1f5f9; -fx-text-fill: #0f172a; -fx-border-color: #94a3b8; -fx-border-width: 1; -fx-font-size: 12.5px; -fx-font-weight: 600; -fx-padding: 5 11 5 11; -fx-background-radius: 7; -fx-border-radius: 7; -fx-cursor: hand;");
        renameButton.setOnAction(e -> onRename.run());

        trashButton = new Button("Usuń", LucideIcon.TRASH_2.create(14, Color.web("#dc2626"), 1.7));
        trashButton.setGraphicTextGap(6);
        trashButton.setTooltip(new Tooltip("Przenieś zaznaczony element do kosza"));
        UiStyles.styleModernButton(
                trashButton,
                "-fx-background-color: #ffffff; -fx-text-fill: #dc2626; -fx-border-color: #fecaca; -fx-border-width: 1; -fx-font-size: 12.5px; -fx-font-weight: 600; -fx-padding: 5 11 5 11; -fx-background-radius: 7; -fx-border-radius: 7; -fx-cursor: hand;",
                "-fx-background-color: #fef2f2; -fx-text-fill: #b91c1c; -fx-border-color: #f87171; -fx-border-width: 1; -fx-font-size: 12.5px; -fx-font-weight: 600; -fx-padding: 5 11 5 11; -fx-background-radius: 7; -fx-border-radius: 7; -fx-cursor: hand;");
        trashButton.setOnAction(e -> onMoveToTrash.run());

        HBox actionsBar = new HBox(6, newFolderButton, renameButton, trashButton);
        actionsBar.setAlignment(Pos.CENTER_RIGHT);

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
                "Mój dysk",
                LucideIcon.HOME.create(14, Color.web("#475569"), 1.6),
                atRoot);
        rootButton.setOnAction(e -> onEnterFolder.accept(ItemId.root()));
        breadcrumbBox.getChildren().add(rootButton);

        for (int i = 0; i < path.size(); i++) {
            DriveItem folder = path.get(i);
            boolean isCurrent = (i == path.size() - 1);

            breadcrumbBox.getChildren().add(LucideIcon.CHEVRON_RIGHT.create(14, Color.web("#94a3b8"), 1.6));

            Button crumb = createBreadcrumbButton(folder.name(), null, isCurrent);
            if (!isCurrent) {
                ItemId targetId = folder.id();
                crumb.setOnAction(e -> onEnterFolder.accept(targetId));
            }
            breadcrumbBox.getChildren().add(crumb);
        }

        backButton.setDisable(!canGoBack);
        forwardButton.setDisable(!canGoForward);
    }

    public void updateActionButtonsState(boolean isLoggedIn, boolean hasSelection, boolean isBusy) {
        newFolderButton.setDisable(!isLoggedIn || isBusy);
        renameButton.setDisable(!hasSelection || isBusy);
        trashButton.setDisable(!hasSelection || isBusy);
    }

    private Button createBreadcrumbButton(String label, Node graphic, boolean isCurrent) {
        Button button = graphic != null ? new Button(label, graphic) : new Button(label);
        button.setGraphicTextGap(6);
        button.setFocusTraversable(false);
        if (isCurrent) {
            button.setStyle(
                    "-fx-background-color: transparent; -fx-text-fill: #0f172a; -fx-font-weight: 700; -fx-font-size: 13px; -fx-padding: 4 8 4 8;");
            button.setDisable(false);
        } else {
            String base = "-fx-background-color: transparent; -fx-text-fill: #475569; -fx-font-weight: 500; -fx-font-size: 13px; -fx-padding: 4 8 4 8; -fx-background-radius: 6; -fx-cursor: hand;";
            String hover = "-fx-background-color: #e2e8f0; -fx-text-fill: #0f172a; -fx-font-weight: 500; -fx-font-size: 13px; -fx-padding: 4 8 4 8; -fx-background-radius: 6; -fx-cursor: hand;";
            button.setStyle(base);
            button.setOnMouseEntered(e -> button.setStyle(hover));
            button.setOnMouseExited(e -> button.setStyle(base));
        }
        return button;
    }
}
