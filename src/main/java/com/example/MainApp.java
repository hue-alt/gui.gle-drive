package com.example;

import com.example.google.GoogleAuthService;
import com.example.google.GoogleDriveGateway;
import com.example.model.AccountId;
import com.example.ui.DriveBrowserController;
import com.example.ui.DriveGridView;
import com.example.ui.DriveKeyHandler;
import com.example.ui.DriveListView;
import com.example.ui.FilterToolbarView;
import com.example.ui.ItemDetailsPanel;
import com.example.ui.PathBarView;
import com.example.ui.StatusBarView;
import com.example.ui.TopBarView;
import com.example.ui.UiStyles;
import javafx.application.Application;
import javafx.scene.Scene;
import javafx.scene.image.Image;
import javafx.scene.input.Dragboard;
import javafx.scene.input.KeyEvent;
import javafx.scene.input.TransferMode;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.Priority;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.text.Font;
import javafx.stage.Stage;

import java.io.InputStream;
import java.net.URL;
import java.nio.file.Path;
import java.util.List;

public class MainApp extends Application {

    private static final AccountId DEFAULT_ACCOUNT = new AccountId("default");

    private DriveBrowserController controller;

    @Override
    public void start(Stage stage) {
        loadFonts();

        stage.setTitle("Gui.gle drive");
        stage.setMinWidth(860);
        stage.setMinHeight(520);
        loadAppIcon(stage);

        GoogleAuthService authService = new GoogleAuthService();
        GoogleDriveGateway driveGateway = new GoogleDriveGateway(authService);
        controller = new DriveBrowserController(DEFAULT_ACCOUNT, authService, driveGateway);

        TopBarView topBarView = new TopBarView(
                controller::loadFromGoogleDrive,
                controller::logout,
                controller::switchSection);
        StatusBarView statusBarView = new StatusBarView();

        PathBarView pathBarView = new PathBarView(
                controller::navigateBack,
                controller::navigateForward,
                controller::enterFolder,
                controller::promptUploadFiles,
                controller::promptUploadFolder,
                controller::promptCreateFolder,
                () -> controller.promptDownload(controller.getSelectedItem()),
                () -> controller.toggleStarred(controller.getSelectedItem()),
                () -> controller.duplicateItem(controller.getSelectedItem()),
                () -> controller.promptMove(controller.getSelectedItem()),
                () -> controller.promptRename(controller.getSelectedItem()),
                controller::toggleDetailsPanel,
                () -> controller.promptMoveToTrash(controller.getSelectedItem()),
                () -> controller.promptRestoreFromTrash(controller.getSelectedItem()),
                () -> controller.promptDeletePermanently(controller.getSelectedItem()),
                controller::promptEmptyTrash,
                controller::canMoveById,
                controller::moveItem,
                controller::canAcceptExternalDrop,
                controller::uploadPathsToFolder,
                controller::hideExternalDropOverlay);

        FilterToolbarView filterToolbarView = new FilterToolbarView(
                controller::onFilterCriteriaChanged,
                controller::switchViewMode,
                controller::getLiveSuggestions,
                controller::formatItemParentPath,
                controller::handleSuggestionSelected);

        DriveGridView gridView = new DriveGridView(
                controller::enterFolder,
                controller::openItem,
                controller::promptDownload,
                controller::promptExportWorkspaceDoc,
                controller::promptUploadFiles,
                controller::promptUploadFolder,
                controller::promptCreateFolder,
                controller::promptMove,
                controller::promptCreateShortcut,
                controller::copyItemLink,
                controller::copyItemDownloadLink,
                controller::promptManagePermissions,
                controller::showItemDetails,
                controller::copyItemToClipboard,
                controller::duplicateItem,
                controller::cutItem,
                controller::pasteClipboardIntoCurrentFolder,
                controller::canPasteIntoCurrentFolder,
                controller::promptRename,
                controller::promptEditDescription,
                controller::promptMoveToTrash,
                controller::promptRestoreFromTrash,
                controller::promptDeletePermanently,
                controller::promptEmptyTrash,
                controller::toggleStarred,
                controller::changeFolderColor,
                controller::isInTrash,
                controller::isInMyDrive,
                controller::hasTrashItems,
                controller::canMoveById,
                controller::moveItem,
                controller::uploadPathsToFolder,
                controller::hideExternalDropOverlay,
                hasSelection -> controller.updateActionButtonsState(),
                controller::canInteract);

        DriveListView listView = new DriveListView(
                controller::enterFolder,
                controller::openItem,
                controller::promptDownload,
                controller::promptExportWorkspaceDoc,
                controller::promptUploadFiles,
                controller::promptUploadFolder,
                controller::promptCreateFolder,
                controller::promptMove,
                controller::promptCreateShortcut,
                controller::copyItemLink,
                controller::copyItemDownloadLink,
                controller::promptManagePermissions,
                controller::showItemDetails,
                controller::copyItemToClipboard,
                controller::duplicateItem,
                controller::cutItem,
                controller::pasteClipboardIntoCurrentFolder,
                controller::canPasteIntoCurrentFolder,
                controller::promptRename,
                controller::promptEditDescription,
                controller::promptMoveToTrash,
                controller::promptRestoreFromTrash,
                controller::promptDeletePermanently,
                controller::promptEmptyTrash,
                controller::toggleStarred,
                controller::changeFolderColor,
                controller::isInTrash,
                controller::isInMyDrive,
                controller::hasTrashItems,
                controller::canMoveById,
                controller::moveItem,
                controller::uploadPathsToFolder,
                controller::hideExternalDropOverlay,
                hasSelection -> controller.updateActionButtonsState(),
                controller::canInteract);

        StackPane contentHost = new StackPane();
        VBox.setVgrow(contentHost, Priority.ALWAYS);

        ItemDetailsPanel detailsPanel = new ItemDetailsPanel(
                controller::closeDetailsPanel,
                controller::promptManagePermissions,
                controller::copyItemLink);

        controller.attachViews(
                topBarView, pathBarView, filterToolbarView, gridView, listView, contentHost, statusBarView, detailsPanel);
        controller.renderBreadcrumbs();
        controller.updateActionButtonsState();

        VBox centerArea = new VBox(pathBarView.getRoot(), filterToolbarView.getRoot(), contentHost);

        BorderPane root = new BorderPane();
        root.setTop(topBarView.getRoot());
        root.setCenter(centerArea);
        root.setRight(detailsPanel.getRoot());
        root.setBottom(statusBarView.getRoot());

        // Fallback drop target: files/folders dropped anywhere outside a hovered folder upload to the current folder.
        root.setOnDragOver(e -> {
            Dragboard db = e.getDragboard();
            if (UiStyles.hasExternalFiles(db) && controller.canAcceptExternalDrop()) {
                e.acceptTransferModes(TransferMode.COPY);
                controller.showCurrentFolderDropOverlay();
                e.consume();
            }
        });
        root.setOnDragExited(e -> {
            controller.hideExternalDropOverlay();
            e.consume();
        });
        root.setOnDragDropped(e -> {
            Dragboard db = e.getDragboard();
            boolean success = false;
            if (UiStyles.hasExternalFiles(db) && controller.canAcceptExternalDrop()) {
                List<Path> paths = UiStyles.extractExternalPaths(db);
                if (!paths.isEmpty()) {
                    controller.uploadDroppedPathsToCurrentFolder(paths);
                    success = true;
                }
            }
            controller.hideExternalDropOverlay();
            e.setDropCompleted(success);
            e.consume();
        });

        Scene scene = new Scene(root, 1020, 640);
        URL stylesheet = MainApp.class.getResource("/styles/app.css");
        if (stylesheet != null) {
            scene.getStylesheets().add(stylesheet.toExternalForm());
        }
        DriveKeyHandler keyHandler = new DriveKeyHandler(controller);
        scene.addEventFilter(KeyEvent.KEY_PRESSED, keyHandler::handle);

        stage.setScene(scene);
        stage.show();

        controller.checkExistingSession();
    }

    @Override
    public void stop() {
        if (controller != null) {
            controller.shutdown();
        }
    }

    private void loadAppIcon(Stage stage) {
        try (InputStream iconStream = MainApp.class.getResourceAsStream("/images/app-icon.png")) {
            if (iconStream != null) {
                stage.getIcons().add(new Image(iconStream));
            }
        } catch (Exception ignored) {
        }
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

    public static void main(String[] args) {
        launch(args);
    }
}
