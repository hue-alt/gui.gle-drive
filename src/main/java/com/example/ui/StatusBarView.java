package com.example.ui;

import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.control.Label;
import javafx.scene.control.ProgressBar;
import javafx.scene.control.ProgressIndicator;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;

public final class StatusBarView {
    private static final double UPLOAD_BAR_WIDTH = 180.0;

    private final HBox root;
    private final ProgressIndicator progressIndicator;
    private final Label statusLabel;
    private final ProgressBar uploadProgressBar;
    private final Label uploadPercentLabel;

    public StatusBarView() {
        progressIndicator = new ProgressIndicator();
        progressIndicator.setPrefSize(18, 18);
        progressIndicator.setMaxSize(18, 18);
        progressIndicator.setVisible(false);

        statusLabel = new Label("Gotowe");
        statusLabel.setStyle("-fx-font-size: 12.5px; -fx-text-fill: #334155;");

        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);

        uploadProgressBar = new ProgressBar(0.0);
        uploadProgressBar.getStyleClass().add("upload-progress-bar");
        uploadProgressBar.setPrefWidth(UPLOAD_BAR_WIDTH);
        uploadProgressBar.setMinWidth(UPLOAD_BAR_WIDTH);
        uploadProgressBar.setMaxWidth(UPLOAD_BAR_WIDTH);
        uploadProgressBar.setPrefHeight(8);
        uploadProgressBar.setMinHeight(8);
        uploadProgressBar.setMaxHeight(8);
        uploadProgressBar.setVisible(false);
        uploadProgressBar.setManaged(false);

        uploadPercentLabel = new Label("");
        uploadPercentLabel.setMinWidth(34);
        uploadPercentLabel.setAlignment(Pos.CENTER_RIGHT);
        uploadPercentLabel.setStyle("-fx-font-size: 12px; -fx-font-weight: 600; -fx-text-fill: #1d4ed8;");
        uploadPercentLabel.setVisible(false);
        uploadPercentLabel.setManaged(false);

        root = new HBox(10, progressIndicator, statusLabel, spacer, uploadProgressBar, uploadPercentLabel);
        root.setAlignment(Pos.CENTER_LEFT);
        root.setPadding(new Insets(8, 16, 8, 16));
        root.setStyle(
                "-fx-background-color: #f8fafc; -fx-border-color: #e2e8f0 transparent transparent transparent; -fx-border-width: 1 0 0 0;");
    }

    public HBox getRoot() {
        return root;
    }

    public void setStatus(String message) {
        statusLabel.setText(message);
    }

    public void setBusy(boolean busy, String message) {
        progressIndicator.setVisible(busy);
        statusLabel.setText(message);
    }

    public void setUploadProgress(double progress, String message) {
        progressIndicator.setVisible(true);
        uploadProgressBar.setVisible(true);
        uploadProgressBar.setManaged(true);
        uploadProgressBar.setProgress(progress);

        if (progress >= 0.0) {
            int percent = (int) Math.round(Math.max(0.0, Math.min(1.0, progress)) * 100.0);
            uploadPercentLabel.setText(percent + "%");
            uploadPercentLabel.setVisible(true);
            uploadPercentLabel.setManaged(true);
        } else {
            uploadPercentLabel.setText("");
            uploadPercentLabel.setVisible(false);
            uploadPercentLabel.setManaged(false);
        }
        statusLabel.setText(message);
    }

    public void hideUploadProgress() {
        uploadProgressBar.setVisible(false);
        uploadProgressBar.setManaged(false);
        uploadProgressBar.setProgress(0.0);
        uploadPercentLabel.setText("");
        uploadPercentLabel.setVisible(false);
        uploadPercentLabel.setManaged(false);
    }
}
