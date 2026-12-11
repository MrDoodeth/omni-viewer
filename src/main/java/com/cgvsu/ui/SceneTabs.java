package com.cgvsu.ui;

import com.cgvsu.scene.SceneDocument;
import com.cgvsu.scene.SceneWorkspace;
import javafx.beans.value.ChangeListener;
import javafx.scene.control.Tab;
import javafx.scene.control.TabPane;
import javafx.scene.control.Tooltip;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Predicate;

/**
 * Adapts workspace selection and lifetime to a JavaFX tab bar.
 */
final class SceneTabs {
    private final TabPane tabPane;
    private final SceneWorkspace workspace;
    private final Runnable changed;
    private final Predicate<SceneDocument> requestClose;
    private final Map<SceneDocument, Tab> tabs = new HashMap<>();
    private final ChangeListener<Tab> selectionListener;
    private boolean synchronizing;

    SceneTabs(TabPane tabPane, SceneWorkspace workspace, Runnable changed, Predicate<SceneDocument> requestClose) {
        this.tabPane = tabPane;
        this.workspace = workspace;
        this.changed = changed;
        this.requestClose = requestClose;
        selectionListener = (observable, previous, selected) -> {
            if (synchronizing || selected == null) return;
            workspace.select((SceneDocument) selected.getUserData());
            changed.run();
        };
        tabPane.getSelectionModel().selectedItemProperty().addListener(selectionListener);
    }

    void createScene() {
        workspace.createScene();
        changed.run();
    }

    private Tab createTab(SceneDocument document) {
        Tab tab = new Tab();
        tab.setUserData(document);
        tab.setOnCloseRequest(event -> {
            event.consume();
            if (workspace.getDocuments().size() > 1 && !document.isEditing() && requestClose.test(document)) {
                workspace.close(document);
                changed.run();
            }
        });
        return tab;
    }

    void refresh() {
        synchronizing = true;
        try {
            tabs.keySet().removeIf(document -> !workspace.contains(document));
            List<SceneDocument> documents = workspace.getDocuments();
            List<Tab> orderedTabs = documents.stream().map(document -> {
                Tab tab = tabs.computeIfAbsent(document, this::createTab);
                tab.setText(document.getDisplayName() + (document.isBusy() ? " …" : ""));
                tab.setClosable(documents.size() > 1 && !document.isEditing());
                tab.setTooltip(new Tooltip(document.getModelPath() == null ? "Empty scene" : document.getModelPath().toString()));
                return tab;
            }).toList();
            if (!tabPane.getTabs().equals(orderedTabs)) tabPane.getTabs().setAll(orderedTabs);
            tabPane.getSelectionModel().select(tabs.get(workspace.getActiveDocument()));
        } finally {
            synchronizing = false;
        }
    }

    void dispose() {
        tabPane.getSelectionModel().selectedItemProperty().removeListener(selectionListener);
    }
}
