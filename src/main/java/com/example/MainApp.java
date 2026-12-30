package com.example;

import com.example.core.DriveSession;
import com.example.google.GoogleAuthService;
import com.example.google.GoogleDriveGateway;
import com.example.model.AccountId;
import com.example.model.AccountProfile;
import com.example.model.DriveItem;
import com.example.model.ItemId;
import com.example.ui.LucideIcon;
import javafx.application.Application;
import javafx.application.Platform;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.ProgressIndicator;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.TextInputControl;
import javafx.scene.control.Tooltip;
import javafx.scene.image.Image;
import javafx.scene.input.KeyEvent;
import javafx.scene.input.MouseButton;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.TilePane;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;
import javafx.scene.text.Font;
import javafx.stage.Stage;

import java.io.InputStream;
import java.net.URL;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class MainApp extends Application {

    private static final AccountId DEFAULT_ACCOUNT = new AccountId("default");
    private static final DateTimeFormatter DATE_FORMATTER = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm")
            .withZone(ZoneId.systemDefault());

    private final GoogleAuthService authService = new GoogleAuthService();
    private final GoogleDriveGateway driveGateway = new GoogleDriveGateway(authService);
    private final ExecutorService executor = Executors.newSingleThreadExecutor(r -> {
        Thread thread = new Thread(r, "drive-worker");
        thread.setDaemon(true);
        return thread;
    });

    private static final double CARD_WIDTH = 185.0;
    private static final double GRID_GAP = 12.0;
    private static final double GRID_PADDING = 16.0;
    private static final String CARD_BASE_STYLE = "-fx-background-color: #ffffff; -fx-border-color: #e2e8f0; -fx-border-width: 1.5; -fx-border-radius: 10; -fx-background-radius: 10; -fx-cursor: hand;";
    private static final String CARD_HOVER_STYLE = "-fx-background-color: #f8fafc; -fx-border-color: #94a3b8; -fx-border-width: 1.5; -fx-border-radius: 10; -fx-background-radius: 10; -fx-cursor: hand;";
    private static final String CARD_SELECTED_STYLE = "-fx-background-color: #eff6ff; -fx-border-color: #2563eb; -fx-border-width: 1.5; -fx-border-radius: 10; -fx-background-radius: 10; -fx-cursor: hand; -fx-effect: dropshadow(gaussian, rgba(37,99,235,0.20), 8, 0, 0, 1);";

    private final ObservableList<DriveItem> items = FXCollections.observableArrayList();
    private final List<VBox> cardNodes = new ArrayList<>();
    private final Map<ItemId, DriveItem> allItemsById = new HashMap<>();
    private final Set<ItemId> folderIds = new HashSet<>();
    private DriveSession session = new DriveSession(DEFAULT_ACCOUNT);
    private TilePane gridPane;
    private ScrollPane gridScrollPane;
    private int selectedIndex = -1;
    private HBox breadcrumbBox;
    private Button backButton;
    private Button forwardButton;
    private Label emptyLabel;
    private Label accountLabel;
    private VBox quotaBox;
    private Label quotaLabel;
    private Region quotaFill;
    private Label statusLabel;
    private ProgressIndicator progressIndicator;
    private Button loginButton;
    private Button refreshButton;
    private Button logoutButton;
    private boolean isLoggedIn = false;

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

        BorderPane root = new BorderPane();
        root.setTop(createTopBar());
        root.setCenter(createCenterArea());
        root.setBottom(createStatusBar());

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

    @Override
    public void stop() {
        executor.shutdownNow();
    }

    private static final double QUOTA_BAR_WIDTH = 120.0;

    private HBox createTopBar() {
        loginButton = new Button("Zaloguj się przez Google", LucideIcon.LOG_IN.create(15, Color.WHITE, 1.8));
        loginButton.setGraphicTextGap(8);
        styleModernButton(
                loginButton,
                "-fx-background-color: #2563eb; -fx-text-fill: #ffffff; -fx-font-size: 13px; -fx-font-weight: 600; -fx-padding: 8 14 8 14; -fx-background-radius: 8; -fx-cursor: hand;",
                "-fx-background-color: #1d4ed8; -fx-text-fill: #ffffff; -fx-font-size: 13px; -fx-font-weight: 600; -fx-padding: 8 14 8 14; -fx-background-radius: 8; -fx-cursor: hand;");
        loginButton.setOnAction(e -> loadFromGoogleDrive());

        refreshButton = new Button("Odśwież", LucideIcon.REFRESH_CW.create(14, Color.web("#334155"), 1.7));
        refreshButton.setGraphicTextGap(7);
        refreshButton.setDisable(true);
        styleModernButton(
                refreshButton,
                "-fx-background-color: #ffffff; -fx-text-fill: #1e293b; -fx-border-color: #cbd5e1; -fx-border-width: 1; -fx-font-size: 13px; -fx-font-weight: 600; -fx-padding: 7 14 7 14; -fx-background-radius: 8; -fx-border-radius: 8; -fx-cursor: hand;",
                "-fx-background-color: #f1f5f9; -fx-text-fill: #0f172a; -fx-border-color: #94a3b8; -fx-border-width: 1; -fx-font-size: 13px; -fx-font-weight: 600; -fx-padding: 7 14 7 14; -fx-background-radius: 8; -fx-border-radius: 8; -fx-cursor: hand;");
        refreshButton.setOnAction(e -> loadFromGoogleDrive());

        logoutButton = new Button("Wyloguj", LucideIcon.LOG_OUT.create(14, Color.web("#dc2626"), 1.7));
        logoutButton.setGraphicTextGap(7);
        styleModernButton(
                logoutButton,
                "-fx-background-color: #ffffff; -fx-text-fill: #dc2626; -fx-border-color: #fecaca; -fx-border-width: 1; -fx-font-size: 13px; -fx-font-weight: 600; -fx-padding: 7 14 7 14; -fx-background-radius: 8; -fx-border-radius: 8; -fx-cursor: hand;",
                "-fx-background-color: #fef2f2; -fx-text-fill: #b91c1c; -fx-border-color: #f87171; -fx-border-width: 1; -fx-font-size: 13px; -fx-font-weight: 600; -fx-padding: 7 14 7 14; -fx-background-radius: 8; -fx-border-radius: 8; -fx-cursor: hand;");
        logoutButton.setOnAction(e -> logout());

        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);

        accountLabel = new Label("Nie zalogowano");
        accountLabel.setStyle("-fx-font-size: 12.5px; -fx-font-weight: 600; -fx-text-fill: #0f172a;");

        quotaLabel = new Label("");
        quotaLabel.setStyle("-fx-font-size: 11px; -fx-text-fill: #64748b;");

        quotaFill = new Region();
        quotaFill.setMinHeight(6);
        quotaFill.setPrefHeight(6);
        quotaFill.setMaxHeight(6);
        quotaFill.setPrefWidth(0);
        quotaFill.setMaxWidth(QUOTA_BAR_WIDTH);
        quotaFill.setStyle("-fx-background-color: #2563eb; -fx-background-radius: 999;");

        StackPane quotaTrack = new StackPane(quotaFill);
        quotaTrack.setAlignment(Pos.CENTER_LEFT);
        quotaTrack.setMinWidth(QUOTA_BAR_WIDTH);
        quotaTrack.setPrefWidth(QUOTA_BAR_WIDTH);
        quotaTrack.setMaxWidth(QUOTA_BAR_WIDTH);
        quotaTrack.setMinHeight(6);
        quotaTrack.setPrefHeight(6);
        quotaTrack.setMaxHeight(6);
        quotaTrack.setStyle("-fx-background-color: #e2e8f0; -fx-background-radius: 999;");

        quotaBox = new VBox(3, quotaLabel, quotaTrack);
        quotaBox.setAlignment(Pos.CENTER_RIGHT);

        VBox accountBox = new VBox(2, accountLabel, quotaBox);
        accountBox.setAlignment(Pos.CENTER_RIGHT);

        setAuthenticated(false);

        HBox topBar = new HBox(8, loginButton, refreshButton, logoutButton, spacer, accountBox);
        topBar.setAlignment(Pos.CENTER_LEFT);
        topBar.setPadding(new Insets(12, 16, 12, 16));
        topBar.setStyle(
                "-fx-background-color: #ffffff; -fx-border-color: transparent transparent #e2e8f0 transparent; -fx-border-width: 0 0 1 0;");
        return topBar;
    }

    private void styleModernButton(Button button, String baseStyle, String hoverStyle) {
        button.setFocusTraversable(false);
        button.setStyle(baseStyle);
        button.setOnMouseEntered(e -> {
            if (!button.isDisabled()) {
                button.setStyle(hoverStyle);
            }
        });
        button.setOnMouseExited(e -> button.setStyle(baseStyle));
    }

    private void updateQuotaDisplay(AccountProfile profile) {
        double ratio = Math.max(0.0, Math.min(1.0, profile.quota().usageRatio()));
        int usedPercent = (int) Math.round(ratio * 100.0);

        quotaLabel
                .setText(profile.quota().summary() + "  (" + usedPercent + "%)");
        double fillWidth = ratio <= 0 ? 0 : Math.max(6.0, QUOTA_BAR_WIDTH * ratio);
        quotaFill.setMinWidth(fillWidth);
        quotaFill.setPrefWidth(fillWidth);
        quotaFill.setMaxWidth(fillWidth);

        String fillColor = ratio >= 0.9 ? "#ef4444" : (ratio >= 0.7 ? "#f59e0b" : "#2563eb");
        quotaFill.setStyle("-fx-background-color: " + fillColor + "; -fx-background-radius: 999;");
    }

    private VBox createCenterArea() {
        HBox pathBar = createPathBar();
        StackPane gridContainer = createFilesGrid();
        VBox.setVgrow(gridContainer, Priority.ALWAYS);
        return new VBox(pathBar, gridContainer);
    }

    private HBox createPathBar() {
        backButton = new Button("", LucideIcon.ARROW_LEFT.create(15, Color.web("#334155"), 1.6));
        backButton.setTooltip(new Tooltip("Wstecz"));
        backButton.setDisable(true);
        backButton.setStyle(
                "-fx-background-color: transparent; -fx-cursor: hand; -fx-padding: 5 7 5 7; -fx-background-radius: 6;");
        backButton.setOnAction(e -> navigateBack());

        forwardButton = new Button("", LucideIcon.ARROW_RIGHT.create(15, Color.web("#334155"), 1.6));
        forwardButton.setTooltip(new Tooltip("Dalej"));
        forwardButton.setDisable(true);
        forwardButton.setStyle(
                "-fx-background-color: transparent; -fx-cursor: hand; -fx-padding: 5 7 5 7; -fx-background-radius: 6;");
        forwardButton.setOnAction(e -> navigateForward());

        breadcrumbBox = new HBox(4);
        breadcrumbBox.setAlignment(Pos.CENTER_LEFT);
        HBox.setHgrow(breadcrumbBox, Priority.ALWAYS);

        ScrollPane pathScroll = new ScrollPane(breadcrumbBox);
        pathScroll.setFitToHeight(true);
        pathScroll.setVbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
        pathScroll.setHbarPolicy(ScrollPane.ScrollBarPolicy.AS_NEEDED);
        pathScroll.setStyle("-fx-background-color: transparent; -fx-background: transparent; -fx-padding: 0;");
        HBox.setHgrow(pathScroll, Priority.ALWAYS);

        HBox pathBar = new HBox(6, backButton, forwardButton, pathScroll);
        pathBar.setAlignment(Pos.CENTER_LEFT);
        pathBar.setPadding(new Insets(6, 16, 8, 16));
        pathBar.setStyle(
                "-fx-border-color: transparent transparent #e2e8f0 transparent; -fx-border-width: 0 0 1 0; -fx-background-color: #f8fafc;");

        renderBreadcrumbs();
        return pathBar;
    }

    private void renderBreadcrumbs() {
        breadcrumbBox.getChildren().clear();
        ItemId currentId = session.getCurrentFolderId();
        boolean atRoot = currentId.equals(ItemId.root());

        Button rootButton = createBreadcrumbButton("Mój dysk", LucideIcon.HOME.create(14, Color.web("#475569"), 1.6),
                atRoot);
        rootButton.setOnAction(e -> enterFolder(ItemId.root()));
        breadcrumbBox.getChildren().add(rootButton);

        List<DriveItem> path = buildBreadcrumbPath(currentId);
        for (int i = 0; i < path.size(); i++) {
            DriveItem folder = path.get(i);
            boolean isCurrent = (i == path.size() - 1);

            breadcrumbBox.getChildren().add(LucideIcon.CHEVRON_RIGHT.create(14, Color.web("#94a3b8"), 1.6));

            Button crumb = createBreadcrumbButton(folder.name(), null, isCurrent);
            if (!isCurrent) {
                ItemId targetId = folder.id();
                crumb.setOnAction(e -> enterFolder(targetId));
            }
            breadcrumbBox.getChildren().add(crumb);
        }

        if (backButton != null) {
            backButton.setDisable(!session.canGoBack());
        }
        if (forwardButton != null) {
            forwardButton.setDisable(!session.canGoForward());
        }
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

    private List<DriveItem> buildBreadcrumbPath(ItemId currentFolderId) {
        LinkedList<DriveItem> path = new LinkedList<>();
        Set<ItemId> visited = new HashSet<>();
        ItemId cursor = currentFolderId;
        while (cursor != null && !cursor.equals(ItemId.root()) && visited.add(cursor)) {
            DriveItem folder = allItemsById.get(cursor);
            if (folder == null) {
                break;
            }
            path.addFirst(folder);
            cursor = folder.parentId();
        }
        return path;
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
        boolean atRoot = currentId.equals(ItemId.root());

        List<DriveItem> visible = new ArrayList<>();
        for (DriveItem item : allItemsById.values()) {
            if (item.trashed()) {
                continue;
            }
            ItemId parentId = item.parentId();
            boolean inCurrentFolder = atRoot
                    ? (parentId == null || parentId.equals(ItemId.root()) || !folderIds.contains(parentId))
                    : currentId.equals(parentId);
            if (inCurrentFolder) {
                visible.add(item);
            }
        }

        visible.sort(Comparator
                .comparing((DriveItem item) -> !item.isNavigable())
                .thenComparing(DriveItem::name, String.CASE_INSENSITIVE_ORDER));

        items.setAll(visible);
        renderBreadcrumbs();
        renderGrid();
        if (isLoggedIn) {
            statusLabel.setText("Elementów w tym folderze: " + visible.size());
        }
    }

    private StackPane createFilesGrid() {
        gridPane = new TilePane();
        gridPane.setHgap(GRID_GAP);
        gridPane.setVgap(GRID_GAP);
        gridPane.setPadding(new Insets(GRID_PADDING));
        gridPane.setPrefColumns(4);
        gridPane.setAlignment(Pos.TOP_LEFT);

        gridScrollPane = new ScrollPane(gridPane);
        gridScrollPane.setFitToWidth(true);
        gridScrollPane.setHbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
        gridScrollPane.setStyle("-fx-background-color: transparent; -fx-background: transparent;");

        emptyLabel = new Label("Zaloguj się przez Google, aby wyświetlić pliki z Dysku.");
        emptyLabel.setStyle("-fx-text-fill: #64748b; -fx-font-size: 13px;");

        StackPane container = new StackPane(gridScrollPane, emptyLabel);
        return container;
    }

    private void renderGrid() {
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
        if (gridScrollPane != null) {
            gridScrollPane.setVvalue(0);
        }
    }

    private void handleKeyPressed(KeyEvent event) {
        if (event.getTarget() instanceof TextInputControl) {
            return;
        }
        switch (event.getCode()) {
            case BACK_SPACE, ESCAPE -> {
                if (isLoggedIn && session.canGoBack()) {
                    navigateBack();
                    event.consume();
                }
            }
            case RIGHT -> {
                if (isLoggedIn && !items.isEmpty()) {
                    int next = selectedIndex < 0 ? 0 : Math.min(items.size() - 1, selectedIndex + 1);
                    selectCard(next);
                    event.consume();
                }
            }
            case LEFT -> {
                if (isLoggedIn && !items.isEmpty()) {
                    int next = selectedIndex < 0 ? 0 : Math.max(0, selectedIndex - 1);
                    selectCard(next);
                    event.consume();
                }
            }
            case DOWN -> {
                if (isLoggedIn && !items.isEmpty()) {
                    int cols = calculateGridColumns();
                    int next = selectedIndex < 0 ? 0 : Math.min(items.size() - 1, selectedIndex + cols);
                    selectCard(next);
                    event.consume();
                }
            }
            case UP -> {
                if (isLoggedIn && !items.isEmpty()) {
                    int cols = calculateGridColumns();
                    int next = selectedIndex < 0 ? 0 : Math.max(0, selectedIndex - cols);
                    selectCard(next);
                    event.consume();
                }
            }
            case ENTER -> {
                if (isLoggedIn && selectedIndex >= 0 && selectedIndex < items.size()) {
                    DriveItem selected = items.get(selectedIndex);
                    if (selected.isNavigable()) {
                        enterFolder(selected.id());
                        event.consume();
                    }
                }
            }
            default -> {
            }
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
            cardNodes.get(i).setStyle(i == selectedIndex ? CARD_SELECTED_STYLE : CARD_BASE_STYLE);
        }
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
        if (gridScrollPane == null || index < 0 || index >= cardNodes.size()) {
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
        Node icon = iconFor(item).create(28, iconColorFor(item), 1.0);

        Label nameLabel = new Label(item.name());
        nameLabel.setWrapText(true);
        nameLabel.setMaxHeight(38);
        nameLabel.setStyle("-fx-font-weight: 600; -fx-font-size: 13px; -fx-text-fill: #0f172a;");

        String sizeText = item.displaySize().isKnown() ? " • " + item.displaySize().formatted() : "";
        Label metaLabel = new Label(formatType(item) + sizeText);
        metaLabel.setStyle("-fx-font-size: 11px; -fx-text-fill: #475569;");

        Label dateLabel = new Label(formatDate(item.modifiedTime()));
        dateLabel.setStyle("-fx-font-size: 10px; -fx-text-fill: #94a3b8;");

        VBox card = new VBox(8, icon, nameLabel, metaLabel, dateLabel);
        card.setPrefWidth(CARD_WIDTH);
        card.setMinWidth(CARD_WIDTH);
        card.setMaxWidth(CARD_WIDTH);
        card.setPrefHeight(135);
        card.setPadding(new Insets(12));
        card.setAlignment(Pos.TOP_LEFT);

        card.setStyle(index == selectedIndex ? CARD_SELECTED_STYLE : CARD_BASE_STYLE);
        card.setOnMouseEntered(e -> {
            if (index != selectedIndex) {
                card.setStyle(CARD_HOVER_STYLE);
            }
        });
        card.setOnMouseExited(e -> card.setStyle(index == selectedIndex ? CARD_SELECTED_STYLE : CARD_BASE_STYLE));

        String hint = item.isNavigable() ? "\nKliknij lub naciśnij Enter, aby otworzyć" : "";
        card.setOnMouseClicked(e -> {
            if (e.getButton() != MouseButton.PRIMARY || e.getClickCount() != 1) {
                return;
            }
            if (item.isNavigable()) {
                enterFolder(item.id());
            } else {
                selectCard(index);
            }
        });

        Tooltip.install(card,
                new Tooltip(item.name() + "\n" + formatType(item) + sizeText + "\n" + formatDate(item.modifiedTime())
                        + hint));
        return card;
    }

    private LucideIcon iconFor(DriveItem item) {
        return switch (item.mimeType().category()) {
            case FOLDER -> LucideIcon.FOLDER;
            case GOOGLE_DOC, TEXT, PDF -> LucideIcon.FILE_TEXT;
            case GOOGLE_SHEET -> LucideIcon.SHEET;
            case GOOGLE_SLIDE -> LucideIcon.PRESENTATION;
            case IMAGE -> LucideIcon.IMAGE;
            case VIDEO -> LucideIcon.VIDEO;
            case AUDIO -> LucideIcon.MUSIC;
            case ARCHIVE -> LucideIcon.FILE_ARCHIVE;
            case OTHER -> LucideIcon.FILE;
        };
    }

    private Color iconColorFor(DriveItem item) {
        return switch (item.mimeType().category()) {
            case FOLDER -> Color.web("#2563eb");
            case GOOGLE_DOC -> Color.web("#1d4ed8");
            case GOOGLE_SHEET -> Color.web("#16a34a");
            case GOOGLE_SLIDE -> Color.web("#ea580c");
            case PDF -> Color.web("#dc2626");
            case IMAGE -> Color.web("#9333ea");
            case VIDEO -> Color.web("#e11d48");
            case AUDIO -> Color.web("#0891b2");
            case TEXT -> Color.web("#475569");
            case ARCHIVE -> Color.web("#ca8a04");
            case OTHER -> Color.web("#64748b");
        };
    }

    private HBox createStatusBar() {
        progressIndicator = new ProgressIndicator();
        progressIndicator.setPrefSize(18, 18);
        progressIndicator.setMaxSize(18, 18);
        progressIndicator.setVisible(false);

        statusLabel = new Label("Gotowe");

        HBox statusBar = new HBox(10, progressIndicator, statusLabel);
        statusBar.setAlignment(Pos.CENTER_LEFT);
        statusBar.setPadding(new Insets(8, 16, 8, 16));
        return statusBar;
    }

    private void checkExistingSession() {
        executor.submit(() -> {
            try {
                if (authService.isAuthorized(DEFAULT_ACCOUNT)) {
                    Platform.runLater(this::loadFromGoogleDrive);
                }
            } catch (RuntimeException e) {
                Platform.runLater(() -> statusLabel
                        .setText("Nie znaleziono credentials.json lub błąd konfiguracji: " + e.getMessage()));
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
                    accountLabel.setText(userText);
                    updateQuotaDisplay(profile);
                    setAuthenticated(true);
                    setBusy(false,
                            "Załadowano " + driveItems.size() + " elementów (w tym folderze: " + items.size() + ")");
                });
            } catch (RuntimeException e) {
                Platform.runLater(() -> {
                    loginButton.setDisable(false);
                    logoutButton.setDisable(false);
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
                    session = new DriveSession(DEFAULT_ACCOUNT);
                    isLoggedIn = false;
                    items.clear();
                    renderBreadcrumbs();
                    renderGrid();
                    accountLabel.setText("Nie zalogowano");
                    setAuthenticated(false);
                    setBusy(false, "Usunięto lokalny token OAuth2.");
                });
            } catch (RuntimeException e) {
                Platform.runLater(() -> setBusy(false, "Błąd podczas wylogowywania: " + e.getMessage()));
            }
        });
    }

    private void setAuthenticated(boolean authenticated) {
        loginButton.setVisible(!authenticated);
        loginButton.setManaged(!authenticated);
        loginButton.setDisable(authenticated);

        logoutButton.setVisible(authenticated);
        logoutButton.setManaged(authenticated);
        logoutButton.setDisable(!authenticated);

        refreshButton.setDisable(!authenticated);

        if (quotaBox != null) {
            quotaBox.setVisible(authenticated);
            quotaBox.setManaged(authenticated);
        }
    }

    private void setBusy(boolean busy, String message) {
        progressIndicator.setVisible(busy);
        statusLabel.setText(message);
        if (busy) {
            loginButton.setDisable(true);
            refreshButton.setDisable(true);
            logoutButton.setDisable(true);
        } else {
            boolean loggedIn = logoutButton.isVisible();
            loginButton.setDisable(loggedIn);
            refreshButton.setDisable(!loggedIn);
            logoutButton.setDisable(!loggedIn);
        }
    }

    private String formatType(DriveItem item) {
        return switch (item.mimeType().category()) {
            case FOLDER -> "Folder";
            case GOOGLE_DOC -> "Dokument Google";
            case GOOGLE_SHEET -> "Arkusz Google";
            case GOOGLE_SLIDE -> "Prezentacja Google";
            case PDF -> "PDF";
            case IMAGE -> "Obraz";
            case VIDEO -> "Wideo";
            case AUDIO -> "Audio";
            case TEXT -> "Tekst";
            case ARCHIVE -> "Archiwum";
            case OTHER -> "Plik";
        };
    }

    private String formatDate(Instant instant) {
        if (instant == null || instant.equals(Instant.EPOCH)) {
            return "-";
        }
        return DATE_FORMATTER.format(instant);
    }

    public static void main(String[] args) {
        launch(args);
    }
}
