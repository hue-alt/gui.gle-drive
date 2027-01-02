package com.example.ui;

import com.example.model.DriveItem;
import javafx.scene.control.TextInputControl;
import javafx.scene.input.KeyEvent;

//Handles global keyboard shortcuts and grid navigation for the main Drive window

public final class DriveKeyHandler {
    private final DriveBrowserController controller;

    public DriveKeyHandler(DriveBrowserController controller) {
        this.controller = controller;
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
        if (!controller.isLoggedIn()) {
            return false;
        }
        if (event.getCode() == javafx.scene.input.KeyCode.F) {
            controller.focusSearch();
            return true;
        }
        if (!controller.canInteract() || controller.isInTrash()) {
            return false;
        }
        DriveItem selected = controller.getSelectedItem();
        return switch (event.getCode()) {
            case S -> {
                if (selected == null) {
                    yield false;
                }
                controller.toggleStarred(selected);
                yield true;
            }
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
                if (event.isShiftDown()) {
                    controller.promptDownload(selected);
                } else {
                    controller.duplicateItem(selected);
                }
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
            case U -> {
                if (event.isShiftDown()) {
                    controller.promptUploadFolder();
                } else {
                    controller.promptUploadFiles();
                }
                yield true;
            }
            default -> false;
        };
    }

    private boolean handleNavigation(KeyEvent event) {
        if (!controller.isLoggedIn()) {
            return false;
        }
        DriveItemsView activeView = controller.getActiveView();
        return switch (event.getCode()) {
            case ESCAPE -> controller.handleEscape();
            case BACK_SPACE -> controller.navigateBack();
            case RIGHT -> {
                if (activeView.getItemCount() == 0) {
                    yield false;
                }
                activeView.moveSelectionRight();
                yield true;
            }
            case LEFT -> {
                if (activeView.getItemCount() == 0) {
                    yield false;
                }
                activeView.moveSelectionLeft();
                yield true;
            }
            case DOWN -> {
                if (activeView.getItemCount() == 0) {
                    yield false;
                }
                activeView.moveSelectionDown();
                yield true;
            }
            case UP -> {
                if (activeView.getItemCount() == 0) {
                    yield false;
                }
                activeView.moveSelectionUp();
                yield true;
            }
            case ENTER -> {
                if (controller.isInTrash()) {
                    yield false;
                }
                DriveItem selected = controller.getSelectedItem();
                if (selected == null) {
                    yield false;
                }
                controller.openItem(selected);
                yield true;
            }
            case DELETE -> {
                if (!controller.canInteract()) {
                    yield false;
                }
                DriveItem selected = controller.getSelectedItem();
                if (selected == null) {
                    yield false;
                }
                if (controller.isInTrash() || event.isShiftDown()) {
                    controller.promptDeletePermanently(selected);
                } else {
                    controller.promptMoveToTrash(selected);
                }
                yield true;
            }
            default -> false;
        };
    }
}
