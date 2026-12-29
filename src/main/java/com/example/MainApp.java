package com.example;

import com.example.google.GoogleAuthService;
import com.example.google.GoogleDriveGateway;
import com.example.model.AccountId;
import com.example.model.AccountProfile;
import com.example.model.DriveItem;
import javafx.application.Application;
import javafx.application.Platform;
import javafx.beans.property.SimpleStringProperty;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.ProgressIndicator;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.stage.Stage;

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
        root.setCenter(createFilesTable());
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

    private TableView<DriveItem> createFilesTable() {
        TableView<DriveItem> table = new TableView<>(items);
        table.setPlaceholder(new Label("Zaloguj się przez Google, aby wyświetlić pliki z Dysku."));
        table.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_FLEX_LAST_COLUMN);

        TableColumn<DriveItem, String> nameCol = new TableColumn<>("Nazwa");
        nameCol.setCellValueFactory(data -> new SimpleStringProperty(data.getValue().name()));
        nameCol.setPrefWidth(380);

        TableColumn<DriveItem, String> typeCol = new TableColumn<>("Typ");
        typeCol.setCellValueFactory(data -> new SimpleStringProperty(formatType(data.getValue())));
        typeCol.setPrefWidth(150);

        TableColumn<DriveItem, String> sizeCol = new TableColumn<>("Rozmiar");
        sizeCol.setCellValueFactory(data -> new SimpleStringProperty(data.getValue().displaySize().formatted()));
        sizeCol.setPrefWidth(110);

        TableColumn<DriveItem, String> modifiedCol = new TableColumn<>("Zmodyfikowano");
        modifiedCol.setCellValueFactory(data -> new SimpleStringProperty(formatDate(data.getValue().modifiedTime())));
        modifiedCol.setPrefWidth(160);

        table.getColumns().addAll(List.of(nameCol, typeCol, sizeCol, modifiedCol));
        return table;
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
