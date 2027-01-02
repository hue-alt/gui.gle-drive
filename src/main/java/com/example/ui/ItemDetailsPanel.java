package com.example.ui;

import com.example.model.ByteSize;
import com.example.model.CloudFile;
import com.example.model.DriveItem;
import com.example.model.DriveItemDetails;
import com.example.model.DrivePermission;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.ProgressIndicator;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.Separator;
import javafx.scene.control.Tooltip;
import javafx.scene.input.Clipboard;
import javafx.scene.input.ClipboardContent;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;

import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.Comparator;
import java.util.List;
import java.util.function.Consumer;

public final class ItemDetailsPanel {
    private static final DateTimeFormatter DETAIL_DATE_FORMAT = DateTimeFormatter.ofPattern("dd.MM.yyyy HH:mm:ss")
            .withZone(ZoneId.systemDefault());

    private final VBox root;
    private final StackPane headerIconHolder = new StackPane();
    private final Label headerTitle = new Label("Szczegóły");
    private final Label headerSubtitle = new Label();
    private final VBox contentBox = new VBox(12);
    private final Label emptyLabel = new Label("Wybierz plik lub folder, aby zobaczyć szczegóły.");
    private final ScrollPane scrollPane;
    private final ProgressIndicator loadingSpinner = new ProgressIndicator();
    private final Label loadingLabel = new Label("Wczytywanie szczegółów...");
    private final HBox loadingBar;

    private final Label ownerValue = createValueLabel("—");
    private final Label sizeValue = createValueLabel("—");
    private final Label typeValue = createValueLabel("—");
    private final Label mimeValue = createMonoValueLabel("—");
    private final Label pathValue = createValueLabel("—");
    private final Label createdValue = createValueLabel("—");
    private final Label modifiedValue = createValueLabel("—");
    private final Label md5Value = createMonoValueLabel("—");
    private final Button copyMd5Button;
    private final Label descriptionValue = createValueLabel("Brak opisu");
    private final VBox permissionsListBox = new VBox(6);
    private final Button managePermissionsButton;
    private final Button copyLinkButton;

    private final Runnable onClose;
    private final Consumer<DriveItem> onManagePermissions;
    private final Consumer<DriveItem> onCopyLink;

    private DriveItem currentItem;
    private String currentMd5;

    public ItemDetailsPanel(
            Runnable onClose,
            Consumer<DriveItem> onManagePermissions,
            Consumer<DriveItem> onCopyLink) {
        this.onClose = onClose;
        this.onManagePermissions = onManagePermissions;
        this.onCopyLink = onCopyLink;

        headerIconHolder.setMinSize(28, 28);
        headerIconHolder.setPrefSize(28, 28);
        headerIconHolder.setMaxSize(28, 28);

        headerTitle.setStyle("-fx-font-size: 13.5px; -fx-font-weight: 700; -fx-text-fill: #0f172a;");
        headerTitle.setWrapText(false);
        headerTitle.setMaxWidth(210);

        headerSubtitle.setStyle("-fx-font-size: 11px; -fx-text-fill: #64748b;");

        VBox headerText = new VBox(1, headerTitle, headerSubtitle);
        HBox.setHgrow(headerText, Priority.ALWAYS);

        Button closeButton = new Button("", LucideIcon.X.create(14, Color.web("#475569"), 1.8));
        closeButton.setTooltip(new Tooltip("Zamknij panel szczegółów"));
        closeButton.setFocusTraversable(false);
        UiStyles.styleModernButton(
                closeButton,
                "-fx-background-color: transparent; -fx-padding: 5; -fx-background-radius: 6; -fx-cursor: hand;",
                "-fx-background-color: #e2e8f0; -fx-padding: 5; -fx-background-radius: 6; -fx-cursor: hand;");
        closeButton.setOnAction(e -> {
            if (this.onClose != null) {
                this.onClose.run();
            }
        });

        HBox header = new HBox(8, headerIconHolder, headerText, closeButton);
        header.setAlignment(Pos.CENTER_LEFT);
        header.setPadding(new Insets(12, 12, 10, 14));
        header.setStyle(
                "-fx-background-color: #f8fafc; -fx-border-color: transparent transparent #e2e8f0 transparent; -fx-border-width: 0 0 1 0;");

        loadingSpinner.setPrefSize(14, 14);
        loadingSpinner.setMaxSize(14, 14);
        loadingLabel.setStyle("-fx-font-size: 11.5px; -fx-text-fill: #64748b;");
        loadingBar = new HBox(6, loadingSpinner, loadingLabel);
        loadingBar.setAlignment(Pos.CENTER_LEFT);
        setLoadingVisible(false);

        copyMd5Button = new Button("", LucideIcon.COPY.create(12, Color.web("#475569"), 1.7));
        copyMd5Button.setTooltip(new Tooltip("Kopiuj sumę MD5"));
        copyMd5Button.setFocusTraversable(false);
        UiStyles.styleModernButton(
                copyMd5Button,
                "-fx-background-color: transparent; -fx-padding: 3 5 3 5; -fx-background-radius: 5; -fx-cursor: hand;",
                "-fx-background-color: #e2e8f0; -fx-padding: 3 5 3 5; -fx-background-radius: 5; -fx-cursor: hand;");
        copyMd5Button.setOnAction(e -> {
            if (currentMd5 != null && !currentMd5.isBlank()) {
                ClipboardContent cc = new ClipboardContent();
                cc.putString(currentMd5);
                Clipboard.getSystemClipboard().setContent(cc);
            }
        });
        copyMd5Button.setVisible(false);
        copyMd5Button.setManaged(false);

        HBox md5Row = new HBox(4, md5Value, copyMd5Button);
        md5Row.setAlignment(Pos.CENTER_LEFT);
        HBox.setHgrow(md5Value, Priority.ALWAYS);

        VBox metadataSection = new VBox(
                9,
                createSectionHeading("Metadane"),
                createFieldBlock("Właściciel", ownerValue),
                createFieldBlock("Rozmiar", sizeValue),
                createFieldBlock("Typ", typeValue),
                createFieldBlock("Typ MIME", mimeValue),
                createFieldBlock("Ścieżka", pathValue),
                createFieldBlock("Data utworzenia", createdValue),
                createFieldBlock("Data modyfikacji", modifiedValue),
                createFieldBlock("Suma MD5", md5Row),
                createFieldBlock("Opis", descriptionValue));

        managePermissionsButton = new Button(
                "Zarządzaj uprawnieniami",
                LucideIcon.USERS.create(13, Color.web("#1d4ed8"), 1.7));
        managePermissionsButton.setGraphicTextGap(6);
        managePermissionsButton.setMaxWidth(Double.MAX_VALUE);
        managePermissionsButton.setFocusTraversable(false);
        UiStyles.styleModernButton(
                managePermissionsButton,
                "-fx-background-color: #ffffff; -fx-text-fill: #1d4ed8; -fx-border-color: #93c5fd; -fx-border-width: 1; -fx-font-size: 12px; -fx-font-weight: 600; -fx-padding: 6 10 6 10; -fx-background-radius: 7; -fx-border-radius: 7; -fx-cursor: hand;",
                "-fx-background-color: #eff6ff; -fx-text-fill: #1d4ed8; -fx-border-color: #2563eb; -fx-border-width: 1; -fx-font-size: 12px; -fx-font-weight: 600; -fx-padding: 6 10 6 10; -fx-background-radius: 7; -fx-border-radius: 7; -fx-cursor: hand;");
        managePermissionsButton.setOnAction(e -> {
            if (currentItem != null && this.onManagePermissions != null) {
                this.onManagePermissions.accept(currentItem);
            }
        });

        copyLinkButton = new Button(
                "Kopiuj link",
                LucideIcon.LINK.create(13, Color.web("#334155"), 1.7));
        copyLinkButton.setGraphicTextGap(6);
        copyLinkButton.setMaxWidth(Double.MAX_VALUE);
        copyLinkButton.setFocusTraversable(false);
        UiStyles.styleModernButton(
                copyLinkButton,
                "-fx-background-color: #ffffff; -fx-text-fill: #334155; -fx-border-color: #cbd5e1; -fx-border-width: 1; -fx-font-size: 12px; -fx-font-weight: 600; -fx-padding: 6 10 6 10; -fx-background-radius: 7; -fx-border-radius: 7; -fx-cursor: hand;",
                "-fx-background-color: #f1f5f9; -fx-text-fill: #0f172a; -fx-border-color: #94a3b8; -fx-border-width: 1; -fx-font-size: 12px; -fx-font-weight: 600; -fx-padding: 6 10 6 10; -fx-background-radius: 7; -fx-border-radius: 7; -fx-cursor: hand;");
        copyLinkButton.setOnAction(e -> {
            if (currentItem != null && this.onCopyLink != null) {
                this.onCopyLink.accept(currentItem);
            }
        });

        VBox permissionsSection = new VBox(
                8,
                createSectionHeading("Uprawnienia"),
                permissionsListBox,
                managePermissionsButton,
                copyLinkButton);

        contentBox.setPadding(new Insets(12, 14, 16, 14));
        contentBox.getChildren().addAll(loadingBar, metadataSection, new Separator(), permissionsSection);

        scrollPane = new ScrollPane(contentBox);
        scrollPane.setFitToWidth(true);
        scrollPane.setHbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
        scrollPane.setStyle("-fx-background-color: transparent; -fx-background: transparent;");
        VBox.setVgrow(scrollPane, Priority.ALWAYS);

        emptyLabel.setWrapText(true);
        emptyLabel.setStyle("-fx-font-size: 12.5px; -fx-text-fill: #64748b; -fx-padding: 24 16 24 16;");
        emptyLabel.setAlignment(Pos.CENTER);

        StackPane bodyHost = new StackPane(scrollPane, emptyLabel);
        VBox.setVgrow(bodyHost, Priority.ALWAYS);

        root = new VBox(header, bodyHost);
        root.setPrefWidth(320);
        root.setMinWidth(280);
        root.setMaxWidth(360);
        root.setStyle(
                "-fx-background-color: #ffffff; -fx-border-color: transparent transparent transparent #e2e8f0; -fx-border-width: 0 0 0 1;");

        setVisible(false);
        showEmpty();
    }

    public VBox getRoot() {
        return root;
    }

    public boolean isVisible() {
        return root.isVisible();
    }

    public void setVisible(boolean visible) {
        root.setVisible(visible);
        root.setManaged(visible);
    }

    public void showEmpty() {
        this.currentItem = null;
        this.currentMd5 = null;
        headerIconHolder.getChildren().setAll(LucideIcon.INFO.create(18, Color.web("#64748b"), 1.7));
        headerTitle.setText("Szczegóły");
        headerSubtitle.setText("Brak zaznaczenia");
        scrollPane.setVisible(false);
        emptyLabel.setVisible(true);
        setLoadingVisible(false);
    }

    public void showItemPreview(DriveItem item, String itemPath) {
        if (item == null) {
            showEmpty();
            return;
        }
        this.currentItem = item;
        scrollPane.setVisible(true);
        emptyLabel.setVisible(false);
        scrollPane.setVvalue(0);

        headerIconHolder.getChildren().setAll(UiStyles.createItemIcon(item, 22, 1.5));
        headerTitle.setText(item.name());
        headerTitle.setTooltip(new Tooltip(item.name()));
        headerSubtitle.setText(UiStyles.formatType(item));

        ownerValue.setText("Wczytywanie...");
        sizeValue.setText(formatSize(item.displaySize(), item.isNavigable()));
        typeValue.setText(UiStyles.formatType(item));
        mimeValue.setText(item.mimeType() != null ? item.mimeType().mimeType() : "—");
        pathValue.setText(itemPath != null && !itemPath.isBlank() ? itemPath : "—");
        createdValue.setText("Wczytywanie...");
        modifiedValue.setText(formatInstant(item.modifiedTime()));

        String md5 = (item instanceof CloudFile cf) ? cf.md5Checksum() : null;
        setMd5(md5);

        descriptionValue.setText(item.description() != null && !item.description().isBlank()
                ? item.description()
                : "Brak opisu");

        managePermissionsButton.setVisible(!item.trashed());
        managePermissionsButton.setManaged(!item.trashed());
        copyLinkButton.setVisible(!item.trashed());
        copyLinkButton.setManaged(!item.trashed());

        permissionsListBox.getChildren().setAll(createMutedLabel("Wczytywanie uprawnień..."));
        setLoadingVisible(true);
    }

    public void applyDetails(DriveItem item, DriveItemDetails details) {
        if (currentItem == null || item == null || !currentItem.id().equals(item.id())) {
            return;
        }
        setLoadingVisible(false);
        if (details == null) {
            ownerValue.setText("Nie udało się wczytać");
            createdValue.setText("—");
            permissionsListBox.getChildren().setAll(createMutedLabel("Nie udało się wczytać uprawnień."));
            return;
        }

        ownerValue.setText(details.ownerLabel());
        if (details.size().isKnown()) {
            sizeValue.setText(formatSize(details.size(), item.isNavigable()));
        }
        if (details.mimeType() != null) {
            mimeValue.setText(details.mimeType());
        }
        createdValue.setText(formatInstant(details.createdTime()));
        if (details.modifiedTime() != null) {
            modifiedValue.setText(formatInstant(details.modifiedTime()));
        }
        if (details.md5Checksum() != null) {
            setMd5(details.md5Checksum());
        }
        descriptionValue.setText(details.description() != null
                ? details.description()
                : "Brak opisu");

        renderPermissions(details.permissions());
    }

    public void showDetailsError(DriveItem item, String message) {
        if (currentItem == null || item == null || !currentItem.id().equals(item.id())) {
            return;
        }
        setLoadingVisible(false);
        ownerValue.setText("Niedostępne");
        createdValue.setText("—");
        Label err = new Label("Nie udało się pobrać pełnych szczegółów: " + message);
        err.setWrapText(true);
        err.setStyle("-fx-font-size: 11.5px; -fx-text-fill: #dc2626;");
        permissionsListBox.getChildren().setAll(err);
    }

    private void renderPermissions(List<DrivePermission> permissions) {
        permissionsListBox.getChildren().clear();
        if (permissions == null || permissions.isEmpty()) {
            permissionsListBox.getChildren().add(createMutedLabel("Brak informacji o uprawnieniach."));
            return;
        }

        DrivePermission anyone = permissions.stream()
                .filter(DrivePermission::isAnyone)
                .findFirst()
                .orElse(null);

        HBox linkBadge = new HBox(8);
        linkBadge.setAlignment(Pos.CENTER_LEFT);
        linkBadge.setPadding(new Insets(7, 9, 7, 9));
        if (anyone != null) {
            linkBadge.setStyle(
                    "-fx-background-color: #f0fdf4; -fx-border-color: #bbf7d0; -fx-border-radius: 7; -fx-background-radius: 7;");
            Label txt = new Label("Link publiczny: " + anyone.role().polishLabel());
            txt.setStyle("-fx-font-size: 11.5px; -fx-font-weight: 600; -fx-text-fill: #15803d;");
            linkBadge.getChildren().addAll(LucideIcon.GLOBE.create(14, Color.web("#15803d"), 1.8), txt);
        } else {
            linkBadge.setStyle(
                    "-fx-background-color: #f8fafc; -fx-border-color: #e2e8f0; -fx-border-radius: 7; -fx-background-radius: 7;");
            Label txt = new Label("Dostęp ograniczony");
            txt.setStyle("-fx-font-size: 11.5px; -fx-font-weight: 600; -fx-text-fill: #475569;");
            linkBadge.getChildren().addAll(LucideIcon.LOCK.create(13, Color.web("#475569"), 1.8), txt);
        }
        permissionsListBox.getChildren().add(linkBadge);

        List<DrivePermission> direct = permissions.stream()
                .filter(p -> !p.isAnyone())
                .sorted(Comparator
                        .comparing((DrivePermission p) -> !p.isOwner())
                        .thenComparing(DrivePermission::principalLabel, String.CASE_INSENSITIVE_ORDER))
                .toList();

        for (DrivePermission perm : direct) {
            HBox row = new HBox(6);
            row.setAlignment(Pos.CENTER_LEFT);
            row.setPadding(new Insets(5, 8, 5, 8));
            row.setStyle(
                    "-fx-background-color: #f8fafc; -fx-border-color: #e2e8f0; -fx-border-radius: 6; -fx-background-radius: 6;");

            Label who = new Label(perm.principalLabel());
            who.setStyle("-fx-font-size: 11.5px; -fx-text-fill: #0f172a;");
            who.setTooltip(new Tooltip(perm.principalLabel()));
            who.setMaxWidth(170);

            Region spacer = new Region();
            HBox.setHgrow(spacer, Priority.ALWAYS);

            Label role = new Label(perm.role().polishLabel());
            role.setStyle(
                    "-fx-font-size: 10.5px; -fx-font-weight: 600; -fx-text-fill: #475569; -fx-background-color: #e2e8f0; -fx-padding: 2 6 2 6; -fx-background-radius: 999;");
            role.setMinWidth(Region.USE_PREF_SIZE);

            row.getChildren().addAll(who, spacer, role);
            permissionsListBox.getChildren().add(row);
        }
    }

    private void setMd5(String md5) {
        this.currentMd5 = (md5 != null && !md5.isBlank()) ? md5.trim() : null;
        if (this.currentMd5 != null) {
            md5Value.setText(this.currentMd5);
            copyMd5Button.setVisible(true);
            copyMd5Button.setManaged(true);
        } else {
            md5Value.setText("—");
            copyMd5Button.setVisible(false);
            copyMd5Button.setManaged(false);
        }
    }

    private void setLoadingVisible(boolean visible) {
        loadingBar.setVisible(visible);
        loadingBar.setManaged(visible);
    }

    private static String formatSize(ByteSize size, boolean isFolder) {
        if (isFolder || size == null || !size.isKnown()) {
            return "—";
        }
        return size.formatted() + " (" + size.bytes() + " B)";
    }

    private static String formatInstant(Instant instant) {
        if (instant == null || instant.equals(Instant.EPOCH)) {
            return "—";
        }
        return DETAIL_DATE_FORMAT.format(instant);
    }

    private static Label createSectionHeading(String text) {
        Label label = new Label(text);
        label.setStyle("-fx-font-size: 12px; -fx-font-weight: 700; -fx-text-fill: #0f172a;");
        return label;
    }

    private static VBox createFieldBlock(String title, Node valueNode) {
        Label key = new Label(title);
        key.setStyle("-fx-font-size: 10.5px; -fx-font-weight: 600; -fx-text-fill: #64748b;");
        return new VBox(2, key, valueNode);
    }

    private static Label createValueLabel(String initial) {
        Label label = new Label(initial);
        label.setWrapText(true);
        label.setStyle("-fx-font-size: 12px; -fx-text-fill: #1e293b;");
        return label;
    }

    private static Label createMonoValueLabel(String initial) {
        Label label = new Label(initial);
        label.setWrapText(true);
        label.setStyle("-fx-font-size: 11px; -fx-text-fill: #334155; -fx-font-family: 'Consolas', monospace;");
        return label;
    }

    private static Label createMutedLabel(String text) {
        Label label = new Label(text);
        label.setWrapText(true);
        label.setStyle("-fx-font-size: 11.5px; -fx-text-fill: #64748b;");
        return label;
    }
}
