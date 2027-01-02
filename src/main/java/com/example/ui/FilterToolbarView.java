package com.example.ui;

import com.example.core.DriveFilterCriteria.SearchScope;
import com.example.core.DriveFilterCriteria.TypeFilter;
import com.example.core.DriveSection;
import com.example.core.SortDirection;
import com.example.core.SortOptions;
import com.example.model.DriveItem;
import javafx.collections.FXCollections;
import javafx.geometry.Bounds;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.ListCell;
import javafx.scene.control.ListView;
import javafx.scene.control.TextField;
import javafx.scene.control.Tooltip;
import javafx.scene.input.KeyCode;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;
import javafx.stage.Popup;

import java.util.List;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Supplier;

//Toolbar providing live search with suggestions (local/global), file type filtering,
// sort field & direction controls, and Grid <-> List view toggle
public final class FilterToolbarView {

    public enum ViewMode {
        GRID,
        LIST
    }

    private static final String SEGMENT_ACTIVE_STYLE = "-fx-background-color: #eff6ff; -fx-text-fill: #1d4ed8; -fx-font-size: 12px; -fx-font-weight: 600; -fx-padding: 5 9 5 9; -fx-background-radius: 6; -fx-cursor: hand; -fx-font-family: 'Plus Jakarta Sans';";
    private static final String SEGMENT_INACTIVE_STYLE = "-fx-background-color: transparent; -fx-text-fill: #475569; -fx-font-size: 12px; -fx-font-weight: 500; -fx-padding: 5 9 5 9; -fx-background-radius: 6; -fx-cursor: hand; -fx-font-family: 'Plus Jakarta Sans';";
    private static final String VIEW_BTN_ACTIVE_STYLE = "-fx-background-color: #eff6ff; -fx-padding: 5 8 5 8; -fx-background-radius: 6; -fx-cursor: hand;";
    private static final String VIEW_BTN_INACTIVE_STYLE = "-fx-background-color: transparent; -fx-padding: 5 8 5 8; -fx-background-radius: 6; -fx-cursor: hand;";

    private final HBox root;
    private final TextField searchField;
    private final Button clearSearchButton;
    private final Button folderScopeButton;
    private final Button globalScopeButton;
    private final HBox scopeToggle;
    private final ComboBox<TypeFilter> typeFilterCombo;
    private final ComboBox<SortOptions> sortFieldCombo;
    private final Button sortDirectionButton;
    private final Button gridViewButton;
    private final Button listViewButton;

    private final Popup suggestionsPopup;
    private final ListView<DriveItem> suggestionsList;

    private SearchScope searchScope = SearchScope.CURRENT_FOLDER;
    private SortDirection sortDirection = SortDirection.ASC;
    private ViewMode viewMode = ViewMode.GRID;
    private DriveSection activeSection = DriveSection.MYSECTION;
    private boolean suppressSuggestions = false;

    private final Runnable onCriteriaChanged;
    private final Consumer<ViewMode> onViewModeChanged;
    private final Supplier<List<DriveItem>> suggestionsSupplier;
    private final Function<DriveItem, String> suggestionPathProvider;
    private final Consumer<DriveItem> onSuggestionSelected;

    public FilterToolbarView(
            Runnable onCriteriaChanged,
            Consumer<ViewMode> onViewModeChanged,
            Supplier<List<DriveItem>> suggestionsSupplier,
            Function<DriveItem, String> suggestionPathProvider,
            Consumer<DriveItem> onSuggestionSelected) {
        this.onCriteriaChanged = onCriteriaChanged;
        this.onViewModeChanged = onViewModeChanged;
        this.suggestionsSupplier = suggestionsSupplier;
        this.suggestionPathProvider = suggestionPathProvider;
        this.onSuggestionSelected = onSuggestionSelected;

        // Search input + icon + clear button
        searchField = new TextField();
        searchField.setPromptText("Szukaj po nazwie... (Ctrl+F)");
        searchField.setPrefWidth(220);
        searchField.setMinWidth(150);
        searchField.setStyle(
                "-fx-background-color: #ffffff; -fx-border-color: #cbd5e1; -fx-border-width: 1; -fx-border-radius: 7; -fx-background-radius: 7; -fx-padding: 5 26 5 28; -fx-font-size: 12.5px; -fx-font-family: 'Plus Jakarta Sans';");

        Node searchIcon = LucideIcon.SEARCH.create(14, Color.web("#94a3b8"), 1.7);
        searchIcon.setMouseTransparent(true);

        clearSearchButton = new Button("", LucideIcon.X.create(13, Color.web("#64748b"), 1.8));
        clearSearchButton.setFocusTraversable(false);
        clearSearchButton.setTooltip(new Tooltip("Wyczyść wyszukiwanie"));
        clearSearchButton.setStyle(
                "-fx-background-color: transparent; -fx-padding: 2; -fx-cursor: hand;");
        clearSearchButton.setVisible(false);
        clearSearchButton.setManaged(false);
        clearSearchButton.setOnAction(e -> clearSearch());

        StackPane searchBox = new StackPane(searchField, searchIcon, clearSearchButton);
        StackPane.setAlignment(searchIcon, Pos.CENTER_LEFT);
        StackPane.setMargin(searchIcon, new Insets(0, 0, 0, 9));
        StackPane.setAlignment(clearSearchButton, Pos.CENTER_RIGHT);
        StackPane.setMargin(clearSearchButton, new Insets(0, 6, 0, 0));
        HBox.setHgrow(searchBox, Priority.SOMETIMES);

        // Live suggestions popup
        suggestionsList = new ListView<>();
        suggestionsList.setPrefWidth(320);
        suggestionsList.setMaxHeight(260);
        suggestionsList.setStyle(
                "-fx-background-color: #ffffff; -fx-border-color: #cbd5e1; -fx-border-width: 1; -fx-border-radius: 8; -fx-background-radius: 8; -fx-effect: dropshadow(gaussian, rgba(15,23,42,0.14), 12, 0, 0, 4); -fx-font-family: 'Plus Jakarta Sans';");
        suggestionsList.setCellFactory(lv -> new ListCell<>() {
            @Override
            protected void updateItem(DriveItem item, boolean empty) {
                super.updateItem(item, empty);
                if (empty || item == null) {
                    setGraphic(null);
                    setText(null);
                    return;
                }
                Node icon = UiStyles.iconFor(item).create(16, UiStyles.iconColorFor(item), 1.5);
                Label nameLabel = new Label(item.name());
                nameLabel.setStyle(
                        "-fx-font-size: 12.5px; -fx-font-weight: 600; -fx-text-fill: #0f172a; -fx-font-family: 'Plus Jakarta Sans';");
                String meta = UiStyles.formatType(item);
                String path = suggestionPathProvider.apply(item);
                if (path != null && !path.isBlank()) {
                    meta = meta + " • " + path;
                }
                Label metaLabel = new Label(meta);
                metaLabel.setStyle(
                        "-fx-font-size: 10.5px; -fx-text-fill: #64748b; -fx-font-family: 'Plus Jakarta Sans';");
                VBox textBox = new VBox(1, nameLabel, metaLabel);
                HBox row = new HBox(8, icon, textBox);
                row.setAlignment(Pos.CENTER_LEFT);
                row.setPadding(new Insets(3, 6, 3, 6));
                setGraphic(row);
                setText(null);
            }
        });

        suggestionsPopup = new Popup();
        suggestionsPopup.setAutoHide(true);
        suggestionsPopup.getContent().add(suggestionsList);

        suggestionsList.setOnMouseClicked(e -> {
            DriveItem chosen = suggestionsList.getSelectionModel().getSelectedItem();
            if (chosen != null) {
                chooseSuggestion(chosen);
            }
        });
        suggestionsList.setOnKeyPressed(e -> {
            if (e.getCode() == KeyCode.ENTER) {
                DriveItem chosen = suggestionsList.getSelectionModel().getSelectedItem();
                if (chosen != null) {
                    chooseSuggestion(chosen);
                    e.consume();
                }
            } else if (e.getCode() == KeyCode.ESCAPE) {
                hideSuggestions();
                searchField.requestFocus();
                e.consume();
            }
        });

        searchField.textProperty().addListener((obs, oldVal, newVal) -> {
            boolean hasText = newVal != null && !newVal.isEmpty();
            clearSearchButton.setVisible(hasText);
            clearSearchButton.setManaged(hasText);
            onCriteriaChanged.run();
            if (!suppressSuggestions) {
                updateSuggestionsPopup();
            }
        });
        searchField.focusedProperty().addListener((obs, wasFocused, isFocused) -> {
            if (isFocused) {
                updateSuggestionsPopup();
            } else if (!suggestionsList.isFocused()) {
                hideSuggestions();
            }
        });
        searchField.setOnKeyPressed(e -> {
            if (e.getCode() == KeyCode.DOWN && suggestionsPopup.isShowing() && !suggestionsList.getItems().isEmpty()) {
                suggestionsList.getSelectionModel().selectFirst();
                suggestionsList.requestFocus();
                e.consume();
            } else if (e.getCode() == KeyCode.ENTER && suggestionsPopup.isShowing()) {
                DriveItem chosen = suggestionsList.getSelectionModel().getSelectedItem();
                if (chosen == null && !suggestionsList.getItems().isEmpty()) {
                    chosen = suggestionsList.getItems().getFirst();
                }
                if (chosen != null) {
                    chooseSuggestion(chosen);
                    e.consume();
                }
            } else if (e.getCode() == KeyCode.ESCAPE) {
                if (suggestionsPopup.isShowing()) {
                    hideSuggestions();
                } else if (!searchField.getText().isEmpty()) {
                    clearSearch();
                }
                getRoot().requestFocus();
                e.consume();
            }
        });

        // Scope segmented toggle (Current folder vs Global)
        folderScopeButton = new Button(SearchScope.CURRENT_FOLDER.label());
        folderScopeButton.setFocusTraversable(false);
        folderScopeButton.setTooltip(new Tooltip("Szukaj i filtruj w bieżącym folderze"));
        folderScopeButton.setOnAction(e -> setSearchScope(SearchScope.CURRENT_FOLDER));

        globalScopeButton = new Button(SearchScope.GLOBAL.label());
        globalScopeButton.setFocusTraversable(false);
        globalScopeButton.setTooltip(new Tooltip("Szukaj i filtruj na całym Dysku Google"));
        globalScopeButton.setOnAction(e -> setSearchScope(SearchScope.GLOBAL));

        scopeToggle = new HBox(2, folderScopeButton, globalScopeButton);
        scopeToggle.setAlignment(Pos.CENTER_LEFT);
        scopeToggle.setPadding(new Insets(2));
        scopeToggle.setStyle(
                "-fx-background-color: #ffffff; -fx-border-color: #cbd5e1; -fx-border-width: 1; -fx-border-radius: 7; -fx-background-radius: 7;");
        updateScopeStyles();

        // Type filter ComboBox
        typeFilterCombo = new ComboBox<>(FXCollections.observableArrayList(TypeFilter.values()));
        typeFilterCombo.setValue(TypeFilter.ALL);
        typeFilterCombo.setFocusTraversable(false);
        typeFilterCombo.setTooltip(new Tooltip("Filtruj według typu pliku"));
        typeFilterCombo.setCellFactory(lv -> createTypeFilterCell());
        typeFilterCombo.setButtonCell(createTypeFilterCell());
        typeFilterCombo.valueProperty().addListener((obs, o, n) -> {
            onCriteriaChanged.run();
            if (searchField.isFocused()) {
                updateSuggestionsPopup();
            }
        });

        // Sort field ComboBox + ASC/DESC toggle
        sortFieldCombo = new ComboBox<>(FXCollections.observableArrayList(SortOptions.values()));
        sortFieldCombo.setValue(SortOptions.NAME);
        sortFieldCombo.setFocusTraversable(false);
        sortFieldCombo.setTooltip(new Tooltip("Sortuj według"));
        sortFieldCombo.setCellFactory(lv -> createSortOptionCell());
        sortFieldCombo.setButtonCell(createSortOptionCell());
        sortFieldCombo.valueProperty().addListener((obs, o, n) -> onCriteriaChanged.run());

        sortDirectionButton = new Button();
        sortDirectionButton.setFocusTraversable(false);
        UiStyles.styleModernButton(
                sortDirectionButton,
                "-fx-background-color: #ffffff; -fx-border-color: #cbd5e1; -fx-border-width: 1; -fx-padding: 6 8 6 8; -fx-background-radius: 7; -fx-border-radius: 7; -fx-cursor: hand;",
                "-fx-background-color: #f1f5f9; -fx-border-color: #94a3b8; -fx-border-width: 1; -fx-padding: 6 8 6 8; -fx-background-radius: 7; -fx-border-radius: 7; -fx-cursor: hand;");
        sortDirectionButton.setOnAction(e -> toggleSortDirection());
        updateSortDirectionIcon();

        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);

        // View mode toggle (Grid <-> List)
        gridViewButton = new Button("", LucideIcon.LAYOUT_GRID.create(15, Color.web("#1d4ed8"), 1.7));
        gridViewButton.setFocusTraversable(false);
        gridViewButton.setTooltip(new Tooltip("Widok siatki (kafelki)"));
        gridViewButton.setOnAction(e -> setViewMode(ViewMode.GRID));

        listViewButton = new Button("", LucideIcon.LIST.create(15, Color.web("#475569"), 1.7));
        listViewButton.setFocusTraversable(false);
        listViewButton.setTooltip(new Tooltip("Widok listy (tabela)"));
        listViewButton.setOnAction(e -> setViewMode(ViewMode.LIST));

        HBox viewToggle = new HBox(2, gridViewButton, listViewButton);
        viewToggle.setAlignment(Pos.CENTER);
        viewToggle.setPadding(new Insets(2));
        viewToggle.setStyle(
                "-fx-background-color: #ffffff; -fx-border-color: #cbd5e1; -fx-border-width: 1; -fx-border-radius: 7; -fx-background-radius: 7;");
        updateViewModeStyles();

        root = new HBox(8, searchBox, scopeToggle, typeFilterCombo, sortFieldCombo, sortDirectionButton, spacer,
                viewToggle);
        root.setAlignment(Pos.CENTER_LEFT);
        root.setPadding(new Insets(7, 16, 7, 16));
        root.setStyle(
                "-fx-background-color: #f8fafc; -fx-border-color: transparent transparent #e2e8f0 transparent; -fx-border-width: 0 0 1 0;");
    }

    public HBox getRoot() {
        return root;
    }

    public String getSearchText() {
        return searchField.getText() == null ? "" : searchField.getText();
    }

    public SearchScope getSearchScope() {
        return searchScope;
    }

    public TypeFilter getTypeFilter() {
        return typeFilterCombo.getValue() != null ? typeFilterCombo.getValue() : TypeFilter.ALL;
    }

    public SortOptions getSortField() {
        return sortFieldCombo.getValue() != null ? sortFieldCombo.getValue() : SortOptions.NAME;
    }

    public SortDirection getSortDirection() {
        return sortDirection;
    }

    public ViewMode getViewMode() {
        return viewMode;
    }

    public boolean isAnyFilterActive() {
        return !getSearchText().isBlank()
                || getTypeFilter() != TypeFilter.ALL
                || (activeSection == DriveSection.MYSECTION && searchScope == SearchScope.GLOBAL);
    }

    public void setSection(DriveSection section) {
        this.activeSection = section != null ? section : DriveSection.MYSECTION;
        boolean showScope = this.activeSection == DriveSection.MYSECTION;
        scopeToggle.setVisible(showScope);
        scopeToggle.setManaged(showScope);
        String prompt = switch (this.activeSection) {
            case MYSECTION -> "Szukaj po nazwie... (Ctrl+F)";
            case SHARED_WITH_ME -> "Szukaj w udostępnionych... (Ctrl+F)";
            case STARRED -> "Szukaj w oznaczonych gwiazdką... (Ctrl+F)";
            case TRASH -> "Szukaj w koszu... (Ctrl+F)";
        };
        searchField.setPromptText(prompt);
        hideSuggestions();
    }

    public void focusSearch() {
        searchField.requestFocus();
        searchField.selectAll();
    }

    public void clearSearch() {
        suppressSuggestions = true;
        try {
            searchField.clear();
        } finally {
            suppressSuggestions = false;
        }
        hideSuggestions();
    }

    public void resetFilters() {
        suppressSuggestions = true;
        try {
            searchField.clear();
            searchScope = SearchScope.CURRENT_FOLDER;
            updateScopeStyles();
            typeFilterCombo.setValue(TypeFilter.ALL);
        } finally {
            suppressSuggestions = false;
        }
        hideSuggestions();
    }

    public void setControlsDisabled(boolean disabled) {
        searchField.setDisable(disabled);
        clearSearchButton.setDisable(disabled);
        folderScopeButton.setDisable(disabled);
        globalScopeButton.setDisable(disabled);
        typeFilterCombo.setDisable(disabled);
        sortFieldCombo.setDisable(disabled);
        sortDirectionButton.setDisable(disabled);
        gridViewButton.setDisable(disabled);
        listViewButton.setDisable(disabled);
        if (disabled) {
            hideSuggestions();
        }
    }

    public void hideSuggestions() {
        if (suggestionsPopup.isShowing()) {
            suggestionsPopup.hide();
        }
    }

    private void setSearchScope(SearchScope scope) {
        if (this.searchScope == scope) {
            return;
        }
        this.searchScope = scope;
        updateScopeStyles();
        onCriteriaChanged.run();
        if (searchField.isFocused()) {
            updateSuggestionsPopup();
        }
    }

    private void updateScopeStyles() {
        folderScopeButton.setStyle(searchScope == SearchScope.CURRENT_FOLDER
                ? SEGMENT_ACTIVE_STYLE
                : SEGMENT_INACTIVE_STYLE);
        globalScopeButton.setStyle(searchScope == SearchScope.GLOBAL
                ? SEGMENT_ACTIVE_STYLE
                : SEGMENT_INACTIVE_STYLE);
    }

    private void toggleSortDirection() {
        sortDirection = (sortDirection == SortDirection.ASC) ? SortDirection.DESC : SortDirection.ASC;
        updateSortDirectionIcon();
        onCriteriaChanged.run();
    }

    private void updateSortDirectionIcon() {
        if (sortDirection == SortDirection.ASC) {
            sortDirectionButton.setGraphic(LucideIcon.ARROW_UP_NARROW_WIDE.create(15, Color.web("#334155"), 1.7));
            sortDirectionButton.setTooltip(new Tooltip("Sortowanie: rosnąco (kliknij, aby zmienić na malejąco)"));
        } else {
            sortDirectionButton.setGraphic(LucideIcon.ARROW_DOWN_WIDE_NARROW.create(15, Color.web("#334155"), 1.7));
            sortDirectionButton.setTooltip(new Tooltip("Sortowanie: malejąco (kliknij, aby zmienić na rosnąco)"));
        }
    }

    private void setViewMode(ViewMode mode) {
        if (this.viewMode == mode) {
            return;
        }
        this.viewMode = mode;
        updateViewModeStyles();
        onViewModeChanged.accept(mode);
    }

    private void updateViewModeStyles() {
        boolean isGrid = viewMode == ViewMode.GRID;
        gridViewButton.setStyle(isGrid ? VIEW_BTN_ACTIVE_STYLE : VIEW_BTN_INACTIVE_STYLE);
        gridViewButton.setGraphic(LucideIcon.LAYOUT_GRID.create(
                15, Color.web(isGrid ? "#1d4ed8" : "#475569"), 1.7));

        listViewButton.setStyle(!isGrid ? VIEW_BTN_ACTIVE_STYLE : VIEW_BTN_INACTIVE_STYLE);
        listViewButton.setGraphic(LucideIcon.LIST.create(
                15, Color.web(!isGrid ? "#1d4ed8" : "#475569"), 1.7));
    }

    private void updateSuggestionsPopup() {
        if (getSearchText().isBlank() || searchField.getScene() == null || searchField.getScene().getWindow() == null) {
            hideSuggestions();
            return;
        }
        List<DriveItem> suggestions = suggestionsSupplier.get();
        if (suggestions.isEmpty()) {
            hideSuggestions();
            return;
        }
        suggestionsList.getItems().setAll(suggestions);
        double rowHeight = 44.0;
        suggestionsList.setPrefHeight(Math.min(260.0, suggestions.size() * rowHeight + 8.0));
        suggestionsList.setPrefWidth(Math.max(300.0, searchField.getWidth() + 80.0));

        Bounds bounds = searchField.localToScreen(searchField.getBoundsInLocal());
        if (bounds != null) {
            if (!suggestionsPopup.isShowing()) {
                suggestionsPopup.show(searchField.getScene().getWindow(), bounds.getMinX(), bounds.getMaxY() + 4);
            } else {
                suggestionsPopup.setX(bounds.getMinX());
                suggestionsPopup.setY(bounds.getMaxY() + 4);
            }
        }
    }

    private void chooseSuggestion(DriveItem item) {
        hideSuggestions();
        onSuggestionSelected.accept(item);
    }

    private ListCell<TypeFilter> createTypeFilterCell() {
        return new ListCell<>() {
            @Override
            protected void updateItem(TypeFilter item, boolean empty) {
                super.updateItem(item, empty);
                setText(empty || item == null ? null : item.label());
            }
        };
    }

    private ListCell<SortOptions> createSortOptionCell() {
        return new ListCell<>() {
            @Override
            protected void updateItem(SortOptions item, boolean empty) {
                super.updateItem(item, empty);
                setText(empty || item == null ? null : sortOptionLabel(item));
            }
        };
    }

    private static String sortOptionLabel(SortOptions option) {
        return switch (option) {
            case NAME -> "Nazwa";
            case MODIFICATION_DATE -> "Data modyfikacji";
            case SIZE -> "Rozmiar";
            case TYPE -> "Typ";
        };
    }
}
