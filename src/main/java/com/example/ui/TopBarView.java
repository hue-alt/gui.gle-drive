package com.example.ui;

import com.example.model.AccountProfile;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;

public final class TopBarView {
    private static final double QUOTA_BAR_WIDTH = 120.0;

    private final HBox root;
    private final Button loginButton;
    private final Button refreshButton;
    private final Button logoutButton;
    private final Label accountLabel;
    private final VBox quotaBox;
    private final Label quotaLabel;
    private final Region quotaFill;

    public TopBarView(Runnable onLoginOrRefresh, Runnable onLogout) {
        loginButton = new Button("Zaloguj się przez Google", LucideIcon.LOG_IN.create(15, Color.WHITE, 1.8));
        loginButton.setGraphicTextGap(8);
        UiStyles.styleModernButton(
                loginButton,
                "-fx-background-color: #2563eb; -fx-text-fill: #ffffff; -fx-font-size: 13px; -fx-font-weight: 600; -fx-padding: 8 14 8 14; -fx-background-radius: 8; -fx-cursor: hand;",
                "-fx-background-color: #1d4ed8; -fx-text-fill: #ffffff; -fx-font-size: 13px; -fx-font-weight: 600; -fx-padding: 8 14 8 14; -fx-background-radius: 8; -fx-cursor: hand;");
        loginButton.setOnAction(e -> onLoginOrRefresh.run());

        refreshButton = new Button("Odśwież", LucideIcon.REFRESH_CW.create(14, Color.web("#334155"), 1.7));
        refreshButton.setGraphicTextGap(7);
        refreshButton.setDisable(true);
        UiStyles.styleModernButton(
                refreshButton,
                "-fx-background-color: #ffffff; -fx-text-fill: #1e293b; -fx-border-color: #cbd5e1; -fx-border-width: 1; -fx-font-size: 13px; -fx-font-weight: 600; -fx-padding: 7 14 7 14; -fx-background-radius: 8; -fx-border-radius: 8; -fx-cursor: hand;",
                "-fx-background-color: #f1f5f9; -fx-text-fill: #0f172a; -fx-border-color: #94a3b8; -fx-border-width: 1; -fx-font-size: 13px; -fx-font-weight: 600; -fx-padding: 7 14 7 14; -fx-background-radius: 8; -fx-border-radius: 8; -fx-cursor: hand;");
        refreshButton.setOnAction(e -> onLoginOrRefresh.run());

        logoutButton = new Button("Wyloguj", LucideIcon.LOG_OUT.create(14, Color.web("#dc2626"), 1.7));
        logoutButton.setGraphicTextGap(7);
        UiStyles.styleModernButton(
                logoutButton,
                "-fx-background-color: #ffffff; -fx-text-fill: #dc2626; -fx-border-color: #fecaca; -fx-border-width: 1; -fx-font-size: 13px; -fx-font-weight: 600; -fx-padding: 7 14 7 14; -fx-background-radius: 8; -fx-border-radius: 8; -fx-cursor: hand;",
                "-fx-background-color: #fef2f2; -fx-text-fill: #b91c1c; -fx-border-color: #f87171; -fx-border-width: 1; -fx-font-size: 13px; -fx-font-weight: 600; -fx-padding: 7 14 7 14; -fx-background-radius: 8; -fx-border-radius: 8; -fx-cursor: hand;");
        logoutButton.setOnAction(e -> onLogout.run());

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

        root = new HBox(8, loginButton, refreshButton, logoutButton, spacer, accountBox);
        root.setAlignment(Pos.CENTER_LEFT);
        root.setPadding(new Insets(12, 16, 12, 16));
        root.setStyle(
                "-fx-background-color: #ffffff; -fx-border-color: transparent transparent #e2e8f0 transparent; -fx-border-width: 0 0 1 0;");
    }

    public HBox getRoot() {
        return root;
    }

    public void setAccountText(String text) {
        accountLabel.setText(text);
    }

    public void updateQuota(AccountProfile profile) {
        double ratio = Math.max(0.0, Math.min(1.0, profile.quota().usageRatio()));
        int usedPercent = (int) Math.round(ratio * 100.0);

        quotaLabel.setText(profile.quota().summary() + "  (" + usedPercent + "%)");
        double fillWidth = ratio <= 0 ? 0 : Math.max(6.0, QUOTA_BAR_WIDTH * ratio);
        quotaFill.setMinWidth(fillWidth);
        quotaFill.setPrefWidth(fillWidth);
        quotaFill.setMaxWidth(fillWidth);

        String fillColor = ratio >= 0.9 ? "#ef4444" : (ratio >= 0.7 ? "#f59e0b" : "#2563eb");
        quotaFill.setStyle("-fx-background-color: " + fillColor + "; -fx-background-radius: 999;");
    }

    public void setAuthenticated(boolean authenticated) {
        loginButton.setVisible(!authenticated);
        loginButton.setManaged(!authenticated);
        loginButton.setDisable(authenticated);

        logoutButton.setVisible(authenticated);
        logoutButton.setManaged(authenticated);
        logoutButton.setDisable(!authenticated);

        refreshButton.setDisable(!authenticated);

        quotaBox.setVisible(authenticated);
        quotaBox.setManaged(authenticated);
    }

    public void setBusy(boolean busy) {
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

    public void enableAuthButtons() {
        loginButton.setDisable(false);
        logoutButton.setDisable(false);
    }
}
