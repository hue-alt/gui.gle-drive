package com.example.ui;

import com.example.core.port.DriveGateway;
import com.example.model.AccountId;
import com.example.model.DriveItem;
import com.example.model.DrivePermission;
import com.example.model.PermissionRole;
import javafx.application.Platform;
import javafx.collections.FXCollections;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonBar;
import javafx.scene.control.ButtonType;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Dialog;
import javafx.scene.control.Label;
import javafx.scene.control.ProgressIndicator;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.Separator;
import javafx.scene.control.TextField;
import javafx.scene.control.Tooltip;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;
import javafx.stage.Window;

import java.net.URL;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.concurrent.ExecutorService;

public final class SharePermissionsDialog {
    private static final String ACCESS_RESTRICTED = "Ograniczony";
    private static final String ACCESS_ANYONE = "Każdy mający link";

    private final AccountId accountId;
    private final DriveItem item;
    private final DriveGateway driveGateway;
    private final ExecutorService executor;
    private final Runnable onCopyLink;

    private final List<DrivePermission> currentPermissions = new ArrayList<>();
    private final VBox peopleListBox = new VBox(6);
    private final Label statusLabel = new Label();
    private final ProgressIndicator spinner = new ProgressIndicator();
    private final TextField emailField = new TextField();
    private final ComboBox<PermissionRole> addRoleCombo = new ComboBox<>();
    private final Button shareButton = new Button("Udostępnij");
    private final StackPane publicAccessIconBox = new StackPane();
    private final ComboBox<String> publicAccessCombo = new ComboBox<>();
    private final ComboBox<PermissionRole> publicRoleCombo = new ComboBox<>();
    private final Label publicAccessDescription = new Label();

    private boolean busy = false;
    private boolean updatingPublicControls = false;

    private SharePermissionsDialog(
            AccountId accountId,
            DriveItem item,
            DriveGateway driveGateway,
            ExecutorService executor,
            Runnable onCopyLink) {
        this.accountId = accountId;
        this.item = item;
        this.driveGateway = driveGateway;
        this.executor = executor;
        this.onCopyLink = onCopyLink;
    }

    public static void show(
            Window owner,
            AccountId accountId,
            DriveItem item,
            DriveGateway driveGateway,
            ExecutorService executor,
            Runnable onCopyLink) {
        SharePermissionsDialog view = new SharePermissionsDialog(
                accountId, item, driveGateway, executor, onCopyLink);
        view.openDialog(owner);
    }

    private void openDialog(Window owner) {
        Dialog<Void> dialog = new Dialog<>();
        if (owner != null) {
            dialog.initOwner(owner);
        }
        URL stylesheet = SharePermissionsDialog.class.getResource("/styles/app.css");
        if (stylesheet != null) {
            dialog.getDialogPane().getStylesheets().add(stylesheet.toExternalForm());
        }
        dialog.setTitle("Zarządzaj uprawnieniami");
        dialog.setHeaderText("Udostępnianie: " + item.name());
        dialog.setResizable(true);

        ButtonType closeType = new ButtonType("Zamknij", ButtonBar.ButtonData.CANCEL_CLOSE);
        dialog.getDialogPane().getButtonTypes().add(closeType);
        dialog.getDialogPane().setPrefWidth(560);
        dialog.getDialogPane().setPrefHeight(560);

        VBox content = buildContent();
        dialog.getDialogPane().setContent(content);

        dialog.setOnShown(e -> {
            Platform.runLater(emailField::requestFocus);
            loadPermissions();
        });

        dialog.showAndWait();
    }

    private VBox buildContent() {
        Label addTitle = new Label("Udostępnij konkretnym osobom");
        addTitle.setStyle("-fx-font-size: 12.5px; -fx-font-weight: 700; -fx-text-fill: #0f172a;");

        emailField.setPromptText("Adres e-mail (np. jan.kowalski@gmail.com)");
        HBox.setHgrow(emailField, Priority.ALWAYS);

        List<PermissionRole> assignable = PermissionRole.assignableRoles(item.isNavigable());
        addRoleCombo.setItems(FXCollections.observableArrayList(assignable));
        addRoleCombo.setValue(PermissionRole.READER);
        addRoleCombo.setPrefWidth(135);

        shareButton.setGraphic(LucideIcon.USERS.create(14, Color.WHITE, 1.7));
        shareButton.setGraphicTextGap(6);
        UiStyles.styleModernButton(
                shareButton,
                "-fx-background-color: #2563eb; -fx-text-fill: #ffffff; -fx-font-size: 12.5px; -fx-font-weight: 600; -fx-padding: 6 12 6 12; -fx-background-radius: 7; -fx-cursor: hand;",
                "-fx-background-color: #1d4ed8; -fx-text-fill: #ffffff; -fx-font-size: 12.5px; -fx-font-weight: 600; -fx-padding: 6 12 6 12; -fx-background-radius: 7; -fx-cursor: hand;");
        shareButton.setOnAction(e -> handleShareWithUser());
        emailField.setOnAction(e -> handleShareWithUser());

        HBox addRow = new HBox(8, emailField, addRoleCombo, shareButton);
        addRow.setAlignment(Pos.CENTER_LEFT);

        Label peopleTitle = new Label("Osoby z dostępem");
        peopleTitle.setStyle("-fx-font-size: 12.5px; -fx-font-weight: 700; -fx-text-fill: #0f172a;");

        peopleListBox.setFillWidth(true);
        peopleListBox.setPadding(new Insets(4, 2, 4, 2));

        ScrollPane peopleScroll = new ScrollPane(peopleListBox);
        peopleScroll.setFitToWidth(true);
        peopleScroll.setPrefHeight(220);
        peopleScroll.setStyle(
                "-fx-background-color: #f8fafc; -fx-background: #f8fafc; -fx-border-color: #e2e8f0; -fx-border-radius: 8; -fx-background-radius: 8;");
        VBox.setVgrow(peopleScroll, Priority.ALWAYS);

        spinner.setPrefSize(16, 16);
        spinner.setMaxSize(16, 16);
        spinner.setVisible(false);
        spinner.setManaged(false);

        statusLabel.setStyle("-fx-font-size: 12px; -fx-text-fill: #475569;");
        statusLabel.setWrapText(true);
        HBox.setHgrow(statusLabel, Priority.ALWAYS);

        Button copyLinkButton = new Button("Kopiuj link", LucideIcon.LINK.create(14, Color.web("#2563eb"), 1.7));
        copyLinkButton.setGraphicTextGap(6);
        UiStyles.styleModernButton(
                copyLinkButton,
                "-fx-background-color: #ffffff; -fx-text-fill: #1d4ed8; -fx-border-color: #93c5fd; -fx-border-width: 1; -fx-font-size: 12px; -fx-font-weight: 600; -fx-padding: 5 10 5 10; -fx-background-radius: 7; -fx-border-radius: 7; -fx-cursor: hand;",
                "-fx-background-color: #eff6ff; -fx-text-fill: #1d4ed8; -fx-border-color: #2563eb; -fx-border-width: 1; -fx-font-size: 12px; -fx-font-weight: 600; -fx-padding: 5 10 5 10; -fx-background-radius: 7; -fx-border-radius: 7; -fx-cursor: hand;");
        copyLinkButton.setOnAction(e -> {
            if (onCopyLink != null) {
                onCopyLink.run();
                setStatus("Skopiowano link do schowka.", false);
            }
        });

        Label generalTitle = new Label("Dostęp ogólny");
        generalTitle.setStyle("-fx-font-size: 12.5px; -fx-font-weight: 700; -fx-text-fill: #0f172a;");

        publicAccessIconBox.setMinSize(34, 34);
        publicAccessIconBox.setPrefSize(34, 34);
        publicAccessIconBox.setMaxSize(34, 34);

        publicAccessCombo.setItems(FXCollections.observableArrayList(ACCESS_RESTRICTED, ACCESS_ANYONE));
        publicAccessCombo.setValue(ACCESS_RESTRICTED);
        publicAccessCombo.setPrefWidth(195);
        publicAccessCombo.setOnAction(e -> handlePublicAccessModeChanged());

        publicRoleCombo.setItems(FXCollections.observableArrayList(assignable));
        publicRoleCombo.setValue(PermissionRole.READER);
        publicRoleCombo.setPrefWidth(135);
        publicRoleCombo.setOnAction(e -> handlePublicRoleChanged());

        publicAccessDescription.setStyle("-fx-font-size: 11px; -fx-text-fill: #64748b;");
        publicAccessDescription.setWrapText(true);

        VBox publicTextCol = new VBox(3, publicAccessCombo, publicAccessDescription);
        HBox.setHgrow(publicTextCol, Priority.ALWAYS);

        HBox publicAccessCard = new HBox(10, publicAccessIconBox, publicTextCol, publicRoleCombo);
        publicAccessCard.setAlignment(Pos.CENTER_LEFT);
        publicAccessCard.setPadding(new Insets(10, 12, 10, 12));
        publicAccessCard.setStyle(
                "-fx-background-color: #f8fafc; -fx-border-color: #e2e8f0; -fx-border-radius: 8; -fx-background-radius: 8;");
        refreshPublicAccessControls();

        HBox footerRow = new HBox(8, spinner, statusLabel, copyLinkButton);
        footerRow.setAlignment(Pos.CENTER_LEFT);

        VBox container = new VBox(
                10,
                addTitle,
                addRow,
                new Separator(),
                peopleTitle,
                peopleScroll,
                new Separator(),
                generalTitle,
                publicAccessCard,
                footerRow);
        container.setPadding(new Insets(10, 4, 4, 4));
        return container;
    }

    private void loadPermissions() {
        setBusy(true, "Wczytywanie uprawnień...");
        executor.submit(() -> {
            try {
                List<DrivePermission> loaded = driveGateway.listPermissions(accountId, item.id());
                Platform.runLater(() -> {
                    currentPermissions.clear();
                    currentPermissions.addAll(loaded);
                    renderPeopleList();
                    refreshPublicAccessControls();
                    setBusy(false, "Wczytano uprawnienia (" + countDirectPermissions() + ").");
                });
            } catch (RuntimeException e) {
                Platform.runLater(() -> {
                    renderEmptyMessage("Nie udało się wczytać uprawnień.");
                    setBusy(false, "Błąd podczas wczytywania uprawnień: " + e.getMessage());
                    statusLabel.setStyle("-fx-font-size: 12px; -fx-text-fill: #dc2626;");
                });
            }
        });
    }

    private void handleShareWithUser() {
        if (busy) {
            return;
        }
        String email = emailField.getText() != null ? emailField.getText().trim() : "";
        if (email.isEmpty() || !email.contains("@") || email.startsWith("@") || email.endsWith("@")) {
            setStatus("Podaj poprawny adres e-mail użytkownika.", true);
            emailField.requestFocus();
            return;
        }
        PermissionRole role = addRoleCombo.getValue();
        if (role == null || !role.isAssignable()) {
            setStatus("Wybierz rolę dostępu.", true);
            return;
        }

        setBusy(true, "Udostępnianie dla " + email + "...");
        executor.submit(() -> {
            try {
                DrivePermission created = driveGateway.shareWithUser(accountId, item.id(), email, role);
                Platform.runLater(() -> {
                    emailField.clear();
                    upsertPermission(created);
                    renderPeopleList();
                    setBusy(false, "Udostępniono dla " + email + " (" + role.polishLabel() + ").");
                });
            } catch (RuntimeException e) {
                Platform.runLater(() -> setBusy(false, "Błąd udostępniania: " + e.getMessage(), true));
            }
        });
    }

    private void handleRoleChange(DrivePermission permission, PermissionRole newRole) {
        if (busy || newRole == null || newRole == permission.role()) {
            return;
        }
        setBusy(true, "Aktualizowanie uprawnień dla " + permission.principalLabel() + "...");
        executor.submit(() -> {
            try {
                DrivePermission updated = driveGateway.updatePermissionRole(
                        accountId, item.id(), permission.id(), newRole);
                Platform.runLater(() -> {
                    upsertPermission(updated);
                    renderPeopleList();
                    setBusy(false, "Zmieniono rolę na " + newRole.polishLabel() + ".");
                });
            } catch (RuntimeException e) {
                Platform.runLater(() -> {
                    renderPeopleList();
                    setBusy(false, "Błąd zmiany roli: " + e.getMessage(), true);
                });
            }
        });
    }

    private void handleRemovePermission(DrivePermission permission) {
        if (busy) {
            return;
        }
        setBusy(true, "Usuwanie dostępu dla " + permission.principalLabel() + "...");
        executor.submit(() -> {
            try {
                driveGateway.removePermission(accountId, item.id(), permission.id());
                Platform.runLater(() -> {
                    currentPermissions.removeIf(p -> p.id().equals(permission.id()));
                    renderPeopleList();
                    setBusy(false, "Usunięto dostęp: " + permission.principalLabel() + ".");
                });
            } catch (RuntimeException e) {
                Platform.runLater(() -> setBusy(false, "Błąd usuwania dostępu: " + e.getMessage(), true));
            }
        });
    }

    private void upsertPermission(DrivePermission permission) {
        for (int i = 0; i < currentPermissions.size(); i++) {
            if (currentPermissions.get(i).id().equals(permission.id())) {
                currentPermissions.set(i, permission);
                return;
            }
        }
        currentPermissions.add(permission);
    }

    private int countDirectPermissions() {
        return (int) currentPermissions.stream().filter(p -> !p.isAnyone()).count();
    }

    private void renderEmptyMessage(String message) {
        peopleListBox.getChildren().clear();
        Label empty = new Label(message);
        empty.setStyle("-fx-font-size: 12.5px; -fx-text-fill: #64748b; -fx-padding: 16;");
        peopleListBox.getChildren().add(empty);
    }

    private void renderPeopleList() {
        peopleListBox.getChildren().clear();
        List<DrivePermission> direct = currentPermissions.stream()
                .filter(p -> !p.isAnyone())
                .sorted(Comparator
                        .comparing((DrivePermission p) -> !p.isOwner())
                        .thenComparing(DrivePermission::principalLabel, String.CASE_INSENSITIVE_ORDER))
                .toList();

        if (direct.isEmpty()) {
            renderEmptyMessage("Brak przypisanych użytkowników.");
            return;
        }

        List<PermissionRole> assignable = PermissionRole.assignableRoles(item.isNavigable());
        for (DrivePermission permission : direct) {
            HBox row = new HBox(10);
            row.setAlignment(Pos.CENTER_LEFT);
            row.setPadding(new Insets(8, 10, 8, 10));
            row.setStyle(
                    "-fx-background-color: #ffffff; -fx-border-color: #e2e8f0; -fx-border-radius: 7; -fx-background-radius: 7;");

            VBox infoBox = new VBox(1);
            String primaryText = permission.displayName() != null
                    ? permission.displayName()
                    : permission.principalLabel();
            Label nameLabel = new Label(primaryText);
            nameLabel.setStyle("-fx-font-size: 12.5px; -fx-font-weight: 600; -fx-text-fill: #0f172a;");
            infoBox.getChildren().add(nameLabel);

            if (permission.emailAddress() != null && !permission.emailAddress().equalsIgnoreCase(primaryText)) {
                Label emailLabel = new Label(permission.emailAddress());
                emailLabel.setStyle("-fx-font-size: 11px; -fx-text-fill: #64748b;");
                infoBox.getChildren().add(emailLabel);
            } else if (permission.domain() != null) {
                Label domainLabel = new Label("Domena: " + permission.domain());
                domainLabel.setStyle("-fx-font-size: 11px; -fx-text-fill: #64748b;");
                infoBox.getChildren().add(domainLabel);
            }

            Region spacer = new Region();
            HBox.setHgrow(spacer, Priority.ALWAYS);

            row.getChildren().addAll(infoBox, spacer);

            if (permission.isOwner() || !permission.role().isAssignable()) {
                Label roleBadge = new Label(permission.role().polishLabel());
                roleBadge.setStyle(
                        "-fx-font-size: 11.5px; -fx-font-weight: 600; -fx-text-fill: #475569; -fx-background-color: #f1f5f9; -fx-padding: 4 10 4 10; -fx-background-radius: 999;");
                row.getChildren().add(roleBadge);
            } else {
                ComboBox<PermissionRole> roleCombo = new ComboBox<>(FXCollections.observableArrayList(assignable));
                if (!assignable.contains(permission.role())) {
                    roleCombo.getItems().add(permission.role());
                }
                roleCombo.setValue(permission.role());
                roleCombo.setPrefWidth(130);
                roleCombo.setDisable(busy);
                roleCombo.setOnAction(e -> handleRoleChange(permission, roleCombo.getValue()));

                Button removeBtn = new Button("", LucideIcon.X.create(13, Color.web("#dc2626"), 1.8));
                removeBtn.setTooltip(new Tooltip("Usuń dostęp"));
                removeBtn.setDisable(busy);
                UiStyles.styleModernButton(
                        removeBtn,
                        "-fx-background-color: #ffffff; -fx-border-color: #fecaca; -fx-border-width: 1; -fx-padding: 5 7 5 7; -fx-background-radius: 6; -fx-border-radius: 6; -fx-cursor: hand;",
                        "-fx-background-color: #fef2f2; -fx-border-color: #f87171; -fx-border-width: 1; -fx-padding: 5 7 5 7; -fx-background-radius: 6; -fx-border-radius: 6; -fx-cursor: hand;");
                removeBtn.setOnAction(e -> handleRemovePermission(permission));

                row.getChildren().addAll(roleCombo, removeBtn);
            }

            peopleListBox.getChildren().add(row);
        }
    }

    private DrivePermission findAnyonePermission() {
        for (DrivePermission permission : currentPermissions) {
            if (permission.isAnyone()) {
                return permission;
            }
        }
        return null;
    }

    private void refreshPublicAccessControls() {
        updatingPublicControls = true;
        try {
            DrivePermission anyone = findAnyonePermission();
            boolean isPublic = anyone != null;
            publicAccessCombo.setValue(isPublic ? ACCESS_ANYONE : ACCESS_RESTRICTED);
            publicRoleCombo.setVisible(isPublic);
            publicRoleCombo.setManaged(isPublic);
            if (isPublic) {
                PermissionRole role = anyone.role();
                if (!publicRoleCombo.getItems().contains(role)) {
                    publicRoleCombo.getItems().add(role);
                }
                publicRoleCombo.setValue(role);
                publicAccessIconBox.setStyle(
                        "-fx-background-color: #dcfce7; -fx-background-radius: 999;");
                Node icon = LucideIcon.GLOBE.create(17, Color.web("#15803d"), 1.8);
                publicAccessIconBox.getChildren().setAll(icon);
                publicAccessDescription.setText(switch (role) {
                    case WRITER -> "Każdy użytkownik w internecie mający link może edytować";
                    case COMMENTER -> "Każdy użytkownik w internecie mający link może komentować";
                    default -> "Każdy użytkownik w internecie mający link może wyświetlać";
                });
            } else {
                publicAccessIconBox.setStyle(
                        "-fx-background-color: #e2e8f0; -fx-background-radius: 999;");
                Node icon = LucideIcon.LOCK.create(16, Color.web("#475569"), 1.8);
                publicAccessIconBox.getChildren().setAll(icon);
                publicAccessDescription.setText("Tylko osoby z dostępem mogą otworzyć za pomocą tego linku");
            }
        } finally {
            updatingPublicControls = false;
        }
    }

    private void handlePublicAccessModeChanged() {
        if (updatingPublicControls || busy) {
            return;
        }
        String selected = publicAccessCombo.getValue();
        DrivePermission existing = findAnyonePermission();

        if (ACCESS_ANYONE.equals(selected)) {
            if (existing != null) {
                return;
            }
            PermissionRole role = publicRoleCombo.getValue() != null
                    ? publicRoleCombo.getValue()
                    : PermissionRole.READER;
            setBusy(true, "Włączanie linku publicznego...");
            executor.submit(() -> {
                try {
                    DrivePermission created = driveGateway.enablePublicLink(accountId, item.id(), role);
                    Platform.runLater(() -> {
                        upsertPermission(created);
                        refreshPublicAccessControls();
                        setBusy(false, "Włączono link publiczny (Każdy mający link — " + role.polishLabel() + ").");
                    });
                } catch (RuntimeException e) {
                    Platform.runLater(() -> {
                        refreshPublicAccessControls();
                        setBusy(false, "Błąd włączania linku publicznego: " + e.getMessage(), true);
                    });
                }
            });
        } else {
            if (existing == null) {
                return;
            }
            setBusy(true, "Wyłączanie linku publicznego...");
            executor.submit(() -> {
                try {
                    driveGateway.disablePublicLink(accountId, item.id());
                    Platform.runLater(() -> {
                        currentPermissions.removeIf(DrivePermission::isAnyone);
                        refreshPublicAccessControls();
                        setBusy(false, "Wyłączono link publiczny (dostęp ograniczony).");
                    });
                } catch (RuntimeException e) {
                    Platform.runLater(() -> {
                        refreshPublicAccessControls();
                        setBusy(false, "Błąd wyłączania linku publicznego: " + e.getMessage(), true);
                    });
                }
            });
        }
    }

    private void handlePublicRoleChanged() {
        if (updatingPublicControls || busy) {
            return;
        }
        DrivePermission existing = findAnyonePermission();
        PermissionRole newRole = publicRoleCombo.getValue();
        if (existing == null || newRole == null || newRole == existing.role()) {
            return;
        }
        setBusy(true, "Zmienianie uprawnień linku publicznego...");
        executor.submit(() -> {
            try {
                DrivePermission updated = driveGateway.updatePermissionRole(
                        accountId, item.id(), existing.id(), newRole);
                Platform.runLater(() -> {
                    upsertPermission(updated);
                    refreshPublicAccessControls();
                    setBusy(false, "Zmieniono dostęp publiczny na: " + newRole.polishLabel() + ".");
                });
            } catch (RuntimeException e) {
                Platform.runLater(() -> {
                    refreshPublicAccessControls();
                    setBusy(false, "Błąd zmiany roli linku publicznego: " + e.getMessage(), true);
                });
            }
        });
    }

    private void setBusy(boolean busy, String message) {
        setBusy(busy, message, false);
    }

    private void setBusy(boolean busy, String message, boolean isError) {
        this.busy = busy;
        spinner.setVisible(busy);
        spinner.setManaged(busy);
        emailField.setDisable(busy);
        addRoleCombo.setDisable(busy);
        shareButton.setDisable(busy);
        publicAccessCombo.setDisable(busy);
        publicRoleCombo.setDisable(busy);
        setStatus(message, isError);
    }

    private void setStatus(String message, boolean isError) {
        statusLabel.setText(message != null ? message : "");
        statusLabel.setStyle(isError
                ? "-fx-font-size: 12px; -fx-text-fill: #dc2626;"
                : "-fx-font-size: 12px; -fx-text-fill: #475569;");
    }
}
