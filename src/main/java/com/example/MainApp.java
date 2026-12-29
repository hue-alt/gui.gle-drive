package com.example;

import com.example.google.GoogleAuthService;
import com.example.google.GoogleDriveGateway;
import com.example.model.AccountId;
import com.example.model.AccountProfile;
import com.example.model.DriveItem;
import javafx.application.Application;
import javafx.application.Platform;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.ProgressIndicator;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.Tooltip;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.TilePane;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;
import javafx.stage.Stage;
import org.kordamp.ikonli.feather.Feather;
import org.kordamp.ikonli.javafx.FontIcon;

import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class MainApp extends Application {

    private static final AccountId DEFAULT_ACCOUNT = new AccountId("default");
    private static final DateTimeFormatter DATE_FORMATTER =
            DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm").withZone(ZoneId.systemDefault());

    private final GoogleAuthService authService = new GoogleAuthService();
    private final GoogleDriveGateway driveGateway = new GoogleDriveGateway(authService);
    private final ExecutorService executor = Executors.newSingleThreadExecutor(r -> {
        Thread thread = new Thread(r, "drive-worker");
        thread.setDaemon(true);
        return thread;
    });

    private final ObservableList<DriveItem> items = FXCollections.observableArrayList();
    private TilePane gridPane;
    private Label emptyLabel;
    private Label accountLabel;
    private Label statusLabel;
    private ProgressIndicator progressIndicator;
    private Button loginButton;
    private Button refreshButton;
    private Button logoutButton;

    @Override
    public void start(Stage stage) {
        stage.setTitle("gui.gle-drive");
        stage.setMinWidth(800);
        stage.setMinHeight(500);

        BorderPane root = new BorderPane();
        root.setTop(createTopBar());
        root.setCenter(createFilesGrid());
        root.setBottom(createStatusBar());

        Scene scene = new Scene(root, 960, 600);
        stage.setScene(scene);
        stage.show();

        checkExistingSession();
    }

    @Override
    public void stop() {
        executor.shutdownNow();
    }

    private HBox createTopBar() {
        loginButton = new Button("Zaloguj się przez Google");
        loginButton.setOnAction(e -> loadFromGoogleDrive());

        refreshButton = new Button("Odśwież");
        refreshButton.setDisable(true);
        refreshButton.setOnAction(e -> loadFromGoogleDrive());

        logoutButton = new Button("Wyloguj");
        logoutButton.setDisable(true);
        logoutButton.setOnAction(e -> logout());

        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);

        accountLabel = new Label("Nie zalogowano");

        HBox topBar = new HBox(10, loginButton, refreshButton, logoutButton, spacer, accountLabel);
        topBar.setAlignment(Pos.CENTER_LEFT);
        topBar.setPadding(new Insets(12, 16, 12, 16));
        return topBar;
    }

    private StackPane createFilesGrid() {
        gridPane = new TilePane();
        gridPane.setHgap(12);
        gridPane.setVgap(12);
        gridPane.setPadding(new Insets(16));
        gridPane.setPrefColumns(4);
        gridPane.setAlignment(Pos.TOP_LEFT);

        ScrollPane scrollPane = new ScrollPane(gridPane);
        scrollPane.setFitToWidth(true);
        scrollPane.setHbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
        scrollPane.setStyle("-fx-background-color: transparent; -fx-background: transparent;");

        emptyLabel = new Label("Zaloguj się przez Google, aby wyświetlić pliki z Dysku.");
        emptyLabel.setStyle("-fx-text-fill: #64748b; -fx-font-size: 13px;");

        StackPane container = new StackPane(scrollPane, emptyLabel);
        return container;
    }

    private void renderGrid() {
        gridPane.getChildren().clear();
        emptyLabel.setVisible(items.isEmpty());
        for (DriveItem item : items) {
            gridPane.getChildren().add(createItemCard(item));
        }
    }

    private VBox createItemCard(DriveItem item) {
        FontIcon icon = FontIcon.of(iconFor(item), 30, iconColorFor(item));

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
        card.setPrefWidth(185);
        card.setMinWidth(185);
        card.setMaxWidth(185);
        card.setPrefHeight(135);
        card.setPadding(new Insets(12));
        card.setAlignment(Pos.TOP_LEFT);

        String baseStyle = "-fx-background-color: #ffffff; -fx-border-color: #e2e8f0; -fx-border-radius: 10; -fx-background-radius: 10;";
        String hoverStyle = "-fx-background-color: #f8fafc; -fx-border-color: #94a3b8; -fx-border-radius: 10; -fx-background-radius: 10; -fx-cursor: hand;";
        card.setStyle(baseStyle);
        card.setOnMouseEntered(e -> card.setStyle(hoverStyle));
        card.setOnMouseExited(e -> card.setStyle(baseStyle));

        Tooltip.install(card, new Tooltip(item.name() + "\n" + formatType(item) + sizeText + "\n" + formatDate(item.modifiedTime())));
        return card;
    }

    private Feather iconFor(DriveItem item) {
        return switch (item.mimeType().category()) {
            case FOLDER -> Feather.FOLDER;
            case GOOGLE_DOC, TEXT, PDF -> Feather.FILE_TEXT;
            case GOOGLE_SHEET -> Feather.GRID;
            case GOOGLE_SLIDE -> Feather.MONITOR;
            case IMAGE -> Feather.IMAGE;
            case VIDEO -> Feather.VIDEO;
            case AUDIO -> Feather.MUSIC;
            case ARCHIVE -> Feather.ARCHIVE;
            case OTHER -> Feather.FILE;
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
                Platform.runLater(() -> statusLabel.setText("Nie znaleziono credentials.json lub błąd konfiguracji: " + e.getMessage()));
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
                    items.setAll(driveItems);
                    renderGrid();
                    String userText = profile.displayName().isBlank() ? profile.email() : profile.displayName() + " (" + profile.email() + ")";
                    accountLabel.setText(userText + "  •  " + profile.quota().summary());
                    refreshButton.setDisable(false);
                    logoutButton.setDisable(false);
                    loginButton.setDisable(true);
                    setBusy(false, "Załadowano elementów: " + driveItems.size());
                });
            } catch (RuntimeException e) {
                Platform.runLater(() -> {
                    loginButton.setDisable(false);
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
                    items.clear();
                    renderGrid();
                    accountLabel.setText("Nie zalogowano");
                    loginButton.setDisable(false);
                    refreshButton.setDisable(true);
                    logoutButton.setDisable(true);
                    setBusy(false, "Usunięto lokalny token OAuth2.");
                });
            } catch (RuntimeException e) {
                Platform.runLater(() -> setBusy(false, "Błąd podczas wylogowywania: " + e.getMessage()));
            }
        });
    }

    private void setBusy(boolean busy, String message) {
        progressIndicator.setVisible(busy);
        statusLabel.setText(message);
        if (busy) {
            loginButton.setDisable(true);
            refreshButton.setDisable(true);
            logoutButton.setDisable(true);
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
