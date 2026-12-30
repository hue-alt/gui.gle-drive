package com.example.ui;

import com.example.model.DriveItem;
import javafx.scene.control.TextInputControl;
import javafx.scene.input.KeyEvent;

//Handles global keyboard shortcuts and grid navigation for the main Drive window.

public final class DriveKeyHandler {
    private final DriveBrowserController controller;
    private final DriveGridView gridView;

    public DriveKeyHandler(DriveBrowserController controller, DriveGridView gridView) {
        this.controller = controller;
        this.gridView = gridView;
    }

    public void handle(KeyEvent event) {
        if (event.getTarget() instanceof TextInputControl) {
            return;
        }
        if (event.isShortcutDown()) {
            if (handleShortcut(event)) {
                event.consume();
            }
            return;
        }
        if (handleNavigation(event)) {
            event.consume();
        }
    }

    private boolean handleShortcut(KeyEvent event) {
        if (!controller.canInteract()) {
            return false;
        }
        DriveItem selected = gridView.getSelectedItem();
        return switch (event.getCode()) {
            case M -> {
                if (selected == null) {
                    yield false;
                }
                controller.promptMove(selected);
                yield true;
            }
            case C -> {
                if (selected == null) {
                    yield false;
                }
                controller.copyItemToClipboard(selected);
                yield true;
            }
            case D -> {
                if (selected == null) {
                    yield false;
                }
                controller.duplicateItem(selected);
                yield true;
            }
            case X -> {
                if (selected == null) {
                    yield false;
                }
                controller.cutItem(selected);
                yield true;
            }
            case V -> {
                if (!controller.canPasteIntoCurrentFolder()) {
                    yield false;
                }
                controller.pasteClipboardIntoCurrentFolder();
                yield true;
            }
            default -> false;
        };
    }

    private boolean handleNavigation(KeyEvent event) {
        if (!controller.isLoggedIn()) {
            return false;
        }
        return switch (event.getCode()) {
            case ESCAPE -> controller.handleEscape();
            case BACK_SPACE -> controller.navigateBack();
            case RIGHT -> {
                if (gridView.getItemCount() == 0) {
                    yield false;
                }
                gridView.moveSelectionRight();
                yield true;
            }
            case LEFT -> {
                if (gridView.getItemCount() == 0) {
                    yield false;
                }
                gridView.moveSelectionLeft();
                yield true;
            }
            case DOWN -> {
                if (gridView.getItemCount() == 0) {
                    yield false;
                }
                gridView.moveSelectionDown();
                yield true;
            }
            case UP -> {
                if (gridView.getItemCount() == 0) {
                    yield false;
                }
                gridView.moveSelectionUp();
                yield true;
            }
            case ENTER -> {
                DriveItem selected = gridView.getSelectedItem();
                if (selected == null || !selected.isNavigable()) {
                    yield false;
                }
                controller.enterFolder(selected.id());
                yield true;
            }
            default -> false;
        };
    }
}
