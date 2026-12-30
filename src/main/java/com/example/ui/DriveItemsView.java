package com.example.ui;

import com.example.model.DriveItem;
import com.example.model.ItemId;
import javafx.scene.Node;

import java.util.List;
import java.util.function.Function;

//Common interface for displaying Drive items in either Grid (tiles) or List (table) mode

public interface DriveItemsView {
    Node getRoot();

    int getItemCount();

    boolean hasSelection();

    DriveItem getSelectedItem();

    void setCutItemId(ItemId cutItemId);

    void render(
            List<DriveItem> visibleItems,
            boolean isLoggedIn,
            String emptyMessage,
            Function<DriveItem, String> locationProvider);

    void selectItemById(ItemId itemId);

    void clearSelection();

    void moveSelectionRight();

    void moveSelectionLeft();

    void moveSelectionDown();

    void moveSelectionUp();
}
