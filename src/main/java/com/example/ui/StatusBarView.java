package com.example.ui;

import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.control.Label;
import javafx.scene.control.ProgressIndicator;
import javafx.scene.layout.HBox;

public final class StatusBarView {
    private final HBox root;
    private final ProgressIndicator progressIndicator;
    private final Label statusLabel;

    public StatusBarView() {
        progressIndicator = new ProgressIndicator();
        progressIndicator.setPrefSize(18, 18);
        progressIndicator.setMaxSize(18, 18);
        progressIndicator.setVisible(false);

        statusLabel = new Label("Gotowe");

        root = new HBox(10, progressIndicator, statusLabel);
        root.setAlignment(Pos.CENTER_LEFT);
        root.setPadding(new Insets(8, 16, 8, 16));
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
}
